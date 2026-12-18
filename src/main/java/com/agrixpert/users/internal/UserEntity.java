package com.agrixpert.users.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
class UserEntity extends BaseEntity {

	@Column(nullable = false, unique = true, length = 16)
	private String mobile;

	@Enumerated(EnumType.STRING)
	private Role role;

	@Column(nullable = false, length = 8)
	private String language;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private UserStatus status = UserStatus.ACTIVE;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected UserEntity() {
	}

	UserEntity(String mobile, String language) {
		this.mobile = mobile;
		this.language = language;
	}

	String getMobile() {
		return mobile;
	}

	Role getRole() {
		return role;
	}

	void assignRole(Role role) {
		this.role = role;
	}

	String getLanguage() {
		return language;
	}

	void setLanguage(String language) {
		this.language = language;
	}

	UserStatus getStatus() {
		return status;
	}

	UserAccount toAccount() {
		return new UserAccount(getId(), mobile, role, language, status);
	}
}
