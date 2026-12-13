package com.example.weatheralert.notification.sender;

/** 발송 실패. 메시지는 발송 이력(사용자 화면)에 그대로 보이므로, 사용자가 읽을 수 있는 문장으로 쓴다. */
public class NotificationSendException extends RuntimeException {

	public NotificationSendException(String message) {
		super(message);
	}
}
