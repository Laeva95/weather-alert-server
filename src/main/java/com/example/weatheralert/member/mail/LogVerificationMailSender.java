package com.example.weatheralert.member.mail;

import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/** 메일 미설정(local 기본): 인증 링크를 콘솔에 출력한다. 이 링크를 브라우저에 붙여 넣으면 인증된다. */
@Slf4j
@Component
@ConditionalOnExpression("'${spring.mail.username:}'.isBlank()")
public class LogVerificationMailSender implements VerificationMailSender {

	@Override
	public void send(String toEmail, String nickname, String verificationLink, Duration validity) {
		log.info("[이메일 인증][LOG] 메일 미설정 → 링크를 콘솔에 출력합니다. 받는 사람: {}({})\n인증 링크: {}",
			nickname, toEmail, verificationLink);
	}
}
