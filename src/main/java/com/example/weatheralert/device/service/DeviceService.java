package com.example.weatheralert.device.service;

import com.example.weatheralert.device.entity.Device;
import com.example.weatheralert.device.entity.DevicePlatform;
import com.example.weatheralert.device.repository.DeviceRepository;
import com.example.weatheralert.member.entity.Member;
import com.example.weatheralert.member.repository.MemberRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 푸시를 받을 기기 등록/해제 */
@Service
@RequiredArgsConstructor
public class DeviceService {

	private final DeviceRepository deviceRepository;
	private final MemberRepository memberRepository;
	private final TransactionTemplate tx;
	private final Clock clock;

	/**
	 * 기기 등록. 이미 있으면 시각만 갱신하고, 다른 회원의 기기였다면 지금 회원으로 옮긴다
	 * (같은 휴대폰에서 다른 계정으로 로그인한 경우. 옮기지 않으면 이전 회원의 알림이 계속 온다).
	 *
	 * <p>앱은 로그인 직후와 FCM 콜백에서 거의 동시에 등록할 수 있다. 둘 다 "없음"을 보고 INSERT하면 하나는 유니크 제약에
	 * 걸리므로, 그때는 먼저 저장된 행을 갱신한다. 제약 위반이 난 트랜잭션은 다시 쓸 수 없어서 단계마다 트랜잭션을 나눈다.
	 */
	public void register(Long memberId, String installationId, DevicePlatform platform) {
		if (reassign(memberId, installationId, platform)) {
			return;
		}
		try {
			tx.executeWithoutResult(status -> deviceRepository.saveAndFlush(Device.register(
				memberRepository.getReferenceById(memberId), installationId, platform, LocalDateTime.now(clock))));
		} catch (DataIntegrityViolationException e) {
			if (!reassign(memberId, installationId, platform)) {
				throw e; // 동시 등록이 아닌 다른 이유의 제약 위반
			}
		}
	}

	private boolean reassign(Long memberId, String installationId, DevicePlatform platform) {
		return Boolean.TRUE.equals(tx.execute(status -> {
			Member member = memberRepository.getReferenceById(memberId); // id만 필요 (SELECT 없음)
			return deviceRepository.reassign(installationId, member, platform, LocalDateTime.now(clock)) > 0;
		}));
	}

	/** 내 기기 해제. 없거나 다른 회원의 기기면 아무 일도 하지 않는다 (로그아웃을 여러 번 해도 안전) */
	@Transactional
	public void unregister(Long memberId, String installationId) {
		deviceRepository.deleteMine(memberId, installationId);
	}

	@Transactional(readOnly = true)
	public List<String> findInstallationIds(Long memberId) {
		return deviceRepository.findInstallationIdsByMemberId(memberId);
	}

	/** 앱 삭제 등으로 무효가 된 기기 정리 */
	@Transactional
	public void removeInvalid(Collection<String> installationIds) {
		if (!installationIds.isEmpty()) {
			deviceRepository.deleteAllByInstallationIds(installationIds);
		}
	}
}
