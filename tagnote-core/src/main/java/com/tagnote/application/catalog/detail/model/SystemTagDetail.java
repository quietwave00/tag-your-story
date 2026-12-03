package com.tagnote.application.catalog.detail.model;

import com.tagnote.domain.enrichment.subject.SubjectType;
import com.tagnote.domain.resolution.ResolutionReason;
import com.tagnote.domain.taxonomy.tag.TagType;

public record SystemTagDetail(long tagId, String name, double score, TagType tagType, SubjectType origin, String mbid) {
    public static SubjectType originForTrack(ResolutionReason reason) {
        return reason == ResolutionReason.INHERITED_FROM_ALBUM ? SubjectType.ALBUM : SubjectType.TRACK;
    }
}
