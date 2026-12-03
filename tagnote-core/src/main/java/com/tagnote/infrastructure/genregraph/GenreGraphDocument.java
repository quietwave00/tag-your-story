package com.tagnote.infrastructure.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphReport;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.time.Instant;
import java.util.*;

/** Public offline data contract; names and identities are independent of database row positions. */
public record GenreGraphDocument(int schemaVersion, UUID graphVersion, UUID listingSnapshotId, Instant collectedAt,
                                 String scope, String completeness, boolean interrupted, List<JsonNode> nodes,
                                 List<JsonEdge> edges, List<Diagnostic> diagnostics, GenreGraphReport validation) {
    public record JsonNode(String id, String name, String source, UUID externalId, String url,
                           Status status, Instant collectedAt, List<Diagnostic> diagnostics) { }
    public record JsonEvidence(String pageId, String pageUrl, String rawLabel, Instant collectedAt) { }
    public record JsonEdge(String source, String target, Type type, List<JsonEvidence> evidence) { }
    private static String id(UUID mbid) { return "musicbrainz:genre:" + mbid; }
    static GenreGraphDocument from(GenreGraphSnapshot snapshot) {
        Map<UUID, PageState> states = new HashMap<>();
        snapshot.graph().pages().forEach(page -> states.put(page.mbid(), page));
        return new GenreGraphDocument(1, snapshot.graphVersion(), snapshot.listingSnapshotId(), snapshot.collectedAt(),
                snapshot.graph().fullScope() ? "FULL" : "SAMPLE", snapshot.completeFullGraph() ? "COMPLETE" : "PARTIAL",
                snapshot.graph().interrupted(), snapshot.graph().nodes().stream().map(node -> {
                    PageState page = states.get(node.mbid());
                    return new JsonNode(node.id(), node.name(), "MUSICBRAINZ", node.mbid(), node.url(), page.status(),
                            page.collectedAt(), page.diagnostics());
                }).toList(), snapshot.graph().edges().stream().map(edge -> new JsonEdge(id(edge.edge().source()),
                        id(edge.edge().target()), edge.edge().type(), edge.evidence().stream()
                        .map(evidence -> new JsonEvidence(id(evidence.pageMbid()), evidence.pageUrl(), evidence.rawLabel(), evidence.collectedAt())).toList()))
                        .toList(), snapshot.graph().diagnostics(), GenreGraphReport.of(snapshot));
    }
    /** Offline load validates identities and references and recovers the same graph without DB or HTTP. */
    public GenreGraphSnapshot toSnapshot() {
        if (schemaVersion != 1 || !(scope.equals("FULL") || scope.equals("SAMPLE"))) {
            throw new IllegalArgumentException("Unsupported graph schema/scope");
        }
        List<Node> restoredNodes = nodes.stream().map(node -> {
            Node restored = new Node(node.externalId(), node.name());
            if (!node.id().equals(restored.id()) || !node.url().equals(restored.url()) || !node.source().equals("MUSICBRAINZ")) {
                throw new IllegalArgumentException("Invalid external node identity");
            }
            return restored;
        }).toList();
        List<GraphEdge> restoredEdges = edges.stream().map(edge -> new GraphEdge(
                new Edge(mbid(edge.source()), mbid(edge.target()), edge.type()), edge.evidence().stream()
                .map(evidence -> new Evidence(mbid(evidence.pageId()), evidence.pageUrl(), evidence.rawLabel(), evidence.collectedAt())).toList())).toList();
        GenreGraphSnapshot snapshot = new GenreGraphSnapshot(graphVersion, listingSnapshotId, collectedAt,
                new Result(restoredNodes, restoredEdges, nodes.stream().map(node -> new PageState(node.externalId(), node.status(),
                        node.collectedAt(), node.diagnostics())).toList(), diagnostics, scope.equals("FULL"), interrupted));
        if (!(snapshot.completeFullGraph() ? "COMPLETE" : "PARTIAL").equals(completeness)
                || !GenreGraphReport.of(snapshot).equals(validation)) { throw new IllegalArgumentException("Graph completeness/report mismatch"); }
        return snapshot;
    }
    private static UUID mbid(String id) {
        String prefix = "musicbrainz:genre:";
        if (!id.startsWith(prefix)) { throw new IllegalArgumentException("Unknown node namespace"); }
        UUID parsed = UUID.fromString(id.substring(prefix.length()));
        if (!id.equals(id(parsed))) { throw new IllegalArgumentException("Noncanonical node identity"); }
        return parsed;
    }
}
