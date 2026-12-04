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
