package com.tagnote.infrastructure.persistence.enrichment;

import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.port.TagCollectionState;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import com.tagnote.domain.enrichment.subject.SubjectType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class JdbcTagCollectionState implements TagCollectionState {
    private static final Set<String> REUSABLE = Set.of("SUCCESS", "EMPTY", "NOT_FOUND");

    private final JdbcTemplate jdbc;
    private final ExternalEnrichmentProperties properties;

    private String table(SubjectRef ref) {
        return ref.type() == SubjectType.TRACK ? "track" : "album";
    }

    private String key(SubjectRef ref) {
        return table(ref) + "_id";
    }

    private void lock(SubjectRef ref) {
        // Album first: album evidence can update the inherited projections of its tracks.
        if (ref.type() == SubjectType.TRACK) {
            jdbc.queryForObject("select album_id from album where album_id = " +
                    "(select album_id from track where track_id = ?) for update", Long.class, ref.subjectId());
        } else {
            jdbc.queryForObject("select album_id from album where album_id = ? for update", Long.class, ref.subjectId());
        }
    }

    @Override
    public Set<ExternalTagSource> completed(SubjectRef ref) {
        return Set.copyOf(jdbc.query("select source from tag_collection_state where " + key(ref)
                + " = ? and status in ('SUCCESS','EMPTY','NOT_FOUND')",
                (row, n) -> ExternalTagSource.valueOf(row.getString(1)), ref.subjectId()));
    }

    @Override
    @Transactional
    public Claim claim(SubjectRef ref, ExternalTagSource source) {
        lock(ref);
        String predicate = key(ref) + " = ? and source = ?";
        List<String> statuses = jdbc.queryForList("select status from tag_collection_state where " +
                predicate, String.class, ref.subjectId(), source.name());
        String token = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Timestamp until = Timestamp.from(now.plusMillis(properties.collectionLeaseMs()));
        if (statuses.isEmpty()) {
            jdbc.update("insert into tag_collection_state (" + key(ref) +
                    ", source,status,lease_token,lease_until) values (?,?,'IN_PROGRESS',?,?)",
                    ref.subjectId(), source.name(), token, until);
        } else {
            if (REUSABLE.contains(statuses.get(0))) return new Claim(true, null);
            int changed = jdbc.update("update tag_collection_state set status='IN_PROGRESS',lease_token=?,lease_until=? where "
                    + predicate + " and (status <> 'IN_PROGRESS' or lease_until <= ?)",
                    token, until, ref.subjectId(), source.name(), Timestamp.from(now));
            if (changed == 0) return new Claim(false, null);
        }
        return new Claim(false, token);
    }

    @Override
    public Availability availability(SubjectRef ref, ExternalTagSource source) {
        List<Availability> rows = jdbc.query("select status, lease_until from tag_collection_state where "
                + key(ref) + " = ? and source = ?", (row, n) -> {
            String status = row.getString(1);
            if (REUSABLE.contains(status)) return Availability.REUSABLE;
            Timestamp until = row.getTimestamp(2);
            boolean leased = "IN_PROGRESS".equals(status) && until != null && until.toInstant().isAfter(Instant.now());
            return leased ? Availability.BUSY : Availability.CLAIMABLE;
        }, ref.subjectId(), source.name());
        return rows.isEmpty() ? Availability.CLAIMABLE : rows.get(0);
    }

    @Override
    @Transactional
    public boolean publish(SubjectRef ref, ExternalTagSource source, String token,
                           ProviderEnrichmentStatus status, Runnable write) {
        lock(ref);
        int changed = jdbc.update("update tag_collection_state set status=?,lease_token=null,lease_until=null where "
                + key(ref) + "=? and source=? and lease_token=? and lease_until > ?",
                status.name(), ref.subjectId(), source.name(), token, Timestamp.from(Instant.now()));
        if (changed == 0) return false;
        write.run();
        return true;
    }
}
