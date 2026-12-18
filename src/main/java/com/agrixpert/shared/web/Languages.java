package com.agrixpert.shared.web;

/** Supported UI languages. Adding Marathi = add "mr" here and an mr.json translation file. */
public final class Languages {

	/** For {@code @Pattern(regexp = Languages.PATTERN)} on request fields. */
	public static final String PATTERN = "en|hi";

	public static final String DEFAULT = "en";

	private Languages() {
	}
}
