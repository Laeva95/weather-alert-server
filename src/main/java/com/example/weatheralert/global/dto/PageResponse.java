package com.example.weatheralert.global.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * API 페이징 응답. 스프링 Page를 그대로 내보내면 내부 구조(pageable, sort 등)가 많고 버전마다 바뀔 수 있어
 * 앱에 필요한 값만 고정된 모양으로 감싼다.
 *
 * @param page 0부터 시작
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, boolean hasNext) {

	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
			page.hasNext());
	}
}
