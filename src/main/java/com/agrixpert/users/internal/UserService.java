package com.agrixpert.users.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.ConsentType;
import com.agrixpert.users.Consents;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserAccounts;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserService implements UserAccounts, Consents {

	private final UserRepository users;
	private final FarmerRepository farmers;
	private final ConsentRepository consents;
	private final AuditLog auditLog;
	private final Clock clock;

	UserService(UserRepository users, FarmerRepository farmers, ConsentRepository consents, AuditLog auditLog,
			Clock clock) {
		this.users = users;
		this.farmers = farmers;
		this.consents = consents;
		this.auditLog = auditLog;
		this.clock = clock;
	}

	@Override
	@Transactional
	public UserAccount findOrCreateByMobile(String e164Mobile, String language) {
		return users.findByMobile(e164Mobile).orElseGet(() -> {
			// ON CONFLICT DO NOTHING: two simultaneous first logins for one number both succeed.
			users.insertIfAbsent(UUID.randomUUID(), e164Mobile, language);
			return users.findByMobile(e164Mobile).orElseThrow();
		}).toAccount();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UserAccount> findById(UUID userId) {
		return users.findById(userId).map(UserEntity::toAccount);
	}

	@Override
	@Transactional
	public UserAccount createAdmin(String e164Mobile) {
		Optional<UserEntity> existing = users.findByMobile(e164Mobile);
		if (existing.isPresent()) {
			if (existing.get().getRole() != Role.ADMIN) {
				throw new IllegalStateException("Mobile " + e164Mobile + " already belongs to a non-admin account");
			}
			return existing.get().toAccount();
		}
		UserEntity admin = new UserEntity(e164Mobile, "en");
		admin.assignRole(Role.ADMIN);
		users.save(admin);
		auditLog.record(AuditEntry.of(null, null, "user.admin.created", "user", admin.getId())
			.withChange(Map.of(), Map.of("role", Role.ADMIN.name())));
		return admin.toAccount();
	}

	@Transactional(readOnly = true)
	MeResponse me(UUID userId, Role activeRole) {
		UserEntity user = load(userId);
		Role role = activeRole != null ? activeRole : user.getRole();
		FarmerProfileResponse farmer = farmers.findByUserId(userId).map(FarmerEntity::toResponse).orElse(null);
		boolean complete = role != null && (role != Role.FARMER || farmer != null);
		return new MeResponse(user.getId(), user.getMobile(), role, user.getLanguage(), user.getStatus(),
				farmer, complete);
	}

	@Transactional
	MeResponse updateLanguage(UUID userId, Role activeRole, String language) {
		if (language != null) {
			load(userId).setLanguage(language);
		}
		return me(userId, activeRole);
	}

	/** One-time role choice, for app versions that do not send the role at sign-in. The client then calls /auth/refresh to get a token carrying the role. */
	@Transactional
	MeResponse chooseRole(UUID userId, Role role) {
		if (role == Role.ADMIN) {
			throw ApiException.forbidden("ROLE_NOT_ALLOWED", "Admin accounts are created by an administrator");
		}
		UserEntity user = load(userId);
		if (user.getRole() != null) {
			if (user.getRole() == role) {
				return me(userId, role);
			}
			throw ApiException.conflict("ROLE_ALREADY_SET", "The role of an account cannot be changed");
		}
		user.assignRole(role);
		auditLog.record(AuditEntry.of(userId, null, "user.role.assigned", "user", userId)
			.withChange(Map.of(), Map.of("role", role.name())));
		return me(userId, role);
	}

	/** Saving the profile for the first time registers the user as a farmer. */
	@Transactional
	MeResponse saveFarmerProfile(UUID userId, FarmerProfileRequest request) {
		load(userId);
		Optional<FarmerEntity> existing = farmers.findByUserId(userId);
		FarmerEntity farmer = existing.orElseGet(() -> new FarmerEntity(userId));
		farmer.update(request);
		farmers.save(farmer);
		if (existing.isEmpty()) {
			auditLog.record(AuditEntry.of(userId, Role.FARMER.name(), "farmer.registered", "user", userId));
		}
		return me(userId, Role.FARMER);
	}

	@Transactional
	ConsentResponse recordConsent(UUID userId, RecordConsentRequest request) {
		load(userId);
		ConsentEntity saved = consents.save(new ConsentEntity(userId, request.type(), request.granted(),
				request.policyVersion(), Instant.now(clock)));
		return saved.toResponse();
	}

	@Transactional(readOnly = true)
	List<ConsentResponse> currentConsents(UUID userId) {
		return consents.findLatestByUserId(userId).stream().map(ConsentEntity::toResponse).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isGranted(UUID userId, ConsentType type) {
		return consents.findLatestByUserId(userId)
			.stream()
			.anyMatch(c -> c.getType() == type && c.isGranted());
	}

	private UserEntity load(UUID userId) {
		return users.findById(userId).orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found"));
	}
}
