package com.agrixpert.media;

/**
 * Which S3 bucket a file lives in (spec sections 3.6 and 6). Expert documents go to a separate
 * private bucket encrypted with a KMS key; only admins get links to them.
 */
public enum StorageBucket {
	/** Crop photos, soil reports, expert profile photos (agrixpert-problem-media). */
	MEDIA,
	/** Expert verification documents (agrixpert-expert-docs, KMS). */
	DOCUMENTS
}
