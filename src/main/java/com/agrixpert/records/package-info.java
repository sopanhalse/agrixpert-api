/**
 * Farm Health Record (spec 3.13): an append-only timeline per farm, built from events published by
 * other modules. Entries are written synchronously in the publisher's transaction, so the record
 * never disagrees with the data. The read API (search and filters) arrives in M5.
 */
package com.agrixpert.records;
