package com.example.weatheralert.notification.push;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param credentialsPath 서비스 계정 키(JSON) 파일의 경로. 비어 있으면 푸시를 보내지 않는다. */
@ConfigurationProperties(prefix = "firebase")
public record FirebaseProperties(String credentialsPath) {
}
