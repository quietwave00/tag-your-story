package com.tagnote.application.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.*;
import com.tagnote.domain.genregraph.GenreRelationNormalizer;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class GenreGraphCollectionServiceTest {
    private final Node parent = new Node(UUID.fromString("00000000-0000-0000-0000-000000000001"), "same name");
    private final Node child = new Node(UUID.fromString("00000000-0000-0000-0000-000000000002"), "same name");
    private GenreGraphSource source(boolean fail, boolean interrupt) {
        return new GenreGraphSource() {
            public void prepare() { }
            public Listing list() { return new Listing(List.of(parent, child, parent), List.of()); }
            public Page detail(UUID id) throws IOException, InterruptedException {
                if (id.equals(child.mbid()) && interrupt) { throw new InterruptedException(); }
                if (id.equals(child.mbid()) && fail) { throw new IOException("fixture failure"); }
                Node node = id.equals(parent.mbid()) ? parent : child;
                Node other = id.equals(parent.mbid()) ? child : parent;
                String label = id.equals(parent.mbid()) ? "subgenres:" : "subgenre of:";
                Edge edge = new GenreRelationNormalizer().normalize(id, other.mbid(), label).orElseThrow();
                Relation relation = new Relation(edge, new Evidence(id, node.url(), label, Instant.EPOCH));
                return new Page(node, List.of(other), List.of(relation, relation), List.of(), Instant.EPOCH);
            }
        };
    }
    @Test void 중복_edge는_합치고_양쪽_페이지_근거와_동명_MBID는_보존한다() throws Exception {
        GenreGraphCollectionService service = new GenreGraphCollectionService(source(false, false));
        Result result = service.collectAll();
        assertThat(result.nodes()).hasSize(2);
        assertThat(result.edges()).singleElement().satisfies(edge -> assertThat(edge.evidence()).hasSize(2));
        assertThat(service.collectAll()).isEqualTo(result);
    }
    @Test void 일부_실패와_중단에도_이미_수집한_관계를_보존한다() throws Exception {
        Result failed = new GenreGraphCollectionService(source(true, false)).collectAll();
        assertThat(failed.edges()).hasSize(1);
        assertThat(failed.pages()).extracting(PageState::status).contains(Status.SUCCESS, Status.FAILED);
        try {
            Result interrupted = new GenreGraphCollectionService(source(false, true)).collectAll();
            assertThat(interrupted.edges()).hasSize(1);
            assertThat(interrupted.interrupted()).isTrue();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally { Thread.interrupted(); }
    }
    @Test void 표본_범위의_연결_노드는_미확인으로_표시한다() throws Exception {
        Result result = new GenreGraphCollectionService(source(false, false)).collectSample(Set.of(parent.mbid()));
        assertThat(result.fullScope()).isFalse();
        assertThat(result.pages()).extracting(PageState::status).contains(Status.SUCCESS, Status.UNCONFIRMED);
    }

    @Test void 목록에서_MBID를_자동_선택해_중복_없이_표본을_수집한다() throws Exception {
        Result result = new GenreGraphCollectionService(source(false, false)).collectFirst(1);
        assertThat(result.fullScope()).isFalse();
        assertThat(result.pages()).filteredOn(page -> page.status() == Status.SUCCESS)
                .extracting(PageState::mbid).containsExactly(parent.mbid());
        assertThat(result.nodes()).extracting(Node::mbid).contains(parent.mbid(), child.mbid());
    }
}
