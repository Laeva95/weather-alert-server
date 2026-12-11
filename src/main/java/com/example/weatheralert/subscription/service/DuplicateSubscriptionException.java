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
		return Map.of("existingSubscriptionId", existingSubscriptionId);
	}
}
