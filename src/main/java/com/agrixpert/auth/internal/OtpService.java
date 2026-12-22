package com.agrixpert.auth.internal;

import com.agrixpert.shared.web.ApiException;
import com.agrixpert.shared.web.ClientIp;
import com.agrixpert.shared.web.Languages;
import com.agrixpert.shared.web.PhoneNumbers;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserAccounts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OtpService {

	private final OtpChallengeRepository challenges;
	private final OtpProperties props;
	private final SmsSender sms;
	private final UserAccounts userAccounts;
	private final SessionService sessions;
	private final Clock clock;

	OtpService(OtpChallengeRepository challenges, OtpProperties props, SmsSender sms, UserAccounts userAccounts,
			SessionService sessions, Clock clock) {
		this.challenges = challenges;
		this.props = props;
		this.sms = sms;
		this.userAccounts = userAccounts;
		this.sessions = sessions;
		this.clock = clock;
	}

	@Transactional
	OtpRequestResponse request(OtpRequest request) {
		String mobile = PhoneNumbers.normalizeIndianMobile(request.mobile());
		Instant now = Instant.now(clock);

		challenges.findFirstByMobileOrderByCreatedAtDesc(mobile).ifPresent(last -> {
			Duration since = Duration.between(last.getCreatedAt(), now);
			if (since.compareTo(props.resendAfter()) < 0) {
				throw tooMany("OTP_RESEND_TOO_SOON", "Wait before requesting another code",
						props.resendAfter().minus(since).toSeconds() + 1);
			}
		});
		Instant hourAgo = now.minus(Duration.ofHours(1));
		if (challenges.countByMobileAndCreatedAtAfter(mobile, hourAgo) >= props.maxPerMobilePerHour()
				|| challenges.countByDeviceIdAndCreatedAtAfter(request.deviceId(), hourAgo) >= props.maxPerDevicePerHour()) {
			throw tooMany("OTP_RATE_LIMITED", "Too many codes requested. Try again later", 3600);
		}

		String code = props.usesFixedCode(mobile) ? props.fixedCode() : Hashing.randomOtp();
		OtpChallengeEntity challenge = new OtpChallengeEntity(mobile, request.deviceId(), now.plus(props.ttl()),
				ClientIp.current());
		challenge.setCodeHash(hash(challenge, code));
		challenges.save(challenge);

		if (!props.usesFixedCode(mobile)) {
			sms.sendOtp(mobile, code, Languages.DEFAULT);
		}
		return new OtpRequestResponse(props.ttl().toSeconds(), props.resendAfter().toSeconds());
	}

	/** Failed attempts must be committed, so ApiException does not roll back. */
	@Transactional(noRollbackFor = ApiException.class)
	TokenResponse verify(OtpVerifyRequest request) {
		if (request.role() == Role.ADMIN) {
			throw adminNotAllowed();
		}
		String mobile = PhoneNumbers.normalizeIndianMobile(request.mobile());
		Instant now = Instant.now(clock);

		OtpChallengeEntity challenge = challenges.findFirstWithLockByMobileOrderByCreatedAtDesc(mobile)
			.filter(c -> !c.isConsumed() && !c.isExpired(now))
			.orElseThrow(() -> ApiException.badRequest("OTP_EXPIRED", "The code has expired. Request a new one"));

		if (challenge.getAttempts() >= props.maxAttempts()) {
			throw tooMany("OTP_TOO_MANY_ATTEMPTS", "Too many wrong attempts. Request a new code", 0);
		}
		challenge.recordAttempt();
		if (!Hashing.constantTimeEquals(hash(challenge, request.code()), challenge.getCodeHash())) {
			int left = props.maxAttempts() - challenge.getAttempts();
			throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID", "Incorrect code",
					Map.of("attemptsLeft", left));
		}
		challenge.consume(now);

		String language = request.language() == null ? Languages.DEFAULT : request.language();
		UserAccount user = userAccounts.findOrCreateByMobile(mobile, language);
		if (!user.isActive()) {
			throw ApiException.forbidden("ACCOUNT_SUSPENDED", "This account is not active");
		}
		// Admins sign in with a password and authenticator code only, never with just an SMS code.
		if (user.role() == Role.ADMIN) {
			throw adminNotAllowed();
		}
		return sessions.start(user, request.deviceId(), request.deviceName(), request.role());
	}

	private String hash(OtpChallengeEntity challenge, String code) {
		return Hashing.hmacSha256Hex(props.hashSecret(), challenge.getId() + ":" + code);
	}

	private static ApiException adminNotAllowed() {
		return ApiException.forbidden("ROLE_NOT_ALLOWED", "Admins sign in on the admin portal");
	}

	private static ApiException tooMany(String code, String message, long retryAfterSeconds) {
		return new ApiException(HttpStatus.TOO_MANY_REQUESTS, code, message,
				Map.of("retryAfterSeconds", retryAfterSeconds));
	}
}
