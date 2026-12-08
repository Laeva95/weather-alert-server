package com.example.weatheralert;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class WeatherAlertApplication {

	public static void main(String[] args) {
		// 서버 시간대는 Asia/Seoul로 고정 (CLAUDE.md 6번)
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
		SpringApplication.run(WeatherAlertApplication.class, args);
	}

}
