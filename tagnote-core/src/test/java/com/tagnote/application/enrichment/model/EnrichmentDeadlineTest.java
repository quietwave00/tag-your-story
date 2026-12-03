package com.tagnote.application.enrichment.model;

import com.tagnote.application.enrichment.exception.ExternalProviderException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnrichmentDeadlineTest {

    @Test
    void 만료된_deadline은_새_작업시간을_허용하지_않는다() {
        EnrichmentDeadline deadline = EnrichmentDeadline.expired();

        assertThat(deadline.remainingMillis()).isZero();
        assertThat(deadline.hasTimeFor(0)).isFalse();
    }

    @Test
    void 연결된_예산이_만료되면_외부요청_시작을_timeout으로_거부한다() {
        try (EnrichmentDeadline.Binding ignored = EnrichmentDeadline.expired().bind()) {
            assertThatThrownBy(() -> EnrichmentDeadline.requireActive("Last.fm"))
                    .isInstanceOfSatisfying(ExternalProviderException.class, failure ->
                            assertThat(failure.getStatus()).isEqualTo(ProviderEnrichmentStatus.TIMEOUT));
        }
    }

    @Test
    void 예산이_연결되지_않았거나_남아있으면_외부요청을_허용하고_연결해제후_이전상태로_복원한다() {
        assertThatCode(() -> EnrichmentDeadline.requireActive("Discogs")).doesNotThrowAnyException();
        EnrichmentDeadline outer = EnrichmentDeadline.afterMillis(60_000);

        try (EnrichmentDeadline.Binding ignoredOuter = outer.bind()) {
            try (EnrichmentDeadline.Binding ignoredInner = EnrichmentDeadline.expired().bind()) {
                assertThat(EnrichmentDeadline.current().orElseThrow()).isNotSameAs(outer);
            }
            assertThat(EnrichmentDeadline.current()).containsSame(outer);
            assertThatCode(() -> EnrichmentDeadline.requireActive("Discogs")).doesNotThrowAnyException();
        }
        assertThat(EnrichmentDeadline.current()).isEmpty();
    }

    @Test
    void 남은시간이_요청비용보다_크면_작업을_허용한다() {
        EnrichmentDeadline deadline = EnrichmentDeadline.afterMillis(60_000);

        assertThat(deadline.remainingMillis()).isPositive();
        assertThat(deadline.hasTimeFor(1_000)).isTrue();
    }
}
