package com.tagnote.application.genregraph;

import com.tagnote.application.genregraph.GenreGraphStore.*;
import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreGraphSnapshot;
import java.io.IOException;
import java.time.Clock;
import java.util.*;

/** HTTP calls happen between store transactions, never inside them. */
public final class DurableGenreGraphService {
    private final GenreGraphSource source;
    private final GenreGraphStore store;
    private final Clock clock;

    public DurableGenreGraphService(GenreGraphSource source, GenreGraphStore store, Clock clock) {
        this.source = source; this.store = store; this.clock = clock;
    }

    public UUID start(boolean full, int sampleSize) throws IOException, InterruptedException {
        if (!full && (sampleSize < 1 || sampleSize > 10)) { throw new IllegalArgumentException("Sample size must be 1..10"); }
        UUID owner = UUID.randomUUID();
        store.acquire(owner);
        try {
            source.prepare();
            GenreGraphSource.Listing listing = source.list();
            if (listing.nodes().isEmpty()) { throw new IOException("Empty listing cannot start a collection"); }
            List<UUID> targets = listing.nodes().stream().map(Node::mbid).distinct()
                    .limit(full ? Long.MAX_VALUE : sampleSize).toList();
            UUID runId = UUID.randomUUID();
            store.create(owner, new Run(runId, listing, targets, full, clock.instant()));
            return runId;
        } finally { store.release(owner); }
    }

    /** Restart uses the original listing; only non-successful target pages are fetched. */
    public GenreGraphSnapshot resume(UUID runId) throws IOException, InterruptedException {
        boolean interrupted = false;
        UUID owner = UUID.randomUUID();
        store.acquire(owner);
        try {
            Run run = store.run(runId);
            Map<UUID, Checkpoint> states = new LinkedHashMap<>(store.checkpoints(runId));
            source.prepare();
            for (UUID id : run.targets()) {
                Checkpoint previous = states.get(id);
                if (previous != null && previous.status() == Status.SUCCESS) { continue; }
                if (Thread.interrupted()) { interrupted = true; break; }
                Checkpoint checkpoint;
                try {
                    Page page = source.detail(id);
                    validatePage(id, page);
                    Status status = page.diagnostics().isEmpty() ? Status.SUCCESS : Status.PARTIAL;
                    checkpoint = new Checkpoint(status, status == Status.SUCCESS ? page.collectedAt()
                            : previous == null ? null : previous.lastSuccess(),
                            merge(previous == null ? null : previous.retained(), page), page.diagnostics());
                } catch (InterruptedException exception) {
                    // Clear the flag while committing; restore it after releasing ownership.
                    Thread.interrupted();
                    checkpoint = new Checkpoint(Status.INTERRUPTED, previous == null ? null : previous.lastSuccess(),
                            previous == null ? null : previous.retained(), List.of(new Diagnostic("INTERRUPTED", id.toString())));
                    interrupted = true;
                } catch (IOException exception) {
                    checkpoint = new Checkpoint(Status.FAILED, previous == null ? null : previous.lastSuccess(),
                            previous == null ? null : previous.retained(),
                            List.of(new Diagnostic("FETCH_OR_PARSE_FAILED", exception.getMessage())));
                }
                store.save(owner, runId, id, checkpoint);
                states.put(id, checkpoint);
                if (interrupted) { break; }
            }
            GenreGraphSnapshot snapshot = assemble(run, states, interrupted);
            store.publish(owner, runId, snapshot);
            return snapshot;
        } finally {
            try { store.release(owner); }
            finally { if (interrupted) { Thread.currentThread().interrupt(); } }
        }
    }

    private void validatePage(UUID id, Page page) throws IOException {
        if (!id.equals(page.node().mbid()) || page.collectedAt() == null) { throw new IOException("Invalid page identity/time"); }
        Set<UUID> ids = new HashSet<>();
        ids.add(id); page.references().forEach(node -> ids.add(node.mbid()));
        for (Relation relation : page.relations()) {
            Evidence evidence = relation.evidence();
            if (!ids.contains(relation.edge().source()) || !ids.contains(relation.edge().target())
                    || relation.edge().type() == null || !id.equals(evidence.pageMbid())
                    || !page.node().url().equals(evidence.pageUrl()) || !page.collectedAt().equals(evidence.collectedAt())
                    || evidence.rawLabel() == null || evidence.rawLabel().isBlank()
                    || (!id.equals(relation.edge().source()) && !id.equals(relation.edge().target()))) {
                throw new IOException("Invalid page relation/evidence");
            }
        }
    }

    /** Missing relations in a retry are not deletion instructions. Preserve prior evidence. */
    private Page merge(Page previous, Page current) {
        if (previous == null) { return current; }
        Map<UUID, Node> references = new LinkedHashMap<>();
        previous.references().forEach(node -> references.put(node.mbid(), node));
        current.references().forEach(node -> references.put(node.mbid(), node));
        Set<Relation> relations = new LinkedHashSet<>(previous.relations());
        relations.addAll(current.relations());
        Set<Edge> currentEdges = new HashSet<>();
        current.relations().forEach(relation -> currentEdges.add(relation.edge()));
        List<Diagnostic> diagnostics = new ArrayList<>(current.diagnostics());
        previous.relations().stream().map(Relation::edge).distinct().filter(edge -> !currentEdges.contains(edge))
                .forEach(edge -> diagnostics.add(new Diagnostic("RELATION_ABSENT_ON_RETRY", current.node().mbid()
                        + ": " + edge.source() + " -> " + edge.target() + " (" + edge.type() + ")")));
        return new Page(current.node(), List.copyOf(references.values()), List.copyOf(relations),
                diagnostics, current.collectedAt());
    }

    private GenreGraphSnapshot assemble(Run run, Map<UUID, Checkpoint> states, boolean interrupted) {
        Map<UUID, Node> nodes = new LinkedHashMap<>();
        Set<UUID> targets = new HashSet<>(run.targets());
        Set<UUID> listed = new HashSet<>();
        run.listing().nodes().forEach(node -> {
            listed.add(node.mbid());
            if (targets.contains(node.mbid())) { nodes.putIfAbsent(node.mbid(), node); }
        });
        Map<UUID, java.time.Instant> observedAt = new HashMap<>();
        nodes.keySet().forEach(id -> observedAt.put(id, run.startedAt()));
        Map<Edge, Set<Evidence>> edges = new LinkedHashMap<>();
        List<Diagnostic> diagnostics = new ArrayList<>(run.listing().diagnostics());
        for (Checkpoint checkpoint : states.values()) {
            if (checkpoint.retained() == null) { continue; }
            Page page = checkpoint.retained();
            page.diagnostics().stream().filter(diagnostic -> diagnostic.code().equals("RELATION_ABSENT_ON_RETRY"))
                    .forEach(diagnostics::add);
            page.references().forEach(node -> observedAt.merge(node.mbid(), page.collectedAt(),
                    (left, right) -> left.isBefore(right) ? left : right));
            page.references().forEach(node -> nodes.putIfAbsent(node.mbid(), node));
            page.relations().forEach(relation -> edges.computeIfAbsent(relation.edge(), ignored -> new LinkedHashSet<>())
                    .add(relation.evidence()));
        }
        // Detail names take precedence over names from listing and references.
        states.values().stream().filter(checkpoint -> checkpoint.retained() != null)
                .forEach(checkpoint -> nodes.put(checkpoint.retained().node().mbid(), checkpoint.retained().node()));
        List<PageState> pages = new ArrayList<>();
        for (UUID id : nodes.keySet()) {
            if (!listed.contains(id)) { diagnostics.add(new Diagnostic("NOT_IN_LIST", id.toString())); }
            Checkpoint checkpoint = states.get(id);
            pages.add(checkpoint == null ? new PageState(id, Status.UNCONFIRMED, observedAt.get(id), List.of())
                    : new PageState(id, checkpoint.status(), checkpoint.retained() == null ? observedAt.get(id)
                    : checkpoint.retained().collectedAt(), checkpoint.diagnostics()));
        }
        Result result = new Result(List.copyOf(nodes.values()), edges.entrySet().stream()
                .map(entry -> new GraphEdge(entry.getKey(), List.copyOf(entry.getValue()))).toList(),
                pages, diagnostics, run.fullScope(), interrupted);
        return new GenreGraphSnapshot(UUID.randomUUID(), run.id(), clock.instant(), result);
    }
}
