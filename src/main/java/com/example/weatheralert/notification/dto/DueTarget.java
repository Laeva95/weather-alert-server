package com.example.weatheralert.notification.dto;

import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.entity.Subscription;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 발송 대상 1건의 스냅샷. 트랜잭션 안에서 엔티티를 이 값으로 복사해 두고,
 * 바깥(기상청 호출, 메일 발송 등 느린 작업)에서는 엔티티 대신 이 값만 쓴다.
 */
public record DueTarget(
	Long subscriptionId,
	Long memberId,
	String email,
	String nickname,
	boolean emailVerified,
	Long regionId,
	String regionName,
	int nx,
	int ny,
	AlertCondition condition,
	NotificationChannel channel,
	LocalTime notifyTime,
	LocalDate forecastDate
) {

	/** region, member가 로딩된 엔티티로, 트랜잭션 안에서 호출해야 한다. */
	public static DueTarget from(Subscription s, LocalDate today) {
		return new DueTarget(s.getId(), s.getMember().getId(), s.getMember().getEmail(), s.getMember().getNickname(),
			s.getMember().isEmailVerified(),
			s.getRegion().getId(), s.getRegion().getFullName(), s.getRegion().getNx(), s.getRegion().getNy(),
			AlertCondition.from(s), s.getChannel(), s.getNotifyTime(), s.forecastDate(today));
	}

	/** 같은 격자 + 같은 날짜면 예보가 같다 → 기상청 조회를 한 번만 하기 위한 묶음 키 */
	public GridDateKey gridDateKey() {
		return new GridDateKey(nx, ny, forecastDate);
	}

	/** 같은 회원 + 같은 채널 + 같은 알림 시각이면 한 통으로 묶어 보낸다 (지역은 달라도 됨) */
	public BundleKey bundleKey() {
		return new BundleKey(memberId, channel, notifyTime);
	}

	public record BundleKey(Long memberId, NotificationChannel channel, LocalTime notifyTime) {
	}

	public record GridDateKey(int nx, int ny, LocalDate date) {
	}
}
