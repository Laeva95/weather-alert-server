package com.example.weatheralert.notification.push;

import com.example.weatheralert.notification.sender.NotificationSendException;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

/**
 * firebase-admin으로 FCM에 보낸다. 받는 기기는 등록 토큰(지원 중단)이 아니라 Firebase Installation ID(FID)로 지정한다.
 */
@Slf4j
public class FirebasePushClient implements PushClient, AutoCloseable {

	/** 앱이 만든 알림 채널의 id와 같아야 한다 (docs/api-for-android.md) */
	static final String ANDROID_CHANNEL_ID = "weather_alert";

	/** FCM이 한 번에 받는 최대 기기 수 */
	static final int MAX_TARGETS = 500;

	private final FirebaseApp app;

	public FirebasePushClient(FirebaseApp app) {
		this.app = app;
	}

	@Override
	public PushResult send(Collection<String> installationIds, String title, String body, Map<String, String> data) {
		List<String> targets = List.copyOf(installationIds);
		int success = 0;
		List<String> unregistered = new ArrayList<>();
		Set<String> errors = new LinkedHashSet<>();
		for (int from = 0; from < targets.size(); from += MAX_TARGETS) {
			List<String> chunk = targets.subList(from, Math.min(from + MAX_TARGETS, targets.size()));
			List<SendResponse> responses = sendChunk(chunk, title, body, data);
			for (int i = 0; i < responses.size(); i++) { // 응답은 보낸 순서와 같다
				SendResponse response = responses.get(i);
				if (response.isSuccessful()) {
					success++;
				} else if (response.getException().getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
					unregistered.add(chunk.get(i));
				} else {
					errors.add(errorCode(response.getException()));
					// 기기 ID는 남기지 않는다
					log.warn("[푸시] 기기 1대 발송 실패: {} / {}", errorCode(response.getException()),
						response.getException().getMessage());
				}
			}
		}
		return new PushResult(success, List.copyOf(unregistered), List.copyOf(errors));
	}

	private List<SendResponse> sendChunk(List<String> installationIds, String title, String body, Map<String, String> data) {
		MulticastMessage message = MulticastMessage.builder()
			.addAllFids(installationIds)
			.setNotification(Notification.builder().setTitle(title).setBody(body).build())
			// notification을 빼고 data만 보내면 앱이 백그라운드일 때 시스템이 알림을 표시하지 않는다 → 항상 함께 보낸다
			.putAllData(data)
			.setAndroidConfig(AndroidConfig.builder()
				// 절전(Doze) 상태의 휴대폰에도 바로 전달
				.setPriority(AndroidConfig.Priority.HIGH)
				.setNotification(AndroidNotification.builder().setChannelId(ANDROID_CHANNEL_ID).build())
				.build())
			.build();
		try {
			return FirebaseMessaging.getInstance(app).sendEachForMulticast(message).getResponses();
		} catch (FirebaseMessagingException e) {
			log.warn("[푸시] FCM 호출 실패: {}", e.getMessage());
			throw new NotificationSendException("푸시 서버(FCM) 호출에 실패했습니다. (" + errorCode(e) + ")");
		}
	}

	private static String errorCode(FirebaseMessagingException e) {
		// FCM 전용 코드가 없는 오류(인증 실패, 네트워크 등)는 공통 코드로
		return e.getMessagingErrorCode() != null ? e.getMessagingErrorCode().name() : e.getErrorCode().name();
	}

	/** 서버 종료 시 정리. FirebaseApp은 static으로 보관되므로, 지우지 않으면 DevTools 재시작 때 "이미 있음" 오류가 난다. */
	@Override
	public void close() {
		app.delete();
	}
}
