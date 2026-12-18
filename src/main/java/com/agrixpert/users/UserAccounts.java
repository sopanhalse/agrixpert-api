package com.agrixpert.users;

import java.util.Optional;
import java.util.UUID;

/** Public API of the users module. */
public interface UserAccounts {

	/** Returns the account for a verified mobile number, creating it (role not chosen yet) if new. */
	UserAccount findOrCreateByMobile(String e164Mobile, String language);

	Optional<UserAccount> findById(UUID userId);

	/**
	 * Creates an ADMIN account for this mobile, or returns it if it already is one. Only for the
	 * admin bootstrap; admins are never created through the public API (spec 3.1).
	 *
	 * @throws IllegalStateException if the number belongs to a farmer or expert account
	 */
	UserAccount createAdmin(String e164Mobile);
}
