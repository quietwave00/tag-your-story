package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface SavedCatalogJpaRepository extends JpaRepository<SavedCatalogEntity, Long> {

    Optional<SavedCatalogEntity> findByOwner_UserIdAndSubjectTypeAndSubjectId(
            Long ownerUserId, SavedCatalogSubjectType subjectType, Long subjectId
    );

    /*
     * 주어진 저장 카탈로그 중 어느 태그에도 담기지 않은 것만 메모와 함께 삭제한다(COLLECTION-001 규칙, 태그 삭제에서 사용).
     */
    @Modifying
    @Query("""
            delete from SavedCatalogEntity s
            where s.savedCatalogId in :savedCatalogIds
              and not exists (
                  select i.userTagItemId
                  from UserTagItemEntity i
                  where i.savedCatalog.savedCatalogId = s.savedCatalogId
              )
            """)
    int deleteUnlinkedByIds(@Param("savedCatalogIds") Collection<Long> savedCatalogIds);
}
