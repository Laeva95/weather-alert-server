package com.example.weatheralert.device.dto;

import com.example.weatheralert.device.entity.Device;
import com.example.weatheralert.device.entity.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 기기 등록 요청. installationId는 Firebase Installation ID(FID) */
public record DeviceRequest(
	@NotBlank(message = "기기 ID가 필요합니다.")
	@Size(max = Device.INSTALLATION_ID_MAX_LENGTH, message = "기기 ID가 너무 깁니다.")
	String installationId,

	@NotNull(message = "기기 종류가 필요합니다.")
	DevicePlatform platform
) {
}
