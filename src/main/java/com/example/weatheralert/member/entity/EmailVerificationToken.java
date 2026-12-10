package com.example.weatheralert.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 이메일 인증 토큰.
 *
 * <p>링크에 들어가는 원문 토큰은 저장하지 않고 SHA-256 해시만 저장한다.
 * DB가 유출돼도 해시로는 인증 링크를 만들 수 없다 (비밀번호를 해시로 저장하는 것과 같은 이유).
 * 토큰 자체가 충분히 긴 무작위 값이라 BCrypt 같은 느린 해시 대신 SHA-256으로 충분하고, 해시로 바로 조회할 수 있다.
 */
@Entity
@Table(name = "email_verification_token",
	uniqueConstraints = @UniqueConstraint(name = "uk_email_verification_token_hash", columnNames = "token_hash"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailVerificationToken {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(nullable = false, length = 64)
	private String tokenHash;

	@Column(nullable = false)
	private LocalDateTime expiresAt;

	/** 사용한 시각 (한 번만 사용 가능) */
	private LocalDateTime usedAt;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static EmailVerificationToken issue(Member member, String tokenHash, LocalDateTime now,
		LocalDateTime expiresAt) {
		EmailVerificationToken token = new EmailVerificationToken();
		token.member = member;
		token.tokenHash = tokenHash;
		token.createdAt = now;
		token.expiresAt = expiresAt;
		return token;
	}

	public boolean isUsed() {
		return usedAt != null;
	}

	public boolean isExpired(LocalDateTime now) {
		return !now.isBefore(expiresAt);
	}

	public void markUsed(LocalDateTime now) {
		this.usedAt = now;
	}
}
