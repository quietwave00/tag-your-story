package com.tagnote.infrastructure.external.musicbrainz.genregraph;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

class MusicBrainzGenreSourceTest {
    private static final class Time extends Clock {
        private Instant now = Instant.parse("2026-11-10T00:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
        void sleep(long millis) { now = now.plusMillis(millis); }
    }
    @Test void robots와_재시도에도_요청_간격을_적용한다() throws Exception {
        Time time = new Time();
        List<Instant> starts = new ArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        MusicBrainzGenreSource source = new MusicBrainzGenreSource(path -> {
            starts.add(time.instant());
            if (path.equals("/robots.txt")) { return new MusicBrainzGenreSource.Response(200, "User-agent: *\nCrawl-delay: 3", ""); }
            if (calls.getAndIncrement() == 0) { return new MusicBrainzGenreSource.Response(429, "", "5"); }
            return new MusicBrainzGenreSource.Response(200, GenreHtmlParserTest.fixture("genres.html"), "");
        }, time, time::sleep);
        source.prepare(); source.list();
        assertThat(starts).containsExactly(Instant.parse("2026-11-10T00:00:00Z"),
                Instant.parse("2026-11-10T00:00:03Z"), Instant.parse("2026-11-10T00:00:08Z"));
    }
    @Test void robots가_금지하면_상세_HTTP를_보내지_않는다() throws Exception {
        Time time = new Time();
        AtomicInteger calls = new AtomicInteger();
        MusicBrainzGenreSource source = new MusicBrainzGenreSource(path -> {
            calls.incrementAndGet();
            return new MusicBrainzGenreSource.Response(200, "User-agent: *\nDisallow: /genre/", "");
        }, time, time::sleep);
        source.prepare();
        assertThatThrownBy(() -> source.detail(GenreHtmlParserTest.HOUSE)).isInstanceOf(IOException.class).hasMessageContaining("disallows");
        assertThat(calls).hasValue(1);
    }
    @Test void 재시도_상한과_중단을_지킨다() throws Exception {
        Time time = new Time();
        AtomicInteger calls = new AtomicInteger();
        MusicBrainzGenreSource source = new MusicBrainzGenreSource(path -> {
            calls.incrementAndGet();
            return new MusicBrainzGenreSource.Response(503, "", "");
        }, time, time::sleep);
        assertThatThrownBy(source::prepare).isInstanceOf(IOException.class).hasMessageContaining("Retry limit");
        assertThat(calls).hasValue(3);
        MusicBrainzGenreSource interrupted = new MusicBrainzGenreSource(path ->
                new MusicBrainzGenreSource.Response(200, "User-agent: *\nCrawl-delay: 2", ""),
                time, millis -> { throw new InterruptedException(); });
        interrupted.prepare();
        assertThatThrownBy(interrupted::list).isInstanceOf(InterruptedException.class);
    }
    @Test void wildcard와_제품별_robots_제약을_보수적으로_반영한다() throws Exception {
        GenreRobotsPolicy policy = GenreRobotsPolicy.parse("User-agent: *\nDisallow: /*/edits\nAllow: /genre/ok$\n"
                + "User-agent: TagNoteGenreGraph\nDisallow: /genres\nCrawl-delay: 4");
        assertThat(policy.allowed("/genre/x/edits")).isFalse();
        assertThat(policy.allowed("/genres")).isFalse();
        assertThat(policy.allowed("/genre/ok")).isTrue();
        assertThat(policy.delayMillis()).isEqualTo(4000);
    }
    @Test void HTTP_날짜와_긴_대기를_조기_재요청으로_우회하지_않는다() throws Exception {
        Time time = new Time();
        AtomicInteger calls = new AtomicInteger();
        MusicBrainzGenreSource source = new MusicBrainzGenreSource(path -> {
            calls.incrementAndGet();
            if (path.equals("/robots.txt")) {
                return new MusicBrainzGenreSource.Response(200, "User-agent: *\nCrawl-delay: 2", "");
            }
            return new MusicBrainzGenreSource.Response(429, "", "Tue, 10 Nov 2026 00:05:00 GMT");
        }, time, time::sleep);
        source.prepare();
        assertThatThrownBy(source::list).isInstanceOf(IOException.class).hasMessageContaining("resume after");
        assertThatThrownBy(source::list).isInstanceOf(IOException.class).hasMessageContaining("deferred until");
        assertThat(calls).hasValue(2);
    }
    @Test void timeout과_잘못된_robots는_실패로_남긴다() {
        Time time = new Time();
        MusicBrainzGenreSource timeout = new MusicBrainzGenreSource(path -> {
            throw new java.net.http.HttpTimeoutException("fixture timeout");
        }, time, time::sleep);
        assertThatThrownBy(timeout::prepare).isInstanceOf(java.net.http.HttpTimeoutException.class);
        assertThatThrownBy(() -> GenreRobotsPolicy.parse("<html>blocked</html>"))
                .isInstanceOf(IOException.class);
    }
}
