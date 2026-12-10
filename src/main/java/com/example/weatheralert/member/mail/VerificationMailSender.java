package com.example.weatheralert.member.mail;

import java.time.Duration;

/**
 * 인증 메일 발송. 메일 설정(MAIL_USERNAME)이 있으면 SMTP, 없으면 콘솔 로그로 보낸다.
 * (알림 발송기 NotificationSender와 같은 방식: 인터페이스 + 설정에 따라 다른 구현체)
 */
public interface VerificationMailSender {

	void send(String toEmail, String nickname, String verificationLink, Duration validity);
}
