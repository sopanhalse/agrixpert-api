package com.agrixpert.users;

import java.util.UUID;

/** Read-only view of a user, for other modules. */
public record UserAccount(UUID id, String mobile, Role role, String language, UserStatus status) {

	public boolean isActive() {
		return status == UserStatus.ACTIVE;
	}
}
