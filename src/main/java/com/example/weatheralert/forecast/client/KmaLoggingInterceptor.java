package com.example.weatheralert.forecast.client;

import java.io.IOException;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * 기상청 API 요청/응답 로그. 서비스키는 로그에 남지 않도록 마스킹한다.
 * (응답 본문은 스트림을 한 번만 읽을 수 있어서 여기서 읽지 않고, 오류일 때 클라이언트에서 남긴다.)
 */
@Slf4j
public class KmaLoggingInterceptor implements ClientHttpRequestInterceptor {

	private static final Pattern SERVICE_KEY = Pattern.compile("(serviceKey=)[^&]*");

	public static String maskServiceKey(String uri) {
		return SERVICE_KEY.matcher(uri).replaceAll("$1****");
	}

	@Override
	public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
		throws IOException {
		String uri = maskServiceKey(request.getURI().toString());
		long start = System.nanoTime();
		log.info("[KMA] --> {} {}", request.getMethod(), uri);
		try {
			ClientHttpResponse response = execution.execute(request, body);
			log.info("[KMA] <-- {} {} ({}ms)", response.getStatusCode().value(),
				response.getHeaders().getContentType(), elapsedMillis(start));
			return response;
		} catch (IOException e) {
			log.warn("[KMA] <-- 실패 {} ({}ms): {}", uri, elapsedMillis(start), e.toString());
			throw e;
		}
	}

	private static long elapsedMillis(long start) {
		return (System.nanoTime() - start) / 1_000_000;
	}
}
