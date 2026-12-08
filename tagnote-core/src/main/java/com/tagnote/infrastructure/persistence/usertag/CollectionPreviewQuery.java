package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/*
 * 태그 카드 미리보기: 태그별 최신 저장순 최대 PREVIEW_SIZE개 항목을 태그 수와 무관하게 1회 쿼리로 읽는다.
 * ROW_NUMBER 윈도 함수는 H2 2.x와 Oracle에서 같은 문법으로 동작한다.
 */
@Repository
@RequiredArgsConstructor
public class CollectionPreviewQuery {

    public static final int PREVIEW_SIZE = 4;

    private static final String SQL = """
            select p.user_tag_id, p.subject_type, p.spotify_id, p.title, p.image_url
            from (
                select i.user_tag_id as user_tag_id,
                       s.subject_type as subject_type,
                       case when s.subject_type = 'TRACK' then tr.spotify_id
                            when s.subject_type = 'ALBUM' then al.spotify_id
                            else ar.spotify_id end as spotify_id,
                       case when s.subject_type = 'TRACK' then tr.title
                            when s.subject_type = 'ALBUM' then al.title
                            else ar.name end as title,
                       case when s.subject_type = 'TRACK' then tra.image_url
                            when s.subject_type = 'ALBUM' then al.image_url
                            else ar.image_url end as image_url,
                       row_number() over (
                           partition by i.user_tag_id
                           order by i.created_at desc, i.user_tag_item_id desc
                       ) as preview_rank
                from user_tag_item i
                join saved_catalog s on s.saved_catalog_id = i.saved_catalog_id
                left join track tr on tr.track_id = s.track_id
                left join album tra on tra.album_id = tr.album_id
                left join album al on al.album_id = s.album_id
                left join artist ar on ar.artist_id = s.artist_id
                where i.user_tag_id in (:userTagIds)
            ) p
            where p.preview_rank <= :previewSize
            order by p.user_tag_id, p.preview_rank
            """;

    private final EntityManager entityManager;

    @SuppressWarnings("unchecked")
    public List<CollectionPreviewRow> findPreviews(Collection<Long> userTagIds) {
        if (userTagIds.isEmpty()) {
            return List.of();
        }
        List<Object[]> rows = entityManager.createNativeQuery(SQL)
                .setParameter("userTagIds", userTagIds)
                .setParameter("previewSize", PREVIEW_SIZE)
                .getResultList();
        return rows.stream()
                .map(row -> new CollectionPreviewRow(
                        ((Number) row[0]).longValue(),
                        SavedCatalogSubjectType.valueOf((String) row[1]),
                        (String) row[2],
                        (String) row[3],
                        (String) row[4]
                ))
                .toList();
    }
}
