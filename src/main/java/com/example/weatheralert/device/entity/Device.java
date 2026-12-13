package com.example.weatheralert.device.entity;

import com.example.weatheralert.member.entity.Member;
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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 푸시를 받을 기기. Firebase Installation ID(FID) 하나가 "앱이 설치된 기기 한 대"를 가리킨다.
 * 기기 하나는 마지막으로 로그인한 회원 한 명의 것이다 (installationId 유일).
 */
@Entity
@Table(name = "device",
	uniqueConstraints = @UniqueConstraint(name = "uk_device_installation_id", columnNames = "installation_id"),
	indexes = @Index(name = "idx_device_member", columnList = "member_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Device {

	public static final int INSTALLATION_ID_MAX_LENGTH = 200;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	/** 대소문자를 구분하는 값이다 (MySQL은 V3에서 _bin 정렬로 지정) */
	@Column(nullable = false, length = INSTALLATION_ID_MAX_LENGTH)
	private String installationId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DevicePlatform platform;

	/** 앱이 마지막으로 등록(갱신)한 시각 */
	@Column(nullable = false)
	private LocalDateTime updatedAt;

	public static Device register(Member member, String installationId, DevicePlatform platform, LocalDateTime now) {
		Device device = new Device();
		device.member = member;
		device.installationId = installationId;
		device.platform = platform;
		device.updatedAt = now;
		return device;
	}
}
