package com.tagnote.infrastructure.persistence.taxonomy;

import com.tagnote.domain.taxonomy.alias.AliasSource;
import com.tagnote.domain.taxonomy.alias.AliasStatus;
import com.tagnote.domain.taxonomy.alias.TagAliasEntity;
import com.tagnote.domain.taxonomy.matching.TagNameNormalizer;
import com.tagnote.domain.taxonomy.tag.TagEntity;
import com.tagnote.domain.taxonomy.tag.TagStatus;
import com.tagnote.domain.taxonomy.tag.TagType;
import jakarta.persistence.PersistenceException;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ContextConfiguration(classes = TaxonomyJpaTestConfiguration.class)
@Import({TagNameNormalizer.class})
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class TaxonomyJpaRepositoryTest {

    @Autowired
    private TagJpaRepository tagRepository;

    @Autowired
    private TagAliasJpaRepository aliasRepository;

    @Autowired
    private TagNameNormalizer normalizer;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void H2_태그_테이블에_병합_대상_컬럼이_없다() {
        var columns = entityManager.getEntityManager().createNativeQuery("""
                select lower(column_name) from information_schema.columns
                where lower(table_schema) = lower(current_schema) and lower(table_name) = 'tag'
                """, String.class).getResultList();
        assertThat(columns).contains("tag_id", "mbid").doesNotContain("merged_into_tag_id");
    }

    @Test
    void 일반_태그는_mbid가_없고_장르_mbid는_한_태그에만_연결된다() {
        TagEntity first = tagRepository.saveAndFlush(tag("Acoustic Rock", TagStatus.ACTIVE));
        TagEntity second = tagRepository.saveAndFlush(tag("Rock", TagStatus.ACTIVE));
        assertThat(first.getMbid()).isNull();
        assertThat(second.getMbid()).isNull();

        String mbid = "00055e8b-b951-46e2-af1e-58b5624e7952";
        var em = entityManager.getEntityManager();
        em.createNativeQuery("update tag set mbid = :mbid where tag_id = :id")
                .setParameter("mbid", mbid).setParameter("id", first.getTagId()).executeUpdate();
        em.refresh(first);
        assertThat(first.getMbid()).isEqualTo(mbid);
        assertThatThrownBy(() -> em.createNativeQuery("update tag set mbid = :mbid where tag_id = :id")
                .setParameter("mbid", mbid).setParameter("id", second.getTagId()).executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void canonical_normalized_name을_bulk_조회하고_전역_unique로_보호한다() {
        TagEntity ambient = tagRepository.saveAndFlush(TagEntity.create(
                "Ambient", TagType.GENRE, TagStatus.ACTIVE, null));

        assertThat(tagRepository.findByNormalizedNameIn(List.of("ambient")))
                .containsExactly(ambient);
        assertThatThrownBy(() -> tagRepository.saveAndFlush(TagEntity.create(
                " AMBIENT ", TagType.GENRE, TagStatus.ACTIVE, null)))
                .isInstanceOfAny(DataIntegrityViolationException.class, PersistenceException.class);
    }

    @Test
    void matchKey는_중복을_허용하고_여러_키를_한_번에_조회한다() {
        TagEntity hyperTechno = tagRepository.save(TagEntity.create(
                "hyper techno", TagType.GENRE, TagStatus.ACTIVE, null));
        TagEntity hypertechno = tagRepository.save(TagEntity.create(
                "hypertechno", TagType.GENRE, TagStatus.ACTIVE, null));
        TagEntity bossaNova = tagRepository.save(TagEntity.create(
                "bossa nova", TagType.GENRE, TagStatus.ACTIVE, null));
        tagRepository.save(TagEntity.create("post-rock", TagType.GENRE, TagStatus.ACTIVE, null));
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        List<TagEntity> found = tagRepository.findByMatchKeyIn(List.of("hypertechno", "bossanova", "missing"));

        assertThat(found).extracting(TagEntity::getTagId).containsExactlyInAnyOrder(
                hyperTechno.getTagId(), hypertechno.getTagId(), bossaNova.getTagId());
        assertThat(found).extracting(TagEntity::getMatchKey).containsOnly("hypertechno", "bossanova");
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void Tag와_Alias를_저장하고_조회한다() {
        TagEntity tag = tagRepository.save(tag("ambient", TagStatus.ACTIVE));
        aliasRepository.save(alias(tag, "Ambient", AliasStatus.APPROVED));
        entityManager.flush();
        entityManager.clear();

        List<TagAliasEntity> aliases = aliasRepository.findApprovedByNormalizedAliases(List.of("ambient"));
        entityManager.clear();

        assertThat(aliases).hasSize(1);
        assertThat(aliases.get(0).getAlias()).isEqualTo("Ambient");
        assertThat(aliases.get(0).getTag().getName()).isEqualTo("ambient");
    }

    @Test
    void 같은_Tag의_normalized_alias_unique_제약이_중복을_거부한다() {
        TagEntity tag = tagRepository.saveAndFlush(tag("ambient", TagStatus.ACTIVE));
        aliasRepository.saveAndFlush(alias(tag, "Ambient", AliasStatus.APPROVED));

        assertThatThrownBy(() -> aliasRepository.saveAndFlush(alias(tag, "AMBIENT", AliasStatus.PENDING)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 존재하지_않는_Tag_FK를_거부한다() {
        assertThatThrownBy(() -> entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into tag_alias (tag_id, alias, normalized_alias, source, status)
                        values (999999, 'Ambient', 'ambient', 'ADMIN', 'APPROVED')
                        """)
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void approved_alias만_normalized_name_목록으로_한번에_조회하고_Tag를_함께_적재한다() {
        TagEntity ambient = tagRepository.save(tag("ambient", TagStatus.ACTIVE));
        TagEntity house = tagRepository.save(tag("house", TagStatus.ACTIVE));
        TagEntity techno = tagRepository.save(tag("techno", TagStatus.ACTIVE));
        aliasRepository.saveAll(List.of(
                alias(ambient, "Ambient", AliasStatus.APPROVED),
                alias(house, "House", AliasStatus.APPROVED),
                alias(techno, "Techno", AliasStatus.PENDING)
        ));
        entityManager.flush();
        entityManager.clear();

        Statistics statistics = entityManager.getEntityManager()
                .getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        statistics.clear();

        List<TagAliasEntity> aliases = aliasRepository.findApprovedByNormalizedAliases(
                List.of("ambient", "house", "techno")
        );
        assertThat(aliases).extracting(TagAliasEntity::getNormalizedAlias)
                .containsExactlyInAnyOrder("ambient", "house");
        assertThat(aliases).extracting(alias -> alias.getTag().getName())
                .containsExactlyInAnyOrder("ambient", "house");
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
    }

    @Test
    void 같은_normalized_alias를_서로_다른_Tag에_저장할_수_있다() {
        TagEntity garageRock = tagRepository.save(tag("garage-rock", TagStatus.ACTIVE));
        TagEntity ukGarage = tagRepository.save(tag("uk-garage", TagStatus.ACTIVE));

        aliasRepository.saveAllAndFlush(List.of(
                alias(garageRock, "Garage", AliasStatus.APPROVED),
                alias(ukGarage, "Garage", AliasStatus.APPROVED)
        ));

        assertThat(aliasRepository.findApprovedByNormalizedAliases(List.of("garage"))).hasSize(2);
    }

    private TagEntity tag(String name, TagStatus status) {
        return TagEntity.create(name, TagType.GENRE, status, null);
    }

    private TagAliasEntity alias(TagEntity tag, String rawAlias, AliasStatus status) {
        return TagAliasEntity.create(tag, rawAlias, normalizer.normalize(rawAlias), AliasSource.ADMIN, status);
    }
}
