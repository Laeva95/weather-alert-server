package com.example.weatheralert.subscription.service;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import java.util.Map;
import lombok.Getter;

/** 같은 지역·시각·채널의 알림이 이미 있음. 화면에서 "기존 알림 수정하기" 링크를 보여 주려고 기존 id를 담는다. */
@Getter
public class DuplicateSubscriptionException extends BusinessException {

	private final Long existingSubscriptionId;

	public DuplicateSubscriptionException(Long existingSubscriptionId) {
		super(ErrorCode.DUPLICATE_SUBSCRIPTION);
		this.existingSubscriptionId = existingSubscriptionId;
	}

	@Override
	public Map<String, Object> getProperties() {
		// 동시 등록에서 DB 제약으로 막혔는데 기존 id를 못 찾은 경우(그 사이 삭제 등)에는 id 없이 응답
		return existingSubscriptionId == null ? Map.of() : Map.of("existingSubscriptionId", existingSubscriptionId);
	}
}
