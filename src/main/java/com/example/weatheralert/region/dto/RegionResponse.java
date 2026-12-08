package com.example.weatheralert.region.dto;

import com.example.weatheralert.region.entity.Region;

/** 지역 응답 DTO. Entity를 컨트롤러 밖으로 내보내지 않기 위해 사용한다. */
public record RegionResponse(
	Long id,
	String sido,
	String sigungu,
	String fullName,
	double latitude,
	double longitude,
	int nx,
	int ny
) {

	public static RegionResponse from(Region region) {
		return new RegionResponse(
			region.getId(),
			region.getSido(),
			region.getSigungu(),
			region.getFullName(),
			region.getLatitude(),
			region.getLongitude(),
			region.getNx(),
			region.getNy());
	}
}
