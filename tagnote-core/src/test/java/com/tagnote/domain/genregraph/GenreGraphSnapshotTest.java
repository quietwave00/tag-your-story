package com.tagnote.domain.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GenreGraphSnapshotTest {
    private final Node parent = new Node(UUID.fromString("00000000-0000-0000-0000-000000000001"), "house");
    private final Node child = new Node(UUID.fromString("00000000-0000-0000-0000-000000000002"), "deep house");
    private final Instant time = Instant.parse("2026-11-12T00:00:00Z");
    private final UUID version = UUID.randomUUID();

    private GenreGraphSnapshot snapshot(List<Node> nodes, List<GraphEdge> edges, boolean full, Status childStatus) {
        return new GenreGraphSnapshot(version, version, time, new Result(nodes, edges,
                List.of(new PageState(parent.mbid(), Status.SUCCESS, time, List.of()),
                        new PageState(child.mbid(), childStatus, time, List.of())), List.of(), full, false));
    }

    private GraphEdge edge() {
        return new GraphEdge(new Edge(parent.mbid(), child.mbid(), Type.SUBGENRE),
                List.of(new Evidence(parent.mbid(), parent.url(), "subgenres", time),
                        new Evidence(child.mbid(), child.url(), "subgenre of", time)));
    }

    @Test
    void 입력순서가_달라도_같은_버전의_정렬결과와_양쪽_근거가_유지된다() {
        GenreGraphSnapshot first = snapshot(List.of(child, parent), List.of(edge()), true, Status.SUCCESS);
        GenreGraphSnapshot second = snapshot(List.of(parent, child), List.of(edge()), true, Status.SUCCESS);
        assertThat(first).isEqualTo(second);
        assertThat(first.graph().edges().get(0).evidence()).hasSize(2);
        assertThat(first.completeFullGraph()).isTrue();
    }

    @Test
    void 표본과_미확인_참조는_전체완료가_아니다() {
        assertThat(snapshot(List.of(parent, child), List.of(edge()), false, Status.SUCCESS).completeFullGraph()).isFalse();
        assertThat(snapshot(List.of(parent, child), List.of(edge()), true, Status.UNCONFIRMED).completeFullGraph()).isFalse();
    }

    @Test
    void 중복노드와_중복관계와_누락된_참조를_거절한다() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                snapshot(List.of(parent, parent, child), List.of(edge()), true, Status.SUCCESS));
        assertThatIllegalArgumentException().isThrownBy(() ->
                snapshot(List.of(parent, child), List.of(edge(), edge()), true, Status.SUCCESS));
        assertThatIllegalArgumentException().isThrownBy(() ->
                snapshot(List.of(parent), List.of(edge()), true, Status.SUCCESS));
    }

    @Test
    void 원본의_자기참조를_임의로_삭제하지_않는다() {
        GraphEdge self = new GraphEdge(new Edge(parent.mbid(), parent.mbid(), Type.SUBGENRE),
                List.of(new Evidence(parent.mbid(), parent.url(), "subgenres", time)));
        assertThat(snapshot(List.of(parent, child), List.of(self), true, Status.SUCCESS).graph().edges())
                .containsExactly(self);
    }
}
