package com.example.weatheralert.member.service;

import com.example.weatheralert.global.security.TokenHashes;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.member.entity.EmailVerificationToken;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.mail.VerificationMailSender;
import com.example.weatheralert.member.repository.EmailVerificationTokenRepository;
import com.example.weatheralert.member.repository.MemberRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 이메일 인증: 토큰 발급 + 메일 발송, 링크 확인.
 *
 * <p>메일 발송은 느리고 실패할 수 있으므로 DB 트랜잭션 밖에서 한다.
 * 그래서 @Transactional 대신 TransactionTemplate으로 "토큰 저장"만 짧게 트랜잭션으로 묶는다.
 * REQUIRES_NEW: 가입 커밋 직후(AFTER_COMMIT) 이벤트에서도 항상 새 트랜잭션으로 저장되게 한다.
 */
@Slf4j
@Service
public class EmailVerificationService {

	private final EmailVerificationTokenRepository tokenRepository;
	private final MemberRepository memberRepository;
	private final VerificationMailSender mailSender;
	private final EmailVerificationProperties properties;
	private final Clock clock;
	private final TransactionTemplate tx;

	public EmailVerificationService(EmailVerificationTokenRepository tokenRepository,
		MemberRepository memberRepository, VerificationMailSender mailSender, EmailVerificationProperties properties,
		Clock clock, PlatformTransactionManager transactionManager) {
		this.tokenRepository = tokenRepository;
		this.memberRepository = memberRepository;
		this.mailSender = mailSender;
		this.properties = properties;
		this.clock = clock;
		this.tx = new TransactionTemplate(transactionManager);
		this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/**
	 * 가입이 커밋된 "뒤에" 인증 메일을 보낸다.
	 * 가입 트랜잭션 안에서 보내면, 메일이 느리면 가입도 느려지고 가입이 롤백돼도 메일은 이미 나간다.
	 * 메일 발송이 실패해도 가입은 유지되고, 사용자는 내 정보 화면에서 다시 받을 수 있다.
	 */
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onSignedUp(MemberSignedUpEvent event) {
		try {
			sendVerificationMail(event.memberId());
		} catch (RuntimeException e) {
			log.warn("[이메일 인증] 가입 직후 인증 메일 발송 실패 (회원 {}): {}", event.memberId(), e.getMessage());
		}
	}

	/** 인증 메일 (재)발송. 이전에 보낸 링크는 무효가 된다. */
	public void sendVerificationMail(Long memberId) {
		LocalDateTime now = LocalDateTime.now(clock);
		String rawToken = newRawToken();

		Mail mail = tx.execute(status -> {
			// 회원 행을 잠근다: 동시에 여러 번 요청해도 한 번에 하나씩 "최근 발송 시각 확인 → 토큰 저장"을 하게 해서,
			// 1분 간격 제한을 둘 다 통과해 메일이 여러 통 나가는 것을 막는다. (메일 발송은 잠금이 풀린 뒤 트랜잭션 밖에서)
			Member member = memberRepository.findByIdForUpdate(memberId)
				.orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
			if (member.isEmailVerified()) {
				throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
			}
			tokenRepository.findFirstByMemberIdOrderByCreatedAtDesc(memberId)
				.filter(last -> last.getCreatedAt().plus(properties.resendInterval()).isAfter(now))
				.ifPresent(last -> {
					throw new BusinessException(ErrorCode.VERIFICATION_EMAIL_TOO_FREQUENT);
				});
			tokenRepository.deleteUnusedByMemberId(memberId);
			tokenRepository.save(EmailVerificationToken.issue(member, hash(rawToken), now,
				now.plus(properties.tokenValidity())));
			return new Mail(member.getEmail(), member.getNickname());
		});

		// 트랜잭션 밖에서 발송 (토큰은 이미 커밋됨)
		String link = properties.baseUrl() + "/verify-email?token=" + rawToken;
		try {
			mailSender.send(mail.email(), mail.nickname(), link, properties.tokenValidity());
		} catch (RuntimeException e) {
			log.warn("[이메일 인증] 메일 발송 실패 (회원 {}): {}", memberId, e.toString());
			throw new BusinessException(ErrorCode.VERIFICATION_EMAIL_SEND_FAILED);
		}
	}

	/** 링크의 토큰으로 인증. 성공하면 인증된 이메일 주소를 돌려준다. */
	public String verify(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) {
			throw new BusinessException(ErrorCode.INVALID_VERIFICATION_TOKEN);
		}
		LocalDateTime now = LocalDateTime.now(clock);
		String tokenHash = hash(rawToken);

		// 누구의 토큰인지만 먼저 알아낸다. 반드시 아래 트랜잭션 "밖에서" 조회한다:
		// MySQL(REPEATABLE READ)은 트랜잭션의 첫 조회 시점으로 데이터를 고정(스냅샷)하므로,
		// 안에서 먼저 조회하면 잠근 뒤 다시 조회해도 재발송이 지운 토큰이 그대로 보인다.
		Long memberId = tokenRepository.findWithMemberByTokenHash(tokenHash)
			.map(found -> found.getMember().getId())
			.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_VERIFICATION_TOKEN));

		return tx.execute(status -> {
			// 재발송(sendVerificationMail)과 같은 순서로 회원 행을 먼저 잠근다.
			// 잠금을 기다리는 동안 재발송이 이 토큰을 지웠을 수 있으므로, 잠근 뒤 토큰을 확인한다.
			// (확인하지 않으면 지워진 행을 UPDATE하려다 낙관적 락 예외 → 500)
			memberRepository.findByIdForUpdate(memberId);
			EmailVerificationToken token = tokenRepository.findWithMemberByTokenHash(tokenHash).orElse(null);
			if (token == null || token.isUsed()) {
				throw new BusinessException(ErrorCode.INVALID_VERIFICATION_TOKEN);
			}
			if (token.isExpired(now)) {
				throw new BusinessException(ErrorCode.VERIFICATION_TOKEN_EXPIRED);
			}
			token.markUsed(now);
			token.getMember().verifyEmail(now);
			return token.getMember().getEmail();
		});
	}

	/** 32바이트(256비트) 무작위 값 → URL에 그대로 쓸 수 있는 Base64 (43자) */
	private static String newRawToken() {
		return TokenHashes.randomToken();
	}

	static String hash(String rawToken) {
		return TokenHashes.sha256(rawToken);
	}

	private record Mail(String email, String nickname) {
	}
}
