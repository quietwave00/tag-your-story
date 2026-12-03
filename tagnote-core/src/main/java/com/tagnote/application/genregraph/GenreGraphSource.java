package com.tagnote.application.genregraph;

import com.tagnote.domain.genregraph.GenreGraph.Node;
import com.tagnote.domain.genregraph.GenreGraph.Page;
import com.tagnote.domain.genregraph.GenreGraph.Diagnostic;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

public interface GenreGraphSource {
    record Listing(List<Node> nodes, List<Diagnostic> diagnostics) {
        public Listing { nodes = List.copyOf(nodes); diagnostics = List.copyOf(diagnostics); }
    }
    void prepare() throws IOException, InterruptedException;
    Listing list() throws IOException, InterruptedException;
    Page detail(UUID mbid) throws IOException, InterruptedException;
}
