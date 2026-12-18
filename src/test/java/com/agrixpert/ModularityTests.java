package com.agrixpert;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Enforces the modular-monolith rules (spec section 7 and CLAUDE.md). No database needed. */
class ModularityTests {

	private final ApplicationModules modules = ApplicationModules.of(AgriXpertApplication.class);

	@Test
	void modulesRespectBoundaries() {
		modules.verify();
	}

	@Test
	void writeModuleDocumentation() {
		new Documenter(modules).writeModulesAsPlantUml().writeIndividualModulesAsPlantUml();
	}
}
