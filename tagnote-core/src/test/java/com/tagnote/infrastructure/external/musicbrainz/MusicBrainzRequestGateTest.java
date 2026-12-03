package com.tagnote.infrastructure.external.musicbrainz;

import com.tagnote.application.enrichment.config.ExternalEnrichmentProperties;
import com.tagnote.application.enrichment.exception.ExternalProviderException;
import com.tagnote.application.enrichment.model.EnrichmentDeadline;
import com.tagnote.application.enrichment.model.ProviderEnrichmentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MusicBrainzRequestGateTest {

    @Test
    void 단일_production_constructor로_spring_bean을_생성한다() {
        new ApplicationContextRunner()
                .withPropertyValues("tag.enrichment.musicbrainz.enabled=true")
                .withBean(ExternalEnrichmentProperties.class, ExternalEnrichmentProperties::new)
                .withBean(MusicBrainzRequestGate.class)
                .run(context -> assertThat(context).hasSingleBean(MusicBrainzRequestGate.class));
    }

    @Test
    void 간격대기가_남은_예산보다_길면_대기없이_timeout으로_끝내고_slot을_소비하지_않는다() {
        ExternalEnrichmentProperties properties = new ExternalEnrichmentProperties();
        properties.getMusicbrainz().setMinimumRequestIntervalMs(1000);
        MusicBrainzRequestGate gate = new MusicBrainzRequestGate(properties);
        gate.awaitPermission();

        long startedAt = System.nanoTime();
        try (EnrichmentDeadline.Binding ignored = EnrichmentDeadline.afterMillis(200).bind()) {
            assertThatThrownBy(gate::awaitPermission)
                    .isInstanceOfSatisfying(ExternalProviderException.class, failure ->
                            assertThat(failure.getStatus()).isEqualTo(ProviderEnrichmentStatus.TIMEOUT));
        }

        assertThat(System.nanoTime() - startedAt).isLessThan(500_000_000L);
        // Without a bound deadline the next caller waits only for the slot of the first request.
        long waitStartedAt = System.nanoTime();
        gate.awaitPermission();
        assertThat(System.nanoTime() - waitStartedAt).isLessThan(1_500_000_000L);
    }

    @Test
    void 만료된_예산이_연결되어_있으면_첫_요청도_시작하지_않는다() {
        MusicBrainzRequestGate gate = new MusicBrainzRequestGate(new ExternalEnrichmentProperties());

        try (EnrichmentDeadline.Binding ignored = EnrichmentDeadline.expired().bind()) {
            assertThatThrownBy(gate::awaitPermission)
                    .isInstanceOfSatisfying(ExternalProviderException.class, failure ->
                            assertThat(failure.getStatus()).isEqualTo(ProviderEnrichmentStatus.TIMEOUT));
        }
    }

    @Test
    void request_start간_대기중_interrupt를_복구하고_timeout으로_변환한다() {
        ExternalEnrichmentProperties properties = new ExternalEnrichmentProperties();
        properties.getMusicbrainz().setMinimumRequestIntervalMs(1000);
        MusicBrainzRequestGate gate = new MusicBrainzRequestGate(properties);

        gate.awaitPermission();
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(gate::awaitPermission)
                    .isInstanceOfSatisfying(ExternalProviderException.class, failure ->
                            assertThat(failure.getStatus()).isEqualTo(ProviderEnrichmentStatus.TIMEOUT)
                    );

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
