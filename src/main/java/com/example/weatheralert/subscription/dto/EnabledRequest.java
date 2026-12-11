package com.example.weatheralert.subscription.dto;

import jakarta.validation.constraints.NotNull;

/** 알림 켜기/끄기. 토글이 아니라 원하는 상태를 보낸다 (같은 요청을 두 번 보내도 결과가 같게) */
public record EnabledRequest(@NotNull(message = "enabled를 입력해 주세요.") Boolean enabled) {
}
