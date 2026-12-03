package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SavedCatalogJpaRepository extends JpaRepository<SavedCatalogEntity, Long> {

    Optional<SavedCatalogEntity> findByOwner_UserIdAndSubjectTypeAndSubjectId(
            Long ownerUserId, SavedCatalogSubjectType subjectType, Long subjectId
    );
}
