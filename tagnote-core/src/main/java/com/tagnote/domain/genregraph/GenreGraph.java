package com.tagnote.domain.genregraph;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Raw external graph; it does not grant internal taxonomy approval. */
public final class GenreGraph {
    private GenreGraph() { }

    public enum Type { SUBGENRE, INFLUENCES, FUSION }
    public enum Status { SUCCESS, PARTIAL, FAILED, UNCONFIRMED, INTERRUPTED }
    public record Node(UUID mbid, String name) {
        public Node {
            if (mbid == null || name == null || name.isBlank()) {
                throw new IllegalArgumentException("Genre identity and name are required");
            }
        }
        public String id() { return "musicbrainz:genre:" + mbid; }
        public String url() { return "https://musicbrainz.org/genre/" + mbid; }
    }
    public record Evidence(UUID pageMbid, String pageUrl, String rawLabel, Instant collectedAt) { }
    public record Edge(UUID source, UUID target, Type type) { }
    public record Relation(Edge edge, Evidence evidence) { }
    public record Diagnostic(String code, String context) { }
    public record Page(Node node, List<Node> references, List<Relation> relations,
                       List<Diagnostic> diagnostics, Instant collectedAt) {
        public Page {
            references = List.copyOf(references);
            relations = List.copyOf(relations);
            diagnostics = List.copyOf(diagnostics);
        }
    }
    public record PageState(UUID mbid, Status status, Instant collectedAt, List<Diagnostic> diagnostics) {
        public PageState { diagnostics = List.copyOf(diagnostics); }
    }
    public record GraphEdge(Edge edge, List<Evidence> evidence) {
        public GraphEdge { evidence = List.copyOf(evidence); }
    }
    public record Result(List<Node> nodes, List<GraphEdge> edges, List<PageState> pages,
                         List<Diagnostic> diagnostics, boolean fullScope, boolean interrupted) {
        public Result {
            nodes = List.copyOf(nodes);
            edges = List.copyOf(edges);
            pages = List.copyOf(pages);
            diagnostics = List.copyOf(diagnostics);
        }
    }
}
