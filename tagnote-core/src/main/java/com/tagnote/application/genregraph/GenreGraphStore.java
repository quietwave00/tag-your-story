package com.tagnote.application.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every mutation is a short transaction fenced by the collector's ownership token. */
public interface GenreGraphStore {
    record Run(UUID id, GenreGraphSource.Listing listing, List<UUID> targets, boolean fullScope, Instant startedAt) {
        public Run { targets = List.copyOf(targets); }
    }
    record Checkpoint(Status status, Instant lastSuccess, Page retained, List<Diagnostic> diagnostics) {
        public Checkpoint { diagnostics = List.copyOf(diagnostics); }
    }
    void acquire(UUID owner);
    void release(UUID owner);
    void create(UUID owner, Run run);
    Run run(UUID id);
    Map<UUID, Checkpoint> checkpoints(UUID run);
    void save(UUID owner, UUID run, UUID page, Checkpoint checkpoint);
    void publish(UUID owner, UUID run, GenreGraphSnapshot snapshot);
    GenreGraphSnapshot snapshot(UUID version);
}
