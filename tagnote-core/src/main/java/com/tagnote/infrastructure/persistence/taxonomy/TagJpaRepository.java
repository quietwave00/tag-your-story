package com.tagnote.infrastructure.persistence.taxonomy;

import com.tagnote.domain.taxonomy.tag.TagEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Collection;

public interface TagJpaRepository extends JpaRepository<TagEntity, Long> {

    List<TagEntity> findByNormalizedNameIn(Collection<String> normalizedNames);

    List<TagEntity> findByMatchKeyIn(Collection<String> matchKeys);
}
