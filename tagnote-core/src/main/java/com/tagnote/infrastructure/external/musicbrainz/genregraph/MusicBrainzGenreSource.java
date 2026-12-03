package com.tagnote.infrastructure.external.musicbrainz.genregraph;

import com.tagnote.application.genregraph.GenreGraphSource;
import com.tagnote.domain.genregraph.GenreGraph.Page;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/** One serial offline collector instance; do not run alongside other crawlers on the same host. */
public final class MusicBrainzGenreSource implements GenreGraphSource {
    private static final String BASE = "https://musicbrainz.org";
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    record Response(int status, String body, String retryAfter) { }
    @FunctionalInterface interface Transport {
        Response get(String path) throws IOException, InterruptedException;
    }
    @FunctionalInterface interface Sleeper { void sleep(long millis) throws InterruptedException; }
    private final Transport transport;
    private final Clock clock;
    private final Sleeper sleeper;
    private final GenreHtmlParser parser = new GenreHtmlParser();
    private GenreRobotsPolicy robots;
    private Instant nextRequest;
    private long interval = 2000;

    public MusicBrainzGenreSource() {
        this(http(), Clock.systemUTC(), Thread::sleep);
    }

    MusicBrainzGenreSource(Transport transport, Clock clock, Sleeper sleeper) {
        this.transport = transport; this.clock = clock; this.sleeper = sleeper;
    }

    private static Transport http() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        return path -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path))
                    .timeout(Duration.ofSeconds(25))
                    .header("User-Agent", "TagNoteGenreGraph/1.0")
                    .header("Accept-Language", "en")
                    .GET().build();
            // ofByteArray keeps the request timeout effective for the entire body.
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.body().length > MAX_BYTES) { throw new IOException("Genre response exceeds size limit"); }
            return new Response(response.statusCode(), new String(response.body(), java.nio.charset.StandardCharsets.UTF_8),
                    response.headers().firstValue("Retry-After").orElse(""));
        };
    }

    @Override public synchronized void prepare() throws IOException, InterruptedException {
        robots = null;
        robots = GenreRobotsPolicy.parse(fetch("/robots.txt"));
        interval = robots.delayMillis();
        nextRequest = nextRequest.isAfter(clock.instant().plusMillis(interval))
                ? nextRequest : clock.instant().plusMillis(interval);
    }

    @Override public synchronized Listing list() throws IOException, InterruptedException {
        return parser.list(checkedFetch("/genres"));
    }

    @Override public synchronized Page detail(UUID mbid) throws IOException, InterruptedException {
        return parser.detail(mbid, checkedFetch("/genre/" + mbid), clock.instant());
    }

    private String checkedFetch(String path) throws IOException, InterruptedException {
        if (robots == null) { throw new IOException("prepare() must check robots before collection"); }
        if (!robots.allowed(path)) { throw new IOException("robots disallows " + path); }
        return fetch(path);
    }

    private String fetch(String path) throws IOException, InterruptedException {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (Thread.currentThread().isInterrupted()) { throw new InterruptedException("Collection interrupted"); }
            long wait = nextRequest == null ? 0 : Duration.between(clock.instant(), nextRequest).toMillis();
            if (wait > 60000) { throw new IOException("Provider deferred until " + nextRequest); }
            if (wait > 0) { sleeper.sleep(wait); }
            nextRequest = clock.instant().plusMillis(interval);
            Response response = transport.get(path);
            if (response.status() == 200) { return response.body(); }
            if (response.status() != 429 && response.status() != 503) {
                throw new IOException("HTTP " + response.status() + " for " + path);
            }
            long retry = retryMillis(response.retryAfter(), attempt);
            nextRequest = clock.instant().plusMillis(Math.max(interval, retry));
            if (retry > 60000) {
                throw new IOException("Retry-After exceeds 60s; resume after " + nextRequest);
            }
        }
        throw new IOException("Retry limit reached for " + path);
    }

    private long retryMillis(String header, int attempt) throws IOException {
        if (header == null || header.isBlank()) { return 2000L << attempt; }
        try { return Math.multiplyExact(Math.max(0, Long.parseLong(header.strip())), 1000); }
        catch (ArithmeticException exception) { throw new IOException("Retry-After out of range", exception); }
        catch (NumberFormatException exception) {
            try {
                return Math.max(0, Duration.between(clock.instant(), ZonedDateTime.parse(header,
                        DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toMillis());
            } catch (DateTimeParseException invalid) { throw new IOException("Invalid Retry-After", invalid); }
        }
    }
}
