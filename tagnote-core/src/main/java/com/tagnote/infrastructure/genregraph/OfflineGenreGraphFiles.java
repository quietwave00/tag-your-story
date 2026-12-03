package com.tagnote.infrastructure.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import static java.nio.file.StandardOpenOption.*;

/** Publishes a versioned JSON and Oracle INSERT script without any database connection. */
public final class OfflineGenreGraphFiles {
    public record Output(Path json, Path sql, boolean complete) { }
    private final GenreGraphJson codec = new GenreGraphJson();

    public Output write(GenreGraphSnapshot snapshot, Path directory) throws IOException {
        Files.createDirectories(directory);
        String stem = "musicbrainz-genre-graph-" + snapshot.graphVersion();
        Path json = directory.resolve(stem + ".json");
        Path sql = snapshot.completeFullGraph() ? directory.resolve(stem + ".sql") : null;
        Path temporaryJson = Files.createTempFile(directory, ".genre-json-", ".tmp");
        Path temporarySql = sql == null ? null : Files.createTempFile(directory, ".genre-sql-", ".tmp");
        try {
            writeBytes(temporaryJson, codec.write(GenreGraphDocument.from(snapshot)) + "\n");
            if (!snapshot.equals(GenreGraphExporter.load(temporaryJson))) {
                throw new IOException("Offline JSON round trip mismatch");
            }
            if (sql != null) {
                writeBytes(temporarySql, insertSql(snapshot));
                // Versioned names avoid replacing any earlier completed export.
                Files.move(temporarySql, sql, StandardCopyOption.ATOMIC_MOVE);
            }
            Files.move(temporaryJson, json, StandardCopyOption.ATOMIC_MOVE);
            return new Output(json, sql, sql != null);
        } finally {
            Files.deleteIfExists(temporaryJson);
            if (temporarySql != null) { Files.deleteIfExists(temporarySql); }
        }
    }

    private static void writeBytes(Path path, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(path, WRITE, TRUNCATE_EXISTING)) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) { channel.write(buffer); }
            channel.force(true);
        }
    }

    /** Target schema: db/genre_graph_schema.sql. A frozen import has no resumable page checkpoints. */
    public String insertSql(GenreGraphSnapshot snapshot) {
        if (!snapshot.completeFullGraph()) { throw new IllegalArgumentException("Incomplete graph cannot produce full INSERT script"); }
        String graphId = snapshot.graphVersion().toString();
        String runId = snapshot.listingSnapshotId().toString();
        Result graph = snapshot.graph();
        StringBuilder sql = new StringBuilder("-- MusicBrainz genre graph " + graphId + "\n"
                + "-- Apply db/genre_graph_schema.sql first. This is a frozen graph import, not a resumable crawl.\n"
                + "SET DEFINE OFF;\nWHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK;\n");
        sql.append("INSERT INTO mbg_run(run_id,payload) VALUES (").append(literal(runId)).append(", '{}');\n");
        sql.append("INSERT INTO mbg_graph(graph_id,run_id,collected_at,full_scope,interrupted,diagnostics) VALUES (")
                .append(literal(graphId)).append(',').append(literal(runId)).append(',')
                .append(literal(snapshot.collectedAt().toString())).append(",1,0,")
                .append(clob(codec.write(graph.diagnostics()))).append(");\n");
        Map<UUID, PageState> pages = graph.pages().stream().collect(Collectors.toMap(PageState::mbid, page -> page));
        for (Node node : graph.nodes()) {
            PageState page = pages.get(node.mbid());
            sql.append("INSERT INTO mbg_node(graph_id,mbid,name,page_state) VALUES (")
                    .append(literal(graphId)).append(',').append(literal(node.mbid().toString())).append(',')
                    .append(literal(node.name())).append(',').append(clob(codec.write(page))).append(");\n");
        }
        for (GraphEdge relation : graph.edges()) {
            Edge edge = relation.edge();
            sql.append("INSERT INTO mbg_edge(graph_id,source_id,target_id,relation_type) VALUES (")
                    .append(literal(graphId)).append(',').append(literal(edge.source().toString())).append(',')
                    .append(literal(edge.target().toString())).append(',').append(literal(edge.type().name())).append(");\n");
        }
        for (GraphEdge relation : graph.edges()) {
            Edge edge = relation.edge();
            for (Evidence evidence : relation.evidence()) {
                sql.append("INSERT INTO mbg_evidence(graph_id,source_id,target_id,relation_type,page_id,page_url,raw_label,collected_at) VALUES (")
                        .append(literal(graphId)).append(',').append(literal(edge.source().toString())).append(',')
                        .append(literal(edge.target().toString())).append(',').append(literal(edge.type().name())).append(',')
                        .append(literal(evidence.pageMbid().toString())).append(',').append(literal(evidence.pageUrl())).append(',')
                        .append(literal(evidence.rawLabel())).append(',').append(literal(evidence.collectedAt().toString()))
                        .append(");\n");
            }
        }
        sql.append("COMMIT;\n");
        return sql.toString();
    }
    private static String literal(String value) { return "'" + value.replace("'", "''") + "'"; }
    private static String clob(String value) {
        if (value.isEmpty()) { return "TO_CLOB('')"; }
        StringBuilder result = new StringBuilder();
        StringBuilder chunk = new StringBuilder();
        int bytes = 0;
        for (int offset = 0; offset < value.length();) {
            int point = value.codePointAt(offset);
            String character = new String(Character.toChars(point));
            int size = character.getBytes(StandardCharsets.UTF_8).length + (point == '\'' ? 1 : 0);
            if (bytes + size > 900 && !chunk.isEmpty()) {
                if (!result.isEmpty()) { result.append(" || "); }
                result.append("TO_CLOB(").append(literal(chunk.toString())).append(')');
                chunk.setLength(0); bytes = 0;
            }
            chunk.append(character); bytes += size; offset += Character.charCount(point);
        }
        if (!chunk.isEmpty()) {
            if (!result.isEmpty()) { result.append(" || "); }
            result.append("TO_CLOB(").append(literal(chunk.toString())).append(')');
        }
        return result.toString();
    }
}
