package com.example.weatheralert.notification.dto;

/** 발송기(NotificationSender)에 넘기는 메시지. 채널과 무관한 공통 형태 */
public record NotificationMessage(String toEmail, String nickname, String title, String body) {
}
