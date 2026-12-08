package com.tagnote.application.usertag;

import com.tagnote.application.user.ActiveUserWriteGuard;
import com.tagnote.application.usertag.model.SaveUserTagItemCommand;
import com.tagnote.application.usertag.model.SavedCatalogSubject;
import com.tagnote.application.usertag.model.SavedCatalogView;
import com.tagnote.application.usertag.model.SavedUserTag;
import com.tagnote.application.usertag.model.UpdateUserTagCommand;
import com.tagnote.application.usertag.model.UserTagItemSaveResult;
import com.tagnote.application.usertag.model.UserTagItemSaveStatus;
import com.tagnote.application.usertag.model.UserTagView;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.user.UserStatus;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.domain.usertag.service.UserTagService;
import com.tagnote.core.domain.usertag.service.UserTagSpec;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.artist.ArtistEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.SavedCatalogJpaRepository;
import com.tagnote.infrastructure.persistence.usertag.UserTagCollectionJpaTestConfiguration;
import com.tagnote.infrastructure.persistence.usertag.UserTagItemJpaRepository;
import org.assertj.core.api.ThrowableAssert;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/*
 * 실제 JPA/H2 위에서 컬렉션 쓰기 규칙을 검증한다. 사용자 잠금(ActiveUserWriteGuard)만 대역으로 둔다.
 */
@DataJpaTest
@ContextConfiguration(classes = UserTagCollectionJpaTestConfiguration.class)
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class UserTagItemTransactionalWriterTest {

    @Autowired
    private UserTagRepository userTagRepository;
    @Autowired
    private SavedCatalogJpaRepository savedCatalogRepository;
    @Autowired
    private UserTagItemJpaRepository userTagItemRepository;
    @Autowired
    private TrackJpaRepository trackRepository;
    @Autowired
    private AlbumJpaRepository albumRepository;
    @Autowired
    private ArtistJpaRepository artistRepository;
    @Autowired
    private TestEntityManager entityManager;

    private UserTagItemTransactionalWriter writer;
    private UserEntity owner;
    private UserEntity other;

    @BeforeEach
    void setUp() {
        ActiveUserWriteGuard guard = mock(ActiveUserWriteGuard.class);
        when(guard.lock(anyLong())).thenAnswer(invocation ->
                entityManager.find(UserEntity.class, invocation.getArgument(0, Long.class)));
        writer = new UserTagItemTransactionalWriter(
                guard, userTagRepository, new UserTagService(userTagRepository),
                savedCatalogRepository, userTagItemRepository, trackRepository, albumRepository, artistRepository
        );
        owner = persistUser("owner");
        other = persistUser("other");
    }

    @Test
    void 기존_태그_2개와_신규_태그_1개에_한번에_저장하면_저장_카탈로그_1건과_연결_3건과_메모_1개를_만든다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagEntity night = tag(owner, "밤");
        TrackEntity track = persistTrack();

        UserTagItemSaveResult result = writer.save(
                command(List.of(commute.getUserTagId(), night.getUserTagId()),
                        List.of(new UserTagSpec("비밀", UserTagVisibility.PRIVATE)), "좋은 곡"),
                trackSubject(track)
        );

        assertThat(savedCatalogRepository.count()).isEqualTo(1L);
        assertThat(userTagItemRepository.count()).isEqualTo(3L);
        assertThat(result.memo()).isEqualTo("좋은 곡");
        assertThat(result.userTags()).extracting(SavedUserTag::name).containsExactly("출근길", "밤", "비밀");
        assertThat(result.userTags()).extracting(SavedUserTag::result)
                .containsOnly(UserTagItemSaveStatus.CREATED);
        assertThat(result.userTags()).extracting(SavedUserTag::visibility).containsExactly(
                UserTagVisibility.PUBLIC, UserTagVisibility.PUBLIC, UserTagVisibility.PRIVATE
        );
        SavedCatalogEntity saved = savedCatalogRepository.findById(result.savedCatalogId()).orElseThrow();
        assertThat(saved.getSubjectType()).isEqualTo(SavedCatalogSubjectType.TRACK);
        assertThat(saved.getSubjectId()).isEqualTo(track.getTrackId());
    }

    @Test
    void 같은_태그에_다시_저장하면_ALREADY_SAVED이고_memo가_없으면_기존_메모를_유지한다() {
        UserTagEntity commute = tag(owner, "출근길");
        TrackEntity track = persistTrack();
        UserTagItemSaveResult first = writer.save(command(List.of(commute.getUserTagId()), List.of(), "처음"),
                trackSubject(track));

        UserTagItemSaveResult again = writer.save(command(List.of(commute.getUserTagId()), List.of(), null),
                trackSubject(track));

        assertThat(again.savedCatalogId()).isEqualTo(first.savedCatalogId());
        assertThat(again.memo()).isEqualTo("처음");
        assertThat(again.userTags()).extracting(SavedUserTag::result)
                .containsExactly(UserTagItemSaveStatus.ALREADY_SAVED);
        assertThat(userTagItemRepository.count()).isEqualTo(1L);
    }

    @Test
    void 다시_저장할때_memo를_주면_메모를_교체하고_빈_문자열이면_지운다() {
        UserTagEntity commute = tag(owner, "출근길");
        TrackEntity track = persistTrack();
        writer.save(command(List.of(commute.getUserTagId()), List.of(), "처음"), trackSubject(track));

        assertThat(writer.save(command(List.of(commute.getUserTagId()), List.of(), "교체"), trackSubject(track))
                .memo()).isEqualTo("교체");
        assertThat(writer.save(command(List.of(commute.getUserTagId()), List.of(), ""), trackSubject(track))
                .memo()).isNull();
    }

    @Test
    void 이미_저장한_카탈로그를_새_태그에_저장하면_저장_카탈로그를_재사용하고_연결만_추가한다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagEntity night = tag(owner, "밤");
        TrackEntity track = persistTrack();
        UserTagItemSaveResult first = writer.save(command(List.of(commute.getUserTagId()), List.of(), "메모"),
                trackSubject(track));

        UserTagItemSaveResult second = writer.save(
                command(List.of(commute.getUserTagId(), night.getUserTagId()), List.of(), null),
                trackSubject(track)
        );

        assertThat(second.savedCatalogId()).isEqualTo(first.savedCatalogId());
        assertThat(second.memo()).isEqualTo("메모");
        assertThat(second.userTags()).extracting(SavedUserTag::result).containsExactly(
                UserTagItemSaveStatus.ALREADY_SAVED, UserTagItemSaveStatus.CREATED
        );
        assertThat(savedCatalogRepository.count()).isEqualTo(1L);
        assertThat(userTagItemRepository.count()).isEqualTo(2L);
    }

    @Test
    void 신규_태그명이_내_기존_태그명이면_재사용하고_visibility를_바꾸지_않는다() {
        UserTagEntity commute = tag(owner, "출근길");
        TrackEntity track = persistTrack();

        UserTagItemSaveResult result = writer.save(
                command(List.of(commute.getUserTagId()), List.of(new UserTagSpec("출근길", UserTagVisibility.PRIVATE)), null),
                trackSubject(track)
        );

        assertThat(result.userTags()).hasSize(1);
        assertThat(result.userTags().get(0).userTagId()).isEqualTo(commute.getUserTagId());
        assertThat(result.userTags().get(0).visibility()).isEqualTo(UserTagVisibility.PUBLIC);
        assertThat(userTagRepository.count()).isEqualTo(1L);
    }

    @Test
    void Album도_저장_카탈로그로_저장한다() {
        UserTagEntity tag = tag(owner, "정주행");
        AlbumEntity album = entityManager.persistAndFlush(AlbumEntity.create("album", "album-" + UUID.randomUUID(), 2026));

        UserTagItemSaveResult result = writer.save(
                command(List.of(tag.getUserTagId()), List.of(), null),
                new SavedCatalogSubject(SavedCatalogSubjectType.ALBUM, album.getAlbumId())
        );

        SavedCatalogEntity saved = savedCatalogRepository.findById(result.savedCatalogId()).orElseThrow();
        assertThat(saved.getSubjectType()).isEqualTo(SavedCatalogSubjectType.ALBUM);
        assertThat(saved.getSubjectId()).isEqualTo(album.getAlbumId());
    }

    @Test
    void Artist도_저장_카탈로그로_저장하고_다시_저장하면_재사용한다() {
        UserTagEntity tag = tag(owner, "최애");
        UserTagEntity another = tag(owner, "공연");
        ArtistEntity artist = entityManager.persistAndFlush(
                ArtistEntity.create("artist", "artist-" + UUID.randomUUID(), "https://img/artist"));
        SavedCatalogSubject subject = new SavedCatalogSubject(SavedCatalogSubjectType.ARTIST, artist.getArtistId());

        UserTagItemSaveResult first = writer.save(command(List.of(tag.getUserTagId()), List.of(), "memo"), subject);
        UserTagItemSaveResult again = writer.save(
                command(List.of(tag.getUserTagId(), another.getUserTagId()), List.of(), null), subject);

        SavedCatalogEntity saved = savedCatalogRepository.findById(first.savedCatalogId()).orElseThrow();
        assertThat(saved.getSubjectType()).isEqualTo(SavedCatalogSubjectType.ARTIST);
        assertThat(saved.getSubjectId()).isEqualTo(artist.getArtistId());
        assertThat(again.savedCatalogId()).isEqualTo(first.savedCatalogId());
        assertThat(again.memo()).isEqualTo("memo");
        assertThat(again.userTags()).extracting(SavedUserTag::result)
                .containsExactly(UserTagItemSaveStatus.ALREADY_SAVED, UserTagItemSaveStatus.CREATED);
        assertThat(savedCatalogRepository.count()).isEqualTo(1L);
    }

    @Test
    void 없는_Artist_PK로는_저장하지_않고_ARTIST_NOT_FOUND다() {
        UserTagEntity tag = tag(owner, "최애");

        assertCode(() -> writer.save(command(List.of(tag.getUserTagId()), List.of(), null),
                        new SavedCatalogSubject(SavedCatalogSubjectType.ARTIST, 999_999L)),
                ExceptionCode.ARTIST_NOT_FOUND);
    }

    @Test
    void 타인_태그를_지정하면_USER_TAG_ACCESS_DENIED이고_데이터를_바꾸지_않는다() {
        UserTagEntity othersTag = tag(other, "남의 태그");
        TrackEntity track = persistTrack();
        long tagCount = userTagRepository.count();

        assertCode(() -> writer.save(
                command(List.of(othersTag.getUserTagId()), List.of(new UserTagSpec("새 태그", null)), "메모"),
                trackSubject(track)
        ), ExceptionCode.USER_TAG_ACCESS_DENIED);

        assertThat(userTagRepository.count()).isEqualTo(tagCount);
        assertThat(savedCatalogRepository.count()).isZero();
        assertThat(userTagItemRepository.count()).isZero();
    }

    @Test
    void 없는_태그_ID를_지정하면_USER_TAG_NOT_FOUND다() {
        assertCode(() -> writer.save(command(List.of(999999L), List.of(), null), trackSubject(persistTrack())),
                ExceptionCode.USER_TAG_NOT_FOUND);
        assertThat(savedCatalogRepository.count()).isZero();
    }

    @Test
    void 저장_SELECT_수는_지정한_태그_수에_비례하지_않는다() {
        UserTagEntity first = tag(owner, "1");
        UserTagEntity second = tag(owner, "2");
        UserTagEntity third = tag(owner, "3");
        TrackEntity oneTagTrack = persistTrack();
        TrackEntity threeTagTrack = persistTrack();
        writer.save(command(List.of(first.getUserTagId()), List.of(), null), trackSubject(persistTrack()));
        entityManager.flush();

        long oneTagStatements = statementsOf(() -> writer.save(
                command(List.of(first.getUserTagId()), List.of(), null), trackSubject(oneTagTrack)));
        long threeTagStatements = statementsOf(() -> writer.save(
                command(List.of(first.getUserTagId(), second.getUserTagId(), third.getUserTagId()), List.of(), null),
                trackSubject(threeTagTrack)));

        // 차이는 추가 연결 INSERT 2건뿐이다.
        assertThat(threeTagStatements - oneTagStatements).isEqualTo(2L);
    }

    @Test
    void 메모를_한번_수정하면_이_카탈로그가_담긴_모든_태그에서_같은_메모가_보인다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagEntity night = tag(owner, "밤");
        TrackEntity track = persistTrack();
        UserTagItemSaveResult saved = writer.save(
                command(List.of(commute.getUserTagId(), night.getUserTagId()), List.of(), "처음"), trackSubject(track));

        SavedCatalogView view = writer.updateMemo(owner.getUserId(), saved.savedCatalogId(), "수정");
        entityManager.flush();
        entityManager.clear();

        assertThat(view.memo()).isEqualTo("수정");
        assertThat(userTagItemRepository.findItem(commute.getUserTagId(), saved.savedCatalogId()).orElseThrow()
                .getSavedCatalog().getMemo()).isEqualTo("수정");
        assertThat(userTagItemRepository.findItem(night.getUserTagId(), saved.savedCatalogId()).orElseThrow()
                .getSavedCatalog().getMemo()).isEqualTo("수정");
    }

    @Test
    void 타인의_저장_카탈로그_메모는_수정할수없고_없는_ID는_SAVED_CATALOG_NOT_FOUND다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagItemSaveResult saved = writer.save(command(List.of(commute.getUserTagId()), List.of(), "원본"),
                trackSubject(persistTrack()));

        assertCode(() -> writer.updateMemo(other.getUserId(), saved.savedCatalogId(), "변조"),
                ExceptionCode.SAVED_CATALOG_ACCESS_DENIED);
        assertCode(() -> writer.updateMemo(owner.getUserId(), 999999L, "없음"),
                ExceptionCode.SAVED_CATALOG_NOT_FOUND);
        assertThat(savedCatalogRepository.findById(saved.savedCatalogId()).orElseThrow().getMemo()).isEqualTo("원본");
    }

    @Test
    void 다른_태그_연결이_남아있으면_태그에서_제거해도_저장_카탈로그와_메모를_유지한다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagEntity night = tag(owner, "밤");
        UserTagItemSaveResult saved = writer.save(
                command(List.of(commute.getUserTagId(), night.getUserTagId()), List.of(), "메모"),
                trackSubject(persistTrack()));

        writer.removeItem(owner.getUserId(), commute.getUserTagId(), saved.savedCatalogId());
        entityManager.flush();
        entityManager.clear();

        assertThat(userTagItemRepository.findUserTagIdsBySavedCatalogId(saved.savedCatalogId()))
                .containsExactly(night.getUserTagId());
        assertThat(savedCatalogRepository.findById(saved.savedCatalogId()).orElseThrow().getMemo()).isEqualTo("메모");
    }

    @Test
    void 마지막_태그에서_제거하면_저장_카탈로그와_메모도_삭제한다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagItemSaveResult saved = writer.save(command(List.of(commute.getUserTagId()), List.of(), "메모"),
                trackSubject(persistTrack()));

        writer.removeItem(owner.getUserId(), commute.getUserTagId(), saved.savedCatalogId());
        entityManager.flush();
        entityManager.clear();

        assertThat(userTagItemRepository.count()).isZero();
        assertThat(savedCatalogRepository.findById(saved.savedCatalogId())).isEmpty();
        assertThat(userTagRepository.findById(commute.getUserTagId())).isPresent();
    }

    @Test
    void 타인_태그에서는_제거할수없고_태그에_없는_항목은_USER_TAG_ITEM_NOT_FOUND다() {
        UserTagEntity commute = tag(owner, "출근길");
        UserTagEntity night = tag(owner, "밤");
        UserTagItemSaveResult saved = writer.save(command(List.of(commute.getUserTagId()), List.of(), null),
                trackSubject(persistTrack()));

        assertCode(() -> writer.removeItem(other.getUserId(), commute.getUserTagId(), saved.savedCatalogId()),
                ExceptionCode.USER_TAG_ACCESS_DENIED);
        assertCode(() -> writer.removeItem(owner.getUserId(), night.getUserTagId(), saved.savedCatalogId()),
                ExceptionCode.USER_TAG_ITEM_NOT_FOUND);
        assertCode(() -> writer.removeItem(owner.getUserId(), 999999L, saved.savedCatalogId()),
                ExceptionCode.USER_TAG_NOT_FOUND);
        assertThat(userTagItemRepository.count()).isEqualTo(1L);
    }

    @Test
    void 태그_visibility를_PRIVATE으로_바꾸고_이름을_바꾼다() {
        UserTagEntity commute = tag(owner, "출근길");

        UserTagView view = writer.updateUserTag(new UpdateUserTagCommand(
                owner.getUserId(), commute.getUserTagId(), "퇴근길", UserTagVisibility.PRIVATE));

        assertThat(view.name()).isEqualTo("퇴근길");
        assertThat(view.visibility()).isEqualTo(UserTagVisibility.PRIVATE);
    }

    @Test
    void 태그_이름이_내_다른_태그와_같으면_USER_TAG_NAME_DUPLICATED이고_자기_이름은_그대로_허용한다() {
        UserTagEntity commute = tag(owner, "출근길");
        tag(owner, "밤");
        tag(other, "남의 이름");

        assertCode(() -> writer.updateUserTag(new UpdateUserTagCommand(
                owner.getUserId(), commute.getUserTagId(), "밤", null)), ExceptionCode.USER_TAG_NAME_DUPLICATED);
        assertThat(writer.updateUserTag(new UpdateUserTagCommand(
                owner.getUserId(), commute.getUserTagId(), "출근길", null)).name()).isEqualTo("출근길");
        assertThat(writer.updateUserTag(new UpdateUserTagCommand(
                owner.getUserId(), commute.getUserTagId(), "남의 이름", null)).name()).isEqualTo("남의 이름");
    }

    @Test
    void 타인_태그는_수정할수없다() {
        UserTagEntity othersTag = tag(other, "남의 태그");

        assertCode(() -> writer.updateUserTag(new UpdateUserTagCommand(
                        owner.getUserId(), othersTag.getUserTagId(), null, UserTagVisibility.PRIVATE)),
                ExceptionCode.USER_TAG_ACCESS_DENIED);
        assertThat(userTagRepository.findById(othersTag.getUserTagId()).orElseThrow().getVisibility())
                .isEqualTo(UserTagVisibility.PUBLIC);
    }

    private long statementsOf(Runnable action) {
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        statistics.clear();
        action.run();
        entityManager.flush();
        return statistics.getPrepareStatementCount();
    }

    private void assertCode(ThrowableAssert.ThrowingCallable action, ExceptionCode code) {
        assertThatThrownBy(action)
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getExceptionCode())
                .isEqualTo(code);
    }

    private SaveUserTagItemCommand command(List<Long> userTagIds, List<UserTagSpec> newUserTags, String memo) {
        return new SaveUserTagItemCommand(owner.getUserId(), SavedCatalogSubjectType.TRACK, "spotify-id", memo,
                userTagIds, newUserTags);
    }

    private SavedCatalogSubject trackSubject(TrackEntity track) {
        return new SavedCatalogSubject(SavedCatalogSubjectType.TRACK, track.getTrackId());
    }

    private UserTagEntity tag(UserEntity tagOwner, String name) {
        return userTagRepository.saveAndFlush(UserTagEntity.create(tagOwner, name));
    }

    private UserEntity persistUser(String userKey) {
        return entityManager.persistAndFlush(UserEntity.builder()
                .userKey(userKey)
                .email(userKey + "@test.com")
                .nickname(userKey)
                .role(Role.ROLE_USER)
                .userStatus(UserStatus.ACTIVE)
                .build());
    }

    private TrackEntity persistTrack() {
        String suffix = UUID.randomUUID().toString();
        AlbumEntity album = entityManager.persistAndFlush(AlbumEntity.create("album-" + suffix, "album-" + suffix, 2026));
        return entityManager.persistAndFlush(TrackEntity.create(
                "track-" + suffix, "track-" + suffix, null, 1000, album
        ));
    }
}
