# COLLECTION-002 · 공개 컬렉션 조회 (Track/Album)

- 2026-12-04 Human Review 승인 및 active 저장. 구현은 사용자 착수 지시로 시작한다(미착수).
- 2026-12-04 구현 완료. 사용자 검증 확인 후 completed로 이동했다. 협의 사항(Board `userTagNameList`)은 수정하지 않고 004 Board 제거로 해소하기로 결정했다.

## Context

COLLECTION-001로 "내 태그에 저장"(쓰기)이 생겼지만, 다른 사람의 컬렉션을 보는 조회가 없다. 그래서 곡 상세의 Board 목록·건수를 대체할 수 없고, 태그 안의 곡 목록 화면도 만들 수 없다. 또 001에서 PRIVATE로 바꾼 태그가 기존 공개 조회에 그대로 노출된다. 002는 Pinterest의 "이 핀이 저장된 보드"와 "보드 상세"에 해당하는 공개 조회를 추가하고, 태그명 공개 조회에 visibility를 반영하고, 기존 Board API를 deprecated로 표시한다. ADR-039를 따른다.

## 사용자 결정 (2026-12-04)

- 태그 카드: 앞쪽 항목 최대 4개의 미리보기를 준다. 4개 미만이면 빈 칸을 회색으로, 1개면 분할 없이 크게 표시한다(클라이언트 렌더링 규칙. 서버는 `previewItems` 0~4개와 `itemCount`를 준다).
- 정렬: 최신 저장순. 페이지: 0-based(`page`, 크기 8, `totalCount`). 동률은 id desc로 고정한다.
- 커버 이미지: `album.image_url` 컬럼을 추가한다. Track 커버는 소속 Album 이미지다.
- 다른 사용자의 PRIVATE 태그 상세는 `USER_TAG_NOT_FOUND`(404)로 존재를 숨긴다.
- 탈퇴 사용자의 PUBLIC 컬렉션은 계속 공개한다. 소유자 이름은 기존 `getDisplayNickname()`("탈퇴한 사용자")을 쓴다(ADR-016).
- 기존 Board API는 deprecated로 표시한다(동작은 유지, 제거는 COLLECTION-004).
- visibility 누락 점검은 구현 마지막 단계에서 한다.

## 범위

### 1. 커버 이미지 저장 (`album.image_url`)
- `AlbumEntity`에 nullable `imageUrl`(`image_url varchar(1000)`)과 `fillImageUrlIfMissing(String)`를 추가한다. Spotify의 `NO_IMAGE`/빈 값은 null로 저장한다.
- `SpotifyTrackMetadataAdapter`, `SpotifyAlbumMetadataAdapter`가 `album.getImages()[0]`을 메타데이터에 담는다(`SpotifyTrackMetadata.albumImageUrl`, `SpotifyAlbumMetadata.imageUrl`). 이미지 선택 규칙은 `SpotifyCatalogDetailAdapter.imageUrl(Image[])`과 같게, 작은 공유 helper로 뽑아서 재사용한다.
- `CatalogWriteService`, `CatalogAlbumWriteService`: 생성 시 저장한다. 기존 Album을 import에서 다시 만나면 비어 있을 때만 채운다(이미 로드된 엔티티라 SELECT 추가 없음).
- `init_schema.sql`과 `migrations/COLLECTION-002.md`(Oracle `alter table album add (image_url varchar2(1000 char))`)를 반영한다.

### 2. 카탈로그별 공개 컬렉션 목록·건수 (공개, 인증 불필요)
`CatalogSubjectTagsController`처럼 `/api/catalog` 아래에 둔다.
- `GET /api/catalog/tracks/{spotifyTrackId}/collections?page=` 와 `/albums/{spotifyAlbumId}/collections?page=`
  - 이 카탈로그를 담은 PUBLIC 태그를, 그 태그에 저장된 시각(`user_tag_item.created_at`, `user_tag_item_id`) desc로 반환한다.
  - 카드: `userTagId`, `name`, `ownerNickname`, `itemCount`, `memo`(그 소유자의 이 카탈로그 메모), `savedAt`, `previewItems[≤4]{subjectType, spotifyId, title, imageUrl}`(태그의 최신 저장순 4개).
  - `totalCount`를 함께 준다.
  - 미등록 카탈로그는 import하지 않고 빈 목록과 0을 준다. 음수 page는 400이다(`LikeController` 방식).
- `GET .../collections/count` → `{count}`. 기존 Board count를 대체한다.

### 3. 컬렉션 상세 (공개 + 소유자)
- `GET /api/user-tags/{userTagId}?page=` 를 `@PreAuthorize` 없이 두고 `@CurrentUserId Long viewerId`(비로그인은 null)를 받는다.
  - `tag`: `userTagId`, `name`, `visibility`, `ownerNickname`, `itemCount`, `mine`.
  - `items`: `savedCatalogId`, `subjectType`, `spotifyId`, `title`, `artistNames[]`, `imageUrl`, `memo`, `savedAt`. 저장순 desc, 크기 8.
  - `totalCount`.
  - PRIVATE이고 소유자가 아니면 `USER_TAG_NOT_FOUND`를 반환한다.

### 4. 태그명 공개 조회에 visibility 반영
- `GET /api/boards/user-tags?userTagName=`: `BoardJpaRepository.findBoardsByUserTagName`에 `t.visibility = PUBLIC` 조건을 추가한다. 다른 동작은 그대로다.

### 5. Board API deprecated
- `BoardApi`의 모든 operation과 `BoardUserTagController`(`/api/board-user-tags/recent`)를 deprecated로 표시한다.
- 패턴은 `TrackApi` 방식이다: `@Operation(deprecated = true)`, 설명에 대체 API, 인터페이스·Controller 메서드에 `@Deprecated(since = "2026-12", forRemoval = false)`.
- `BoardUserTagController`에는 Swagger interface가 없으므로 최소한의 `BoardUserTagApi` interface를 추가해 deprecated를 표시한다.

### 6. 마지막 단계: visibility 누락 점검
구현 후 `user_tag`를 읽는 모든 공개 경로를 grep으로 나열하고 하나씩 대조한다.
- 예상 대상:
  - `BoardQueryService.assemble`의 `userTagNames`(Board 목록·상세)
  - `BoardUserTagService.getRecentBoardUserTagList`
  - Like·Notification 응답
  - 검색
- 수정 방식: 002 범위(공개 조회의 PRIVATE 노출)에 해당하면 PUBLIC 필터만 추가하고 테스트를 붙인다. 그 밖의 것은 보고하고 003/004로 넘긴다.
- 점검 결과는 Plan과 `progress.md`에 기록한다.

## 범위 밖
- 댓글, 좋아요, 알림, 태그 삭제, 좋아요순 정렬: 003
- Board 제거: 004
- Artist: 005
- 커서 페이지
- 클라이언트 소스 변경 (계약 문서만 갱신)

## 설계

### 계층 구조
- **조회 서비스:** `application/usertag/CollectionQueryService`(`@Transactional(readOnly = true)`)를 새로 만든다. 001의 `UserTagQueryService`(내 태그 목록)와 책임을 나눈다. 외부 호출은 없다.
- **모델:** `application/usertag/model/`
  - `CollectionCard`, `CollectionPreviewItem`, `CollectionCardPage`
  - `CollectionDetail`, `CollectionItem`, `CollectionItemPage`
- **Repository:** 001 패턴대로 `infrastructure/persistence/usertag/`에 둔다.
  - `UserTagItemJpaRepository`에 추가:
    - 카탈로그별 카드 페이지 JPQL과 countQuery. `join i.userTag t join t.owner o join i.savedCatalog s`이고, 조건은 `s.subjectType`/`s.subjectId`/`t.visibility = PUBLIC`이다. 생성자 projection으로 `UserTagEntity`·`UserEntity`·memo를 한 번에 읽는다.
    - 태그 상세 항목 페이지와 countQuery. `join fetch i.savedCatalog s left join fetch s.track tr left join fetch tr.album left join fetch s.album`.
    - 태그별 항목 수 일괄 조회: `group by` + `in :tagIds`.
  - 미리보기 조회는 `CollectionPreviewQuery`(native SQL)로 만든다.
    - `ROW_NUMBER() over (partition by i.user_tag_id order by i.created_at desc, i.user_tag_item_id desc) <= 4`, `user_tag_id in (:ids)`
    - `saved_catalog`·`track`·`album`을 join해 제목과 이미지를 한 번에 읽는다.
    - H2 2.x와 Oracle 공통 문법이다. 기존에 JDBC로 쿼리를 만든 `JdbcTagCollectionState`를 참고한다.
  - artistNames 일괄 조회: `TrackArtistEntity`/`AlbumArtistEntity`를 id `in` + position 순으로 읽는다. 타입별로 1회씩이다.

### 쿼리 수 목표 (테스트로 고정)
- 카탈로그별 목록: 최대 5 (카탈로그 id 조회 1, 카드 페이지 1, count 1, 항목 수 1, 미리보기 1). 미등록 카탈로그는 1.
- 건수: 2 이하.
- 상세: 최대 6 (태그+소유자 1, 항목 수 1, 항목 페이지 1, count 1, 아티스트 타입별 ≤2).

### Controller와 Swagger
- `api/domain/usertag/CollectionApi` + `CollectionController`(001 `UserTagApi` 패턴). 응답 DTO는 `dto/response/`에 `from(model)`로 만든다.
- 상세 API는 기존 `PATCH /api/user-tags/{userTagId}`와 경로가 같고 메서드만 다르다. `UserTagController`에 두지 않고 `CollectionController`에 둬서 공개 조회와 인증 쓰기를 분리한다.
- 문서화할 제약: 만료·잘못된 토큰은 비로그인으로 처리되지 않고 기존 필터 오류가 난다.

## 테스트
- 도메인: `AlbumEntityTest`. 이미지 정규화(NO_IMAGE→null)와 fillIfMissing이 기존 값을 덮지 않는지 확인한다.
- import:
  - 기존 `CatalogWriteService`/`CatalogAlbumWriteService`/adapter 테스트에 image 매핑과 기존 Album 채움을 추가한다.
  - fixture JSON에 images 필드가 있는지 확인한다.
- JPA (`CollectionQueryJpaTest`, `@DataJpaTest` + Statistics. `UserTagItemJpaRepositoryTest` 패턴):
  - PRIVATE 태그 제외, 최신 저장순·동률 id 순서, page 경계와 totalCount
  - 미리보기: 태그별 최대 4개, 최신순, 0·1·5개 항목인 태그를 섞어 확인. Track은 Album 이미지 사용
  - 탈퇴 소유자 공개 유지와 "탈퇴한 사용자" 표시
  - 메모가 해당 소유자 것인지 확인
  - 상세: PRIVATE을 소유자는 조회 가능, 타인·비로그인은 NOT_FOUND
  - 위 쿼리 수 목표
  - 미등록 카탈로그는 import 없이 빈 결과
- `BoardJpaRepositoryTest`: 태그명 조회에서 PRIVATE 태그 제외.
- WebMvc `CollectionControllerTest`:
  - 비로그인 200, 로그인 시 viewerId 전달, 음수 page 400, NOT_FOUND의 `success=false`
  - deprecated 표시는 Swagger 문서 검사 대신 기존 Board 테스트가 계속 통과하는 것으로 확인
- `BoardControllerTest` 등 기존 테스트는 그대로 통과해야 한다(동작 변경 없음).

## 문서
- 새 ADR은 필요 없다. ADR-039의 Consequence가 002의 visibility 반영과 공개 범위를 이미 정했다.
- 다만 `album.image_url` 추가가 Catalog 정책 ADR과 충돌하는지 구현 전에 확인한다. 충돌하면 보고한다.
- `server_spec.md`: §21 "UserTag 컬렉션"에 조회 API, §8 album.image_url, Board 섹션에 deprecated 안내.
- `api-contract.md`(tag-note-client worktree, migration-client 브랜치): 새 API, 카드 렌더링 규칙(0~4 미리보기, 회색 빈 칸, 1개는 크게), Board deprecated.
- `migrations/COLLECTION-002.md`, `progress.md`, 이 Plan(점검 결과 포함).

## 검증 (사용자 실행)
```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```
Claude는 `git diff --check`와 diff 검토만 한다. 결과를 받은 뒤 completed로 이동한다.

## 핵심 파일
- 새로 만들 파일:
  - `tagnote-core/.../application/usertag/CollectionQueryService.java`
  - `tagnote-core/.../infrastructure/persistence/usertag/CollectionPreviewQuery.java`
  - `tagnote-api/.../api/domain/usertag/{CollectionApi, CollectionController}.java`
  - `tagnote-api/.../api/domain/boardusertag/BoardUserTagApi.java`
- 수정할 파일:
  - `UserTagItemJpaRepository`
  - `AlbumEntity`
  - `Spotify{Track,Album}MetadataAdapter`
  - `SpotifyTrackMetadata`, `SpotifyAlbumMetadata`
  - `CatalogWriteService`, `CatalogAlbumWriteService`
  - `BoardJpaRepository`
  - `BoardApi`, `BoardController`, `BoardUserTagController`
  - `init_schema.sql`

## 구현 기록 (2026-12-04)

### Plan과 다르게 구현한 부분
- 카탈로그별 카드 쿼리는 생성자 projection 대신 `UserTagItemEntity`에서 `userTag`·`owner`·`savedCatalog`를 `join fetch`(모두 to-one)로 1회에 읽는다. 쿼리 수는 같고, 소유자 이름에 `UserEntity.getDisplayNickname()`을 그대로 쓰기 위해서다(탈퇴 표시 규칙 중복 방지).
- 상세의 `itemCount`와 `totalCount`는 같은 값이라 항목 페이지의 count를 함께 쓴다. 상세 SELECT는 최대 5회다(목표 6 이하).
- Spring Data는 첫 페이지 결과가 페이지 크기보다 작으면 count 쿼리를 생략하므로, 쿼리 수 테스트는 상한(`<=`)으로 고정했다.
- `AlbumEntity`는 1000자를 넘는 커버 URL도 null로 저장한다(import를 실패시키지 않기 위해).
- 응답 목록 필드명: 카탈로그별 목록은 `collections`, 상세는 `tag`/`items`. nested DTO는 Swagger 스키마 이름 충돌(`Item` 등)을 피하려고 `@Schema(name = "Collection...")`을 붙였다.
- 기존 `SpotifyTrackMetadata.of`(9인자)와 `SpotifyAlbumMetadata`(4인자) 생성자는 이미지 null로 위임하는 overload로 유지해 기존 테스트 호출부를 바꾸지 않았다.

### visibility 누락 점검 결과
`user_tag`를 읽는 main 코드를 `UserTag|userTag|user_tag`로 grep해 대조했다.

| 경로 | 공개 여부 | 결과 |
| --- | --- | --- |
| `BoardJpaRepository.findBoardsByUserTagName` (`GET /api/boards/user-tags`) | 공개 | 수정: PUBLIC 조건 추가, `BoardJpaRepositoryTest` |
| `BoardUserTagRepository.findRecentBoardUserTagList` (`GET /api/board-user-tags/recent`) | 공개 | 수정: PUBLIC 조건 추가, `BoardJpaRepositoryTest` |
| `BoardQueryService.assemble` → `findNamesByBoardIds` (Board 목록·상세·태그명 조회의 `userTagNameList`, Board 작성·수정 응답) | 공개 + 작성자 응답 | 미수정. 004 Board 제거로 해소(2026-12-04 사용자 결정) |
| `BoardUserTagService.getUserTagNameByBoardId` | 호출자 없음 | 해당 없음(사용처 없는 코드, 004에서 Board와 함께 제거) |
| Like·Comment·Notification | - | `user_tag`를 읽지 않음 |
| 검색 | - | 구현된 UserTag 검색 API 없음(`server_spec` §21 "UserTag 검색"은 미구현 초안). Catalog 검색은 `user_tag`를 읽지 않음 |
| `UserTagQueryService`(내 태그) | 소유자 | 의도대로 PRIVATE 포함 |

협의 사항: `assemble`에 PUBLIC 필터만 추가하면 공개 노출은 막히지만, Board 작성·수정 응답과 수정 화면 prefill(공개 상세 사용)에서도 작성자 본인의 PRIVATE 태그가 빠진다. 클라이언트가 그 목록으로 `PATCH /api/boards`를 보내면 PRIVATE 태그 연결이 지워질 수 있다(기존 동작 퇴보). 선택지: (A) 필터 추가하고 퇴보 감수(Board는 deprecated), (B) 미수정·004 제거로 해소, (C) 조회자 기준 필터(Board 상세에 viewer 추가, deprecated API 변경). 결정 전까지 미수정으로 둔다.

## Closure Record

- 2026-12-04 사용자가 검증 결과를 확인했다고 전달하고 완료 처리를 요청해 `plans/completed/`로 이동했다. Claude는 Gradle·verify를 실행하지 않았고 `git diff --check`와 diff 검토만 수행했다. Oracle DDL 실제 적용은 미확인이다.
- 2026-12-04 사용자 결정: Board `userTagNameList`(`BoardQueryService.assemble`)의 PRIVATE 태그 노출은 수정하지 않는다. Board는 COLLECTION-004에서 코드째 제거되고 운영 오픈 전이므로, 삭제 예정 코드에 필터를 추가하지 않는다(B안). 004 완료로 해소된다.
