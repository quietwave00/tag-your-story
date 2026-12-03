package com.tagnote.application.enrichment.port;

import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import java.util.Set;

public interface TagCollectionState {
    Set<ExternalTagSource> completed(SubjectRef subject);
    Claim claim(SubjectRef subject, ExternalTagSource source);
    /** Reads the branch state without locking, for requests waiting on another owner's lease. */
    Availability availability(SubjectRef subject, ExternalTagSource source);
    boolean publish(SubjectRef subject, ExternalTagSource source, String token,
                    ProviderEnrichmentStatus status, Runnable write);
    record Claim(boolean reusable, String token) {}
    enum Availability { REUSABLE, BUSY, CLAIMABLE }
}
