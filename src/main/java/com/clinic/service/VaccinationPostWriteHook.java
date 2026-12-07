package com.clinic.service;

/**
 * Extension point invoked inside {@link VaccinationService#vaccinate} after both SQL writes
 * (stock decrement and record insert) have been flushed to the database within the active transaction.
 *
 * <p>No production bean implements this interface, so normal runtime never aborts a commit.
 * Integration tests register a test-only implementation to prove real transaction rollback.
 */
@FunctionalInterface
public interface VaccinationPostWriteHook {

    void afterFlush();
}
