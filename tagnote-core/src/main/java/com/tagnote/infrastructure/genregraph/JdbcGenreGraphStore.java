package com.tagnote.infrastructure.genregraph;

import com.tagnote.application.genregraph.GenreGraphStore;
import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.io.StringReader;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Explicit offline adapter; no component scanning or server schema initialization. */
public final class JdbcGenreGraphStore implements GenreGraphStore {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final GenreGraphJson json = new GenreGraphJson();
    private record Clob(String value) { }
    private record Header(UUID run, Instant time, boolean full, boolean interrupted, List<Diagnostic> diagnostics) { }

    public JdbcGenreGraphStore(DataSource dataSource) {
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }
    @Override public void acquire(UUID owner) {
        if (jdbc.update("UPDATE mbg_lock SET owner=? WHERE lock_id=1 AND owner IS NULL", owner.toString()) != 1) {
            throw new IllegalStateException("Collector already owned by " + owner() + "; stop that process before explicit recovery");
        }
    }
    public String owner() { return jdbc.queryForObject("SELECT owner FROM mbg_lock WHERE lock_id=1", String.class); }
    @Override public void release(UUID owner) {
        jdbc.update("UPDATE mbg_lock SET owner=NULL WHERE lock_id=1 AND owner=?", owner.toString());
    }
    /** Operator must stop the previous process first. Token comparison fences its later commits. */
    public void recover(UUID expectedOwner) {
        if (jdbc.update("UPDATE mbg_lock SET owner=NULL WHERE lock_id=1 AND owner=?", expectedOwner.toString()) != 1) {
            throw new IllegalStateException("Ownership changed; recovery rejected");
        }
    }
    private void fenced(UUID owner, Runnable action) {
        transaction.executeWithoutResult(status -> {
            String current = jdbc.queryForObject("SELECT owner FROM mbg_lock WHERE lock_id=1 FOR UPDATE", String.class);
            if (!owner.toString().equals(current)) { throw new IllegalStateException("Collector ownership lost"); }
            action.run();
        });
    }
    @Override public void create(UUID owner, Run run) {
        fenced(owner, () -> {
            batch("INSERT INTO mbg_run(run_id,payload) VALUES (?,?)",
                    Collections.singletonList(new Object[]{run.id().toString(), new Clob(json.write(run))}));
            Clob pending = new Clob(json.write(new Checkpoint(Status.UNCONFIRMED, null, null, List.of())));
            batch("INSERT INTO mbg_page(run_id,mbid,payload) VALUES (?,?,?)", run.targets().stream()
                    .map(id -> new Object[]{run.id().toString(), id.toString(), pending}).toList());
        });
    }
    @Override public Run run(UUID id) {
        return json.read(jdbc.queryForObject("SELECT payload FROM mbg_run WHERE run_id=?", String.class, id.toString()), Run.class);
    }
    @Override public Map<UUID, Checkpoint> checkpoints(UUID run) {
        Map<UUID, Checkpoint> result = new LinkedHashMap<>();
        jdbc.query("SELECT mbid,payload FROM mbg_page WHERE run_id=? ORDER BY mbid", rs -> {
            result.put(UUID.fromString(rs.getString(1)), json.read(rs.getString(2), Checkpoint.class));
        }, run.toString());
        return result;
    }
    @Override public void save(UUID owner, UUID run, UUID page, Checkpoint checkpoint) {
        fenced(owner, () -> {
            String payload = json.write(checkpoint);
            int count = jdbc.update(connection -> {
                PreparedStatement statement = connection.prepareStatement("UPDATE mbg_page SET payload=? WHERE run_id=? AND mbid=?");
                bind(statement, new Object[]{new Clob(payload), run.toString(), page.toString()});
                return statement;
            });
            if (count != 1) { throw new IllegalArgumentException("Page outside collection scope"); }
        });
    }
    @Override public void publish(UUID owner, UUID run, GenreGraphSnapshot snapshot) {
        if (!run.equals(snapshot.listingSnapshotId())) { throw new IllegalArgumentException("Snapshot/listing mismatch"); }
        fenced(owner, () -> {
            String version = snapshot.graphVersion().toString();
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM mbg_graph WHERE graph_id=?", Integer.class, version);
            if (count != null && count > 0) {
                if (!snapshot.equals(snapshot(snapshot.graphVersion()))) { throw new IllegalArgumentException("Immutable version conflict"); }
                return;
            }
            Result graph = snapshot.graph();
            batch("INSERT INTO mbg_graph(graph_id,run_id,collected_at,full_scope,interrupted,diagnostics) VALUES (?,?,?,?,?,?)",
                    Collections.singletonList(new Object[]{version, run.toString(), snapshot.collectedAt().toString(),
                            graph.fullScope() ? 1 : 0, graph.interrupted() ? 1 : 0, new Clob(json.write(graph.diagnostics()))}));
            Map<UUID, PageState> states = new HashMap<>();
            graph.pages().forEach(page -> states.put(page.mbid(), page));
            batch("INSERT INTO mbg_node(graph_id,mbid,name,page_state) VALUES (?,?,?,?)", graph.nodes().stream()
                    .map(node -> new Object[]{version, node.mbid().toString(), node.name(), new Clob(json.write(states.get(node.mbid())))})
                    .toList());
            batch("INSERT INTO mbg_edge(graph_id,source_id,target_id,relation_type) VALUES (?,?,?,?)", graph.edges().stream()
                    .map(edge -> new Object[]{version, edge.edge().source().toString(), edge.edge().target().toString(), edge.edge().type().name()})
                    .toList());
            List<Object[]> evidenceRows = new ArrayList<>();
            graph.edges().forEach(edge -> edge.evidence().forEach(evidence -> evidenceRows.add(new Object[]{version,
                    edge.edge().source().toString(), edge.edge().target().toString(), edge.edge().type().name(),
                    evidence.pageMbid().toString(), evidence.pageUrl(), evidence.rawLabel(), evidence.collectedAt().toString()})));
            batch("INSERT INTO mbg_evidence(graph_id,source_id,target_id,relation_type,page_id,page_url,raw_label,collected_at) VALUES (?,?,?,?,?,?,?,?)", evidenceRows);
            // Round trip checks all graph content before making this immutable version visible.
            if (!snapshot.equals(snapshot(snapshot.graphVersion()))) { throw new IllegalStateException("Stored graph differs from input"); }
        });
    }
    @Override public GenreGraphSnapshot snapshot(UUID versionId) {
        // Published rows are immutable and inserted in one transaction: queries cannot mix versions.
        String version = versionId.toString();
        Header header = jdbc.queryForObject("SELECT run_id,collected_at,full_scope,interrupted,diagnostics FROM mbg_graph WHERE graph_id=?",
                (rs, row) -> new Header(UUID.fromString(rs.getString(1)), Instant.parse(rs.getString(2)), rs.getInt(3) == 1,
                        rs.getInt(4) == 1, Arrays.asList(json.read(rs.getString(5), Diagnostic[].class))), version);
        if (header == null) { throw new IllegalArgumentException("Unknown graph version"); }
        List<PageState> pages = new ArrayList<>();
        List<Node> nodes = jdbc.query("SELECT mbid,name,page_state FROM mbg_node WHERE graph_id=?", (rs, row) -> {
            pages.add(json.read(rs.getString(3), PageState.class));
            return new Node(UUID.fromString(rs.getString(1)), rs.getString(2));
        }, version);
        Map<Edge, List<Evidence>> edges = new LinkedHashMap<>();
        jdbc.query("SELECT source_id,target_id,relation_type FROM mbg_edge WHERE graph_id=?", rs -> {
            edges.put(new Edge(UUID.fromString(rs.getString(1)), UUID.fromString(rs.getString(2)), Type.valueOf(rs.getString(3))), new ArrayList<>());
        }, version);
        jdbc.query("SELECT source_id,target_id,relation_type,page_id,page_url,raw_label,collected_at FROM mbg_evidence WHERE graph_id=?", rs -> {
            Edge edge = new Edge(UUID.fromString(rs.getString(1)), UUID.fromString(rs.getString(2)), Type.valueOf(rs.getString(3)));
            List<Evidence> evidence = edges.get(edge);
            if (evidence == null) { throw new IllegalStateException("Dangling evidence"); }
            evidence.add(new Evidence(UUID.fromString(rs.getString(4)), rs.getString(5), rs.getString(6), Instant.parse(rs.getString(7))));
        }, version);
        return new GenreGraphSnapshot(versionId, header.run(), header.time(), new Result(nodes,
                edges.entrySet().stream().map(entry -> new GraphEdge(entry.getKey(), entry.getValue())).toList(),
                pages, header.diagnostics(), header.full(), header.interrupted()));
    }
    private void batch(String sql, List<Object[]> rows) {
        if (!rows.isEmpty()) { jdbc.batchUpdate(sql, rows, 50, JdbcGenreGraphStore::bind); }
    }
    private static void bind(PreparedStatement statement, Object[] values) throws SQLException {
        for (int index = 0; index < values.length; index++) {
            Object value = values[index];
            if (value instanceof Clob clob) {
                statement.setCharacterStream(index + 1, new StringReader(clob.value()), clob.value().length());
            } else { statement.setObject(index + 1, value); }
        }
    }
}
