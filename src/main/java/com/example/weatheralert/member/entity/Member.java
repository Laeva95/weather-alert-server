package com.example.weatheralert.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원. 비밀번호는 BCrypt로 인코딩된 값만 저장한다. */
@Entity
@Table(name = "member", uniqueConstraints = @UniqueConstraint(name = "uk_member_email", columnNames = "email"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String email;

	/** BCrypt 해시 (60자). 원문 비밀번호는 저장하지 않는다. */
	@Column(nullable = false, length = 100)
	private String password;

	@Column(nullable = false, length = 20)
	private String nickname;

	@Enumerated(EnumType.STRING) // 숫자(ORDINAL)로 저장하면 enum 순서가 바뀔 때 데이터가 꼬인다
	@Column(nullable = false, length = 20)
	private MemberRole role;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	/** 이메일 인증 시각. null이면 미인증 (EMAIL 알림을 받을 수 없다) */
	private LocalDateTime emailVerifiedAt;

	private Member(String email, String encodedPassword, String nickname, MemberRole role, LocalDateTime createdAt) {
		this.email = email;
		this.password = encodedPassword;
		this.nickname = nickname;
		this.role = role;
		this.createdAt = createdAt;
	}

	/** 일반 회원 생성. 가입 시각은 Clock 기준으로 서비스에서 넘겨받는다. */
	public static Member createUser(String email, String encodedPassword, String nickname, LocalDateTime createdAt) {
		return new Member(email, encodedPassword, nickname, MemberRole.USER, createdAt);
	}

	public boolean isEmailVerified() {
		return emailVerifiedAt != null;
	}

	/** 이메일 인증 완료. 이미 인증됐으면 처음 인증 시각을 유지한다. */
	public void verifyEmail(LocalDateTime now) {
		if (emailVerifiedAt == null) {
			emailVerifiedAt = now;
		}
	}
}
