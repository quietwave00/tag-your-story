package com.tagnote.infrastructure.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Reads four tab-separated tables from the official MusicBrainz PostgreSQL dump. */
public final class MusicBrainzDumpGenreReader {
    private static final UUID SUBGENRE = UUID.fromString("9d61bc67-fa39-4719-8025-ea056a5bd7e6");
    private static final UUID INFLUENCED_BY = UUID.fromString("59117855-52db-4371-8dd3-87a16f285499");
    private static final UUID FUSION_OF = UUID.fromString("723732ec-762c-4cb3-a2d0-e7e797c51915");
    private record Row(int link, int entity0, int entity1) { }
    private record LinkType(Type type, boolean reverse, String label) { }

    public GenreGraphSnapshot read(Path directory, Instant capturedAt) throws IOException {
        if (capturedAt == null) { throw new IllegalArgumentException("Capture time required"); }
        Map<Integer, Node> genres = new HashMap<>();
        each(directory.resolve("genre"), 3, fields -> {
            int id = integer(fields[0]);
            Node node = new Node(UUID.fromString(fields[1]), unescape(fields[2]));
            if (genres.putIfAbsent(id, node) != null) { throw new IOException("Duplicate genre row " + id); }
        });
        if (genres.isEmpty()) { throw new IOException("Genre dump is empty"); }
        List<Row> rows = new ArrayList<>();
        Set<Integer> requiredLinks = new HashSet<>();
        each(directory.resolve("l_genre_genre"), 4, fields -> {
            Row row = new Row(integer(fields[1]), integer(fields[2]), integer(fields[3]));
            rows.add(row); requiredLinks.add(row.link());
        });
        Map<Integer, Integer> links = new HashMap<>();
        each(directory.resolve("link"), 2, fields -> {
            int id = integer(fields[0]);
            if (requiredLinks.contains(id) && links.putIfAbsent(id, integer(fields[1])) != null) {
                throw new IOException("Duplicate link row " + id);
            }
        });
        if (!links.keySet().equals(requiredLinks)) { throw new IOException("Missing genre relationship link rows"); }
        Set<Integer> requiredTypes = new HashSet<>(links.values());
        Map<Integer, LinkType> types = new HashMap<>();
        each(directory.resolve("link_type"), 10, fields -> {
            int id = integer(fields[0]);
            if (!requiredTypes.contains(id)) { return; }
            if (!fields[4].equals("genre") || !fields[5].equals("genre")) {
                throw new IOException("Unexpected entity type for genre link " + id);
            }
            UUID gid = UUID.fromString(fields[3]);
            Type type;
            boolean reverse;
            if (gid.equals(SUBGENRE)) { type = Type.SUBGENRE; reverse = false; }
            else if (gid.equals(INFLUENCED_BY)) { type = Type.INFLUENCES; reverse = true; }
            else if (gid.equals(FUSION_OF)) { type = Type.FUSION; reverse = true; }
            else { throw new IOException("Unsupported genre-genre relationship type " + gid); }
            String label = unescape(fields[8]);
            if (types.putIfAbsent(id, new LinkType(type, reverse, label)) != null) {
                throw new IOException("Duplicate link type " + id);
            }
        });
        if (!types.keySet().equals(requiredTypes)) { throw new IOException("Missing genre relationship type rows"); }
        Map<Edge, Set<Evidence>> edges = new LinkedHashMap<>();
        for (Row row : rows) {
            Node first = genres.get(row.entity0());
            Node second = genres.get(row.entity1());
            if (first == null || second == null) { throw new IOException("Genre relationship references a missing genre"); }
            LinkType type = types.get(links.get(row.link()));
            Edge edge = type.reverse() ? new Edge(second.mbid(), first.mbid(), type.type())
                    : new Edge(first.mbid(), second.mbid(), type.type());
            // This is dump-derived evidence, not an assertion that the HTML page was fetched.
            Evidence evidence = new Evidence(first.mbid(), first.url(), type.label(), capturedAt);
            edges.computeIfAbsent(edge, ignored -> new LinkedHashSet<>()).add(evidence);
        }
        List<Node> nodes = genres.values().stream().sorted(Comparator.comparing(Node::id)).toList();
        List<PageState> states = nodes.stream().map(node -> new PageState(node.mbid(), Status.SUCCESS, capturedAt, List.<Diagnostic>of())).toList();
        Result result = new Result(nodes, edges.entrySet().stream()
                .map(entry -> new GraphEdge(entry.getKey(), List.copyOf(entry.getValue()))).toList(), states,
                List.of(), true, false);
        return new GenreGraphSnapshot(UUID.randomUUID(), UUID.randomUUID(), capturedAt, result);
    }

    @FunctionalInterface private interface RowConsumer { void accept(String[] fields) throws IOException; }
    private static void each(Path path, int minimumFields, RowConsumer consumer) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line; long lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String[] fields = line.split("\\t", -1);
                if (fields.length < minimumFields) { throw new IOException(path + ":" + lineNumber + " has too few columns"); }
                try { consumer.accept(fields); }
                catch (IllegalArgumentException exception) { throw new IOException(path + ":" + lineNumber + " has invalid data", exception); }
            }
        }
    }
    private static int integer(String value) { return Integer.parseInt(value); }
    private static String unescape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character != '\\' || i + 1 == value.length()) { out.append(character); continue; }
            char escaped = value.charAt(++i);
            switch (escaped) {
                case 't' -> out.append('\t');
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'v' -> out.append('\013');
                case '\\' -> out.append('\\');
                default -> throw new IllegalArgumentException("Unsupported PostgreSQL COPY escape: " + escaped);
            }
        }
        return out.toString();
    }
}
