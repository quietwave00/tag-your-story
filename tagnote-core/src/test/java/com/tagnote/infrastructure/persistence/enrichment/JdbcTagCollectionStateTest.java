package com.tagnote.infrastructure.persistence.enrichment;

import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import com.tagnote.application.enrichment.port.TagCollectionState.Availability;
import com.tagnote.application.enrichment.port.TagCollectionState.Claim;
import com.tagnote.domain.enrichment.observation.ExternalTagSource;
import com.tagnote.domain.enrichment.subject.SubjectRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class JdbcTagCollectionStateTest {
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private ExternalEnrichmentProperties properties;
    private JdbcTagCollectionState store;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1","sa","");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("create table album(album_id bigint primary key)");
        jdbc.execute("create table track(track_id bigint primary key,album_id bigint references album(album_id))");
        jdbc.update("insert into album values(1)");
        jdbc.update("insert into track values(1,1)");
        new ResourceDatabasePopulator(new ClassPathResource("db/tag_collection_state_h2.sql")).execute(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        properties = new ExternalEnrichmentProperties();
        store = new JdbcTagCollectionState(jdbc, properties);
    }

    @Test
    void 만료된_소유자를_차단하고_저장_실패는_완료와_함께_롤백한다() {
        SubjectRef track = SubjectRef.track(1);
        ExternalTagSource source = ExternalTagSource.LASTFM;
        Claim first = tx.execute(s -> store.claim(track, source));
        assertThat(tx.<Claim>execute(s -> store.claim(track, source)).token()).isNull();
        jdbc.update("update tag_collection_state set lease_until = timestamp '2000-01-01 00:00:00'");
        Claim next = tx.execute(s -> store.claim(track, source));
        assertThat(tx.<Boolean>execute(s -> store.publish(track, source, first.token(),
                ProviderEnrichmentStatus.EMPTY, () -> { throw new AssertionError(); }))).isFalse();
        assertThatThrownBy(() -> tx.execute(s -> store.publish(track, source, next.token(),
                ProviderEnrichmentStatus.EMPTY, () -> { throw new IllegalStateException(); })))
                .isInstanceOf(IllegalStateException.class);
        assertThat(store.completed(track)).isEmpty();
        tx.executeWithoutResult(s -> store.publish(track, source, next.token(), ProviderEnrichmentStatus.EMPTY, () -> {}));
        assertThat(store.completed(track)).containsExactly(source);
        assertThat(store.completed(SubjectRef.album(1))).isEmpty();
    }

    @Test
    void 소유권_만료시간은_첫_로드_예산에_여유시간을_더한_값이다() {
        properties.setTotalFirstLoadBudgetMs(12_000);
        properties.setCollectionLeaseMarginMs(10_000);
        Instant before = Instant.now();

        tx.execute(s -> store.claim(SubjectRef.album(1), ExternalTagSource.DISCOGS));

        Instant until = jdbc.queryForObject("select lease_until from tag_collection_state", Timestamp.class).toInstant();
        assertThat(Duration.between(before, until)).isBetween(Duration.ofSeconds(21), Duration.ofSeconds(23));
    }

    @Test
    void 대기자의_상태조회는_소유중_재사용가능_재획득가능을_구분한다() {
        SubjectRef album = SubjectRef.album(1);
        ExternalTagSource source = ExternalTagSource.MUSICBRAINZ;
        assertThat(store.availability(album, source)).isEqualTo(Availability.CLAIMABLE);

        Claim claim = tx.execute(s -> store.claim(album, source));
        assertThat(store.availability(album, source)).isEqualTo(Availability.BUSY);

        jdbc.update("update tag_collection_state set lease_until = timestamp '2000-01-01 00:00:00'");
        assertThat(store.availability(album, source)).isEqualTo(Availability.CLAIMABLE);

        Claim next = tx.execute(s -> store.claim(album, source));
        tx.executeWithoutResult(s -> store.publish(album, source, next.token(), ProviderEnrichmentStatus.TIMEOUT, () -> {}));
        assertThat(store.availability(album, source)).isEqualTo(Availability.CLAIMABLE);

        Claim retry = tx.execute(s -> store.claim(album, source));
        tx.executeWithoutResult(s -> store.publish(album, source, retry.token(), ProviderEnrichmentStatus.NOT_FOUND, () -> {}));
        assertThat(store.availability(album, source)).isEqualTo(Availability.REUSABLE);
        assertThat(claim.token()).isNotEqualTo(next.token());
    }
}
