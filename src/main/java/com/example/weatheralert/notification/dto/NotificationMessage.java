package com.example.weatheralert.notification.dto;

import java.time.LocalDate;

/**
 * 발송기(NotificationSender)에 넘기는 메시지. 채널과 무관한 공통 형태.
 *
 * @param memberId     푸시 기기를 찾는 데 쓴다
 * @param regionId     알림을 눌렀을 때 열 지역 (여러 지역을 묶었으면 제목에 나오는 첫 번째 지역)
 * @param forecastDate 알림을 눌렀을 때 열 예보 날짜
 */
public record NotificationMessage(Long memberId, String toEmail, String nickname, String title, String body,
	Long regionId, LocalDate forecastDate) {
}
