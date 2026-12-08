# COLLECTION-003 · 댓글·좋아요·알림을 태그로 이전, 태그 삭제

- 2026-12-04 Human Review 승인 및 active 저장(사용자 요청으로 004·005와 함께 미리 작성). 구현은 사용자 착수 지시로 새 세션에서 시작한다(미착수).
- 선행: COLLECTION-002 완료. 002 구현 결과에 따라 아래 "착수 전 재확인"을 먼저 수행한다.

## Context

ADR-039에 따라 댓글·좋아요·알림의 대상은 Board가 아니라 태그(컬렉션)다. 현재 구조는 다음과 같다.
- **댓글** `comments`: `board_id` FK, 대댓글 1단계(`parent_id`), `status` 소프트 삭제. API는 `/api/comments/{boardId}/{page}`, `/count/{boardId}`, `/replies...`
- **좋아요** `board_like`: `UNIQUE(user_id, board_id)`, 비정규화 `board.like_count`와 인덱스. API는 `/api/boards/{boardId}/likes`, `/api/users/me/liked-boards`
- **알림** `notification`: `type`은 COMMENT|LIKE, 대상은 문자열 `contentId`(boardId), SSE 전송.

이를 태그 대상으로 옮기고 태그 삭제 정책을 정한다. Board 쪽 댓글·좋아요는 004까지 그대로 동작해야 한다.

## 사용자 결정 (2026-12-04, 추천안 전부 수용)

1. **새 테이블:** `user_tag_comment`, `user_tag_like`를 추가한다. 기존 `comments`/`board_like`는 그대로 두고 004에서 제거한다. 개발 DB는 재생성하며 데이터 이관은 없다.
2. **대상 태그:** PUBLIC 태그만 댓글·좋아요를 받는다. PRIVATE은 소유자 포함 누구도 쓸 수 없다.
3. **내 태그 좋아요:** 허용한다. 자기 행동에는 알림을 보내지 않는다.
4. **PRIVATE 전환:** PUBLIC→PRIVATE으로 바꾸면 기존 댓글·좋아요는 삭제하지 않고 숨긴다. 숨긴 동안 다른 사용자의 "좋아요한 컬렉션" 목록에서도 빠지고, 다시 PUBLIC으로 바꾸면 복구된다.
5. **좋아요 수:** `user_tag.like_count`(NOT NULL, 기본 0)에 비정규화하고 정렬 인덱스를 둔다. 증감은 원자적 UPDATE(`like_count = like_count ± 1`)로 하고, unique 위반 시 증가하지 않는다.
6. **좋아요순 정렬:** 002의 카탈로그별 공개 컬렉션 목록에 `order-type=SAVED_AT|LIKE`(기본 SAVED_AT)를 추가한다. LIKE 정렬의 동률은 최신 저장순으로 깬다.
7. **댓글 구조:** 기존 규칙을 유지한다(대댓글 1단계, 소프트 삭제, 작성자 수정). 기존 `CommentEntity` 규칙과 테스트를 참고해 재사용 가능한 부분은 재사용한다.
8. **알림:** COMMENT·LIKE 타입을 유지하고 `contentId`는 태그 ID다. 알림 종류 확장은 범위 밖이다.
9. **태그 삭제:** 하드 삭제한다. 태그, 연결 항목(`user_tag_item`), 댓글, 좋아요, 관련 알림을 함께 지운다. 다른 태그에 남지 않은 `saved_catalog`(와 메모)는 001 규칙대로 지운다.
10. **삭제된 태그의 알림:** 함께 삭제한다.
11. **남이 좋아요한 태그:** 소유자는 그대로 삭제할 수 있다.
12. **탈퇴 사용자:** 댓글·좋아요를 유지하고 "탈퇴한 사용자"로 표시한다(ADR-016).
13. **API 경로:** 태그 하위 경로를 쓴다.

## 범위

### 데이터
- **`user_tag_comment`:** `user_tag_comment_id`, `user_tag_id` FK, `user_id` FK, `parent_id`(self FK, 1단계), `content`, `status`, `created_at`/`updated_at`. index `(user_tag_id, parent_id, created_at)`.
- **`user_tag_like`:** `user_tag_like_id`, `user_id` FK, `user_tag_id` FK, `created_at`. `UNIQUE(user_id, user_tag_id)`, index `(user_id, created_at)`.
- **`user_tag.like_count`:** NOT NULL default 0, index.
- `init_schema.sql`, Entity, `migrations/COLLECTION-003.md`(Oracle DDL)에 반영한다.

### 패키지 배치 (2026-12-04 사용자 결정)
- 댓글·좋아요는 기존처럼 독립 도메인에 둔다. 대상만 태그로 바꾼다.
  - 새 Entity: `core/domain/comment`에 `UserTagCommentEntity`, `core/domain/like`에 `UserTagLikeEntity`
  - 같은 방식으로 `application/comment`·`application/like`, `infrastructure/persistence/...`, `api/domain/comment`·`api/domain/like`에 둔다.
- 의존은 comment·like → usertag 한 방향으로만 둔다. usertag 도메인은 comment·like를 모른다.
  - 예외: 태그 삭제를 조율하는 application 서비스는 comment·like의 bulk delete Repository를 호출한다.
- URL은 리소스 관계를 따라 태그 하위로 두고, 코드는 기능 책임을 따른다. 기존 `LikeController`의 `/boards/{boardId}/likes`와 같은 방식이다.
- Controller는 001 `UserTagController`처럼 클래스에 `@RequestMapping("/api")`를 두고, 메서드마다 전체 경로를 적는다. 댓글 Controller가 `/user-tags/{id}/comments...`와 `/user-tag-comments/{commentId}` 두 경로를 다루기 때문이다.
- 004에서는 같은 패키지의 Board용 클래스만 삭제한다.

### API (모두 `/api`)
| Method | Path | 인증 | 내용 |
| --- | --- | --- | --- |
| GET | `/user-tags/{id}/comments?page=` | 공개 | 최상위 댓글 페이지 (0-based, 기존 크기 따름) |
| GET | `/user-tags/{id}/comments/{commentId}/replies?page=` | 공개 | 대댓글 |
| GET | `/user-tags/{id}/comments/count` | 공개 | 댓글 수 |
| POST | `/user-tags/{id}/comments` | USER | `{content, parentId?}` |
| PATCH | `/user-tag-comments/{commentId}` | USER(작성자) | 수정 |
| DELETE | `/user-tag-comments/{commentId}` | USER(작성자) | 소프트 삭제 |
| POST / DELETE | `/user-tags/{id}/likes` | USER | 좋아요 / 취소 (멱등) |
| GET | `/user-tags/{id}/likes/me` | USER | 내 좋아요 여부 |
| GET | `/users/me/liked-collections?page=` | USER | 좋아요한 PUBLIC 컬렉션, 좋아요 최신순, 002 카드 형태 재사용 |
| DELETE | `/user-tags/{id}` | USER(소유자) | 태그 하드 삭제 |

- **응답 범위:** 002의 컬렉션 상세·카드 응답에 `likeCount`를 추가한다. 로그인 사용자의 `liked` 여부는 상세 응답에만 둔다.
- **PRIVATE·없는 태그:** 댓글·좋아요 조회와 쓰기 모두 `USER_TAG_NOT_FOUND`로 응답한다. 002의 404 정책과 같다.
- **Board 쪽 API:** 댓글·좋아요·liked-boards API를 deprecated로 표시한다(동작 유지). 패턴은 `TrackApi`와 같다.

### 동시성·트랜잭션
- 좋아요: unique 제약을 최종 방어선으로 둔다. 중복 요청은 성공 응답으로 처리하고 카운트는 증가하지 않는다.
- 삭제: 행 잠금 순서를 `ActiveUserWriteGuard`(소유자) → 태그 순으로 정한다. 삭제 순서는 알림 → 좋아요 → 댓글(자식 먼저) → item → 고아 saved_catalog → 태그이고, bulk delete로 N+1을 피한다.
- 알림: 기존처럼 커밋 후 전송한다. 기존 `NotificationDelivery` 흐름을 확인해 재사용한다.

### 마지막 단계: visibility·삭제 누락 점검
- 태그를 읽는 모든 경로(002 점검 목록 + 댓글·좋아요·알림·liked-collections)에서 PRIVATE 숨김이 지켜지는지 확인한다.
- 삭제 후 남는 참조가 없는지 FK와 테스트로 확인한다.

## 범위 밖
Board 제거(004), Artist(005), 알림 종류 확장, 신고·차단.

## 착수 전 재확인 (미리 작성된 Plan)
- 002에서 실제 만든 API 경로·응답 DTO·쿼리 구조에 맞춰 `likeCount`·`order-type` 추가 위치를 조정한다.
- 기존 Comment/Like/Notification 코드와 ADR(016 등)을 다시 읽는다.
- Scope나 결정이 바뀌어야 하면 구현 전에 보고한다.

## 문서
- **ADR-040(태그 삭제·댓글·좋아요 정책):** 위 결정 2·4·9·10·11을 기록한다. 착수 시 작성한다.
- `server_spec.md`(§8, §16, §21), `api-contract.md`(tag-note-client worktree), `migrations/COLLECTION-003.md`, `progress.md`.

## 테스트
- 도메인: 댓글 1단계 제한, 상태 전이, 좋아요 Entity.
- JPA:
  - unique와 FK 제약
  - like_count 원자 증감, 중복 좋아요
  - PRIVATE 숨김과 복구
  - 삭제 cascade와 고아 saved_catalog 삭제
  - liked-collections의 쿼리 수 고정과 PRIVATE 제외
  - LIKE 정렬과 동률 처리
- 서비스: 알림 생성 조건(자기 행동 제외), 삭제 후 알림 제거.
- WebMvc: 인증 403, 작성자·소유자가 아닐 때 403, NOT_FOUND, validation 400.
- 기존 Board 댓글·좋아요 테스트는 그대로 통과해야 한다.

## 검증 (사용자 실행)
```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

## 구현 기록 (2026-12-04)

상태: 완료(2026-12-04). Claude는 Gradle과 `verify.sh`를 실행하지 않았고 정적 검사로 `git diff --check`만 했다.

### Plan과 다른 점·추가한 것
- 댓글 응답에 `mine`과 `updatedAt`을 추가했다. Board의 "작성 가능 댓글 ID" API를 대체한다.
- 최상위 목록은 대댓글 본문을 넣지 않고 `replyCount`만 준다. 본문은 대댓글 API로 조회한다.
- 좋아요·취소·상태 응답은 `{liked, likeCount}`다.
- liked-collections 카드는 카탈로그 문맥이 없어 `memo`·`savedAt` 대신 `likedAt`을 준다.
- 인덱스 `idx_user_tag_like_tag`, `idx_user_tag_comment_parent`를 추가했다. 삭제 bulk delete와 FK 검사에 쓴다.
- 오류 코드 `COMMENT_ACCESS_DENIED`(403)와 `INVALID_COMMENT_PARENT`(400)를 추가했다.
- 댓글 본문은 최대 255자다.
- 댓글 수는 "보이는 댓글"만 센다. 지운 최상위 댓글의 대댓글은 제외한다.
- 댓글 알림은 기존 Board 규칙처럼 다른 사용자의 최상위 댓글에만 보낸다.
- 상세 응답에 `liked`를 두지 않는다. Plan의 "응답 범위" 결정을 사용자가 바꿨다(2026-12-04): 클라이언트가 상세 API와 `GET .../likes/me`를 따로 호출한다.

### visibility 점검 (마지막 단계)
| 경로 | PRIVATE 처리 | 근거 |
| --- | --- | --- |
| 카탈로그별 컬렉션 목록·count (SAVED_AT·LIKE) | PUBLIC만 | 002 쿼리 조건, LIKE 쿼리도 같은 조건 |
| 컬렉션 상세 | 소유자만, `likeCount=0` | `getVisibleLikeCount` |
| 댓글 목록·대댓글·count·작성 | 소유자 포함 `USER_TAG_NOT_FOUND` | `PublicUserTagGuard.get/lock` |
| 댓글 수정·삭제 | 작성자는 PRIVATE이어도 허용(사용자 결정). 목록에서는 계속 숨김 | `getWritableComment`는 댓글 행만 잠금 |
| 좋아요·취소·상태 | `USER_TAG_NOT_FOUND` | `PublicUserTagGuard` |
| liked-collections 목록·count | PUBLIC만, PUBLIC으로 돌아오면 다시 보임 | `findLikedCollections(visibility)` |
| 알림 | PRIVATE 전환 후 새 알림 없음(쓰기 차단). 기존 알림은 소유자 본인 것이라 유지 | 쓰기 경로 guard |
| 내 태그 목록·태그 수정·삭제 | 소유자 전용, PRIVATE 포함 | 001 정책 유지 |
| Board `userTagNameList` | 미수정 | 002에서 사용자가 004 제거로 해소하기로 결정 |

### 삭제 누락 점검
- `user_tag`를 참조하는 FK: `user_tag_item`, `board_user_tag`, `user_tag_comment`, `user_tag_like`.
- `UserTagDeletionService`는 `board_user_tag`를 제외한 셋을 지운다.
- `board_user_tag`는 004에서 Board와 함께 제거된다. 오픈 전 소스이므로 003~004 사이의 공백 기간은 고려하지 않고 처리하지 않는다(2026-12-04 사용자 확인).
- 테스트 `UserTagReactionJpaTest`는 다음을 확인한다:
  - 항목·댓글·좋아요·알림 삭제
  - 고아 `saved_catalog` 삭제와 다른 태그에 남은 `saved_catalog` 보존
  - 다른 사용자 태그의 삭제 거부

### 협의 결과 (2026-12-04 사용자 결정)
1. 비동기 알림 경합으로 남은 알림(삭제된 태그를 가리킴)은 정리하지 않고 그대로 둔다. 코드 변경은 없다.
2. "Plan과 다른 점"의 추가 사항을 승인했다.
3. 댓글 작성자는 PRIVATE 태그에서도 자기 댓글을 수정·삭제할 수 있다. `UserTagCommentCommandService.getWritableComment`를 바꾸고 JPA 테스트를 추가했다.
4. 태그 행 잠금 범위를 줄였다. 태그 삭제만 `FOR UPDATE`를 쓴다. 좋아요는 PUBLIC 조건부 원자 UPDATE와 unique로 처리하고, 댓글 작성은 잠금 없이 확인하며, 댓글 수정·삭제는 댓글 행만 잠근다. 이 과정에서 기존 잠재 버그를 함께 고쳤다: 태그 이름·visibility 변경이 읽어 둔 옛 `like_count`를 덮어쓸 수 있었다. `UserTagEntity`에 `@DynamicUpdate`를 붙여 막았다. 남는 경합은 ADR-040 Consequence에 적었다. JPA 테스트 2개를 추가했다.
5. 컬렉션 상세의 `liked`를 제거했다. 클라이언트가 좋아요 상태 API를 따로 호출한다. `CollectionController`의 like 의존과 `UserTagLikeQueryService.isLikedBy`도 함께 지웠다.

### 검증
- 1차 `./gradlew test`: tagnote-core 571개 중 2개 실패. 실패한 것은 `LikeJpaRepositoryTest` 2개다. 원인은 like 패키지에 추가한 `UserTagLikeEntity`가 가리키는 `UserTagEntity`를 테스트 설정이 스캔하지 않은 것이다. `LikeJpaTestConfiguration`의 EntityScan에 usertag 패키지를 추가했다.
- 2026-12-04: 수정 후 사용자가 테스트 결과를 확인했다고 전달했다. 명령별 출력은 받지 않았다. Oracle DDL(`migrations/COLLECTION-003.md`)의 실제 적용은 확인하지 않았다.
