package com.agrixpert.users;

/**
 * One number can be a FARMER, an EXPERT or both; each session acts in one of them (spec section 2).
 * ADMIN is never self-assigned or combined with the others.
 */
public enum Role {
	FARMER, EXPERT, ADMIN
}
