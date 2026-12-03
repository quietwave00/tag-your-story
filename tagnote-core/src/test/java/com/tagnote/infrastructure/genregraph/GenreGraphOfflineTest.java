package com.tagnote.infrastructure.genregraph;

import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GenreGraphOfflineTest {
    @TempDir Path directory;
    @Test void 참조대상이_없는_JSON은_거절한다() throws Exception {
        Path fixture = Path.of(getClass().getResource("/musicbrainz/genregraph/graph-example.json").toURI());
        String content = Files.readString(fixture).replace(
                "\"target\": \"musicbrainz:genre:00000000-0000-0000-0000-000000000002\"",
                "\"target\": \"musicbrainz:genre:00000000-0000-0000-0000-000000000099\"");
        Path invalid = directory.resolve("invalid.json"); Files.writeString(invalid, content);
        assertThatThrownBy(() -> GenreGraphExporter.load(invalid)).isInstanceOf(IOException.class);
    }

    @Test void 예제파일만으로_관계와_양쪽_출처를_복원한다() throws Exception {
        Path fixture = Path.of(getClass().getResource("/musicbrainz/genregraph/graph-example.json").toURI());
        GenreGraphSnapshot snapshot = GenreGraphExporter.load(fixture);
        assertThat(snapshot.graph().nodes()).hasSize(2);
        assertThat(snapshot.graph().edges()).singleElement().satisfies(edge -> assertThat(edge.evidence()).hasSize(2));
        assertThat(snapshot.completeFullGraph()).isFalse();
    }
}
