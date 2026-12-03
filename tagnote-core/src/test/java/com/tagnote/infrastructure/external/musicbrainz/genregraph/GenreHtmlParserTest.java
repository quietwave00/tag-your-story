package com.tagnote.infrastructure.external.musicbrainz.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class GenreHtmlParserTest {
    static final UUID HOUSE = UUID.fromString("a2782cb6-1cd0-477c-a61d-b3f8b42dd1b3");
    static final UUID DEEP = UUID.fromString("7fa479e7-3d35-40d1-96f7-b619a5ca9d9f");
    private final GenreHtmlParser parser = new GenreHtmlParser();
    static String fixture(String name) throws IOException {
        try (java.io.InputStream input = GenreHtmlParserTest.class.getResourceAsStream("/musicbrainz/genregraph/" + name)) {
            if (input == null) { throw new IOException("Missing fixture " + name); }
            return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
    @Test void 실제_HTML의_정방향과_역방향을_같은_edge로_정규화한다() throws Exception {
        Page house = parser.detail(HOUSE, fixture("house.html"), Instant.EPOCH);
        Page deep = parser.detail(DEEP, fixture("deep-house.html"), Instant.EPOCH);
        Edge expected = new Edge(HOUSE, DEEP, Type.SUBGENRE);
        assertThat(house.relations()).extracting(Relation::edge).contains(expected);
        assertThat(deep.relations()).extracting(Relation::edge).contains(expected);
        assertThat(house.diagnostics()).isEmpty();
        assertThat(deep.diagnostics()).isEmpty();
        assertThat(parser.list(fixture("genres.html")).nodes()).hasSize(7);
    }
    @Test void 영향과_융합의_양쪽_근거를_별도_유형으로_보존한다() throws Exception {
        UUID discoId = UUID.fromString("a04d680b-b5c5-4f6a-87a3-f9f1ff98e3ea");
        UUID bubblingId = UUID.fromString("9ae2e708-136a-4954-8ec0-9ba13eae5e35");
        Page house = parser.detail(HOUSE, fixture("house.html"), Instant.EPOCH);
        Page disco = parser.detail(discoId, fixture("disco.html"), Instant.EPOCH);
        Page bubbling = parser.detail(bubblingId, fixture("bubbling-house.html"), Instant.EPOCH);
        Edge influence = new Edge(discoId, HOUSE, Type.INFLUENCES);
        Edge fusion = new Edge(HOUSE, bubblingId, Type.FUSION);
        assertThat(house.relations()).extracting(Relation::edge).contains(influence, fusion);
        assertThat(disco.relations()).extracting(Relation::edge).contains(influence);
        assertThat(bubbling.relations()).extracting(Relation::edge).contains(fusion);
    }
    @Test void 잘못된_DOM과_identity를_빈_관계로_간주하지_않는다() throws Exception {
        assertThatThrownBy(() -> parser.detail(DEEP, fixture("house.html"), Instant.EPOCH)).isInstanceOf(IOException.class);
        String missing = fixture("house.html").replace("class=\"relationships\"", "class=\"changed\"");
        assertThatThrownBy(() -> parser.detail(HOUSE, missing, Instant.EPOCH)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> parser.list("<html>blocked</html>")).isInstanceOf(IOException.class);
    }
    @Test void 브라우저_검증페이지를_장르목록이나_상세로_처리하지_않는다() {
        String verification = "<html><head><title>Verifying your browser</title></head><body>Checking</body></html>";
        assertThatThrownBy(() -> parser.list(verification)).isInstanceOf(IOException.class)
                .hasMessageContaining("browser verification page");
        assertThatThrownBy(() -> parser.detail(HOUSE, verification, Instant.EPOCH)).isInstanceOf(IOException.class)
                .hasMessageContaining("browser verification page");
    }
    @Test void 미지의_관계와_잘못된_MBID를_진단으로_남긴다() throws Exception {
        String html = fixture("house.html").replace("subgenres:", "unknown relation:")
                .replace(DEEP.toString(), "invalid-mbid");
        Page page = parser.detail(HOUSE, html, Instant.EPOCH);
        assertThat(page.diagnostics()).extracting(Diagnostic::code).contains("UNKNOWN_RELATION", "INVALID_GENRE_LINK");
    }
    @Test void 정상적인_외부_링크만_있는_페이지는_장르_관계가_비어있다() throws Exception {
        // Synthetic mutation of captured DOM; no claim that the live house page is empty.
        String html = "<div id='content'><div class='genreheader'><h1><a href='/genre/" + HOUSE
                + "'>house</a></h1></div><h2 class='relationships'>Relationships</h2>"
                + "<table class='details'><tr><th>Wikidata:</th><td><a href='https://wikidata.org/wiki/Q1'>Q1</a></td></tr></table></div>";
        Page page = parser.detail(HOUSE, html, Instant.EPOCH);
        assertThat(page.relations()).isEmpty();
        assertThat(page.diagnostics()).isEmpty();
    }
    @Test void 여러_부모와_자기참조를_원본_그대로_보존한다() throws Exception {
        String html = fixture("house.html").replace("subgenres:", "subgenre of:")
                .replace(DEEP.toString(), HOUSE.toString());
        Page page = parser.detail(HOUSE, html, Instant.EPOCH);
        assertThat(page.relations().stream().map(Relation::edge)
                .filter(edge -> edge.type() == Type.SUBGENRE && edge.target().equals(HOUSE)).count()).isGreaterThan(2);
        assertThat(page.relations()).extracting(Relation::edge).contains(new Edge(HOUSE, HOUSE, Type.SUBGENRE));
    }
}
