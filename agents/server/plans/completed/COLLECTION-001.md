# COLLECTION-001 · 커스텀 태그 컬렉션 저장 기반 (Track/Album)

- 2026-12-02 Human Review 승인. ADR-039 작성, `progress.md` 로드맵 등록, `server_spec.md` §4.1에 전환 예정 안내 추가. 코드 구현은 사용자 착수 지시로 시작한다(미착수).
- 2026-12-03 사용자 정정: 메모는 태그별이 아니라 **카탈로그별**(사용자당 카탈로그 1개 메모)이다. 데이터 모델·API·수용 기준을 `saved_catalog` + `user_tag_item` 구조로 수정했다.

## Context

Tag·Board 기획을 핀터레스트형으로 바꾼다.

- 커스텀 태그(UserTag)는 핀터레스트 보드처럼 사용자 소유 **컬렉션**이 되고 공개/비공개를 가진다.
- 사용자는 Artist/Album/Track 화면의 `+`로 카탈로그를 **여러 태그에 동시에 저장**하고, 저장 시 간단한 메모를 남긴다. 메모가 `board.content`를 대체한다. 즉 글 작성 = 태그에 저장이다.
- 글 목록 = 이 카탈로그가 저장된 (공개) 태그 컬렉션 목록이다. 댓글·좋아요는 컬렉션 상세 화면에서 **태그 자체**에 단다.

현재 구조와의 차이(조사 결과):

- Board 1건(작성자, Track|Album, content)에 `board_user_tag`로 태그 N개가 붙는다. 태그는 글 작성의 부산물(find-or-create)이고 visibility·관리 API가 없다.
- Comment·Like·Notification(`contentId`)·File이 모두 `board_id`를 대상으로 한다.
- Artist는 독립 Catalog subject가 아니다. Track/Album import의 credit으로만 생성되고 `ArtistSelectionService`, enrichment `SubjectType.ARTIST`가 없다.

## 사용자 결정 (2026-12-02)

| 항목 | 결정 |
| --- | --- |
| 메모 단위 | (사용자, 카탈로그)마다 메모 1개. 여러 태그에 저장해도 메모는 하나이고, 수정하면 모든 태그에서 같은 메모가 보인다 (2026-12-03 정정) |
| 댓글 대상 | 컬렉션(태그) 자체 |
| 좋아요 | 댓글과 같은 대상(태그)으로 이전. 정렬·알림·마이페이지 목록 포함 |
| 데이터 | 운영 오픈 전이므로 개발 DB 재생성. 기존 Board 데이터 이관 없음 |
| Artist | 후속 마일스톤 |

## 전체 로드맵 (progress.md에 기록, 상세 Plan은 착수 시 작성)

| 순서 | 마일스톤 | 내용 |
| --- | --- | --- |
| 1 | **COLLECTION-001 (이 Plan)** | 태그 visibility, 저장 카탈로그(`saved_catalog`)와 카탈로그별 메모, 태그 연결(`user_tag_item`), 다중 저장·내 태그 목록·태그 수정·메모 수정·태그에서 항목 제거 API. Track/Album만 |
| 2 | COLLECTION-002 | 조회: 카탈로그별 공개 컬렉션 목록·건수(Board 목록/건수 대체), 컬렉션 상세(태그 정보 + 항목 페이지), 태그명 공개 조회의 visibility 반영 |
| 3 | COLLECTION-003 | Comment·Like·Notification 대상을 `board_id`에서 `user_tag_id`로 이전. 좋아요 수 정렬, 마이페이지 좋아요 컬렉션 목록, 태그 삭제 정책(댓글·좋아요 포함) |
| 4 | COLLECTION-004 | Board 제거: Board/BoardUserTag API·Entity·테이블, `board-user-tags/recent`, File의 `board_id` 처리 결정 |
| 5 | COLLECTION-005 | Artist 저장: Artist Catalog 선택(Spotify ID 기반 영속화) 경로와 항목 subject `ARTIST` 추가 |

순서 근거: 쓰기 모델을 먼저 만들고 Board는 마지막에 제거해 각 단계에서 기존 API가 동작하도록 점진 이전한다.

## ADR-039 (승인 시 작성) — 커스텀 태그 컬렉션

- **Decision**: UserTag는 사용자 소유 컬렉션이며 `visibility(PUBLIC|PRIVATE)`를 가진다. 메모는 (사용자, 카탈로그) 단위로 하나이고, 태그는 그 저장 카탈로그를 담는다. 저장 카탈로그 소유자 = 태그 소유자. 공개 조회는 PUBLIC 태그만 노출하고 PRIVATE은 소유자만 조회한다. Board는 컬렉션 항목으로 대체되고(제거는 COLLECTION-004), 댓글·좋아요 대상은 태그다(COLLECTION-003). Artist subject는 COLLECTION-005에서 허용한다.
- **대체/영향 ADR**: ADR-013(Board subject) 대체 예정. ADR-002/003의 owner-scoped `(user_id, name)` exact-name identity는 **유지**하고, "게시글에 연결되는 UserTag 소유자 = 작성자"는 "항목 작성자 = 태그 소유자"로 바뀐다. ADR-003의 공개 태그명 조회는 PUBLIC 태그만 대상으로 바뀐다(COLLECTION-002). ADR-016: 탈퇴 사용자의 PUBLIC 컬렉션은 공개 유지, PRIVATE은 비공개 유지.

## COLLECTION-001 설계와 범위

### 데이터 모델

- `user_tag`에 `visibility VARCHAR(10) NOT NULL DEFAULT 'PUBLIC'` 추가. 기존 unique `(user_id, name)` 유지.
- 신규 `saved_catalog` (사용자가 저장한 카탈로그와 메모):
  - `saved_catalog_id` PK, `user_id` FK NOT NULL, `subject_type`(TRACK|ALBUM) NOT NULL, `subject_id` NOT NULL(Catalog 내부 PK), `track_id`·`album_id` nullable FK, `memo` nullable, `created_at`, `updated_at`.
  - CHECK: subject_type과 정확히 하나의 FK가 일치하고 `subject_id`가 그 FK 값과 같다.
  - `UNIQUE(user_id, subject_type, subject_id)` — 사용자당 카탈로그 1건, 메모 1개. nullable FK만으로 composite unique를 걸면 Oracle(일부 NULL도 중복 판정)과 H2 MySQL 모드(NULL 비중복)가 다르게 동작하므로 NOT NULL 키를 둔다.
  - INDEX `(subject_type, subject_id)` — 002의 카탈로그별 컬렉션 조회용.
- 신규 `user_tag_item` (태그 ↔ 저장 카탈로그 연결):
  - `user_tag_item_id` PK, `user_tag_id` FK NOT NULL, `saved_catalog_id` FK NOT NULL, `created_at`.
  - `UNIQUE(user_tag_id, saved_catalog_id)`, INDEX `(saved_catalog_id, user_tag_id)`, INDEX `(user_tag_id, created_at)`.
  - 불변식: 태그 소유자 = 저장 카탈로그 소유자 (Entity factory에서 검증, 기존 `BoardUserTagEntity.of` 방식).
- 모든 관계는 단방향 LAZY ManyToOne. UserTag·SavedCatalog에 역방향 컬렉션을 두지 않는다.
- 메모: 선택 입력, 최대 500자(가정, 리뷰에서 조정). 빈 문자열은 null로 저장하고 그 외 입력은 변형하지 않는다.
- 저장 카탈로그가 마지막 태그에서 제거되면 같은 트랜잭션에서 `saved_catalog`(메모 포함)도 삭제한다. 태그에 없는 저장 카탈로그는 두지 않는다.
- 같은 카탈로그가 공개 태그와 비공개 태그에 함께 있으면 메모는 공개 태그 쪽 조회(002)에서 노출된다(2026-12-03 사용자 확인).
- DDL: `tagnote-core/src/main/resources/db/init_schema.sql`(H2) 수정. 운영 오픈 전 재생성이므로 Oracle 이관 runbook 대신 기준 DDL을 `agents/server/migrations/COLLECTION-001.md`에 기록.

### API (신규 `UserTagApi` Swagger interface + `UserTagController`)

| Method | Path | Auth | 설명 |
| --- | --- | --- | --- |
| POST | `/api/user-tags/items` | USER | `{subjectType: TRACK\|ALBUM, spotifyId, memo?, userTagIds?: [Long], newUserTags?: [{name, visibility?}]}`. 둘 중 하나 이상 필수. 응답: `{savedCatalogId, memo, userTags: [{userTagId, name, visibility, result: CREATED\|ALREADY_SAVED}]}` |
| GET | `/api/users/me/user-tags` | USER | 내 태그 전체(비공개 포함) `{userTags: [{userTagId, name, visibility, itemCount, saved?}], savedCatalog?: {savedCatalogId, memo}}`. 선택 `subjectType`+`spotifyId`가 오면 태그별 저장 여부 `saved`와 현재 메모를 함께 반환(+ 다이얼로그 초기값용, import 하지 않음. Catalog에 없거나 저장 전이면 `saved` 모두 false, `savedCatalog` null) |
| PATCH | `/api/user-tags/{userTagId}` | USER, 소유자 | `{name?, visibility?}`. 이름 중복 409 |
| PATCH | `/api/saved-catalogs/{savedCatalogId}` | USER, 소유자 | `{memo}`. 이 카탈로그가 담긴 모든 태그에 같은 메모가 반영됨 |
| DELETE | `/api/user-tags/{userTagId}/items/{savedCatalogId}` | USER, 소유자 | 해당 태그에서만 제거. 마지막 태그였다면 저장 카탈로그와 메모도 삭제 |

규칙:

- `newUserTags`의 이름이 이미 내 태그에 있으면 ADR-003 find-or-create대로 기존 태그를 재사용하고 visibility는 바꾸지 않는다. 신규 기본값 PUBLIC.
- 저장 카탈로그가 없으면 생성하고, 있으면 재사용한다. 요청에 `memo`가 있으면 메모를 그 값으로 바꾸고, 없으면(null) 기존 메모를 유지한다.
- 이미 연결된 (태그, 저장 카탈로그)는 오류 없이 `ALREADY_SAVED`로 응답한다.
- 다른 사용자의 `userTagId` 지정·수정·삭제는 403, 없는 ID는 404. 오류 코드는 기존 `error_code`/`custom_error_code` 체계에 추가(`USER_TAG_ACCESS_DENIED`, `USER_TAG_ITEM_NOT_FOUND`, `USER_TAG_NAME_DUPLICATED` 등, 기존 명명 위치 준수).
- 태그 삭제는 댓글·좋아요 정책과 묶여 COLLECTION-003으로 미룬다.

### Application 흐름 (Board 생성 패턴 재사용)

- `UserTagItemCommandService.save`: `BoardCommandService.selectSubject`와 같은 방식으로 `TrackSelectionService.select` / `AlbumSelectionService.select`를 **트랜잭션 밖**에서 호출해 Catalog PK 확보 → `UserTagItemTransactionalWriter.save`.
- Writer(`@Transactional`): `ActiveUserWriteGuard.lock(userId)`로 같은 사용자의 쓰기를 직렬화 → 지정 태그 소유 검증(bulk 조회) → 신규 태그 find-or-create(`UserTagService.makeUserTagList`를 visibility 지정 가능하도록 최소 확장) → `saved_catalog` find-or-create 및 메모 반영 → 기존 연결 bulk 조회 후 없는 것만 `saveAll`. DB unique는 최종 방어선.
- 태그에서 제거: 사용자 잠금 → 연결 삭제 → 남은 연결 수가 0이면 `saved_catalog` 삭제.
- 내 태그 목록: 태그 + `itemCount`를 group by 1쿼리. subject가 오면 Catalog spotifyId → PK, `saved_catalog` 단건, 그 연결 태그 ID 1쿼리. N+1 없음.
- Board 기능은 그대로 둔다. Board 작성으로 생기는 user_tag는 visibility PUBLIC 기본값을 받는다(전환 기간 공존).

### 주요 파일

- 수정: `core/domain/usertag/UserTagEntity.java`(visibility), `core/domain/usertag/service/UserTagService.java`, `UserTagRepository`, `db/init_schema.sql`, 오류 코드 enum.
- 신규: `core/domain/usertag/UserTagVisibility`, `SavedCatalogEntity`·`UserTagItemEntity`와 Repository(Infrastructure JPA), `application/usertag/UserTagItemCommandService`·`UserTagItemTransactionalWriter`·`UserTagQueryService`, `api/domain/usertag/UserTagApi`·`UserTagController`·DTO.
- 재사용: `TrackSelectionService`, `AlbumSelectionService`, `ActiveUserWriteGuard`, `BoardCommandService.selectSubject`의 subject 분기 패턴.
- 문서: ADR-039, `server_spec.md`(§4.1 User Tag, §8 UserTag, §21 API), `progress.md`, `tag-note-client/agents/client/api-contract.md`, `migrations/COLLECTION-001.md`.

### 범위 제외

카탈로그별 컬렉션 조회·컬렉션 상세(002), 댓글·좋아요·알림 이전과 태그 삭제(003), Board 제거(004), Artist(005), 클라이언트 소스 변경(conventions상 직접 수정 금지, 필요한 변경만 안내).

## 수용 기준

| 상황 | 기대 |
| --- | --- |
| 다중 저장 | 기존 태그 2개 + 신규 태그 1개에 한 번에 저장 시 `saved_catalog` 1건, 연결 3건, 메모 1개 |
| 재저장 | 같은 태그 재요청 시 `ALREADY_SAVED`, 연결 중복 없음. `memo` 미전달 시 기존 메모 유지, 전달 시 교체 |
| 다른 태그 추가 | 이미 저장한 카탈로그를 새 태그에 저장하면 `saved_catalog` 재사용, 연결만 추가 |
| 신규 태그명 중복 | 내 기존 태그명이면 재사용, visibility 유지 |
| 소유권 | 타인 태그·저장 카탈로그로 저장/수정/삭제 시 403, 데이터 변경 없음 |
| 메모 수정 | 메모 1회 수정이 이 카탈로그가 담긴 모든 태그에서 같은 값으로 조회됨 |
| 태그에서 제거 | 다른 태그 연결이 남으면 메모 유지, 마지막 연결 제거 시 `saved_catalog` 삭제 |
| visibility | 생성 기본 PUBLIC, PATCH로 PRIVATE 전환, 내 목록에서는 항상 노출 |
| 트랜잭션 | Spotify selection/enrichment는 트랜잭션 밖. selection 실패 시 DB 쓰기 없음 |
| 제약 | H2에서 `saved_catalog (user_id, subject_type, subject_id)`·`user_tag_item (user_tag_id, saved_catalog_id)` 중복과 CHECK 위반 거부 |
| 쿼리 | 저장·내 목록 조회가 태그/항목 수에 비례하지 않는 SELECT 수 |
| 회귀 | 기존 Board·Comment·Like API와 테스트 동작 유지 |

## 테스트 (작성·갱신 대상)

- `SavedCatalogEntityTest`: subject 일치·메모 길이 검증. `UserTagItemEntityTest`: 소유자 불일치 거부.
- `UserTagItemTransactionalWriterTest`, `UserTagItemCommandServiceTest`: 다중 저장, 저장 카탈로그 재사용, 메모 교체/유지, ALREADY_SAVED, 마지막 태그 제거 시 저장 카탈로그 삭제, 소유권, selection 실패 시 미기록.
- `UserTagServiceTest` 갱신: visibility 지정 find-or-create.
- `SavedCatalogJpaRepositoryTest`·`UserTagItemJpaRepositoryTest`(@DataJpaTest): unique·CHECK·FK, 내 목록 itemCount/saved 쿼리 수.
- `UserTagControllerTest`(@WebMvcTest): 인증, 검증 400, 403/404/409 매핑.
- 기존 `BoardControllerTest`, `BoardTransactionalWriterTest`, `UserTagJpaRepositoryTest` 회귀.

## 검증

Codex/Claude는 Gradle을 실행하지 않는다. 사용자가 실행 후 결과를 전달한다.

```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

참고: `plans/active/TAG-COLLECTION-001.md`가 사용자 검증 대기 중으로 active에 남아 있다. 도메인이 달라 충돌은 없지만 active Plan이 2개가 된다.

## Closure Record

- 2026-12-03 사용자 완료 처리 요청으로 `plans/completed/`로 이동했다. 구현·테스트·문서(`server_spec.md`, `api-contract.md`, `migrations/COLLECTION-001.md`) 작성은 완료됐다.
- 2026-12-03 사용자가 `./gradlew test`, `./gradlew check`, `./scripts/verify.sh` 검증 결과를 확인했다고 전달했다. 이를 검증 근거로 완료 처리한다. Oracle 기준 DDL의 실제 적용은 별도로 확인되지 않았다.
