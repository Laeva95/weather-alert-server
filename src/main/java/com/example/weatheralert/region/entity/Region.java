package com.example.weatheralert.region.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 지역(시도 + 시군구). 초기 데이터는 data.sql로 넣는다.
 * nx, ny는 GridConverter로 위경도에서 계산한 기상청 격자 좌표.
 */
@Entity
@Table(name = "region",
	uniqueConstraints = @UniqueConstraint(name = "uk_region_sido_sigungu", columnNames = {"sido", "sigungu"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA용 기본 생성자, 외부에서 빈 객체 생성 방지
public class Region {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 20)
	private String sido;

	@Column(nullable = false, length = 20)
	private String sigungu;

	@Column(nullable = false)
	private double latitude;

	@Column(nullable = false)
	private double longitude;

	@Column(nullable = false)
	private int nx;

	@Column(nullable = false)
	private int ny;

	/** "서울특별시 종로구" 형태의 표시용 이름 */
	public String getFullName() {
		return sido + " " + sigungu;
	}
}
