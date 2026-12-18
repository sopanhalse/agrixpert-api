package com.agrixpert.auth.internal;

import com.agrixpert.shared.web.PhoneNumbers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Development stand-in: writes the OTP to the log instead of sending an SMS. Never use in production. */
@Component
@ConditionalOnProperty(name = "agrixpert.sms.provider", havingValue = "log")
class LoggingSmsSender implements SmsSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingSmsSender.class);

	@Override
	public void sendOtp(String e164Mobile, String code, String language) {
		log.warn("[DEV SMS] OTP for {} is {}", PhoneNumbers.mask(e164Mobile), code);
	}
}
