package com.tagnote.infrastructure.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.*;

class OfflineGenreGraphFilesTest {
    @TempDir Path directory;
    private final Instant at = Instant.parse("2026-11-13T00:00:00Z");
    private final Node first = new Node(new UUID(0, 1), "rock'n'roll");
    private final Node second = new Node(new UUID(0, 2), "deep house");
    private final UUID version = new UUID(0, 3);
    private final UUID listing = new UUID(0, 4);

    private GenreGraphSnapshot snapshot(boolean full) {
        Edge edge = new Edge(first.mbid(), second.mbid(), Type.SUBGENRE);
        List<GraphEdge> edges = List.of(new GraphEdge(edge, List.of(
                new Evidence(first.mbid(), first.url(), "subgenres", at),
                new Evidence(second.mbid(), second.url(), "subgenre of", at))));
        List<PageState> pages = List.of(new PageState(first.mbid(), Status.SUCCESS, at, List.of()),
                new PageState(second.mbid(), full ? Status.SUCCESS : Status.UNCONFIRMED,
                        full ? at : null, List.of()));
        return new GenreGraphSnapshot(version, listing, at, new Result(List.of(first, second), edges,
                pages, List.of(), full, false));
    }

    @Test void 전체그래프는_동일버전_JSON과_노드관계근거의_INSERT파일을_생성한다() throws Exception {
        GenreGraphSnapshot snapshot = snapshot(true);
        OfflineGenreGraphFiles exporter = new OfflineGenreGraphFiles();
        OfflineGenreGraphFiles.Output output = exporter.write(snapshot, directory);
        assertThat(output.complete()).isTrue();
        assertThat(GenreGraphExporter.load(output.json())).isEqualTo(snapshot);
        String sql = Files.readString(output.sql());
        assertThat(sql).contains("WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK", "COMMIT;");
        assertThat(sql.split("INSERT INTO mbg_node", -1)).hasSize(3);
        assertThat(sql.split("INSERT INTO mbg_edge", -1)).hasSize(2);
        assertThat(sql.split("INSERT INTO mbg_evidence", -1)).hasSize(3);
        assertThat(sql).contains("rock''n''roll");
        assertThat(exporter.insertSql(snapshot)).isEqualTo(sql);
    }

    @Test void 미완료그래프는_부분_JSON만_생성하고_전체_INSERT를_거절한다() throws Exception {
        GenreGraphSnapshot snapshot = snapshot(false);
        OfflineGenreGraphFiles exporter = new OfflineGenreGraphFiles();
        OfflineGenreGraphFiles.Output output = exporter.write(snapshot, directory);
        assertThat(output.complete()).isFalse();
        assertThat(output.sql()).isNull();
        assertThat(GenreGraphExporter.load(output.json())).isEqualTo(snapshot);
        assertThatIllegalArgumentException().isThrownBy(() -> exporter.insertSql(snapshot));
    }
}
