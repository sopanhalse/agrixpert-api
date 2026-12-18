package com.agrixpert.auth.internal;

/**
 * Sends the OTP SMS. Implementations: LoggingSmsSender (local/staging, prints the code) and, once DLT
 * registration is approved, a real provider (AWS End User Messaging SMS or MSG91) selected with
 * agrixpert.sms.provider. SMS is used only for OTP in v1 (spec 3.14).
 */
interface SmsSender {

	void sendOtp(String e164Mobile, String code, String language);
}
