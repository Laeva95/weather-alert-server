package com.example.weatheralert.notification.service;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.notification.dto.AlertDecision;
import com.example.weatheralert.notification.dto.DueTarget;
import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.notification.sender.NotificationDispatcher;
import com.example.weatheralert.notification.sender.NotificationSendException;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 알림 발송의 전체 흐름.
 * <ol>
 *   <li>대상 조회: 켜져 있고, 알림 시각이 지났고(최근 catchUpMinutes 안), 오늘 아직 처리하지 않은 구독</li>
 *   <li>같은 격자 + 같은 날짜끼리 묶어서 예보를 한 번만 조회 (같은 발표시각은 캐시도 적용)</li>
 *   <li>구독마다: 오늘 처리 선점(claim) → 조건 판정. 맞은 것만 모아 둔다</li>
 *   <li>맞은 알림을 <b>회원 + 채널 + 알림 시각</b>으로 묶어 한 통씩 발송 → 구독마다 이력 저장</li>
 * </ol>
 * 이 클래스에는 트랜잭션을 걸지 않는다. 기상청 호출, 메일 발송처럼 느린 작업 동안 DB 커넥션을 잡고 있지 않도록
 * 짧은 DB 작업만 NotificationTargetService/NotificationHistoryService의 트랜잭션으로 처리한다.
 * 구독마다 따로 커밋되므로 한 건이 실패해도 다른 건은 영향이 없다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

	static final String FORECAST_FAILED_MESSAGE = "[날씨 알림] 예보를 가져오지 못해 오늘 알림을 보내지 못했습니다.";
	static final String FORECAST_FAILED_REASON = "기상청 예보 조회 실패 (알림 시각부터 계속 실패)";

	private final NotificationTargetService targetService;
	private final NotificationHistoryService historyService;
	private final ForecastService forecastService;
	private final AlertRuleEvaluator evaluator;
	private final NotificationDispatcher dispatcher;
	private final NotificationProperties properties;
	private final Clock clock;

	/** 스케줄러가 매분 호출 */
	public RunResult sendDueNotifications() {
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		LocalTime to = now.toLocalTime();
		LocalDateTime catchUpStart = now.minusMinutes(properties.catchUpMinutes());
		// 자정을 넘어가는 범위는 자르기: 어제 시각의 알림은 어제 몫이다
		LocalTime from = catchUpStart.toLocalDate().isBefore(today) ? LocalTime.MIN : catchUpStart.toLocalTime();

		List<DueTarget> targets = targetService.findDueTargets(from, to, today);
		if (targets.isEmpty()) {
			return RunResult.EMPTY;
		}

		Map<DueTarget.GridDateKey, List<DueTarget>> groups = targets.stream()
			.collect(Collectors.groupingBy(DueTarget::gridDateKey, LinkedHashMap::new, Collectors.toList()));

		// 1) 예보 조회 + 선점 + 판정. 맞은 알림은 바로 보내지 않고 모아 둔다
		Counter counter = new Counter();
		List<Matched> matched = new ArrayList<>();
		groups.forEach((key, group) -> {
			DailyForecast forecast;
			try {
				forecast = forecastService.getDailyForecast(group.getFirst().regionId(), key.date());
			} catch (RuntimeException e) {
				// 처리 선점(claim) 전이므로 다음 실행(1분 뒤)에 다시 시도된다.
				// 단, 다음 실행부터 대상에서 빠지는(늦게 보낼 수 있는 시간이 끝난) 구독은 여기서 포기하고 실패 이력을 남긴다.
				log.warn("[알림] 예보 조회 실패, 다음 실행에서 재시도: 격자({}, {}) {} / {}건 / {}",
					key.nx(), key.ny(), key.date(), group.size(), e.getMessage());
				counter.forecastFailed += group.size();
				group.stream()
					.filter(target -> isLastChance(target, now))
					.forEach(target -> giveUp(target, today, now));
				return;
			}
			for (DueTarget target : group) {
				try {
					// 오늘 처리 선점. 이미 처리됐으면(동시에 다른 실행이 가져감) 건너뛴다 → 중복 발송 방지
					if (!targetService.claim(target.subscriptionId(), today)) {
						counter.skipped++;
						continue;
					}
					// 판정. 맞지 않아도 오늘은 처리 완료 (매분 다시 판정하지 않음)
					AlertDecision decision = evaluator.evaluate(target.condition(), target.regionName(), forecast,
						today);
					if (decision.matched()) {
						matched.add(new Matched(target, decision));
					} else {
						counter.notMatched++;
					}
				} catch (RuntimeException e) {
					log.error("[알림] 구독 {} 처리 중 오류 (다른 구독은 계속 처리)", target.subscriptionId(), e);
					counter.error++;
				}
			}
		});

		// 2) 같은 회원 + 같은 채널 + 같은 알림 시각은 한 통으로
		Map<DueTarget.BundleKey, List<Matched>> bundles = matched.stream()
			.sorted(Comparator.comparing(m -> m.target().subscriptionId()))
			.collect(Collectors.groupingBy(m -> m.target().bundleKey(), LinkedHashMap::new, Collectors.toList()));
		bundles.values().forEach(bundle -> {
			try {
				Message message = combine(bundle);
				SendResult result = send(bundle, message.title(), message.body(), now, false);
				if (result.success()) {
					counter.sent += bundle.size();
					counter.messages++;
				} else {
					counter.failed += bundle.size();
				}
			} catch (RuntimeException e) {
				log.error("[알림] 묶음 발송 중 오류 (구독 {})", bundle.stream().map(m -> m.target().subscriptionId()).toList(), e);
				counter.error += bundle.size();
			}
		});

		RunResult result = counter.toResult(targets.size(), groups.size());
		log.info("[알림] 대상 {}건 (예보 조회 {}회): 발송 {} (메시지 {}통), 조건 불일치 {}, 발송 실패 {}, 이미 처리됨 {}, 예보 실패 {}, 오류 {}",
			result.total(), result.forecastCalls(), result.sent(), result.messages(), result.notMatched(),
			result.failed(), result.skipped(), result.forecastFailed(), result.error());
		return result;
	}

	/**
	 * 이번이 이 구독을 보낼 마지막 실행인가? (다음 실행(1분 뒤)의 대상 범위에서 빠지면 마지막)
	 * 대상 범위 계산(sendDueNotifications의 from)과 같은 규칙을 1분 뒤 시각으로 적용한다.
	 * 다음 실행이 다음 날이면 오늘 알림은 모두 마지막이다.
	 */
	boolean isLastChance(DueTarget target, LocalDateTime now) {
		LocalDateTime nextRun = now.plusMinutes(1);
		if (!nextRun.toLocalDate().equals(now.toLocalDate())) {
			return true;
		}
		LocalDateTime nextCatchUpStart = nextRun.minusMinutes(properties.catchUpMinutes());
		LocalTime nextFrom = nextCatchUpStart.toLocalDate().isBefore(nextRun.toLocalDate())
			? LocalTime.MIN : nextCatchUpStart.toLocalTime();
		return target.notifyTime().isBefore(nextFrom);
	}

	/**
	 * 예보를 끝내 못 가져와 오늘 알림을 포기한다. 선점(claim)해서 오늘 처리 완료로 표시하고,
	 * 사용자가 "왜 안 왔는지" 알 수 있도록 실패 이력을 남긴다. (기록 없이 사라지지 않게)
	 */
	private void giveUp(DueTarget target, LocalDate today, LocalDateTime now) {
		try {
			if (!targetService.claim(target.subscriptionId(), today)) {
				return; // 다른 실행이 이미 처리함
			}
			historyService.record(target, target.channel(), FORECAST_FAILED_MESSAGE, false,
				FORECAST_FAILED_REASON, false, now, 1);
			log.warn("[알림] 구독 {}: 예보를 {}분 동안 가져오지 못해 오늘 알림을 포기하고 실패로 기록",
				target.subscriptionId(), properties.catchUpMinutes());
		} catch (RuntimeException e) {
			log.error("[알림] 구독 {} 포기 기록 중 오류", target.subscriptionId(), e);
		}
	}

	/**
	 * 한 통으로 보낼 제목과 본문. 한 건이면 판정 결과 그대로, 여러 건이면 지역별로 나눠 적는다.
	 * 묶음 안의 알림은 알림 시각이 같으므로 예보 날짜(오늘/내일)도 같다.
	 */
	static Message combine(List<Matched> bundle) {
		if (bundle.size() == 1) {
			AlertDecision only = bundle.getFirst().decision();
			return new Message(only.title(), only.body());
		}
		Matched first = bundle.getFirst();
		String day = first.decision().dayLabel();
		String title = "[날씨 알림] %s %s 외 %d곳".formatted(day, first.target().regionName(), bundle.size() - 1);
		StringBuilder body = new StringBuilder("%s 날씨 알림 %d곳입니다.".formatted(day, bundle.size()));
		for (Matched m : bundle) {
			body.append("\n\n[").append(m.target().regionName()).append("]\n").append(m.decision().detail());
		}
		return new Message(title, body.toString());
	}

	/**
	 * 개발용 "지금 테스트 발송": 시각, 켜짐 여부, 오늘 처리 여부와 상관없이 지금 판정해서 바로 보낸다.
	 * 조건에 맞지 않아도 보내되 그 사실을 본문에 적는다. 오늘 처리 기록(lastSentDate)은 건드리지 않는다.
	 * 버튼을 누른 그 알림 하나만 보낸다 (묶지 않음).
	 */
	public TestSendResult sendTest(Long memberId, Long subscriptionId) {
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		DueTarget target = targetService.findMyTarget(memberId, subscriptionId, today);
		DailyForecast forecast = forecastService.getDailyForecast(target.regionId(), target.forecastDate());
		AlertDecision decision = evaluator.evaluate(target.condition(), target.regionName(), forecast, today);

		String body = decision.matched()
			? decision.body()
			: "지금 예보로는 조건에 맞지 않아, 실제로는 보내지 않는 알림입니다.\n\n예보 요약: "
				+ AlertRuleEvaluator.summary(forecast);
		SendResult result = send(List.of(new Matched(target, decision)), "[테스트] " + decision.title(), body, now,
			true);
		return new TestSendResult(decision.matched(), result.success(), result.usedChannel(), result.failReason());
	}

	/**
	 * 한 통을 보내고, 묶음에 포함된 구독마다 이력을 남긴다 (성공/실패 모두 같은 결과).
	 * 묶음 안은 회원과 채널이 같으므로 받는 사람과 인증 여부도 같다.
	 */
	private SendResult send(List<Matched> bundle, String title, String body, LocalDateTime now, boolean test) {
		DueTarget first = bundle.getFirst().target();
		NotificationMessage message = new NotificationMessage(first.memberId(), first.email(), first.nickname(), title,
			body, first.regionId(), first.forecastDate());
		NotificationChannel used;
		String failReason = null;
		if (first.channel() == NotificationChannel.EMAIL && !first.emailVerified()) {
			// 이메일 인증 전에 만든 EMAIL 구독(기능 추가 전 데이터 등)은 보내지 않고 실패로 기록
			used = NotificationChannel.EMAIL;
			failReason = "이메일 미인증: 내 정보에서 이메일 인증을 완료해 주세요.";
		} else {
			try {
				used = dispatcher.dispatch(first.channel(), message);
			} catch (RuntimeException e) {
				used = first.channel();
				// NotificationSendException은 사용자용 문장이므로 그대로, 그 외(메일 오류 등)는 원인을 알 수 있게 종류도 함께
				failReason = e instanceof NotificationSendException ? e.getMessage()
					: e.getClass().getSimpleName() + ": " + e.getMessage();
				log.warn("[알림] 구독 {} 발송 실패: {}",
					bundle.stream().map(m -> m.target().subscriptionId()).toList(), failReason);
			}
		}
		boolean success = failReason == null;
		for (Matched m : bundle) {
			// 이력은 구독마다: 묶음이면 그 구독(지역) 부분만 남겨서 이력 화면에서 지역별로 볼 수 있게
			String historyMessage = bundle.size() == 1 ? title + "\n" + body
				: m.decision().title() + "\n" + m.decision().body();
			historyService.record(m.target(), used, historyMessage, success, failReason, test, now, bundle.size());
		}
		return new SendResult(success, used, failReason);
	}

	/** 판정에서 맞은 알림 1건 */
	record Matched(DueTarget target, AlertDecision decision) {
	}

	record Message(String title, String body) {
	}

	private record SendResult(boolean success, NotificationChannel usedChannel, String failReason) {
	}

	public record TestSendResult(boolean matched, boolean success, NotificationChannel usedChannel,
		String failReason) {
	}

	/**
	 * 한 번 실행한 결과 (로그와 테스트 확인용).
	 * sent/failed는 구독(알림) 수, messages는 실제로 나간 메시지 수 (묶음이면 여러 구독이 1통).
	 */
	public record RunResult(int total, int forecastCalls, int sent, int notMatched, int failed, int skipped,
		int forecastFailed, int error, int messages) {

		static final RunResult EMPTY = new RunResult(0, 0, 0, 0, 0, 0, 0, 0, 0);
	}

	private static final class Counter {

		int sent, notMatched, failed, skipped, forecastFailed, error, messages;

		RunResult toResult(int total, int forecastCalls) {
			return new RunResult(total, forecastCalls, sent, notMatched, failed, skipped, forecastFailed, error,
				messages);
		}
	}
}
