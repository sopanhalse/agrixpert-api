package com.agrixpert.shared.web;

/** Supported UI languages. Adding one = add its code here and a translation file in agrixpert-mobile. */
public final class Languages {

	/** For {@code @Pattern(regexp = Languages.PATTERN)} on request fields. */
	public static final String PATTERN = "en|hi|mr";

	public static final String DEFAULT = "en";

	private Languages() {
	}
}
