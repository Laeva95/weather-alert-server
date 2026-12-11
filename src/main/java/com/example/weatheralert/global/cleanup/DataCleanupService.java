package com.example.weatheralert.global.cleanup;

import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.RefreshTokenRepository;
import com.example.weatheralert.notification.repository.NotificationHistoryRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 쓸모가 없어진 데이터를 지워 테이블이 끝없이 커지지 않게 한다.
 * <ul>
 *   <li>Refresh Token: 만료된 것 (로그인하지 않는 회원의 토큰은 로그인 때 정리되지 않으므로 여기서 지운다)</li>
 *   <li>이메일 인증 토큰: 만료되고 유예 기간(기본 7일)까지 지난 것</li>
 *   <li>발송 이력: 보관 기간(기본 30일)이 지난 것</li>
 * </ul>
 * 각각 DELETE 한 문장으로 지운다 (엔티티를 불러와 하나씩 지우면 건수만큼 쿼리가 나간다).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DataCleanupService {

	private final RefreshTokenRepository refreshTokenRepository;
	private final EmailVerificationTokenRepository verificationTokenRepository;
	private final NotificationHistoryRepository historyRepository;
	private final DataCleanupProperties properties;
	private final Clock clock;

	public record CleanupResult(int refreshTokens, int verificationTokens, int histories) {
	}

	@Transactional
	public CleanupResult cleanUp() {
		LocalDateTime now = LocalDateTime.now(clock);
		CleanupResult result = new CleanupResult(
			refreshTokenRepository.deleteExpired(now),
			verificationTokenRepository.deleteExpiredBefore(now.minus(properties.verificationTokenGrace())),
			historyRepository.deleteSentBefore(now.minus(properties.historyRetention())));
		log.info("[정리] 만료된 로그인 토큰 {}건, 이메일 인증 토큰 {}건, {}일 지난 발송 이력 {}건 삭제",
			result.refreshTokens(), result.verificationTokens(), properties.historyRetention().toDays(),
			result.histories());
		return result;
	}
}
