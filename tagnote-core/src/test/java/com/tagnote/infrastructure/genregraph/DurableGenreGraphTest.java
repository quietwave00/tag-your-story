package com.tagnote.infrastructure.genregraph;

import com.tagnote.application.genregraph.*;
import com.tagnote.application.genregraph.GenreGraphStore.*;
import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphReport;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.assertj.core.api.Assertions.*;

class DurableGenreGraphTest {
    @TempDir Path directory;
    private JdbcGenreGraphStore store;
    private JdbcTemplate jdbc;
    private final Node parent = new Node(UUID.fromString("00000000-0000-0000-0000-000000000001"), "house");
    private final Node child = new Node(UUID.fromString("00000000-0000-0000-0000-000000000002"), "deep house");
    private final Instant time = Instant.parse("2026-11-12T00:00:00Z");
    private boolean failChild;
    private boolean interruptChild;
    private boolean partialParent;
    private boolean omitParentRelation;
    private int parentCalls;
    private int childCalls;
    private DurableGenreGraphService service;

    @BeforeEach void 준비() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("db/genre_graph_schema.sql")).execute(dataSource);
        store = new JdbcGenreGraphStore(dataSource); jdbc = new JdbcTemplate(dataSource);
        service = new DurableGenreGraphService(new GenreGraphSource() {
            public void prepare() { assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse(); }
            public Listing list() {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                return new Listing(List.of(parent, child), List.of());
            }
            public Page detail(UUID id) throws IOException, InterruptedException {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                if (id.equals(child.mbid())) {
                    childCalls++;
                    if (interruptChild) { throw new InterruptedException("fixture interruption"); }
                    if (failChild) { throw new IOException("fixture failure"); }
                } else { parentCalls++; }
                Node current = id.equals(parent.mbid()) ? parent : child;
                Node other = id.equals(parent.mbid()) ? child : parent;
                Evidence evidence = new Evidence(id, current.url(), id.equals(parent.mbid()) ? "subgenres" : "subgenre of", time);
                return new Page(current, List.of(other), id.equals(parent.mbid()) && omitParentRelation ? List.of()
                        : List.of(new Relation(new Edge(parent.mbid(), child.mbid(), Type.SUBGENRE), evidence)),
                        id.equals(parent.mbid()) && partialParent ? List.of(new Diagnostic("UNKNOWN_RELATION", "fixture")) : List.of(), time);
            }
        }, store, Clock.fixed(time, ZoneOffset.UTC));
    }

    @Test void 실패후_재개는_성공페이지를_재수집하지_않고_새버전을_발행한다() throws Exception {
        UUID run = service.start(true, 10); failChild = true;
        GenreGraphSnapshot partial = service.resume(run);
        assertThat(partial.completeFullGraph()).isFalse();
        assertThat(partial.graph().edges()).hasSize(1);
        failChild = false;
        GenreGraphSnapshot complete = service.resume(run);
        assertThat(complete.completeFullGraph()).isTrue();
        assertThat(parentCalls).isEqualTo(1); assertThat(childCalls).isEqualTo(2);
        assertThat(store.snapshot(partial.graphVersion())).isEqualTo(partial);
        assertThat(store.snapshot(complete.graphVersion())).isEqualTo(complete);
        assertThat(complete.graph().edges().get(0).evidence()).hasSize(2);
        assertThat(store.checkpoints(run).get(child.mbid()).lastSuccess()).isEqualTo(time);
    }

    @Test void 부분페이지_재시도에서_사라진_관계는_근거와_진단으로_남긴다() throws Exception {
        UUID run = service.start(true, 10); partialParent = true;
        GenreGraphSnapshot partial = service.resume(run);
        assertThat(partial.completeFullGraph()).isFalse();
        partialParent = false; omitParentRelation = true;
        GenreGraphSnapshot complete = service.resume(run);
        assertThat(complete.completeFullGraph()).isTrue();
        assertThat(complete.graph().edges()).singleElement().satisfies(edge -> assertThat(edge.evidence()).hasSize(2));
        assertThat(complete.graph().diagnostics()).extracting(Diagnostic::code).contains("RELATION_ABSENT_ON_RETRY");
        assertThat(childCalls).isEqualTo(1);
    }

    @Test void 저장오류는_버전전체를_rollback하고_기존버전을_보존한다() throws Exception {
        UUID run = service.start(true, 10); GenreGraphSnapshot original = service.resume(run);
        Result graph = original.graph();
        GenreGraphSnapshot invalid = new GenreGraphSnapshot(UUID.randomUUID(), run, time, new Result(
                List.of(new Node(parent.mbid(), "x".repeat(1001)), child), graph.edges(), graph.pages(),
                graph.diagnostics(), graph.fullScope(), graph.interrupted()));
        UUID owner = UUID.randomUUID(); store.acquire(owner);
        try { assertThatThrownBy(() -> store.publish(owner, run, invalid)).isInstanceOf(org.springframework.dao.DataAccessException.class); }
        finally { store.release(owner); }
        assertThat(store.snapshot(original.graphVersion())).isEqualTo(original);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mbg_graph", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mbg_node", Integer.class)).isEqualTo(2);
    }

    @Test void 같은_버전의_재저장은_멱등이고_FK와_유일제약이_작동한다() throws Exception {
        UUID run = service.start(true, 10); GenreGraphSnapshot snapshot = service.resume(run);
        UUID owner = UUID.randomUUID(); store.acquire(owner);
        try { store.publish(owner, run, snapshot); store.publish(owner, run, snapshot); }
        finally { store.release(owner); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mbg_node", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mbg_edge", Integer.class)).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO mbg_edge VALUES (?,?,?,?)", snapshot.graphVersion().toString(),
                parent.mbid().toString(), child.mbid().toString(), "SUBGENRE")).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO mbg_edge VALUES (?,?,?,?)", snapshot.graphVersion().toString(),
                parent.mbid().toString(), UUID.randomUUID().toString(), "SUBGENRE")).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test void 소유권은_동시실행을_차단하고_복구후_이전소유자의_commit을_거절한다() throws Exception {
        UUID run = service.start(true, 10); UUID owner = UUID.randomUUID(); store.acquire(owner);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> rejected = executor.submit(() -> {
                try { store.acquire(UUID.randomUUID()); return false; }
                catch (IllegalStateException expected) { return true; }
            });
            assertThat(rejected.get(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> store.recover(UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
            store.recover(owner);
            UUID next = UUID.randomUUID(); store.acquire(next);
            assertThatThrownBy(() -> store.save(owner, run, parent.mbid(), new Checkpoint(Status.FAILED, null, null, List.of())))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(store.checkpoints(run).values()).extracting(Checkpoint::status).containsOnly(Status.UNCONFIRMED);
            store.release(owner); assertThat(store.owner()).isEqualTo(next.toString()); store.release(next);
        } finally { executor.shutdownNow(); store.release(owner); }
    }

    @Test void 중단된_페이지와_성공_근거를_저장하고_재개한다() throws Exception {
        UUID run = service.start(true, 10); interruptChild = true;
        try {
            GenreGraphSnapshot partial = service.resume(run);
            assertThat(partial.graph().interrupted()).isTrue();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally { Thread.interrupted(); }
        assertThat(store.checkpoints(run).get(child.mbid()).status()).isEqualTo(Status.INTERRUPTED);
        interruptChild = false;
        assertThat(service.resume(run).completeFullGraph()).isTrue();
        assertThat(parentCalls).isEqualTo(1);
    }

    @Test void JSON은_DB없이_복원되고_재출력해도_바이트가_같다() throws Exception {
        UUID run = service.start(true, 10); GenreGraphSnapshot snapshot = service.resume(run);
        GenreGraphExporter exporter = new GenreGraphExporter(store);
        Path file = exporter.export(snapshot.graphVersion(), directory);
        byte[] first = Files.readAllBytes(file);
        assertThat(GenreGraphExporter.load(file)).isEqualTo(snapshot);
        exporter.export(snapshot.graphVersion(), directory);
        assertThat(Files.readAllBytes(file)).isEqualTo(first);
        assertThat(GenreGraphReport.of(snapshot).reciprocalMissing()).isEmpty();
    }

    @Test void 부분파일과_원자교체실패는_기존_전체파일을_보존한다() throws Exception {
        UUID run = service.start(true, 10); GenreGraphSnapshot complete = service.resume(run);
        GenreGraphExporter exporter = new GenreGraphExporter(store);
        Path full = exporter.export(complete.graphVersion(), directory); byte[] original = Files.readAllBytes(full);
        UUID sampleRun = service.start(false, 1); GenreGraphSnapshot sample = service.resume(sampleRun);
        Path partial = exporter.export(sample.graphVersion(), directory);
        assertThat(partial.getFileName().toString()).contains("partial-");
        assertThat(Files.readAllBytes(full)).isEqualTo(original);
        GenreGraphExporter broken = new GenreGraphExporter(store, (source, target) -> { throw new IOException("fixture move failure"); });
        assertThatThrownBy(() -> broken.export(complete.graphVersion(), directory)).isInstanceOf(IOException.class);
        assertThat(Files.readAllBytes(full)).isEqualTo(original);
        try (java.util.stream.Stream<Path> files = Files.list(directory)) {
            assertThat(files.noneMatch(path -> path.toString().endsWith(".tmp"))).isTrue();
        }
    }
}
