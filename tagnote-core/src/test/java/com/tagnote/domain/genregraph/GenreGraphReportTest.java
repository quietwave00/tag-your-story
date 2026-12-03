package com.tagnote.domain.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GenreGraphReportTest {
    private final Node a = new Node(new UUID(0, 1), "a");
    private final Node b = new Node(new UUID(0, 2), "b");
    private final Node c = new Node(new UUID(0, 3), "c");
    private GraphEdge edge(Node source, Node target, Type type, String label) {
        return new GraphEdge(new Edge(source.mbid(), target.mbid(), type),
                List.of(new Evidence(source.mbid(), source.url(), label, Instant.EPOCH)));
    }
    @Test void cycle과_다중부모와_방향오류를_보고하되_수집완전성과_구분한다() {
        List<Node> nodes = List.of(a, b, c);
        GenreGraphSnapshot snapshot = new GenreGraphSnapshot(UUID.randomUUID(), UUID.randomUUID(), Instant.EPOCH,
                new Result(nodes, List.of(edge(a, b, Type.SUBGENRE, "subgenres"), edge(b, a, Type.SUBGENRE, "subgenres"),
                        edge(a, c, Type.SUBGENRE, "subgenres"), edge(b, c, Type.SUBGENRE, "subgenres"),
                        edge(c, c, Type.INFLUENCES, "influenced genres"), edge(a, c, Type.FUSION, "subgenres")),
                        nodes.stream().map(node -> new PageState(node.mbid(), Status.SUCCESS, Instant.EPOCH, List.of())).toList(),
                        List.of(), true, false));
        GenreGraphReport report = GenreGraphReport.of(snapshot);
        assertThat(snapshot.completeFullGraph()).isTrue();
        assertThat(report.cycles().get(Type.SUBGENRE)).containsExactly(List.of(a.id(), b.id()));
        assertThat(report.cycles().get(Type.INFLUENCES)).containsExactly(List.of(c.id()));
        assertThat(report.multipleParents()).containsEntry(c.id(), List.of(a.id(), b.id()));
        assertThat(report.selfReferences()).containsExactly(new Edge(c.mbid(), c.mbid(), Type.INFLUENCES));
        assertThat(report.directionMismatch()).containsExactly(new Edge(a.mbid(), c.mbid(), Type.FUSION));
        assertThat(report.reciprocalMissing()).hasSize(5);
    }
}
