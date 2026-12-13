package com.example.weatheralert.notification.push;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 푸시 서버(FCM)로 메시지를 보내는 클라이언트. 테스트에서는 이 인터페이스만 가짜로 바꾼다.
 * 구현체: FirebasePushClient(실제 발송), UnavailablePushClient(서비스 계정 키가 없을 때)
 */
public interface PushClient {

	/**
	 * 여러 기기에 같은 알림을 보낸다. 일부 기기만 실패하면 예외가 아니라 결과에 담는다.
	 *
	 * @param data 화면에 보이지 않고 앱에 전달되는 값
	 */
	PushResult send(Collection<String> installationIds, String title, String body, Map<String, String> data);

	/**
	 * @param successCount    FCM이 접수한 기기 수
	 * @param unregisteredIds 더 이상 유효하지 않은 기기 (앱 삭제 등) → 등록을 지워야 한다
	 * @param errors          그 외 실패의 오류 코드 (중복 제거, 예: UNAVAILABLE)
	 */
	record PushResult(int successCount, List<String> unregisteredIds, List<String> errors) {
	}
}
