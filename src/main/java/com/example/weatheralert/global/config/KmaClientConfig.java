package com.example.weatheralert.global.config;

import com.example.weatheralert.forecast.client.KmaLoggingInterceptor;
import com.example.weatheralert.forecast.client.KmaProperties;
import java.net.http.HttpClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.DefaultUriBuilderFactory;
import org.springframework.web.util.DefaultUriBuilderFactory.EncodingMode;

/** 기상청 API 전용 RestClient 설정. */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class KmaClientConfig {

	private final KmaProperties properties;

	@Bean
	public RestClient kmaRestClient() {
		return kmaRestClientBuilder(properties).build();
	}

	/**
	 * 테스트에서도 같은 설정(baseUrl, 인코딩, 로깅)을 쓰도록 static으로 분리.
	 * 테스트는 이 빌더에 MockRestServiceServer를 연결한다.
	 */
	public static RestClient.Builder kmaRestClientBuilder(KmaProperties properties) {
		// 연결 타임아웃 3초 (JDK HttpClient). HTTP/1.1 고정: 공공 API 서버와의 HTTP/2 협상 문제 예방
		HttpClient httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(properties.connectTimeout())
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(properties.readTimeout()); // 읽기 타임아웃 5초

		// 서비스키 이중 인코딩 방지:
		// VALUES_ONLY = URI 템플릿은 그대로 두고, URI 변수 값만 "엄격하게 한 번" 인코딩한다.
		// Decoding 키의 '+', '/', '=' 가 %2B, %2F, %3D 로 정확히 한 번 인코딩된다.
		DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory(properties.baseUrl());
		uriBuilderFactory.setEncodingMode(EncodingMode.VALUES_ONLY);

		return RestClient.builder()
			.requestFactory(requestFactory)
			.uriBuilderFactory(uriBuilderFactory)
			.requestInterceptor(new KmaLoggingInterceptor());
	}

	@EventListener(ApplicationReadyEvent.class)
	public void warnIfServiceKeyMissing() {
		if (!properties.hasServiceKey()) {
			log.warn("""
				[KMA] 서비스키(KMA_SERVICE_KEY 환경변수)가 설정되지 않았습니다.
				      날씨 조회 API는 503(WEATHER_API_UNAVAILABLE)을 반환합니다.
				      공공데이터포털의 'Decoding' 키를 환경변수로 넣어 주세요.""");
		}
	}
}
