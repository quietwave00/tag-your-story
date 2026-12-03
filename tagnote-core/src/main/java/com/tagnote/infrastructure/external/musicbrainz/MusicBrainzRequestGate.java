package com.tagnote.infrastructure.external.musicbrainz;

import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.exception.ExternalProviderException;
import com.tagnote.application.enrichment.model.EnrichmentDeadline;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(prefix = "tag.enrichment.musicbrainz", name = "enabled", havingValue = "true")
@Slf4j
public class MusicBrainzRequestGate {

    private final long minimumIntervalNanos;
    private long lastStartedAtNanos = Long.MIN_VALUE;

    public MusicBrainzRequestGate(ExternalEnrichmentProperties properties) {
        this.minimumIntervalNanos = properties.getMusicbrainz().getMinimumRequestIntervalMs() * 1_000_000L;
    }

    public synchronized void awaitPermission() {
        EnrichmentDeadline.requireActive("MusicBrainz");
        long previousStartedAt = lastStartedAtNanos;
        long now = System.nanoTime();

        if (previousStartedAt != Long.MIN_VALUE) {
            long remaining = minimumIntervalNanos - (now - previousStartedAt);
            if (remaining > 0) {
                long waitMs = TimeUnit.NANOSECONDS.toMillis(remaining) + 1;
                if (EnrichmentDeadline.current().filter(deadline -> !deadline.hasTimeFor(waitMs)).isPresent()) {
                    // The slot is not consumed, so the next caller is not delayed by a request that never starts.
                    throw new ExternalProviderException(ProviderEnrichmentStatus.TIMEOUT,
                            "MusicBrainz request gate wait exceeds the remaining first-load budget");
                }
                try {
                    long millis = remaining / 1_000_000L;
                    int nanos = (int) (remaining % 1_000_000L);
                    Thread.sleep(millis, nanos);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new ExternalProviderException(
                            ProviderEnrichmentStatus.TIMEOUT,
                            "MusicBrainz request wait was interrupted",
                            interrupted
                    );
                }
            }
        }

        long actualStartedAt = System.nanoTime();

        if (previousStartedAt == Long.MIN_VALUE) {
            log.info("MusicBrainz request permitted. firstRequest=true");
        } else {
            log.info(
                    "MusicBrainz request permitted. actualGapMs={}",
                    (actualStartedAt - previousStartedAt) / 1_000_000
            );
        }
        lastStartedAtNanos = actualStartedAt;
    }
}
