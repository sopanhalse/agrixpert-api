package com.agrixpert.users;

import java.util.UUID;

/**
 * Read-only view of a user, for other modules. {@code role} is ADMIN, or the role chosen in an older
 * app version, or null; use the session's role to decide what a request may do.
 */
public record UserAccount(UUID id, String mobile, Role role, String language, UserStatus status) {

	public boolean isActive() {
		return status == UserStatus.ACTIVE;
	}
}
