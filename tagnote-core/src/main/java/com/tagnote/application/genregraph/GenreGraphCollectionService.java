package com.tagnote.application.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Explicit offline invocation only. No repository or transaction dependency. */
public final class GenreGraphCollectionService {
    private final GenreGraphSource source;

    public GenreGraphCollectionService(GenreGraphSource source) { this.source = source; }

    public Result collectSample(Set<UUID> mbids) throws IOException, InterruptedException {
        if (mbids.isEmpty()) { throw new IllegalArgumentException("Sample must not be empty"); }
        return collect(Set.copyOf(mbids), false, 0);
    }

    public Result collectFirst(int count) throws IOException, InterruptedException {
        if (count < 1 || count > 10) { throw new IllegalArgumentException("Sample count must be 1..10"); }
        return collect(Set.of(), false, count);
    }

    public Result collectAll() throws IOException, InterruptedException { return collect(Set.of(), true, 0); }

    private Result collect(Set<UUID> requested, boolean full, int firstCount) throws IOException, InterruptedException {
        source.prepare();
        GenreGraphSource.Listing listing = source.list();
        if (firstCount > 0) {
            requested = listing.nodes().stream().map(Node::mbid).distinct().limit(firstCount)
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        }
        Map<UUID, Node> nodes = new LinkedHashMap<>();
        Map<UUID, PageState> states = new LinkedHashMap<>();
        Map<Edge, Set<Evidence>> edges = new LinkedHashMap<>();
        List<Diagnostic> diagnostics = new ArrayList<>(listing.diagnostics());
        Set<UUID> listed = new LinkedHashSet<>();
        for (Node node : listing.nodes()) {
            listed.add(node.mbid());
            if (full || requested.contains(node.mbid())) { nodes.putIfAbsent(node.mbid(), node); }
        }
        List<UUID> targets = (full ? listed : requested).stream().sorted().toList();
        boolean interrupted = false;
        for (UUID mbid : targets) {
            if (Thread.currentThread().isInterrupted()) { interrupted = true; break; }
            try {
                Page page = source.detail(mbid);
                if (!mbid.equals(page.node().mbid())) { throw new IOException("Detail identity mismatch"); }
                nodes.put(mbid, page.node());
                for (Node node : page.references()) {
                    nodes.putIfAbsent(node.mbid(), node);
                    if (!listed.contains(node.mbid())) {
                        diagnostics.add(new Diagnostic("NOT_IN_LIST", node.mbid().toString()));
                    }
                }
                for (Relation relation : page.relations()) {
                    edges.computeIfAbsent(relation.edge(), ignored -> new LinkedHashSet<>()).add(relation.evidence());
                }
                states.put(mbid, new PageState(mbid, page.diagnostics().isEmpty() ? Status.SUCCESS : Status.PARTIAL,
                        page.collectedAt(), page.diagnostics()));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                states.put(mbid, new PageState(mbid, Status.INTERRUPTED, null, List.of()));
                interrupted = true;
                break;
            } catch (IOException exception) {
                states.put(mbid, new PageState(mbid, Status.FAILED, null,
                        List.of(new Diagnostic("FETCH_OR_PARSE_FAILED", exception.getMessage()))));
            }
        }
        for (UUID mbid : targets) {
            states.putIfAbsent(mbid, new PageState(mbid, Status.UNCONFIRMED, null, List.of()));
        }
        for (UUID mbid : nodes.keySet()) {
            states.putIfAbsent(mbid, new PageState(mbid, Status.UNCONFIRMED, null, List.of()));
        }
        List<GraphEdge> graphEdges = edges.entrySet().stream()
                .sorted(Comparator.comparing(entry -> entry.getKey().source() + ":" + entry.getKey().target() + ":" + entry.getKey().type()))
                .map(entry -> new GraphEdge(entry.getKey(), List.copyOf(entry.getValue()))).toList();
        return new Result(nodes.values().stream().sorted(Comparator.comparing(Node::mbid)).toList(), graphEdges,
                states.values().stream().sorted(Comparator.comparing(PageState::mbid)).toList(),
                diagnostics, full, interrupted);
    }
}
