package com.example.weatheralert.member.dto;

import jakarta.validation.constraints.NotBlank;

/** 재발급/로그아웃 요청 */
public record RefreshTokenRequest(@NotBlank(message = "refreshToken을 입력해 주세요.") String refreshToken) {
}
