package com.agrixpert.experts;

/**
 * Expert verification status (spec 3.6). Draft → Pending → Under review → Verified or Rejected,
 * plus Needs more documents, Suspended and (via the REACTIVATE action) back to Verified.
 */
public enum VerificationStatus {
	DRAFT, PENDING, UNDER_REVIEW, NEEDS_MORE_DOCUMENTS, VERIFIED, REJECTED, SUSPENDED;

	/** The expert can change their profile and documents only before review or when asked for more. */
	public boolean editableByExpert() {
		return this == DRAFT || this == NEEDS_MORE_DOCUMENTS;
	}
}
