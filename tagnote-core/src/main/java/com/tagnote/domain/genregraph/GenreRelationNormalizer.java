package com.tagnote.domain.genregraph;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import com.tagnote.domain.genregraph.GenreGraph.Edge;
import com.tagnote.domain.genregraph.GenreGraph.Type;

public final class GenreRelationNormalizer {
    public Optional<Edge> normalize(UUID page, UUID target, String rawLabel) {
        String label = rawLabel.strip().toLowerCase(Locale.ROOT).replaceFirst(":$", "").strip();
        return switch (label) {
            case "subgenre of" -> Optional.of(new Edge(target, page, Type.SUBGENRE));
            case "subgenres" -> Optional.of(new Edge(page, target, Type.SUBGENRE));
            case "influenced by" -> Optional.of(new Edge(target, page, Type.INFLUENCES));
            case "influenced genres" -> Optional.of(new Edge(page, target, Type.INFLUENCES));
            case "fusion of" -> Optional.of(new Edge(target, page, Type.FUSION));
            case "has fusion genres" -> Optional.of(new Edge(page, target, Type.FUSION));
            default -> Optional.empty();
        };
    }
}
