package com.agrixpert.shared.web;

import java.util.regex.Pattern;

/** Normalizes Indian mobile numbers to E.164 (+91XXXXXXXXXX). */
public final class PhoneNumbers {

	private static final Pattern INDIAN_MOBILE = Pattern.compile("[6-9]\\d{9}");

	private PhoneNumbers() {
	}

	public static String normalizeIndianMobile(String input) {
		if (input == null) {
			throw invalid();
		}
		String digits = input.replaceAll("[\\s\\-()]", "");
		if (digits.startsWith("+91")) {
			digits = digits.substring(3);
		}
		else if (digits.startsWith("0091")) {
			digits = digits.substring(4);
		}
		else if (digits.length() == 12 && digits.startsWith("91")) {
			digits = digits.substring(2);
		}
		else if (digits.length() == 11 && digits.startsWith("0")) {
			digits = digits.substring(1);
		}
		if (!INDIAN_MOBILE.matcher(digits).matches()) {
			throw invalid();
		}
		return "+91" + digits;
	}

	/** For logs: +91******3210 */
	public static String mask(String e164) {
		if (e164 == null || e164.length() < 7) {
			return "***";
		}
		return e164.substring(0, 3) + "******" + e164.substring(e164.length() - 4);
	}

	private static ApiException invalid() {
		return ApiException.badRequest("MOBILE_INVALID", "Enter a valid 10-digit Indian mobile number");
	}
}
