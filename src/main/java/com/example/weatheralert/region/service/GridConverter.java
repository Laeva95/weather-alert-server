package com.example.weatheralert.region.service;

/**
 * 위경도 → 기상청 격자(nx, ny) 변환기.
 *
 * <p>기상청이 제공하는 람베르트 정각원추도법(LCC) 변환 공식을 그대로 옮긴 것이다.
 * 스프링 의존성이 없는 순수 자바 클래스라서 어디서든 {@code new} 로 쓸 수 있고 단위 테스트가 쉽다.
 *
 * <p>상수 출처: 기상청 "단기예보 조회서비스" 활용가이드의 격자 변환 코드.
 */
public final class GridConverter {

	private static final double RE = 6371.00877; // 지구 반경 (km)
	private static final double GRID = 5.0;      // 격자 간격 (km)
	private static final double SLAT1 = 30.0;    // 표준위도 1 (degree)
	private static final double SLAT2 = 60.0;    // 표준위도 2 (degree)
	private static final double OLON = 126.0;    // 기준점 경도 (degree)
	private static final double OLAT = 38.0;     // 기준점 위도 (degree)
	private static final double XO = 43;         // 기준점 X 격자좌표
	private static final double YO = 136;        // 기준점 Y 격자좌표

	/** 기상청 API가 받는 격자 범위 */
	public static final int MIN_NX = 1;
	public static final int MAX_NX = 149;
	public static final int MIN_NY = 1;
	public static final int MAX_NY = 253;

	private static final double DEGRAD = Math.PI / 180.0;

	// 공식의 중간값은 입력과 무관하므로 한 번만 계산해 둔다.
	private static final double re = RE / GRID;
	private static final double olon = OLON * DEGRAD;
	private static final double sn;
	private static final double sf;
	private static final double ro;

	static {
		double slat1 = SLAT1 * DEGRAD;
		double slat2 = SLAT2 * DEGRAD;
		double olat = OLAT * DEGRAD;

		double snTmp = Math.tan(Math.PI * 0.25 + slat2 * 0.5) / Math.tan(Math.PI * 0.25 + slat1 * 0.5);
		sn = Math.log(Math.cos(slat1) / Math.cos(slat2)) / Math.log(snTmp);

		double sfTmp = Math.tan(Math.PI * 0.25 + slat1 * 0.5);
		sf = Math.pow(sfTmp, sn) * Math.cos(slat1) / sn;

		double roTmp = Math.tan(Math.PI * 0.25 + olat * 0.5);
		ro = re * sf / Math.pow(roTmp, sn);
	}

	/**
	 * 위경도를 격자 좌표로 변환한다.
	 *
	 * @throws IllegalArgumentException 위경도가 유효 범위를 벗어났거나, 결과가 기상청 격자 범위 밖일 때
	 */
	public GridPoint toGrid(double latitude, double longitude) {
		validateLatLon(latitude, longitude);

		double ra = Math.tan(Math.PI * 0.25 + latitude * DEGRAD * 0.5);
		ra = re * sf / Math.pow(ra, sn);

		double theta = longitude * DEGRAD - olon;
		if (theta > Math.PI) {
			theta -= 2.0 * Math.PI;
		}
		if (theta < -Math.PI) {
			theta += 2.0 * Math.PI;
		}
		theta *= sn;

		// +0.5 후 내림 = 반올림 (기상청 원본 코드와 동일)
		int nx = (int) Math.floor(ra * Math.sin(theta) + XO + 0.5);
		int ny = (int) Math.floor(ro - ra * Math.cos(theta) + YO + 0.5);

		if (nx < MIN_NX || nx > MAX_NX || ny < MIN_NY || ny > MAX_NY) {
			throw new IllegalArgumentException(
				"기상청 격자 범위를 벗어난 좌표입니다. lat=%s, lon=%s → (nx=%d, ny=%d)"
					.formatted(latitude, longitude, nx, ny));
		}
		return new GridPoint(nx, ny);
	}

	private static void validateLatLon(double latitude, double longitude) {
		// 위도 ±90은 극점이라 공식에서 0으로 나누게 되므로 제외한다.
		if (Double.isNaN(latitude) || latitude <= -90.0 || latitude >= 90.0) {
			throw new IllegalArgumentException("위도는 -90 초과 90 미만이어야 합니다: " + latitude);
		}
		if (Double.isNaN(longitude) || longitude < -180.0 || longitude > 180.0) {
			throw new IllegalArgumentException("경도는 -180 이상 180 이하여야 합니다: " + longitude);
		}
	}
}
