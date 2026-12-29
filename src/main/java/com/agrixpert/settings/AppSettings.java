package com.agrixpert.settings;

/** Reads platform settings. Every key is created by a migration, so a missing one is a bug. */
public interface AppSettings {

	/** The setting's JSON value as {@code type}. */
	<T> T get(String key, Class<T> type);
}
