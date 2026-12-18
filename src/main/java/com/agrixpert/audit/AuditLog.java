package com.agrixpert.audit;

/**
 * Writes to the append-only audit log (spec sections 3.6, 3.10 and 6). Call it inside the same
 * transaction as the change being audited, so both commit or neither does.
 */
public interface AuditLog {

	void record(AuditEntry entry);
}
