package com.tagnote.application.enrichment;

import com.tagnote.application.catalog.importer.model.ImportedAlbum;
import com.tagnote.application.catalog.importer.model.ImportedTrack;
import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.model.CatalogExternalIdentityMatch;
import com.tagnote.application.enrichment.model.CollectedExternalTags;
import com.tagnote.application.enrichment.model.EnrichmentDeadline;
import com.tagnote.application.enrichment.model.ExternalTagInput;
import com.tagnote.application.enrichment.model.ProviderEnrichmentResult;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.port.ExternalTagProvider;
import com.tagnote.application.enrichment.port.TagCollectionState;
import com.tagnote.domain.enrichment.assertion.EvidenceType;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import com.tagnote.infrastructure.external.musicbrainz.MusicBrainzRequestGate;
import com.tagnote.infrastructure.persistence.enrichment.JdbcTagCollectionState;
import com.tagnote.infrastructure.persistence.resolution.SubjectTagResolvedJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Scenario checks for TAG-COLLECTION-001 changes 1-3 and 5. The service, collector, the shared and
 * MusicBrainz executors, the MusicBrainz request gate and the JDBC collection state are real. Only the provider HTTP calls are
 * fixtures with fixed latency, so the budget, lease and queueing behavior is the production behavior.
 */
class TagCollectionScenarioTest {

    private static final long TOLERANCE_MS = 1_000;
    // Thread.sleep overshoot (about 15ms on Windows) is not a budget violation.
    private static final long START_SLACK_MS = 50;
    private static final Set<String> FINISHED = Set.of("SUCCESS", "TIMEOUT");

    // Production defaults: tag.enrichment.executor-size=3, tag.enrichment.musicbrainz.executor-size=2.
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final ExecutorService musicBrainzExecutor = Executors.newFixedThreadPool(2);
    private final ExecutorService clients = Executors.newFixedThreadPool(4);
    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final AtomicInteger startedAfterDeadline = new AtomicInteger();
    private final CollectedTagWriter writer = mock(CollectedTagWriter.class);
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("create table album(album_id bigint primary key)");
        jdbc.execute("create table track(track_id bigint primary key,album_id bigint references album(album_id))");
        new ResourceDatabasePopulator(new ClassPathResource("db/tag_collection_state_h2.sql")).execute(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    }

    @AfterEach
    void tearDown() {
        clients.shutdownNow();
        executor.shutdownNow();
        musicBrainzExecutor.shutdownNow();
    }

    @Test
    void 서로_다른_신규곡_4개를_동시에_import해도_MusicBrainz_대기와_무관하게_다른_제공자를_수집하고_예산_밖_요청은_시작하지_않는다()
            throws Exception {
        long budgetMs = 1_500;
        long intervalMs = 300;
        ExternalEnrichmentProperties properties = properties(budgetMs, 10_000, intervalMs);
        TagCollectionService service = service(properties, 50, 50);
        warmUp(properties);
        List<ImportedTrack> tracks = new ArrayList<>();
        for (long i = 1; i <= 4; i++) {
            tracks.add(track(100 + i, 10 + i));
        }

        // 4 imports need 8 MusicBrainz gate slots (2.4s), more than the 1.5s budget.
        List<Long> elapsed = importConcurrently(service, tracks);
        long sharedProbeWaitMs = probe(executor);
        long musicBrainzProbeWaitMs = probe(musicBrainzExecutor);

        assertThat(awaitUntil(this::noLeaseLeft, 5_000)).as("all leases published").isTrue();
        Map<String, String> statuses = statuses();
        System.out.printf("[scenario concurrent-new-tracks] elapsedMs=%s p95Ms=%d sharedProbeWaitMs=%d "
                        + "musicBrainzProbeWaitMs=%d statuses=%s httpCalls=%s%n", elapsed, p95(elapsed),
                sharedProbeWaitMs, musicBrainzProbeWaitMs, statuses, snapshot());

        assertThat(elapsed).allSatisfy(ms -> assertThat(ms).isLessThan(budgetMs + TOLERANCE_MS));
        assertThat(startedAfterDeadline).as("HTTP started after the import budget").hasValue(0);
        assertThat(count(ExternalTagSource.MUSICBRAINZ)).as("MusicBrainz calls fit in the budget's gate slots")
                .isLessThanOrEqualTo((int) (1 + budgetMs / intervalMs));
        for (long i = 1; i <= 4; i++) {
            assertThat(statuses).as("Discogs and Last.fm are not starved by MusicBrainz gate waits")
                    .containsEntry("DISCOGS/album:" + (10 + i), "SUCCESS")
                    .containsEntry("LASTFM/album:" + (10 + i), "SUCCESS")
                    .containsEntry("LASTFM/track:" + (100 + i), "SUCCESS");
        }
        assertThat(sharedProbeWaitMs).as("shared executor is free soon after the imports return").isLessThan(500);
        assertThat(musicBrainzProbeWaitMs).as("MusicBrainz executor is free soon after the imports return")
                .isLessThan(500);
        assertThat(statuses.values()).as("unfinished branches stay retryable").allMatch(FINISHED::contains);
        assertThat(statuses).as("gate budget overflow is recorded as TIMEOUT")
                .containsValue("TIMEOUT");

        Set<String> completed = keysWithStatus(statuses, "SUCCESS");
        calls.clear();
        importConcurrently(service, tracks);
        assertThat(awaitUntil(this::noLeaseLeft, 5_000)).isTrue();
        System.out.printf("[scenario concurrent-new-tracks retry] completedBefore=%s httpCalls=%s%n",
                completed, snapshot());

        assertThat(calls.keySet()).as("retry only requests unfinished branches").isNotEmpty()
                .doesNotContainAnyElementsOf(completed);
    }

    @Test
    void 첫_요청이_시간초과된_직후_같은_앨범의_다른곡은_큐대기없이_수집하고_늦게_저장된_앨범결과를_재사용한다() {
        long budgetMs = 1_500;
        ExternalEnrichmentProperties properties = properties(budgetMs, 3_000, 100);
        // Only the MusicBrainz Album request is slower than the budget.
        TagCollectionService service = service(properties, 30, 30, 1_800);
        ImportedTrack first = track(1, 1);
        ImportedTrack second = track(2, 1);
        SubjectRef album = SubjectRef.album(1);

        long firstElapsed = timed(() -> service.collect(first));
        TagCollectionState.Availability afterFirst = state(properties)
                .availability(album, ExternalTagSource.MUSICBRAINZ);
        long secondElapsed = timed(() -> service.collect(second));

        assertThat(awaitUntil(this::noLeaseLeft, 5_000)).as("all leases published").isTrue();
        Map<String, String> statuses = statuses();
        System.out.printf("[scenario timeout-then-same-album] firstElapsedMs=%d secondElapsedMs=%d "
                + "statuses=%s httpCalls=%s%n", firstElapsed, secondElapsed, statuses, snapshot());

        assertThat(afterFirst).as("first import returned before the MusicBrainz Album request finished")
                .isEqualTo(TagCollectionState.Availability.BUSY);
        assertThat(firstElapsed).isLessThan(budgetMs + TOLERANCE_MS);
        assertThat(secondElapsed).isLessThan(budgetMs + TOLERANCE_MS);
        assertThat(calls("MUSICBRAINZ", "album:1")).as("late Album result is reused, not requested again")
                .isEqualTo(1);
        assertThat(calls("DISCOGS", "album:1")).isEqualTo(1);
        assertThat(calls("LASTFM", "album:1")).isEqualTo(1);
        assertThat(calls("MUSICBRAINZ", "track:2")).isEqualTo(1);
        assertThat(calls("LASTFM", "track:2")).isEqualTo(1);
        assertThat(statuses).containsEntry("MUSICBRAINZ/album:1", "SUCCESS")
                .as("second track branches are not starved by the first request's late task")
                .containsEntry("MUSICBRAINZ/track:2", "SUCCESS")
                .containsEntry("LASTFM/track:2", "SUCCESS");
        verify(writer).persist(eq(album), argThat(result -> result.source() == ExternalTagSource.MUSICBRAINZ
                && result.status() == ProviderEnrichmentStatus.SUCCESS));
    }

    private ExternalEnrichmentProperties properties(long budgetMs, long leaseMarginMs, long intervalMs) {
        ExternalEnrichmentProperties properties = new ExternalEnrichmentProperties();
        properties.setTotalFirstLoadBudgetMs(budgetMs);
        properties.setCollectionLeaseMarginMs(leaseMarginMs);
        properties.getMusicbrainz().setMinimumRequestIntervalMs(intervalMs);
        return properties;
    }

    private TagCollectionService service(ExternalEnrichmentProperties properties, long trackLatencyMs,
                                         long albumLatencyMs) {
        return service(properties, trackLatencyMs, albumLatencyMs, albumLatencyMs);
    }

    private TagCollectionService service(ExternalEnrichmentProperties properties, long trackLatencyMs,
                                         long albumLatencyMs, long musicBrainzAlbumLatencyMs) {
        MusicBrainzRequestGate gate = new MusicBrainzRequestGate(properties);
        List<ExternalTagProvider> providers = List.of(
                new FixtureProvider(ExternalTagSource.MUSICBRAINZ, gate, trackLatencyMs, musicBrainzAlbumLatencyMs),
                new FixtureProvider(ExternalTagSource.DISCOGS, null, trackLatencyMs, albumLatencyMs),
                new FixtureProvider(ExternalTagSource.LASTFM, null, trackLatencyMs, albumLatencyMs));
        ExternalEnrichmentCollector collector = new ExternalEnrichmentCollector(providers, executor,
                musicBrainzExecutor, properties);
        return new TagCollectionService(collector, providers, state(properties), writer,
                mock(AlbumInheritanceRefreshService.class), mock(SubjectTagResolvedJpaRepository.class));
    }

    private TagCollectionState state(ExternalEnrichmentProperties properties) {
        return new TransactionalState(new JdbcTagCollectionState(jdbc, properties), tx);
    }

    private ImportedTrack track(long trackId, long albumId) {
        jdbc.update("merge into album key(album_id) values(?)", albumId);
        jdbc.update("insert into track values(?,?)", trackId, albumId);
        ImportedAlbum album = ImportedAlbum.of(albumId, "spotify-album-" + albumId, "Album " + albumId, 2026,
                List.of());
        return ImportedTrack.of(trackId, "spotify-track-" + trackId, null, "Track " + trackId, null, 180_000,
                List.of(), album);
    }

    /** Opens the first H2 connections and transactions so their one-time cost is not charged to the budget. */
    private void warmUp(ExternalEnrichmentProperties properties) {
        jdbc.update("insert into album values(99)");
        TagCollectionState state = state(properties);
        SubjectRef album = SubjectRef.album(99);
        TagCollectionState.Claim claim = state.claim(album, ExternalTagSource.DISCOGS);
        state.availability(album, ExternalTagSource.DISCOGS);
        state.publish(album, ExternalTagSource.DISCOGS, claim.token(), ProviderEnrichmentStatus.EMPTY, () -> { });
        jdbc.update("delete from tag_collection_state");
    }

    private long probe(ExecutorService target) throws Exception {
        long startedAt = System.nanoTime();
        target.submit(() -> { }).get(5, TimeUnit.SECONDS);
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    private List<Long> importConcurrently(TagCollectionService service, List<ImportedTrack> tracks)
            throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Long>> futures = new ArrayList<>();
        for (ImportedTrack track : tracks) {
            futures.add(clients.submit(() -> {
                start.await();
                return timed(() -> service.collect(track));
            }));
        }
        start.countDown();
        List<Long> elapsed = new ArrayList<>();
        for (Future<Long> future : futures) {
            elapsed.add(future.get(30, TimeUnit.SECONDS));
        }
        return elapsed;
    }

    private long timed(Runnable action) {
        long startedAt = System.nanoTime();
        action.run();
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    private long p95(List<Long> values) {
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(Long::compare);
        int index = (int) Math.ceil(sorted.size() * 0.95) - 1;
        return sorted.get(Math.max(index, 0));
    }

    private boolean noLeaseLeft() {
        Integer leased = jdbc.queryForObject(
                "select count(*) from tag_collection_state where status = 'IN_PROGRESS'", Integer.class);
        return leased != null && leased == 0;
    }

    private Map<String, String> statuses() {
        Map<String, String> statuses = new TreeMap<>();
        jdbc.query("select source, track_id, album_id, status from tag_collection_state", row -> {
            long trackId = row.getLong(2);
            String target = row.wasNull() ? "album:" + row.getLong(3) : "track:" + trackId;
            statuses.put(row.getString(1) + "/" + target, row.getString(4));
        });
        return statuses;
    }

    private Set<String> keysWithStatus(Map<String, String> statuses, String status) {
        Set<String> keys = new HashSet<>();
        statuses.forEach((key, value) -> {
            if (value.equals(status)) keys.add(key);
        });
        return keys;
    }

    private Map<String, Integer> snapshot() {
        Map<String, Integer> snapshot = new TreeMap<>();
        calls.forEach((key, value) -> snapshot.put(key, value.get()));
        return snapshot;
    }

    private int calls(String source, String target) {
        AtomicInteger counter = calls.get(source + "/" + target);
        return counter == null ? 0 : counter.get();
    }

    private int count(ExternalTagSource source) {
        int total = 0;
        for (Map.Entry<String, AtomicInteger> entry : calls.entrySet()) {
            if (entry.getKey().startsWith(source.name() + "/")) total += entry.getValue().get();
        }
        return total;
    }

    private boolean awaitUntil(BooleanSupplier condition, long timeoutMs) {
        long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < until) {
            if (condition.getAsBoolean()) return true;
            sleep(20);
        }
        return condition.getAsBoolean();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Fixture HTTP provider that follows the real clients: budget check, MusicBrainz gate, then the request. */
    private final class FixtureProvider implements ExternalTagProvider {
        private final ExternalTagSource source;
        private final MusicBrainzRequestGate gate;
        private final long trackLatencyMs;
        private final long albumLatencyMs;

        private FixtureProvider(ExternalTagSource source, MusicBrainzRequestGate gate, long trackLatencyMs,
                                long albumLatencyMs) {
            this.source = source;
            this.gate = gate;
            this.trackLatencyMs = trackLatencyMs;
            this.albumLatencyMs = albumLatencyMs;
        }

        @Override
        public ExternalTagSource source() {
            return source;
        }

        @Override
        public ProviderEnrichmentResult collect(ImportedTrack track, EnrichmentDeadline deadline) {
            return http("track:" + track.getCatalogTrackId(), trackLatencyMs, false, deadline);
        }

        @Override
        public ProviderEnrichmentResult collectAlbum(ImportedAlbum album, EnrichmentDeadline deadline) {
            return http("album:" + album.getAlbumId(), albumLatencyMs, true, deadline);
        }

        private ProviderEnrichmentResult http(String target, long latencyMs, boolean album,
                                              EnrichmentDeadline deadline) {
            EnrichmentDeadline.requireActive(source.name());
            long checkedAt = System.nanoTime();
            long remainingMs = deadline.remainingMillis();
            if (gate != null) gate.awaitPermission();
            long waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - checkedAt);
            if (waitedMs > remainingMs + START_SLACK_MS) {
                startedAfterDeadline.incrementAndGet();
            }
            calls.computeIfAbsent(source.name() + "/" + target, key -> new AtomicInteger()).incrementAndGet();
            sleep(latencyMs);
            ExternalTagInput input = new ExternalTagInput(source, "Shoegaze",
                    source.name().toLowerCase() + ":" + target,
                    source == ExternalTagSource.LASTFM ? EvidenceType.COMMUNITY_TAG : EvidenceType.EXPLICIT_GENRE,
                    0.7);
            CollectedExternalTags tags = album
                    ? new CollectedExternalTags(List.of(input), List.of())
                    : new CollectedExternalTags(List.of(), List.of(input));
            return ProviderEnrichmentResult.completed(source, tags, CatalogExternalIdentityMatch.none());
        }
    }

    /** Applies the transaction boundaries that Spring's @Transactional gives JdbcTagCollectionState. */
    private record TransactionalState(TagCollectionState delegate, TransactionTemplate tx)
            implements TagCollectionState {
        @Override
        public Set<ExternalTagSource> completed(SubjectRef subject) {
            return delegate.completed(subject);
        }

        @Override
        public Claim claim(SubjectRef subject, ExternalTagSource source) {
            return tx.execute(status -> delegate.claim(subject, source));
        }

        @Override
        public Availability availability(SubjectRef subject, ExternalTagSource source) {
            return delegate.availability(subject, source);
        }

        @Override
        public boolean publish(SubjectRef subject, ExternalTagSource source, String token,
                               ProviderEnrichmentStatus status, Runnable write) {
            return Boolean.TRUE.equals(tx.execute(ignored -> delegate.publish(subject, source, token, status, write)));
        }
    }
}
