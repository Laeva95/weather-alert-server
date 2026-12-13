package com.example.weatheralert.notification.dto;

/** 발송기(NotificationSender)에 넘기는 메시지. 채널과 무관한 공통 형태 (memberId는 푸시 기기를 찾는 데 쓴다) */
public record NotificationMessage(Long memberId, String toEmail, String nickname, String title, String body) {
}
