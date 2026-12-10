package com.tagnote.domain.taxonomy.tag;

import com.tagnote.core.domain.BaseTime;
import com.tagnote.domain.taxonomy.matching.NormalizedTagName;
import com.tagnote.domain.taxonomy.matching.TagNameNormalizer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Objects;

@Getter
@Entity
@Table(
        name = "tag",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_tag_normalized_name", columnNames = "normalized_name"),
                @UniqueConstraint(name = "uk_tag_mbid", columnNames = "mbid")
        },
        indexes = {
                @Index(name = "idx_tag_type_status", columnList = "type, status"),
                @Index(name = "idx_tag_name", columnList = "name"),
                @Index(name = "idx_tag_match_key_status", columnList = "match_key, status")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TagEntity extends BaseTime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long tagId;

    @Column(nullable = false)
    private String name;

    @Column(name = "normalized_name", nullable = false)
    private String normalizedName;

    @Column(name = "match_key", nullable = false)
    private String matchKey;

    @Column(length = 36)
    private String mbid;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TagType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TagStatus status;

    private String description;

    private TagEntity(String name, TagType type, TagStatus status, String description) {
        this.name = requireText(name, "Tag name");
        NormalizedTagName normalized = new TagNameNormalizer().normalize(name);
        this.normalizedName = normalized.value();
        this.matchKey = normalized.matchKey();
        this.type = Objects.requireNonNull(type, "Tag type must not be null");
        this.status = Objects.requireNonNull(status, "Tag status must not be null");
        this.description = description;
    }

    public static TagEntity create(String name, TagType type, TagStatus status, String description) {
        return new TagEntity(name, type, status, description);
    }

    public void changeStatus(TagStatus status) {
        Objects.requireNonNull(status, "Tag status must not be null");
        this.status = status;
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }
}
