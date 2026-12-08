package com.example.weatheralert.region.service;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.region.dto.RegionResponse;
import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.repository.RegionRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegionService {

	private final RegionRepository regionRepository;

	public List<RegionResponse> findAll() {
		return regionRepository.findAllByOrderByIdAsc().stream()
			.map(RegionResponse::from)
			.toList();
	}

	/** 다른 도메인 서비스(예보, 구독)에서 쓰는 조회. 엔티티는 서비스 계층 안에서만 다룬다. */
	public Region getRegion(Long regionId) {
		return regionRepository.findById(regionId)
			.orElseThrow(() -> new BusinessException(ErrorCode.REGION_NOT_FOUND,
				"지역을 찾을 수 없습니다. (id=%d)".formatted(regionId)));
	}
}
