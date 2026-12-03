package com.tagnote.api.domain.tracks.dto.response;

import com.tagnote.domain.enrichment.subject.SubjectType;
import com.tagnote.domain.taxonomy.tag.TagType;

import com.tagnote.application.catalog.detail.model.SystemTagDetail;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@Schema(description = "대상에 계산된 System Tag")
public class SystemTagResponse {

    @Schema(description = "System Tag ID", example = "1")
    private long tagId;

    @Schema(description = "System Tag 표시 이름", example = "Ambient")
    private String name;

    @Schema(description = "Resolver 계산 점수", example = "0.9", minimum = "0", maximum = "1")
    private double score;

    @Schema(description = "저장된 표준 태그 분류. UNCLASSIFIED는 장르 미확정", requiredMode = Schema.RequiredMode.REQUIRED)
    private TagType tagType;

    @Schema(description = "태그 적용 대상. Track의 앨범 상속 및 Album 응답은 ALBUM, Track 자체 결과는 TRACK", requiredMode = Schema.RequiredMode.REQUIRED)
    private SubjectType origin;

    @Schema(description = "장르 지도 JSON의 노드 ID. 지도 MBID가 없는 태그는 null", nullable = true,
            example = "musicbrainz:genre:00055e8b-b951-46e2-af1e-58b5624e7952")
    private String genreGraphNodeId;

    public static SystemTagResponse from(SystemTagDetail detail) {
        return SystemTagResponse.builder()
                .tagId(detail.tagId())
                .name(detail.name())
                .score(detail.score())
                .tagType(detail.tagType())
                .origin(detail.origin())
                .genreGraphNodeId(detail.mbid() == null ? null : "musicbrainz:genre:" + detail.mbid())
                .build();
    }
}
