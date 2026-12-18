package com.agrixpert.auth.internal;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface OtpChallengeRepository extends JpaRepository<OtpChallengeEntity, UUID> {

	Optional<OtpChallengeEntity> findFirstByMobileOrderByCreatedAtDesc(String mobile);

	/** Row lock so parallel verify calls cannot exceed the attempt limit. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<OtpChallengeEntity> findFirstWithLockByMobileOrderByCreatedAtDesc(String mobile);

	long countByMobileAndCreatedAtAfter(String mobile, Instant since);

	long countByDeviceIdAndCreatedAtAfter(String deviceId, Instant since);
}

interface SessionRepository extends JpaRepository<SessionEntity, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<SessionEntity> findByRefreshHash(String refreshHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<SessionEntity> findByPreviousRefreshHash(String previousRefreshHash);

	List<SessionEntity> findByUserIdAndRevokedAtIsNull(UUID userId);

	List<SessionEntity> findByUserIdAndDeviceIdAndRevokedAtIsNull(UUID userId, String deviceId);
}
