package com.tagnote.infrastructure.genregraph;

import com.tagnote.application.genregraph.GenreGraphStore;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import static java.nio.file.StandardOpenOption.*;

public final class GenreGraphExporter {
    @FunctionalInterface interface AtomicMove { void move(Path source, Path target) throws IOException; }
    private final GenreGraphStore store;
    private final AtomicMove move;
    private final GenreGraphJson json = new GenreGraphJson();
    public GenreGraphExporter(GenreGraphStore store) {
        this(store, (source, target) -> Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING));
    }
    GenreGraphExporter(GenreGraphStore store, AtomicMove move) { this.store = store; this.move = move; }

    public Path export(UUID version, Path directory) throws IOException {
        GenreGraphSnapshot snapshot = store.snapshot(version);
        Files.createDirectories(directory);
        String filename = snapshot.completeFullGraph() ? "musicbrainz-genre-graph.json"
                : "musicbrainz-genre-graph.partial-" + version + ".json";
        Path target = directory.resolve(filename);
        try (FileChannel lockChannel = FileChannel.open(directory.resolve(".genre-graph-export.lock"), CREATE, WRITE);
             FileLock lock = lockChannel.tryLock()) {
            if (lock == null) { throw new IOException("Another graph export owns this directory"); }
            Path temporary = Files.createTempFile(directory, ".genre-graph-", ".tmp");
            try {
                byte[] bytes = (json.write(GenreGraphDocument.from(snapshot)) + "\n").getBytes(StandardCharsets.UTF_8);
                try (FileChannel channel = FileChannel.open(temporary, WRITE, TRUNCATE_EXISTING)) {
                    ByteBuffer buffer = ByteBuffer.wrap(bytes);
                    while (buffer.hasRemaining()) { channel.write(buffer); }
                    channel.force(true);
                }
                GenreGraphSnapshot restored = load(temporary);
                if (!snapshot.equals(restored) || !store.snapshot(version).equals(restored)) {
                    throw new IOException("DB/JSON graph mismatch for " + version);
                }
                move.move(temporary, target);
                return target;
            } catch (IOException | RuntimeException exception) {
                throw new IOException("Export failed for DB graphVersion=" + version
                        + "; existing publication preserved, export this version again", exception);
            } finally { Files.deleteIfExists(temporary); }
        }
    }
    public static GenreGraphSnapshot load(Path path) throws IOException {
        try { return new GenreGraphJson().read(Files.readString(path, StandardCharsets.UTF_8), GenreGraphDocument.class).toSnapshot(); }
        catch (RuntimeException exception) { throw new IOException("Invalid offline graph file", exception); }
    }
}
