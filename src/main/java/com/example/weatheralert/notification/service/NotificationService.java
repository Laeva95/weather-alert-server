package com.example.weatheralert.notification.service;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.notification.dto.AlertDecision;
import com.example.weatheralert.notification.dto.DueTarget;
import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.notification.sender.NotificationDispatcher;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
 *   <li>구독마다: 오늘 처리 선점(claim) → 조건 판정 → 맞으면 발송 → 이력 저장</li>
 * </ol>
 * 이 클래스에는 트랜잭션을 걸지 않는다. 기상청 호출, 메일 발송처럼 느린 작업 동안 DB 커넥션을 잡고 있지 않도록
 * 짧은 DB 작업만 NotificationTargetService/NotificationHistoryService의 트랜잭션으로 처리한다.
 * 구독마다 따로 커밋되므로 한 건이 실패해도 다른 건은 영향이 없다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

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

		Counter counter = new Counter();
		groups.forEach((key, group) -> {
			DailyForecast forecast;
			try {
				forecast = forecastService.getDailyForecast(group.getFirst().regionId(), key.date());
			} catch (RuntimeException e) {
				// 처리 선점(claim) 전이므로 다음 실행(1분 뒤)에 다시 시도된다
				log.warn("[알림] 예보 조회 실패, 다음 실행에서 재시도: 격자({}, {}) {} / {}건 / {}",
					key.nx(), key.ny(), key.date(), group.size(), e.getMessage());
				counter.forecastFailed += group.size();
				return;
			}
			for (DueTarget target : group) {
				try {
					counter.add(processOne(target, forecast, today, now));
				} catch (RuntimeException e) {
					log.error("[알림] 구독 {} 처리 중 오류 (다른 구독은 계속 처리)", target.subscriptionId(), e);
					counter.add(Outcome.ERROR);
				}
			}
		});

		RunResult result = counter.toResult(targets.size(), groups.size());
		log.info("[알림] 대상 {}건 (예보 조회 {}회): 발송 {}, 조건 불일치 {}, 발송 실패 {}, 이미 처리됨 {}, 예보 실패 {}, 오류 {}",
			result.total(), result.forecastCalls(), result.sent(), result.notMatched(), result.failed(),
			result.skipped(), result.forecastFailed(), result.error());
		return result;
	}

	private Outcome processOne(DueTarget target, DailyForecast forecast, LocalDate today, LocalDateTime now) {
		// 1) 오늘 처리 선점. 이미 처리됐으면(동시에 다른 실행이 가져감) 건너뛴다 → 중복 발송 방지
		if (!targetService.claim(target.subscriptionId(), today)) {
			return Outcome.SKIPPED;
		}
		// 2) 판정. 맞지 않아도 오늘은 처리 완료 (매분 다시 판정하지 않음)
		AlertDecision decision = evaluator.evaluate(target.condition(), target.regionName(), forecast, today);
		if (!decision.matched()) {
			return Outcome.NOT_MATCHED;
		}
		// 3) 발송 + 이력
		return send(target, decision.title(), decision.body(), now, false).success() ? Outcome.SENT : Outcome.FAILED;
	}

	/**
	 * 개발용 "지금 테스트 발송": 시각, 켜짐 여부, 오늘 처리 여부와 상관없이 지금 판정해서 바로 보낸다.
	 * 조건에 맞지 않아도 보내되 그 사실을 본문에 적는다. 오늘 처리 기록(lastSentDate)은 건드리지 않는다.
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
		SendResult result = send(target, "[테스트] " + decision.title(), body, now, true);
		return new TestSendResult(decision.matched(), result.success(), result.usedChannel(), result.failReason());
	}

	private SendResult send(DueTarget target, String title, String body, LocalDateTime now, boolean test) {
		NotificationMessage message = new NotificationMessage(target.email(), target.nickname(), title, body);
		// 이메일 인증 전에 만든 EMAIL 구독(기능 추가 전 데이터 등)은 보내지 않고 실패로 기록
		if (target.channel() == NotificationChannel.EMAIL && !target.emailVerified()) {
			String reason = "이메일 미인증: 내 정보에서 이메일 인증을 완료해 주세요.";
			historyService.record(target, NotificationChannel.EMAIL, title + "\n" + body, false, reason, test, now);
			return new SendResult(false, NotificationChannel.EMAIL, reason);
		}
		NotificationChannel used;
		try {
			used = dispatcher.dispatch(target.channel(), message);
		} catch (RuntimeException e) {
			String reason = e.getClass().getSimpleName() + ": " + e.getMessage();
			log.warn("[알림] 구독 {} 발송 실패: {}", target.subscriptionId(), reason);
			historyService.record(target, target.channel(), title + "\n" + body, false, reason, test, now);
			return new SendResult(false, target.channel(), reason);
		}
		historyService.record(target, used, title + "\n" + body, true, null, test, now);
		return new SendResult(true, used, null);
	}

	enum Outcome { SENT, NOT_MATCHED, FAILED, SKIPPED, ERROR }

	private record SendResult(boolean success, NotificationChannel usedChannel, String failReason) {
	}

	public record TestSendResult(boolean matched, boolean success, NotificationChannel usedChannel,
		String failReason) {
	}

	/** 한 번 실행한 결과 (로그와 테스트 확인용) */
	public record RunResult(int total, int forecastCalls, int sent, int notMatched, int failed, int skipped,
		int forecastFailed, int error) {

		static final RunResult EMPTY = new RunResult(0, 0, 0, 0, 0, 0, 0, 0);
	}

	private static final class Counter {

		int sent, notMatched, failed, skipped, forecastFailed, error;

		void add(Outcome outcome) {
			switch (outcome) {
				case SENT -> sent++;
				case NOT_MATCHED -> notMatched++;
				case FAILED -> failed++;
				case SKIPPED -> skipped++;
				case ERROR -> error++;
			}
		}

		RunResult toResult(int total, int forecastCalls) {
			return new RunResult(total, forecastCalls, sent, notMatched, failed, skipped, forecastFailed, error);
		}
	}
}
