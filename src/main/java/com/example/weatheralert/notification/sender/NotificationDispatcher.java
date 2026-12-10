package com.example.weatheralert.notification.sender;

import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 채널에 맞는 발송기를 골라 보낸다.
 * 스프링이 NotificationSender 구현 빈을 모두 List로 주입해 주므로, 발송기를 추가해도 이 클래스는 바뀌지 않는다.
 * 해당 채널의 발송기가 없으면(예: 메일 미설정) LOG로 대체한다.
 */
@Slf4j
@Component
public class NotificationDispatcher {

	private final Map<NotificationChannel, NotificationSender> senders = new EnumMap<>(NotificationChannel.class);

	public NotificationDispatcher(List<NotificationSender> senderBeans) {
		senderBeans.forEach(sender -> senders.put(sender.channel(), sender));
		log.info("[알림] 사용 가능한 발송 채널: {}", senders.keySet());
	}

	/** 발송하고, 실제로 사용한 채널을 돌려준다. 발송 실패 시 예외가 그대로 전달된다. */
	public NotificationChannel dispatch(NotificationChannel requested, NotificationMessage message) {
		NotificationSender sender = senders.get(requested);
		if (sender == null) {
			log.debug("[알림] {} 발송기가 없어 LOG로 대체", requested);
			sender = senders.get(NotificationChannel.LOG);
		}
		sender.send(message);
		return sender.channel();
	}

	public boolean supports(NotificationChannel channel) {
		return senders.containsKey(channel);
	}
}
