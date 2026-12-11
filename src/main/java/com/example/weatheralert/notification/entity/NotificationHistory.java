package com.example.weatheralert.notification.entity;

import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.subscription.entity.NotificationChannel;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림 발송 이력 (성공/실패 모두).
 *
 * <p>구독(Subscription)은 FK로 연결하지 않고 id와 지역 이름만 복사해 둔다.
 * FK로 연결하면 이력이 있는 구독을 삭제할 수 없거나(FK 위반) 이력까지 같이 지워야 하는데,
 * 발송 이력은 "그때 무엇을 보냈는지"의 기록이라 구독이 지워져도 남아야 하기 때문이다.
 */
@Entity
@Table(name = "notification_history", indexes = {
	@Index(name = "idx_history_member_sent", columnList = "member_id, sent_at"),
	// 정리 스케줄러: 보관 기간이 지난 이력 찾기 (sent_at만으로 조회하므로 위 인덱스를 쓸 수 없다)
	@Index(name = "idx_history_sent", columnList = "sent_at")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	/** 발송 당시 구독 id (구독이 삭제되어도 값은 남는다) */
	@Column(nullable = false)
	private Long subscriptionId;

	@Column(nullable = false, length = 50)
	private String regionName;

	/** 어느 날짜의 예보로 판정했는지 */
	private LocalDate forecastDate;

	/** 실제로 사용한 채널 (EMAIL이 설정되지 않아 LOG로 대체됐으면 LOG) */
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NotificationChannel channel;

	@Column(nullable = false, length = 1000)
	private String message;

	@Column(nullable = false)
	private boolean success;

	@Column(length = 500)
	private String failReason;

	/** 개발용 "지금 테스트 발송"으로 보낸 것인지 */
	@Column(nullable = false)
	private boolean test;

	/** 한 통으로 묶여 나간 알림 수 (1 = 단독). 기존 데이터를 위해 null 허용, null도 단독으로 본다 */
	private Integer bundleSize;

	@Column(nullable = false)
	private LocalDateTime sentAt;

	public static NotificationHistory of(Member member, Long subscriptionId, String regionName,
		LocalDate forecastDate, NotificationChannel channel, String message, boolean success, String failReason,
		boolean test, LocalDateTime sentAt, int bundleSize) {
		NotificationHistory history = new NotificationHistory();
		history.member = member;
		history.subscriptionId = subscriptionId;
		history.regionName = regionName;
		history.forecastDate = forecastDate;
		history.channel = channel;
		history.message = truncate(message, 1000);
		history.success = success;
		history.failReason = truncate(failReason, 500);
		history.test = test;
		history.sentAt = sentAt;
		history.bundleSize = bundleSize;
		return history;
	}

	/** 다른 알림과 한 통으로 묶여 나갔는지 */
	public boolean isBundled() {
		return bundleSize != null && bundleSize > 1;
	}

	private static String truncate(String value, int max) {
		return value == null || value.length() <= max ? value : value.substring(0, max);
	}
}
