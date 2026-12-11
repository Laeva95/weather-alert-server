package com.example.weatheralert.global.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** 추측할 수 없는 무작위 토큰 생성과 SHA-256 해시 (DB에는 원문 대신 해시만 저장) */
public final class TokenHashes {

	private static final SecureRandom RANDOM = new SecureRandom();

	private TokenHashes() {
	}

	/** 32바이트 무작위 값 → Base64 URL (43자, URL에 그대로 넣을 수 있음) */
	public static String randomToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** SHA-256 16진수 (64자) */
	public static String sha256(String raw) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
