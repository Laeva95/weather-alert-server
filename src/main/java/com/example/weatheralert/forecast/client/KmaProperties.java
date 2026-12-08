package com.example.weatheralert.forecast.client;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 기상청 단기예보 API 설정 (application.yml의 kma.*).
 *
 * @param serviceKey 공공데이터포털 "Decoding" 키. 환경변수 KMA_SERVICE_KEY로만 주입한다.
 */
@ConfigurationProperties(prefix = "kma")
public record KmaProperties(
	@DefaultValue("https://apis.data.go.kr/1360000/VilageFcstInfoService_2.0") String baseUrl,
	String serviceKey,
	@DefaultValue("3s") Duration connectTimeout,
	@DefaultValue("5s") Duration readTimeout,
	@DefaultValue("1500") int numOfRows
) {

	public boolean hasServiceKey() {
		return serviceKey != null && !serviceKey.isBlank();
	}
}
