package com.agrixpert;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;

/**
 * Modular monolith (spec section 7). Each top-level package is a module; types in a module's base
 * package are its public API and sub-packages are internal. ModularityTests fails the build on
 * cross-module access to internals or dependency cycles.
 */
@Modulithic(sharedModules = "shared")
@SpringBootApplication
@ConfigurationPropertiesScan
public class AgriXpertApplication {

	public static void main(String[] args) {
		SpringApplication.run(AgriXpertApplication.class, args);
	}
}
