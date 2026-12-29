package com.agrixpert.settings.internal;

import com.agrixpert.settings.AppSettings;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
class JdbcAppSettings implements AppSettings {

	private final JdbcClient jdbc;
	private final JsonMapper json;

	JdbcAppSettings(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public <T> T get(String key, Class<T> type) {
		return json.readValue(jdbc.sql("select value::text from app_settings where key = :key")
			.param("key", key)
			.query(String.class)
			.single(), type);
	}
}
