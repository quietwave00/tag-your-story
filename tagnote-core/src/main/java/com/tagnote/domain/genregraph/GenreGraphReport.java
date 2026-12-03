package com.tagnote.domain.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import java.util.*;

/** Diagnostics describe the source graph; cycles do not change collection completeness. */
public record GenreGraphReport(int nodeCount, Map<Type, Long> edgeCounts, int evidenceCount,
                               int collapsedRelations, List<String> unconfirmed, List<String> failed,
                               List<Edge> selfReferences, Map<String, List<String>> multipleParents,
                               Map<Type, List<List<String>>> cycles, List<Edge> reciprocalMissing,
                               List<Edge> directionMismatch) {
    public static GenreGraphReport of(GenreGraphSnapshot snapshot) {
        Result graph = snapshot.graph();
        Map<Type, Long> counts = new EnumMap<>(Type.class);
        Map<Type, List<List<String>>> cycles = new EnumMap<>(Type.class);
        for (Type type : Type.values()) {
            counts.put(type, graph.edges().stream().filter(edge -> edge.edge().type() == type).count());
            cycles.put(type, cycles(graph, type));
        }
        Map<UUID, Status> states = new HashMap<>();
        graph.pages().forEach(page -> states.put(page.mbid(), page.status()));
        Map<String, List<String>> parents = new TreeMap<>();
        List<Edge> missing = new ArrayList<>();
        List<Edge> invalid = new ArrayList<>();
        GenreRelationNormalizer normalizer = new GenreRelationNormalizer();
        int evidenceCount = 0;
        for (GraphEdge edge : graph.edges()) {
            evidenceCount += edge.evidence().size();
            Edge key = edge.edge();
            if (key.type() == Type.SUBGENRE) {
                parents.computeIfAbsent(id(key.target()), ignored -> new ArrayList<>()).add(id(key.source()));
            }
            Set<UUID> pages = new HashSet<>();
            boolean mismatch = false;
            for (Evidence evidence : edge.evidence()) {
                pages.add(evidence.pageMbid());
                UUID other = key.source().equals(evidence.pageMbid()) ? key.target() : key.source();
                if (!normalizer.normalize(evidence.pageMbid(), other, evidence.rawLabel()).equals(Optional.of(key))) { mismatch = true; }
            }
            if (mismatch) { invalid.add(key); }
            if (states.get(key.source()) == Status.SUCCESS && states.get(key.target()) == Status.SUCCESS
                    && (!pages.contains(key.source()) || !pages.contains(key.target()))) { missing.add(key); }
        }
        parents.entrySet().removeIf(entry -> entry.getValue().size() < 2);
        parents.values().forEach(Collections::sort);
        return new GenreGraphReport(graph.nodes().size(), counts, evidenceCount, evidenceCount - graph.edges().size(),
                graph.pages().stream().filter(page -> page.status() == Status.UNCONFIRMED).map(page -> id(page.mbid())).toList(),
                graph.pages().stream().filter(page -> page.status() != Status.SUCCESS && page.status() != Status.UNCONFIRMED)
                        .map(page -> id(page.mbid())).toList(),
                graph.edges().stream().map(GraphEdge::edge).filter(edge -> edge.source().equals(edge.target())).toList(),
                parents, cycles, missing, invalid);
    }
    private static String id(UUID id) { return "musicbrainz:genre:" + id; }

    /** Iterative Kosaraju avoids a call-stack limit on deep genre chains. */
    private static List<List<String>> cycles(Result graph, Type type) {
        Map<UUID, Set<UUID>> forward = new TreeMap<>();
        Map<UUID, Set<UUID>> reverse = new TreeMap<>();
        graph.nodes().forEach(node -> { forward.put(node.mbid(), new TreeSet<>()); reverse.put(node.mbid(), new TreeSet<>()); });
        graph.edges().stream().map(GraphEdge::edge).filter(edge -> edge.type() == type).forEach(edge -> {
            forward.get(edge.source()).add(edge.target()); reverse.get(edge.target()).add(edge.source());
        });
        record Frame(UUID node, Iterator<UUID> children) { }
        Set<UUID> visited = new HashSet<>();
        List<UUID> finish = new ArrayList<>();
        for (UUID root : forward.keySet()) {
            if (!visited.add(root)) { continue; }
            Deque<Frame> stack = new ArrayDeque<>();
            stack.push(new Frame(root, forward.get(root).iterator()));
            while (!stack.isEmpty()) {
                Frame frame = stack.peek();
                if (!frame.children().hasNext()) { finish.add(stack.pop().node()); continue; }
                UUID child = frame.children().next();
                if (visited.add(child)) { stack.push(new Frame(child, forward.get(child).iterator())); }
            }
        }
        visited.clear();
        Collections.reverse(finish);
        List<List<String>> result = new ArrayList<>();
        for (UUID root : finish) {
            if (!visited.add(root)) { continue; }
            List<String> component = new ArrayList<>();
            Deque<UUID> stack = new ArrayDeque<>(); stack.push(root);
            while (!stack.isEmpty()) {
                UUID node = stack.pop(); component.add(id(node));
                for (UUID child : reverse.get(node)) { if (visited.add(child)) { stack.push(child); } }
            }
            if (component.size() > 1 || forward.get(root).contains(root)) {
                Collections.sort(component); result.add(List.copyOf(component));
            }
        }
        result.sort(Comparator.comparing(component -> component.get(0)));
        return List.copyOf(result);
    }
}
