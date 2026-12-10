package com.example.weatheralert.notification.sender;

import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * 메일 발송. spring.mail.username(환경변수 MAIL_USERNAME)이 있을 때만 빈으로 등록된다.
 * 등록되지 않으면 NotificationDispatcher가 EMAIL 구독을 LOG로 대체 발송한다.
 *
 * <p>@ConditionalOnProperty는 값이 빈 문자열이어도 "있음"으로 보기 때문에, 비어 있지 않은지를 SpEL로 확인한다.
 */
@Component
@ConditionalOnExpression("!'${spring.mail.username:}'.isBlank()")
public class EmailNotificationSender implements NotificationSender {

	private final JavaMailSender mailSender;
	private final String from;

	public EmailNotificationSender(JavaMailSender mailSender, @Value("${spring.mail.username}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public NotificationChannel channel() {
		return NotificationChannel.EMAIL;
	}

	@Override
	public void send(NotificationMessage message) {
		SimpleMailMessage mail = new SimpleMailMessage();
		mail.setFrom(from);
		mail.setTo(message.toEmail());
		mail.setSubject(message.title());
		mail.setText(message.nickname() + "님, 안녕하세요.\n\n" + message.body()
			+ "\n\n- weather-alert (알림 설정은 '내 알림' 화면에서 바꿀 수 있습니다)");
		mailSender.send(mail); // 실패 시 MailException → 이력에 실패로 기록
	}
}
