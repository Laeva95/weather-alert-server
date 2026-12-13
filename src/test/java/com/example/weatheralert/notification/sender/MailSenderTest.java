package com.example.weatheralert.notification.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import com.example.weatheralert.member.mail.SmtpVerificationMailSender;
import com.example.weatheralert.member.mail.VerificationMailSender;
import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * MAIL_USERNAME이 설정된 상태(실제 메일 발송)를 흉내 낸다. SMTP 서버 대신 JavaMailSender를 가짜(mock)로 바꾼다.
 * (메일 설정이 없을 때 LOG로 대체되는 경우는 다른 테스트들이 기본 설정으로 확인한다)
 */
@SpringBootTest(properties = "spring.mail.username=sender@example.com")
@ActiveProfiles("test")
class MailSenderTest {

	@MockitoBean
	JavaMailSender javaMailSender;

	@Autowired
	NotificationDispatcher dispatcher;

	@Autowired
	VerificationMailSender verificationMailSender;

	@BeforeEach
	void setUp() {
		Mockito.reset(javaMailSender);
	}

	@Test
	@DisplayName("메일 설정이 있으면 EMAIL 알림이 LOG로 대체되지 않고 실제 메일로 나간다")
	void 알림_메일() {
		NotificationMessage message = new NotificationMessage(1L, "user@example.com", "홍길동", "[날씨 알림] 비 소식", "우산 챙기세요", 1L,
			LocalDate.of(2026, 12, 15));

		NotificationChannel used = dispatcher.dispatch(NotificationChannel.EMAIL, message);

		assertThat(used).isEqualTo(NotificationChannel.EMAIL);
		SimpleMailMessage mail = captureSentMail();
		assertThat(mail.getFrom()).isEqualTo("sender@example.com");
		assertThat(mail.getTo()).containsExactly("user@example.com");
		assertThat(mail.getSubject()).isEqualTo("[날씨 알림] 비 소식");
		assertThat(mail.getText()).startsWith("홍길동님, 안녕하세요.").contains("우산 챙기세요");
	}

	@Test
	@DisplayName("SMTP 오류는 숨기지 않고 던진다 (호출한 쪽이 발송 이력에 실패로 기록)")
	void 알림_메일_실패() {
		willThrow(new MailSendException("SMTP 연결 실패")).given(javaMailSender).send(any(SimpleMailMessage.class));
		NotificationMessage message = new NotificationMessage(1L, "user@example.com", "홍길동", "제목", "본문", 1L,
			LocalDate.of(2026, 12, 15));

		assertThatThrownBy(() -> dispatcher.dispatch(NotificationChannel.EMAIL, message))
			.isInstanceOf(MailSendException.class);
	}

	@Test
	@DisplayName("메일 설정이 있으면 인증 메일도 콘솔 출력이 아니라 SMTP로 보낸다 (링크와 유효 시간 포함)")
	void 인증_메일() {
		assertThat(verificationMailSender).isInstanceOf(SmtpVerificationMailSender.class);

		verificationMailSender.send("user@example.com", "홍길동",
			"https://weather.example.com/verify-email?token=abc", Duration.ofHours(24));

		SimpleMailMessage mail = captureSentMail();
		assertThat(mail.getTo()).containsExactly("user@example.com");
		assertThat(mail.getSubject()).contains("이메일 주소를 인증");
		assertThat(mail.getText())
			.contains("https://weather.example.com/verify-email?token=abc")
			.contains("24시간");
	}

	private SimpleMailMessage captureSentMail() {
		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(javaMailSender).send(captor.capture());
		return captor.getValue();
	}
}
