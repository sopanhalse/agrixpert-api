package com.agrixpert.users.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<UserEntity, UUID> {

	Optional<UserEntity> findByMobile(String mobile);

	@Modifying
	@Query(value = """
			insert into users (id, mobile, language, status, created_at, updated_at)
			values (:id, :mobile, :language, 'ACTIVE', now(), now())
			on conflict (mobile) do nothing
			""", nativeQuery = true)
	int insertIfAbsent(UUID id, String mobile, String language);
}

interface FarmerRepository extends JpaRepository<FarmerEntity, UUID> {

	Optional<FarmerEntity> findByUserId(UUID userId);
}

interface ConsentRepository extends JpaRepository<ConsentEntity, UUID> {

	/** Current state: the latest row for each consent type. */
	@Query(value = """
			select distinct on (type) * from consents
			where user_id = :userId
			order by type, recorded_at desc
			""", nativeQuery = true)
	List<ConsentEntity> findLatestByUserId(UUID userId);
}
