package com.agrixpert.experts;

/** Verification documents (spec 3.6). Bank details are deferred until payments exist. */
public enum DocumentType {
	GOVERNMENT_ID(true), EDUCATION(true), PROFESSIONAL_CERTIFICATE(false), ORGANIZATION_AFFILIATION(false);

	private final boolean requiredForSubmission;

	DocumentType(boolean requiredForSubmission) {
		this.requiredForSubmission = requiredForSubmission;
	}

	public boolean requiredForSubmission() {
		return requiredForSubmission;
	}
}
