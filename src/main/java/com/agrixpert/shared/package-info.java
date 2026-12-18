/**
 * Cross-cutting infrastructure used by every module: error format, security, phone numbers, realtime.
 * Open module: its sub-packages may be used by other modules.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.agrixpert.shared;

import org.springframework.modulith.ApplicationModule;
