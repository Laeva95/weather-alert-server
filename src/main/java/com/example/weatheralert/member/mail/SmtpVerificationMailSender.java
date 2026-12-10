package com.example.weatheralert.member.mail;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** 메일 설정이 있으면 실제 인증 메일을 보낸다. */
@Component
@ConditionalOnExpression("!'${spring.mail.username:}'.isBlank()")
public class SmtpVerificationMailSender implements VerificationMailSender {

	private final JavaMailSender mailSender;
	private final String from;

	public SmtpVerificationMailSender(JavaMailSender mailSender, @Value("${spring.mail.username}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(String toEmail, String nickname, String verificationLink, Duration validity) {
		SimpleMailMessage mail = new SimpleMailMessage();
		mail.setFrom(from);
		mail.setTo(toEmail);
		mail.setSubject("[날씨 알림] 이메일 주소를 인증해 주세요");
		mail.setText("""
			%s님, 날씨 알림에 가입해 주셔서 감사합니다.

			아래 링크를 누르면 이메일 인증이 완료되고, 이메일로 날씨 알림을 받을 수 있습니다.
			%s

			이 링크는 %d시간 동안 유효합니다.
			본인이 가입하지 않았다면 이 메일을 무시해 주세요.
			""".formatted(nickname, verificationLink, validity.toHours()));
		mailSender.send(mail);
	}
}
