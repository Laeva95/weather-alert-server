package com.example.weatheralert.region.api;

import com.example.weatheralert.region.dto.RegionResponse;
import com.example.weatheralert.region.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 지역 목록 API (인증 불필요). 앱에서 지역 선택 목록으로 사용한다. */
@Tag(name = "공개", description = "로그인 없이 호출 가능")
@SecurityRequirements
@RestController
@RequestMapping("/api/v1/regions")
@RequiredArgsConstructor
public class RegionApiController {

	private final RegionService regionService;

	@GetMapping
	public List<RegionResponse> list() {
		return regionService.findAll();
	}
}
