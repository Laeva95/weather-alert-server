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
 * 앱 로그인 유지용 Refresh Token. 원문은 앱만 갖고, DB에는 SHA-256 해시만 둔다.
 * 기기(로그인)마다 한 행. 재발급하면 행을 지우고 새로 만든다(rotation), 로그아웃하면 지운다.
 */
@Entity
@Table(name = "refresh_token",
	uniqueConstraints = @UniqueConstraint(name = "uk_refresh_token_hash", columnNames = "token_hash"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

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

	@Column(nullable = false)
	private LocalDateTime createdAt;

	public static RefreshToken issue(Member member, String tokenHash, LocalDateTime now, LocalDateTime expiresAt) {
		RefreshToken token = new RefreshToken();
		token.member = member;
		token.tokenHash = tokenHash;
		token.createdAt = now;
		token.expiresAt = expiresAt;
		return token;
	}

	public boolean isExpired(LocalDateTime now) {
		return !now.isBefore(expiresAt);
	}
}
