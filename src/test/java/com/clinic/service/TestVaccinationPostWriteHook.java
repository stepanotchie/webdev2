package com.clinic.service;

import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Test-profile implementation of {@link VaccinationPostWriteHook}.
 * Normal runtime never activates {@code test} or {@code mysql-test}, so production commits cannot be aborted.
 */
@Component
@Primary
@Profile({ "test", "mysql-test" })
public class TestVaccinationPostWriteHook implements VaccinationPostWriteHook {

    private final AtomicBoolean failNext = new AtomicBoolean(false);

    public void failNextWriteOnce() {
        failNext.set(true);
    }

    public void reset() {
        failNext.set(false);
    }

    @Override
    public void afterFlush() {
        if (failNext.compareAndSet(true, false)) {
            throw new IllegalStateException("Simulated failure after both database writes flushed");
        }
    }
}
