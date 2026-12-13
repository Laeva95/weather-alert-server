package com.example.weatheralert.region.service;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.region.dto.RegionResponse;
import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.repository.RegionRepository;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegionService {

	private static final Comparator<Region> DISPLAY_ORDER = Comparator
		.comparing((Region region) -> !region.getSido().startsWith("서울")) // false가 먼저
		.thenComparing(Region::getSido)
		.thenComparing(Region::getSigungu);

	private final RegionRepository regionRepository;

	/** 전국 시·군·구. 찾기 쉽게 서울을 맨 앞에 두고 시도, 시군구 가나다순 (앱은 처음 실행할 때 첫 번째 지역을 보여 준다) */
	public List<RegionResponse> findAll() {
		return regionRepository.findAll().stream()
			.sorted(DISPLAY_ORDER)
			.map(RegionResponse::from)
			.toList();
	}

	/** 시도 → 그 시도의 시군구 목록 (웹 화면의 두 단계 선택용). 순서는 findAll과 같다 */
	public Map<String, List<RegionResponse>> findAllBySido() {
		return findAll().stream()
			.collect(Collectors.groupingBy(RegionResponse::sido, LinkedHashMap::new, Collectors.toList()));
	}

	/** 다른 도메인 서비스(예보, 구독)에서 쓰는 조회. 엔티티는 서비스 계층 안에서만 다룬다. */
	public Region getRegion(Long regionId) {
		return regionRepository.findById(regionId)
			.orElseThrow(() -> new BusinessException(ErrorCode.REGION_NOT_FOUND,
				"지역을 찾을 수 없습니다. (id=%d)".formatted(regionId)));
	}
}
