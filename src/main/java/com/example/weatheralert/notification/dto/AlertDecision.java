package com.example.weatheralert.notification.dto;

import java.util.List;

/**
 * 판정 결과.
 *
 * @param matched  조건 중 하나라도 맞았는지 (true면 발송)
 * @param title    알림 제목 (메일 제목, 푸시 제목)
 * @param body     알림 본문. 맞은 조건별 안내 + 예보 요약
 * @param reasons  맞은 조건 목록 (예: "강수확률 최대 70% (기준 60% 이상)")
 * @param dayLabel 예보 날짜 표시 (예: "오늘(12/10 목)")
 * @param detail   본문에서 인사말을 뺀 부분 (조건별 안내 + 예보 요약). 여러 지역을 한 통으로 묶을 때 사용
 */
public record AlertDecision(boolean matched, String title, String body, List<String> reasons, String dayLabel,
	String detail) {
}
