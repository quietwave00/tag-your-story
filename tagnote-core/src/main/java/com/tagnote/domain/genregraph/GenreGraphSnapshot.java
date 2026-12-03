package com.tagnote.domain.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Immutable publication boundary shared by persistence and offline export. */
public record GenreGraphSnapshot(UUID graphVersion, UUID listingSnapshotId, Instant collectedAt,
                                 Result graph) {
    public GenreGraphSnapshot {
        if (graphVersion == null || listingSnapshotId == null || collectedAt == null || graph == null) {
            throw new IllegalArgumentException("Snapshot identity, timestamp and graph are required");
        }
        Set<UUID> nodes = new HashSet<>();
        for (Node node : graph.nodes()) {
            if (!nodes.add(node.mbid())) { throw new IllegalArgumentException("Duplicate node: " + node.mbid()); }
        }
        Set<Edge> edges = new HashSet<>();
        for (GraphEdge edge : graph.edges()) {
            if (edge.edge().type() == null || !nodes.contains(edge.edge().source())
                    || !nodes.contains(edge.edge().target())) {
                throw new IllegalArgumentException("Invalid edge reference: " + edge.edge());
            }
            if (!edges.add(edge.edge())) { throw new IllegalArgumentException("Duplicate edge: " + edge.edge()); }
            if (edge.evidence().isEmpty()) { throw new IllegalArgumentException("Edge evidence is required"); }
            for (Evidence evidence : edge.evidence()) {
                if (!nodes.contains(evidence.pageMbid()) || evidence.collectedAt() == null
                        || !("https://musicbrainz.org/genre/" + evidence.pageMbid()).equals(evidence.pageUrl())
                        || evidence.rawLabel() == null || evidence.rawLabel().isBlank()
                        || (!evidence.pageMbid().equals(edge.edge().source())
                        && !evidence.pageMbid().equals(edge.edge().target()))) {
                    throw new IllegalArgumentException("Invalid edge evidence: " + evidence);
                }
            }
        }
        Set<UUID> pages = new HashSet<>();
        for (PageState page : graph.pages()) {
            if (!nodes.contains(page.mbid()) || !pages.add(page.mbid()) || page.status() == null) {
                throw new IllegalArgumentException("Invalid page state: " + page.mbid());
            }
            if (page.status() == Status.SUCCESS && (page.collectedAt() == null || !page.diagnostics().isEmpty())) {
                throw new IllegalArgumentException("Successful page requires timestamp and no diagnostics");
            }
        }
        if (!pages.equals(nodes)) { throw new IllegalArgumentException("Every node requires a page state"); }
        Comparator<Diagnostic> diagnosticOrder = Comparator.comparing(Diagnostic::code)
                .thenComparing(Diagnostic::context, Comparator.nullsFirst(Comparator.naturalOrder()));
        Comparator<Evidence> evidenceOrder = Comparator.comparing((Evidence evidence) -> evidence.pageMbid().toString())
                .thenComparing(Evidence::pageUrl).thenComparing(Evidence::rawLabel).thenComparing(Evidence::collectedAt);
        List<GraphEdge> sortedEdges = graph.edges().stream()
                .sorted(Comparator.comparing((GraphEdge edge) -> edge.edge().source().toString())
                        .thenComparing(edge -> edge.edge().target().toString())
                        .thenComparing(edge -> edge.edge().type().name()))
                .map(edge -> new GraphEdge(edge.edge(), edge.evidence().stream().distinct().sorted(evidenceOrder).toList()))
                .toList();
        graph = new Result(graph.nodes().stream().sorted(Comparator.comparing(Node::id)).toList(), sortedEdges,
                graph.pages().stream().sorted(Comparator.comparing(page -> page.mbid().toString()))
                        .map(page -> new PageState(page.mbid(), page.status(), page.collectedAt(),
                                page.diagnostics().stream().sorted(diagnosticOrder).toList())).toList(),
                graph.diagnostics().stream().sorted(diagnosticOrder).toList(), graph.fullScope(), graph.interrupted());
    }

    /** Sample scope and unconfirmed references can never replace the full publication. */
    public boolean completeFullGraph() {
        return graph.fullScope() && !graph.interrupted() && !graph.nodes().isEmpty()
                && graph.diagnostics().stream().allMatch(diagnostic -> diagnostic.code().equals("RELATION_ABSENT_ON_RETRY"))
                && graph.pages().stream().allMatch(page -> page.status() == Status.SUCCESS);
    }
}
