package com.tagnote.domain.taxonomy.matching;

import java.util.Objects;

public record NormalizedTagName(String value) {

    public NormalizedTagName {
        Objects.requireNonNull(value, "Normalized tag name must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Normalized tag name must not be blank");
        }
    }

    /**
     * Separator-insensitive key: removes every space and hyphen ({@code bossa-nova} → {@code bossanova}).
     * The genre seed SQL computes the same value with {@code REGEXP_REPLACE(normalized_name, '[ -]', '')}.
     * A name made only of separators keeps its normalized value so the key is never empty.
     */
    public String matchKey() {
        String key = value.replaceAll("[ -]", "");
        return key.isEmpty() ? value : key;
    }
}
