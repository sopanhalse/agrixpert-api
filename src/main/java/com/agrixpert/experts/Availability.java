package com.agrixpert.experts;

/** Whether an expert is taking requests now (spec 3.7). Requests to an offline expert are allowed. */
public enum Availability {
	AVAILABLE, BUSY, OFFLINE
}
