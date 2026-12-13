package com.example.weatheralert.device.api;

import com.example.weatheralert.device.dto.DeviceRequest;
import com.example.weatheralert.device.service.DeviceService;
import com.example.weatheralert.global.security.MemberUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 푸시를 받을 기기 등록/해제 */
@Tag(name = "푸시 기기")
@RestController
@RequestMapping("/api/v1/devices")
@RequiredArgsConstructor
public class DeviceApiController {

	private final DeviceService deviceService;

	@Operation(summary = "기기 등록", description = "Firebase Installation ID(FID)를 보낸다. 같은 값을 다시 보내면 갱신, "
		+ "다른 회원의 기기였다면 지금 회원의 기기로 바뀐다.")
	@PostMapping
	public ResponseEntity<Void> register(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@Valid @RequestBody DeviceRequest request) {
		deviceService.register(me.getId(), request.installationId(), request.platform());
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "기기 해제", description = "내 기기만 지운다. 등록되지 않은 값이어도 204")
	@DeleteMapping("/{installationId}")
	public ResponseEntity<Void> unregister(@Parameter(hidden = true) @AuthenticationPrincipal MemberUserDetails me,
		@PathVariable String installationId) {
		deviceService.unregister(me.getId(), installationId);
		return ResponseEntity.noContent().build();
	}
}
