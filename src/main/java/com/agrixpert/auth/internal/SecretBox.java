package com.agrixpert.auth.internal;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Encrypts small secrets (admin TOTP seeds) before they are stored, with AES-256-GCM. The key is
 * derived from the application secret (OTP_HASH_SECRET, in Secrets Manager), so a database dump
 * alone does not reveal the seeds.
 */
@Component
class SecretBox {

	private static final int IV_BYTES = 12;
	private static final int TAG_BITS = 128;
	private static final String KEY_PURPOSE = "agrixpert/admin-totp/v1";

	private final SecretKeySpec key;
	private final SecureRandom random = new SecureRandom();

	SecretBox(OtpProperties otp) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(otp.hashSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			this.key = new SecretKeySpec(mac.doFinal(KEY_PURPOSE.getBytes(StandardCharsets.UTF_8)), "AES");
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	String encrypt(String plain) {
		try {
			byte[] iv = new byte[IV_BYTES];
			random.nextBytes(iv);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
			byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
			return Base64.getEncoder()
				.encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	String decrypt(String stored) {
		try {
			byte[] all = Base64.getDecoder().decode(stored);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
			return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot decrypt stored secret", e);
		}
	}
}
