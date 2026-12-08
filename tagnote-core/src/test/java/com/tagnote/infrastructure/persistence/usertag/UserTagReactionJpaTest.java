package com.tagnote.infrastructure.persistence.usertag;

import com.tagnote.application.comment.UserTagCommentCommandService;
import com.tagnote.application.comment.UserTagCommentQueryService;
import com.tagnote.application.comment.model.UserTagCommentPage;
import com.tagnote.application.comment.model.UserTagCommentThread;
import com.tagnote.application.comment.model.UserTagCommentView;
import com.tagnote.application.comment.model.UserTagReplyPage;
import com.tagnote.application.like.UserTagLikeQueryService;
import com.tagnote.application.like.UserTagLikeTransactionalWriter;
import com.tagnote.application.like.model.LikedCollectionCard;
import com.tagnote.application.like.model.LikedCollectionPage;
import com.tagnote.application.like.model.UserTagLikeStatus;
import com.tagnote.application.user.ActiveUserWriteGuard;
import com.tagnote.application.usertag.CollectionQueryService;
import com.tagnote.application.usertag.PublicUserTagGuard;
import com.tagnote.application.usertag.UserTagDeletionService;
import com.tagnote.application.usertag.model.CollectionCard;
import com.tagnote.application.usertag.model.CollectionCardPage;
import com.tagnote.application.usertag.model.CollectionOrderType;
import com.tagnote.core.common.CommonRedisTemplate;
import com.tagnote.core.domain.comment.UserTagCommentEntity;
import com.tagnote.core.domain.event.publisher.CommonEventPublisher;
import com.tagnote.core.domain.like.UserTagLikeEntity;
import com.tagnote.core.domain.notification.NotificationEntity;
import com.tagnote.core.domain.notification.NotificationType;
import com.tagnote.core.domain.notification.adaptor.NotificationAdaptor;
import com.tagnote.core.domain.notification.repository.NotificationRepository;
import com.tagnote.core.domain.notification.service.Notification;
import com.tagnote.core.domain.user.Role;
import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.user.UserStatus;
import com.tagnote.core.domain.user.repository.UserRepository;
import com.tagnote.core.domain.usertag.SavedCatalogEntity;
import com.tagnote.core.domain.usertag.SavedCatalogSubjectType;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagItemEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import com.tagnote.core.exception.CustomException;
import com.tagnote.core.exception.ExceptionCode;
import com.tagnote.domain.catalog.album.AlbumEntity;
import com.tagnote.domain.catalog.track.TrackEntity;
import com.tagnote.infrastructure.persistence.catalog.AlbumArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.AlbumJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.ArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackArtistJpaRepository;
import com.tagnote.infrastructure.persistence.catalog.TrackJpaRepository;
import com.tagnote.infrastructure.persistence.comment.UserTagCommentJpaRepository;
import com.tagnote.infrastructure.persistence.like.UserTagLikeJpaRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/*
 * COLLECTION-003: 태그 댓글·좋아요·태그 삭제의 제약, 좋아요 수, PRIVATE 숨김·복구, 삭제 cascade, 쿼리 수, 좋아요순 정렬.
 * 서비스는 Spring 프록시 없이 직접 만들어 테스트 트랜잭션 안에서 실행한다.
 */
@DataJpaTest
@ContextConfiguration(classes = UserTagReactionJpaTestConfiguration.class)
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class UserTagReactionJpaTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 12, 1, 12, 0);

    @MockBean
    private CommonRedisTemplate redis;

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserTagRepository userTagRepository;
    @Autowired
    private SavedCatalogJpaRepository savedCatalogRepository;
    @Autowired
    private UserTagItemJpaRepository userTagItemRepository;
    @Autowired
    private UserTagCommentJpaRepository commentRepository;
    @Autowired
    private UserTagLikeJpaRepository likeRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private TrackJpaRepository trackRepository;
    @Autowired
    private AlbumJpaRepository albumRepository;
    @Autowired
    private ArtistJpaRepository artistRepository;
    @Autowired
    private TrackArtistJpaRepository trackArtistRepository;
    @Autowired
    private AlbumArtistJpaRepository albumArtistRepository;
    @Autowired
    private TestEntityManager entityManager;

    private final List<Object> published = new ArrayList<>();
    private UserTagLikeTransactionalWriter likeWriter;
    private UserTagLikeQueryService likeQuery;
    private UserTagCommentCommandService commentCommand;
    private UserTagCommentQueryService commentQuery;
    private UserTagDeletionService deletion;
    private CollectionQueryService collectionQuery;
    private UserEntity owner;
    private UserEntity liker;

    @BeforeEach
    void setUp() {
        ActiveUserWriteGuard userGuard = new ActiveUserWriteGuard(userRepository);
        PublicUserTagGuard tagGuard = new PublicUserTagGuard(userTagRepository);
        CommonEventPublisher events = new CommonEventPublisher(published::add);
        collectionQuery = new CollectionQueryService(userTagRepository, userTagItemRepository,
                new CollectionPreviewQuery(entityManager.getEntityManager()), trackRepository, albumRepository,
                artistRepository, trackArtistRepository, albumArtistRepository);
        likeWriter = new UserTagLikeTransactionalWriter(userGuard, tagGuard, userTagRepository, likeRepository, events);
        likeQuery = new UserTagLikeQueryService(tagGuard, likeRepository, collectionQuery);
        commentCommand = new UserTagCommentCommandService(userGuard, tagGuard, commentRepository, events);
        commentQuery = new UserTagCommentQueryService(tagGuard, commentRepository);
        deletion = new UserTagDeletionService(userGuard, userTagRepository, userTagItemRepository,
                savedCatalogRepository, commentRepository, likeRepository, notificationRepository);
        owner = persistUser("owner");
        liker = persistUser("liker");
    }

    @Test
    void 좋아요는_원자적으로_증감하고_중복_좋아요와_없는_취소는_수를_바꾸지_않는다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();

        assertThat(likeWriter.like(liker.getUserId(), tagId)).isEqualTo(new UserTagLikeStatus(true, 1));
        clear();
        assertThat(likeWriter.like(liker.getUserId(), tagId)).isEqualTo(new UserTagLikeStatus(true, 1));
        clear();
        assertThat(storedLikeCount(tagId)).isEqualTo(1L);
        assertThat(likeRepository.count()).isEqualTo(1L);

        assertThat(likeWriter.unlike(liker.getUserId(), tagId)).isEqualTo(new UserTagLikeStatus(false, 0));
        clear();
        assertThat(likeWriter.unlike(liker.getUserId(), tagId)).isEqualTo(new UserTagLikeStatus(false, 0));
        clear();
        assertThat(storedLikeCount(tagId)).isZero();
        assertThat(likeRepository.count()).isZero();
    }

    @Test
    void 좋아요_수_감소는_0_미만으로_내려가지_않는다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();

        assertThat(userTagRepository.addLikeCount(tagId, -1)).isZero();
        clear();
        assertThat(storedLikeCount(tagId)).isZero();
    }

    @Test
    void 좋아요_수_증가는_PUBLIC_태그에서만_조건부로_반영된다() {
        Long publicTagId = persistTag(owner, "공개", UserTagVisibility.PUBLIC).getUserTagId();
        Long privateTagId = persistTag(owner, "비밀", UserTagVisibility.PRIVATE).getUserTagId();
        clear();

        assertThat(userTagRepository.increaseLikeCountIf(publicTagId, UserTagVisibility.PUBLIC)).isEqualTo(1);
        assertThat(userTagRepository.increaseLikeCountIf(privateTagId, UserTagVisibility.PUBLIC)).isZero();
        assertThat(userTagRepository.increaseLikeCountIf(999_999L, UserTagVisibility.PUBLIC)).isZero();
        clear();

        assertThat(storedLikeCount(publicTagId)).isEqualTo(1L);
        assertThat(storedLikeCount(privateTagId)).isZero();
    }

    @Test
    void 좋아요_전에_읽어_둔_태그의_공개_범위를_바꿔도_좋아요_수를_덮어쓰지_않는다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();
        UserTagEntity staleTag = userTagRepository.findById(tagId).orElseThrow();

        likeWriter.like(liker.getUserId(), tagId);
        staleTag.changeVisibility(UserTagVisibility.PRIVATE);
        clear();

        assertThat(storedLikeCount(tagId)).isEqualTo(1L);
        assertThat(userTagRepository.findById(tagId).orElseThrow().getVisibility()).isEqualTo(UserTagVisibility.PRIVATE);
    }

    @Test
    void DB_unique는_같은_사용자와_태그의_두번째_좋아요를_막는다() {
        UserTagEntity tag = persistTag(owner, "출근길", UserTagVisibility.PUBLIC);
        likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, tag));

        assertThatThrownBy(() -> likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, tag)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void FK는_좋아요가_남은_태그의_삭제를_막는다() {
        UserTagEntity liked = persistTag(owner, "좋아요", UserTagVisibility.PUBLIC);
        likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, liked));

        assertThatThrownBy(() -> {
            userTagRepository.delete(liked);
            userTagRepository.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void FK는_댓글이_남은_태그와_대댓글이_남은_부모_댓글의_삭제를_막는다() {
        UserTagEntity commented = persistTag(owner, "댓글", UserTagVisibility.PUBLIC);
        UserTagCommentEntity top = commentRepository.saveAndFlush(UserTagCommentEntity.create(commented, liker, "본문"));
        commentRepository.saveAndFlush(UserTagCommentEntity.reply(top, owner, "답글"));
        Long tagId = commented.getUserTagId();
        clear();

        assertThatThrownBy(() -> commentRepository.deleteTopLevelByUserTagId(tagId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 다른_사용자의_좋아요와_최상위_댓글만_소유자에게_알림을_발행한다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();

        likeWriter.like(owner.getUserId(), tagId);
        UserTagCommentView mine = commentCommand.create(owner.getUserId(), tagId, "내 댓글", null);
        assertThat(published).isEmpty();

        likeWriter.like(liker.getUserId(), tagId);
        likeWriter.like(liker.getUserId(), tagId);
        UserTagCommentView top = commentCommand.create(liker.getUserId(), tagId, "남의 댓글", null);
        commentCommand.create(liker.getUserId(), tagId, "답글", mine.commentId());
        commentCommand.create(liker.getUserId(), tagId, "답글2", top.commentId());

        assertThat(published).hasSize(2);
        assertThat(published).map(event -> ((NotificationAdaptor) event).getNotification())
                .extracting(Notification::getType, Notification::getContentId,
                        notification -> notification.getSubscriber().getUserId(),
                        notification -> notification.getPublisher().getUserId())
                .containsExactly(
                        tuple(NotificationType.LIKE, String.valueOf(tagId), owner.getUserId(), liker.getUserId()),
                        tuple(NotificationType.COMMENT, String.valueOf(tagId), owner.getUserId(), liker.getUserId())
                );
    }

    @Test
    void PRIVATE_태그는_소유자도_댓글과_좋아요를_쓰거나_조회할_수_없다() {
        Long tagId = persistTag(owner, "비밀", UserTagVisibility.PRIVATE).getUserTagId();
        clear();

        assertNotFound(() -> likeWriter.like(owner.getUserId(), tagId));
        assertNotFound(() -> likeWriter.unlike(owner.getUserId(), tagId));
        assertNotFound(() -> likeQuery.getStatus(owner.getUserId(), tagId));
        assertNotFound(() -> commentCommand.create(owner.getUserId(), tagId, "본문", null));
        assertNotFound(() -> commentQuery.getComments(tagId, owner.getUserId(), 0));
        assertNotFound(() -> commentQuery.countComments(tagId));
        assertNotFound(() -> likeWriter.like(liker.getUserId(), 999_999L));
    }

    @Test
    void PRIVATE으로_바꾸면_댓글과_좋아요를_숨기고_PUBLIC으로_되돌리면_복구한다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        link(userTagRepository.findById(tagId).orElseThrow(), saveTrack(owner, persistTrack(), null), BASE_TIME);
        clear();
        likeWriter.like(liker.getUserId(), tagId);
        UserTagCommentView comment = commentCommand.create(liker.getUserId(), tagId, "본문", null);
        clear();

        changeVisibility(tagId, UserTagVisibility.PRIVATE);
        assertThat(likeQuery.getLikedCollections(liker.getUserId(), 0).totalCount()).isZero();
        assertThat(likeQuery.getLikedCollections(liker.getUserId(), 0).collections()).isEmpty();
        assertThat(collectionQuery.getCollection(tagId, owner.getUserId(), 0).tag().likeCount()).isZero();
        assertNotFound(() -> commentQuery.getComments(tagId, liker.getUserId(), 0));
        assertThat(commentCommand.edit(liker.getUserId(), comment.commentId(), "수정").content()).isEqualTo("수정");
        assertThat(likeRepository.count()).isEqualTo(1L);
        assertThat(commentRepository.count()).isEqualTo(1L);
        assertThat(storedLikeCount(tagId)).isEqualTo(1L);

        changeVisibility(tagId, UserTagVisibility.PUBLIC);
        LikedCollectionPage restored = likeQuery.getLikedCollections(liker.getUserId(), 0);
        assertThat(restored.collections()).extracting(LikedCollectionCard::userTagId, LikedCollectionCard::likeCount)
                .containsExactly(tuple(tagId, 1L));
        assertThat(collectionQuery.getCollection(tagId, owner.getUserId(), 0).tag().likeCount()).isEqualTo(1L);
        assertThat(commentQuery.getComments(tagId, null, 0).comments()).hasSize(1);
    }

    @Test
    void PRIVATE_태그에서도_작성자는_자기_댓글을_수정하고_삭제하며_다른_사용자는_못_한다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();
        UserTagCommentView comment = commentCommand.create(liker.getUserId(), tagId, "본문", null);
        clear();
        changeVisibility(tagId, UserTagVisibility.PRIVATE);

        assertCode(() -> commentCommand.edit(owner.getUserId(), comment.commentId(), "남의 수정"),
                ExceptionCode.COMMENT_ACCESS_DENIED);
        assertThat(commentCommand.edit(liker.getUserId(), comment.commentId(), "수정").content()).isEqualTo("수정");
        commentCommand.remove(liker.getUserId(), comment.commentId());
        clear();

        assertThat(commentRepository.findById(comment.commentId())).get()
                .extracting(UserTagCommentEntity::isPosted).isEqualTo(false);
        assertNotFound(() -> commentCommand.create(liker.getUserId(), tagId, "새 댓글", null));
    }

    @Test
    void 대댓글은_같은_태그의_게시_상태_최상위_댓글에만_1단계로_단다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        Long otherTagId = persistTag(owner, "퇴근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();
        UserTagCommentView top = commentCommand.create(liker.getUserId(), tagId, "최상위", null);
        UserTagCommentView reply = commentCommand.create(owner.getUserId(), tagId, "답글", top.commentId());
        UserTagCommentView removed = commentCommand.create(liker.getUserId(), tagId, "지울 댓글", null);
        commentCommand.remove(liker.getUserId(), removed.commentId());
        clear();

        assertThat(reply.parentId()).isEqualTo(top.commentId());
        assertCode(() -> commentCommand.create(liker.getUserId(), tagId, "답글의 답글", reply.commentId()),
                ExceptionCode.INVALID_COMMENT_PARENT);
        assertCode(() -> commentCommand.create(liker.getUserId(), otherTagId, "다른 태그", top.commentId()),
                ExceptionCode.COMMENT_NOT_FOUND);
        assertCode(() -> commentCommand.create(liker.getUserId(), tagId, "지운 댓글에", removed.commentId()),
                ExceptionCode.COMMENT_NOT_FOUND);
        assertCode(() -> commentQuery.getReplies(tagId, reply.commentId(), null, 0), ExceptionCode.COMMENT_NOT_FOUND);
    }

    @Test
    void 작성자만_게시_상태_댓글을_수정하고_소프트_삭제한다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();
        UserTagCommentView comment = commentCommand.create(liker.getUserId(), tagId, "본문", null);
        clear();

        assertCode(() -> commentCommand.edit(owner.getUserId(), comment.commentId(), "남의 수정"),
                ExceptionCode.COMMENT_ACCESS_DENIED);
        assertCode(() -> commentCommand.remove(owner.getUserId(), comment.commentId()),
                ExceptionCode.COMMENT_ACCESS_DENIED);

        UserTagCommentView edited = commentCommand.edit(liker.getUserId(), comment.commentId(), "수정");
        assertThat(edited.content()).isEqualTo("수정");
        assertThat(edited.mine()).isTrue();
        commentCommand.remove(liker.getUserId(), comment.commentId());
        clear();

        assertThat(commentRepository.findById(comment.commentId())).get()
                .extracting(UserTagCommentEntity::isPosted).isEqualTo(false);
        assertCode(() -> commentCommand.edit(liker.getUserId(), comment.commentId(), "다시"),
                ExceptionCode.COMMENT_NOT_FOUND);
        assertCode(() -> commentCommand.remove(liker.getUserId(), comment.commentId()),
                ExceptionCode.COMMENT_NOT_FOUND);
        assertCode(() -> commentCommand.edit(liker.getUserId(), 999_999L, "없음"), ExceptionCode.COMMENT_NOT_FOUND);
    }

    @Test
    void 댓글_목록은_최신순이고_대댓글_수와_보이는_댓글_수를_준다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();
        UserTagCommentView first = commentCommand.create(liker.getUserId(), tagId, "첫 댓글", null);
        UserTagCommentView second = commentCommand.create(owner.getUserId(), tagId, "둘째 댓글", null);
        UserTagCommentView removedParent = commentCommand.create(liker.getUserId(), tagId, "지울 부모", null);
        commentCommand.create(owner.getUserId(), tagId, "답글1", first.commentId());
        UserTagCommentView removedReply = commentCommand.create(owner.getUserId(), tagId, "답글2", first.commentId());
        commentCommand.create(owner.getUserId(), tagId, "답글3", first.commentId());
        commentCommand.create(owner.getUserId(), tagId, "숨겨질 답글", removedParent.commentId());
        commentCommand.remove(owner.getUserId(), removedReply.commentId());
        commentCommand.remove(liker.getUserId(), removedParent.commentId());
        clear();
        setCommentCreatedAt(first.commentId(), BASE_TIME);
        setCommentCreatedAt(second.commentId(), BASE_TIME.plusMinutes(1));

        UserTagCommentPage page = commentQuery.getComments(tagId, liker.getUserId(), 0);
        UserTagReplyPage replies = commentQuery.getReplies(tagId, first.commentId(), null, 0);

        assertThat(page.totalCount()).isEqualTo(2L);
        assertThat(page.comments()).extracting(thread -> thread.comment().commentId(), UserTagCommentThread::replyCount,
                        thread -> thread.comment().mine())
                .containsExactly(tuple(second.commentId(), 0L, false), tuple(first.commentId(), 2L, true));
        assertThat(replies.replies()).extracting(UserTagCommentView::content).containsExactly("답글1", "답글3");
        assertThat(replies.totalCount()).isEqualTo(2L);
        // 최상위 2 + 게시 상태 답글 2. 지운 답글과 지운 부모의 답글은 세지 않는다.
        assertThat(commentQuery.countComments(tagId)).isEqualTo(4L);
    }

    @Test
    void 탈퇴한_사용자의_댓글과_좋아요는_유지되고_탈퇴한_사용자로_표시한다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();
        likeWriter.like(liker.getUserId(), tagId);
        commentCommand.create(liker.getUserId(), tagId, "본문", null);
        userRepository.findById(liker.getUserId()).orElseThrow().withdraw();
        clear();

        assertThat(commentQuery.getComments(tagId, null, 0).comments())
                .extracting(thread -> thread.comment().nickname()).containsExactly("탈퇴한 사용자");
        assertThat(storedLikeCount(tagId)).isEqualTo(1L);
        assertCode(() -> likeWriter.unlike(liker.getUserId(), tagId), ExceptionCode.ACCOUNT_WITHDRAWN);
    }

    @Test
    void 태그_삭제는_연결_데이터와_고아_저장_카탈로그와_그_태그의_알림만_지운다() {
        UserTagEntity target = persistTag(owner, "삭제", UserTagVisibility.PRIVATE);
        UserTagEntity kept = persistTag(owner, "유지", UserTagVisibility.PUBLIC);
        SavedCatalogEntity onlyInTarget = saveTrack(owner, persistTrack(), "고아 메모");
        SavedCatalogEntity shared = saveTrack(owner, persistTrack(), "공유 메모");
        link(target, onlyInTarget, BASE_TIME);
        link(target, shared, BASE_TIME);
        link(kept, shared, BASE_TIME);
        likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, target));
        likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, kept));
        UserTagCommentEntity top = commentRepository.saveAndFlush(UserTagCommentEntity.create(target, liker, "댓글"));
        commentRepository.saveAndFlush(UserTagCommentEntity.reply(top, owner, "답글"));
        UserTagCommentEntity keptComment = commentRepository.saveAndFlush(
                UserTagCommentEntity.create(kept, liker, "남는 댓글"));
        persistNotification(NotificationType.LIKE, String.valueOf(target.getUserTagId()));
        persistNotification(NotificationType.COMMENT, String.valueOf(target.getUserTagId()));
        NotificationEntity keptTagNotification = persistNotification(NotificationType.LIKE,
                String.valueOf(kept.getUserTagId()));
        NotificationEntity boardNotification = persistNotification(NotificationType.COMMENT,
                UUID.randomUUID().toString());
        Long targetId = target.getUserTagId();
        clear();

        deletion.delete(owner.getUserId(), targetId);
        entityManager.flush();
        clear();

        assertThat(userTagRepository.findById(targetId)).isEmpty();
        assertThat(userTagRepository.findById(kept.getUserTagId())).isPresent();
        assertThat(savedCatalogRepository.findById(onlyInTarget.getSavedCatalogId())).isEmpty();
        assertThat(savedCatalogRepository.findById(shared.getSavedCatalogId())).get()
                .extracting(SavedCatalogEntity::getMemo).isEqualTo("공유 메모");
        assertThat(userTagItemRepository.findAll()).extracting(item -> item.getUserTag().getUserTagId())
                .containsExactly(kept.getUserTagId());
        assertThat(likeRepository.findAll()).extracting(like -> like.getUserTag().getUserTagId())
                .containsExactly(kept.getUserTagId());
        assertThat(commentRepository.findAll()).extracting(UserTagCommentEntity::getUserTagCommentId)
                .containsExactly(keptComment.getUserTagCommentId());
        assertThat(notificationRepository.findAll()).extracting(NotificationEntity::getNotificationId)
                .containsExactlyInAnyOrder(keptTagNotification.getNotificationId(), boardNotification.getNotificationId());
    }

    @Test
    void 태그_삭제는_소유자만_할_수_있다() {
        Long tagId = persistTag(owner, "출근길", UserTagVisibility.PUBLIC).getUserTagId();
        clear();

        assertCode(() -> deletion.delete(liker.getUserId(), tagId), ExceptionCode.USER_TAG_ACCESS_DENIED);
        assertCode(() -> deletion.delete(owner.getUserId(), 999_999L), ExceptionCode.USER_TAG_NOT_FOUND);
        assertThat(userTagRepository.findById(tagId)).isPresent();
    }

    @Test
    void 좋아요한_컬렉션은_PUBLIC만_좋아요_최신순으로_카드_수와_무관한_쿼리로_반환한다() {
        List<Long> tagIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UserEntity tagOwner = persistUser("owner-" + i);
            UserTagEntity tag = persistTag(tagOwner, "tag-" + i, UserTagVisibility.PUBLIC);
            link(tag, saveTrack(tagOwner, persistTrack(), null), BASE_TIME.plusMinutes(i));
            UserTagLikeEntity like = likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, tag));
            setLikeCreatedAt(like.getUserTagLikeId(), BASE_TIME.plusMinutes(i));
            tagIds.add(tag.getUserTagId());
        }
        UserTagEntity hidden = persistTag(owner, "비밀", UserTagVisibility.PRIVATE);
        likeRepository.saveAndFlush(UserTagLikeEntity.of(liker, hidden));
        likeRepository.saveAndFlush(UserTagLikeEntity.of(owner, userTagRepository.findById(tagIds.get(0)).orElseThrow()));
        clear();
        Statistics statistics = statistics();
        statistics.clear();

        LikedCollectionPage page = likeQuery.getLikedCollections(liker.getUserId(), 0);

        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(4L);
        assertThat(page.totalCount()).isEqualTo(5L);
        assertThat(page.collections()).extracting(LikedCollectionCard::userTagId)
                .containsExactly(tagIds.get(4), tagIds.get(3), tagIds.get(2), tagIds.get(1), tagIds.get(0));
        assertThat(page.collections()).allSatisfy(card -> {
            assertThat(card.itemCount()).isEqualTo(1L);
            assertThat(card.previewItems()).hasSize(1);
        });
        assertThat(page.collections().get(0).likedAt()).isEqualTo(BASE_TIME.plusMinutes(4));
    }

    @Test
    void 좋아요순_정렬은_좋아요_수_desc이고_동률은_최신_저장순이다() {
        TrackEntity target = persistTrack();
        UserTagEntity olderTie = persistTag(owner, "동률-오래됨", UserTagVisibility.PUBLIC);
        UserTagEntity newerTie = persistTag(owner, "동률-최신", UserTagVisibility.PUBLIC);
        UserTagEntity popular = persistTag(owner, "인기", UserTagVisibility.PUBLIC);
        UserTagEntity hidden = persistTag(owner, "비밀", UserTagVisibility.PRIVATE);
        SavedCatalogEntity saved = saveTrack(owner, target, null);
        link(olderTie, saved, BASE_TIME);
        link(newerTie, saved, BASE_TIME.plusMinutes(1));
        link(popular, saved, BASE_TIME.minusDays(1));
        link(hidden, saved, BASE_TIME.plusMinutes(2));
        userTagRepository.addLikeCount(olderTie.getUserTagId(), 2);
        userTagRepository.addLikeCount(newerTie.getUserTagId(), 2);
        userTagRepository.addLikeCount(popular.getUserTagId(), 5);
        userTagRepository.addLikeCount(hidden.getUserTagId(), 9);
        clear();

        CollectionCardPage byLike = collectionQuery.getCollections(
                SavedCatalogSubjectType.TRACK, target.getSpotifyId(), CollectionOrderType.LIKE, 0);
        CollectionCardPage bySavedAt = collectionQuery.getCollections(
                SavedCatalogSubjectType.TRACK, target.getSpotifyId(), CollectionOrderType.SAVED_AT, 0);

        assertThat(byLike.collections()).extracting(CollectionCard::name, CollectionCard::likeCount)
                .containsExactly(tuple("인기", 5L), tuple("동률-최신", 2L), tuple("동률-오래됨", 2L));
        assertThat(byLike.totalCount()).isEqualTo(3L);
        assertThat(bySavedAt.collections()).extracting(CollectionCard::name)
                .containsExactly("동률-최신", "동률-오래됨", "인기");
    }

    private void assertNotFound(ThrowingCallable call) {
        assertCode(call, ExceptionCode.USER_TAG_NOT_FOUND);
    }

    private void assertCode(ThrowingCallable call, ExceptionCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getExceptionCode())
                .isEqualTo(code);
    }

    private void clear() {
        entityManager.flush();
        entityManager.clear();
    }

    private long storedLikeCount(Long tagId) {
        return entityManager.getEntityManager()
                .createQuery("select t.likeCount from UserTagEntity t where t.userTagId = :id", Long.class)
                .setParameter("id", tagId)
                .getSingleResult();
    }

    private void changeVisibility(Long tagId, UserTagVisibility visibility) {
        userTagRepository.findById(tagId).orElseThrow().changeVisibility(visibility);
        clear();
    }

    private Statistics statistics() {
        return entityManager.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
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

    private UserTagEntity persistTag(UserEntity tagOwner, String name, UserTagVisibility visibility) {
        return userTagRepository.saveAndFlush(UserTagEntity.create(tagOwner, name, visibility));
    }

    private TrackEntity persistTrack() {
        String suffix = UUID.randomUUID().toString();
        AlbumEntity album = entityManager.persistAndFlush(AlbumEntity.create("album-" + suffix, "album-" + suffix, 2026));
        return entityManager.persistAndFlush(TrackEntity.create("track-" + suffix, "track-" + suffix, null, 1000, album));
    }

    private SavedCatalogEntity saveTrack(UserEntity savedOwner, TrackEntity track, String memo) {
        return savedCatalogRepository.saveAndFlush(SavedCatalogEntity.forTrack(savedOwner, track, memo));
    }

    private void link(UserTagEntity tag, SavedCatalogEntity saved, LocalDateTime savedAt) {
        UserTagItemEntity item = userTagItemRepository.saveAndFlush(UserTagItemEntity.of(tag, saved));
        entityManager.getEntityManager()
                .createNativeQuery("update user_tag_item set created_at = :createdAt where user_tag_item_id = :id")
                .setParameter("createdAt", savedAt)
                .setParameter("id", item.getUserTagItemId())
                .executeUpdate();
    }

    private void setLikeCreatedAt(Long likeId, LocalDateTime createdAt) {
        entityManager.getEntityManager()
                .createNativeQuery("update user_tag_like set created_at = :createdAt where user_tag_like_id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", likeId)
                .executeUpdate();
    }

    private void setCommentCreatedAt(Long commentId, LocalDateTime createdAt) {
        entityManager.getEntityManager()
                .createNativeQuery("update user_tag_comment set created_at = :createdAt where user_tag_comment_id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", commentId)
                .executeUpdate();
    }

    private NotificationEntity persistNotification(NotificationType type, String contentId) {
        return entityManager.persistAndFlush(NotificationEntity.builder()
                .publisher(liker)
                .subscriber(owner)
                .type(type)
                .contentId(contentId)
                .isRead(false)
                .build());
    }
}
