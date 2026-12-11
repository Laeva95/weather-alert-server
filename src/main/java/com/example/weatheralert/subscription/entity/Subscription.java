package com.example.weatheralert.subscription.entity;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.region.entity.Region;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림 구독(조건). "매일 notifyTime에 region 예보를 보고, 조건 중 하나라도 맞으면 channel로 알려 줘."
 *
 * <p>조건 (null이면 사용 안 함, 최소 1개 필수)
 * <ul>
 *   <li>rainProbabilityThreshold: 강수확률이 이 값(%) 이상이면</li>
 *   <li>minTempBelow: 최저기온이 이 값(℃) 이하이면</li>
 *   <li>maxTempAbove: 최고기온이 이 값(℃) 이상이면</li>
 * </ul>
 */
@Entity
@Table(name = "subscription",
	// 중복 알림 방지의 최종 방어선: 서비스의 중복 확인(조회)은 동시에 두 요청이 오면 둘 다 통과할 수 있다
	// (버튼 두 번 클릭 등). DB 제약은 동시에 와도 하나만 저장되게 보장한다. → SubscriptionService.saveCheckingDuplicate
	uniqueConstraints = @UniqueConstraint(name = "uk_subscription_member_region_time_channel",
		columnNames = {"member_id", "region_id", "notify_time", "channel"}),
	indexes = {
	@Index(name = "idx_subscription_member", columnList = "member_id"),
	// Phase 5 스케줄러: "켜져 있고 알림 시각이 된 구독" 조회용
	@Index(name = "idx_subscription_enabled_time", columnList = "enabled, notify_time")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Subscription {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// LAZY: 구독을 조회할 때 회원/지역을 바로 가져오지 않는다. 필요할 때만 fetch join으로 함께 가져온다.
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "region_id", nullable = false)
	private Region region;

	@Column(nullable = false)
	private LocalTime notifyTime;

	private Integer rainProbabilityThreshold;

	private Integer minTempBelow;

	private Integer maxTempAbove;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NotificationChannel channel;

	@Column(nullable = false)
	private boolean enabled;

	/**
	 * 마지막으로 알림을 "처리"한 날짜 (하루 중복 발송 방지).
	 * 조건이 맞지 않아 보내지 않은 날도 기록한다. 그래야 매분 다시 판정하지 않는다.
	 */
	private LocalDate lastSentDate;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	private Subscription(Member member, LocalDateTime createdAt) {
		this.member = member;
		this.enabled = true;
		this.createdAt = createdAt;
	}

	public static Subscription create(Member member, Region region, LocalTime notifyTime,
		Integer rainProbabilityThreshold, Integer minTempBelow, Integer maxTempAbove,
		NotificationChannel channel, LocalDateTime now) {
		Subscription subscription = new Subscription(member, now);
		subscription.update(region, notifyTime, rainProbabilityThreshold, minTempBelow, maxTempAbove, channel);
		return subscription;
	}

	/** 조건 변경. 도메인 규칙(조건 1개 이상, 선택 가능한 채널)은 엔티티가 직접 지킨다. */
	public void update(Region region, LocalTime notifyTime, Integer rainProbabilityThreshold,
		Integer minTempBelow, Integer maxTempAbove, NotificationChannel channel) {
		if (rainProbabilityThreshold == null && minTempBelow == null && maxTempAbove == null) {
			throw new BusinessException(ErrorCode.SUBSCRIPTION_CONDITION_REQUIRED);
		}
		if (channel == null || !channel.isSelectable()) {
			throw new BusinessException(ErrorCode.CHANNEL_NOT_SUPPORTED);
		}
		this.region = region;
		this.notifyTime = notifyTime.truncatedTo(ChronoUnit.MINUTES); // 스케줄러가 분 단위로 동작
		this.rainProbabilityThreshold = rainProbabilityThreshold;
		this.minTempBelow = minTempBelow;
		this.maxTempAbove = maxTempAbove;
		this.channel = channel;
	}

	public void changeEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public void toggle() {
		this.enabled = !this.enabled;
	}

	/**
	 * 어느 날짜의 예보로 판정할지. 알림 시각이 12시 전이면 오늘, 12시부터는 내일.
	 * 예: 07:00 → 오늘 날씨, 21:00 → 내일 날씨를 미리 알림
	 */
	public static boolean forecastsTomorrow(LocalTime notifyTime) {
		return !notifyTime.isBefore(LocalTime.NOON);
	}

	public LocalDate forecastDate(LocalDate today) {
		return forecastsTomorrow(notifyTime) ? today.plusDays(1) : today;
	}
}
