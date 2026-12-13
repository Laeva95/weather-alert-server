package com.example.weatheralert.device.repository;

import com.example.weatheralert.device.entity.Device;
import com.example.weatheralert.device.entity.DevicePlatform;
import com.example.weatheralert.member.entity.Member;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeviceRepository extends JpaRepository<Device, Long> {

	@Query("select d.installationId from Device d where d.member.id = :memberId order by d.id")
	List<String> findInstallationIdsByMemberId(@Param("memberId") Long memberId);

	/** 이미 등록된 기기면 주인과 시각을 바꾼다. 바뀐 행 수(없던 기기면 0) */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
		update Device d set d.member = :member, d.platform = :platform, d.updatedAt = :now
		where d.installationId = :installationId""")
	int reassign(@Param("installationId") String installationId, @Param("member") Member member,
		@Param("platform") DevicePlatform platform, @Param("now") LocalDateTime now);

	/** 내 기기만 삭제 (다른 회원의 기기면 0행) */
	@Modifying
	@Query("delete from Device d where d.installationId = :installationId and d.member.id = :memberId")
	int deleteMine(@Param("memberId") Long memberId, @Param("installationId") String installationId);

	/** FCM이 더 이상 유효하지 않다고 알려 준 기기 삭제 */
	@Modifying
	@Query("delete from Device d where d.installationId in :installationIds")
	int deleteAllByInstallationIds(@Param("installationIds") Collection<String> installationIds);
}
