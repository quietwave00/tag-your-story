package com.tagnote.infrastructure.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.nio.file.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.*;

class MusicBrainzDumpGenreReaderTest {
    @TempDir Path directory;
    private final UUID house = new UUID(0, 1);
    private final UUID deep = new UUID(0, 2);
    private final UUID disco = new UUID(0, 3);

    @Test void 공식덤프형식에서_장르와_관계방향을_복원하고_파일을_만든다() throws Exception {
        Files.writeString(directory.resolve("genre"), "1\t" + house + "\thouse's music\t\\N\n"
                + "2\t" + deep + "\tdeep house\t\\N\n3\t" + disco + "\tdisco\t\\N\n");
        Files.writeString(directory.resolve("l_genre_genre"), "100\t10\t1\t2\n101\t11\t1\t3\n102\t12\t2\t3\n");
        Files.writeString(directory.resolve("link"), "10\t20\n11\t21\n12\t22\n");
        Files.writeString(directory.resolve("link_type"), "20\t\\N\t0\t9d61bc67-fa39-4719-8025-ea056a5bd7e6\tgenre\tgenre\tsubgenre\t\\N\tsubgenres\tsubgenre of\n"
                + "21\t\\N\t0\t59117855-52db-4371-8dd3-87a16f285499\tgenre\tgenre\tinfluenced by\t\\N\tinfluenced by\tinfluenced genres\n"
                + "22\t\\N\t0\t723732ec-762c-4cb3-a2d0-e7e797c51915\tgenre\tgenre\tfusion of\t\\N\tfusion of\thas fusion genres\n");
        GenreGraphSnapshot snapshot = new MusicBrainzDumpGenreReader().read(directory, Instant.EPOCH);
        assertThat(snapshot.completeFullGraph()).isTrue();
        assertThat(snapshot.graph().nodes()).extracting(Node::name).contains("house's music");
        assertThat(snapshot.graph().edges()).extracting(GraphEdge::edge).contains(
                new Edge(house, deep, Type.SUBGENRE), new Edge(disco, house, Type.INFLUENCES),
                new Edge(disco, deep, Type.FUSION));
        OfflineGenreGraphFiles.Output output = new OfflineGenreGraphFiles().write(snapshot, directory.resolve("out"));
        assertThat(GenreGraphExporter.load(output.json())).isEqualTo(snapshot);
        assertThat(Files.readString(output.sql())).contains("house''s music");
    }

    @Test void 알수없는_관계유형은_임의분류하지_않는다() throws Exception {
        Files.writeString(directory.resolve("genre"), "1\t" + house + "\thouse\n2\t" + deep + "\tdeep house\n");
        Files.writeString(directory.resolve("l_genre_genre"), "100\t10\t1\t2\n");
        Files.writeString(directory.resolve("link"), "10\t20\n");
        Files.writeString(directory.resolve("link_type"), "20\t\\N\t0\t00000000-0000-0000-0000-000000000099\tgenre\tgenre\tother\t\\N\tother\tother\n");
        assertThatThrownBy(() -> new MusicBrainzDumpGenreReader().read(directory, Instant.EPOCH))
                .isInstanceOf(java.io.IOException.class).hasMessageContaining("Unsupported genre-genre relationship type");
    }
}
