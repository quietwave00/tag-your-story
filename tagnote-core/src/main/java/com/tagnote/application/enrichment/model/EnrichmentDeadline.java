package com.tagnote.application.enrichment.model;

import com.tagnote.application.enrichment.exception.ExternalProviderException;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

public final class EnrichmentDeadline {

    // Provider HTTP adapters do not receive the deadline as an argument. The collector binds it to the
    // worker thread so every external request can refuse to start after the first-load budget is spent.
    private static final ThreadLocal<EnrichmentDeadline> CURRENT = new ThreadLocal<>();

    private final long deadlineNanos;

    private EnrichmentDeadline(long deadlineNanos) {
        this.deadlineNanos = deadlineNanos;
    }

    public static EnrichmentDeadline afterMillis(long budgetMs) {
        if (budgetMs <= 0) {
            throw new IllegalArgumentException("Enrichment deadline budget must be positive");
        }
        long now = System.nanoTime();
        long budgetNanos = TimeUnit.MILLISECONDS.toNanos(budgetMs);
        try {
            return new EnrichmentDeadline(Math.addExact(now, budgetNanos));
        } catch (ArithmeticException overflow) {
            return new EnrichmentDeadline(Long.MAX_VALUE);
        }
    }

    public static EnrichmentDeadline expired() {
        return new EnrichmentDeadline(System.nanoTime());
    }

    public long remainingMillis() {
        long remainingNanos = remainingNanos();
        if (remainingNanos == 0) {
            return 0;
        }
        long millis = TimeUnit.NANOSECONDS.toMillis(remainingNanos);
        return millis == 0 ? 1 : millis;
    }

    public boolean hasTimeFor(long requiredMs) {
        if (requiredMs < 0) {
            throw new IllegalArgumentException("Required enrichment time must not be negative");
        }
        return remainingNanos() > TimeUnit.MILLISECONDS.toNanos(requiredMs);
    }

    public Binding bind() {
        EnrichmentDeadline previous = CURRENT.get();
        CURRENT.set(this);
        return () -> {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        };
    }

    public static Optional<EnrichmentDeadline> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static void requireActive(String provider) {
        EnrichmentDeadline deadline = CURRENT.get();
        if (deadline != null && deadline.remainingNanos() == 0) {
            throw new ExternalProviderException(ProviderEnrichmentStatus.TIMEOUT,
                    provider + " request skipped because the first-load budget is exhausted");
        }
    }

    public interface Binding extends AutoCloseable {
        @Override
        void close();
    }

    private long remainingNanos() {
        long remaining = deadlineNanos - System.nanoTime();
        return remaining > 0 ? remaining : 0;
    }
}
