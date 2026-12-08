package com.example.weatheralert.region.service;

import com.example.weatheralert.region.dto.RegionResponse;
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
}
