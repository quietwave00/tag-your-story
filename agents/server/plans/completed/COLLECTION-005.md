# COLLECTION-005 · Artist 저장

- 2026-12-04 Human Review 승인 및 active 저장(사용자 요청으로 003·004와 함께 미리 작성). 구현은 사용자 착수 지시로 새 세션에서 시작한다(미착수).
- 선행: COLLECTION-002 완료(미리보기·상세 응답에 Artist를 추가하므로). 003·004와는 독립적이지만, 순서대로 진행하는 것을 기본으로 한다.

## Context

ADR-039는 Artist subject를 COLLECTION-005에서 허용한다고 정했다. 현재 Artist는 Track/Album import의 credit으로만 `ArtistEntity`(name, spotifyId, musicbrainzId)가 생긴다.
- 독립 선택 경로(`ArtistSelectionService`)가 없다.
- Artist 상세는 `CatalogDetailService.getArtist`(Spotify 실시간 조회, `SpotifyArtistDetail`에 imageUrl 포함)로만 제공된다.
- 사용자가 Artist 화면에서 `+`로 아티스트를 태그에 저장할 수 있게 한다.

## 사용자 결정 (2026-12-04)

- `artist.image_url`을 추가하고 **최소 import**만 한다.
  - 저장 시 DB에 Artist가 없으면 트랜잭션 밖에서 Spotify Artist를 조회해 `ArtistEntity`(이름·이미지)만 만든다.
  - 이미 있는 Artist(credit으로 생긴 것)는 이미지가 비어 있을 때만 채운다.
- 시스템 태그 수집(enrichment)은 하지 않는다. enrichment `SubjectType`에 ARTIST를 추가하지 않는다.

## 범위

### 데이터
- **`ArtistEntity`:** nullable `imageUrl`(`image_url varchar(1000)`)과 `fillImageUrlIfMissing`을 추가한다. `NO_IMAGE`나 빈 값은 null로 저장한다(002 Album 규칙과 같음).
- **`SavedCatalogSubjectType`:** `ARTIST`를 추가한다.
- **`saved_catalog`:**
  - nullable `artist_id` FK(`fk_saved_catalog_artist`)와 index를 추가한다.
  - CHECK `ck_saved_catalog_subject`에 ARTIST 분기를 추가한다. 세 FK 중 정확히 하나만 값이 있고, `subject_id`가 그 FK와 같아야 한다.
  - `SavedCatalogEntity.forArtist`를 추가하고 Hibernate `@Check`를 갱신한다.
- `init_schema.sql`, `migrations/COLLECTION-005.md`(Oracle: 컬럼 추가, CHECK drop/recreate)에 반영한다.

### 선택 경로
- **`ArtistSelectionService`**(`application/catalog/selection/`)를 추가한다. `Track/AlbumSelectionService`의 역할을 참고하되, 태그 수집·preview 없이 영속화만 한다.
  - 흐름: `ArtistJpaRepository.findBySpotifyId`로 찾는다. 없으면 트랜잭션 밖에서 `CatalogDetailService.getArtist`를 호출하고, 짧은 쓰기 트랜잭션에서 생성한다.
  - 중복 생성 경합: `spotify_id` unique 위반 시 기존 `CatalogConflictTranslator`/재조회 방식(ADR-009)을 따른다.
- `UserTagItemCommandService.save`의 subject 선택에 ARTIST 분기를 추가한다.

### API·조회 반영
- `POST /api/user-tags/items`와 `GET /api/users/me/user-tags`의 `subjectType`에 `ARTIST`를 허용한다. GET은 import하지 않는다.
- 002 조회에 Artist를 반영한다.
  - 미리보기·상세 항목에 Artist를 추가한다. `title`은 아티스트명, `imageUrl`은 `artist.image_url`, `artistNames`는 빈 배열이다.
  - 카탈로그별 공개 컬렉션 목록·건수에 `/api/catalog/artists/{spotifyArtistId}/collections`(및 `/count`)를 추가한다.
  - 미리보기 native SQL에 `artist` join을 추가한다.
- Swagger의 `allowableValues`, `api-contract.md`, `server_spec.md`에 ARTIST를 추가한다.

### 마지막 단계: 점검
- Artist subject가 추가된 모든 조회에서 visibility 규칙과 쿼리 수 목표(002 기준 +0)가 유지되는지 확인한다.

## 범위 밖
Artist 시스템 태그와 enrichment, Artist의 Album/Track 목록 저장, Board 관련(004).

## 착수 전 재확인 (미리 작성된 Plan)
- 002에서 구현한 미리보기 쿼리와 응답 DTO 구조를 다시 읽고 Artist 분기 위치를 맞춘다.
- `ArtistJpaRepository`에 `findBySpotifyId`가 있는지, 없으면 추가한다.
- `CatalogDetailService.getArtist`의 실패 처리(`SPOTIFY_EXCEPTION` 등)를 확인한다.
- Artist 상세 API(`GET /api/catalog/artists/{id}`)가 DB 쓰기 없이 유지되는지 확인한다(ADR-032).

## 테스트
- 도메인:
  - `SavedCatalogEntity.forArtist`
  - CHECK 위반(native insert): artist와 track이 동시에 있는 경우, subject_id 불일치
  - `ArtistEntity` 이미지 규칙
- 서비스:
  - 없는 Artist는 Spotify 1회 호출 후 생성, 있는 Artist는 호출 0회
  - Spotify 실패 시 DB 변경 없음
  - 생성 경합 복구
- JPA: ARTIST 저장·재사용, 002 조회에 Artist 항목과 이미지 포함, 쿼리 수 유지.
- WebMvc: `subjectType=ARTIST` 허용과 Artist 컬렉션 목록.

## 문서
- `server_spec.md`(§8, §21), `api-contract.md`(tag-note-client worktree), `migrations/COLLECTION-005.md`, `progress.md`.
- ADR-039의 Artist 결정을 구현하는 단계라 새 ADR은 필요 없다. 다만 최소 import 정책이 ADR-031(catalog-first enrichment)이나 ADR-032와 충돌하면 보고하고 ADR을 작성한다.

## 검증 (사용자 실행)
```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

## 구현 기록 (2026-12-08)

### 착수 전 재확인 결과
- 002 미리보기 native SQL·상세 `findCollectionItems`·응답 DTO 구조를 다시 읽고 Artist 분기를 각 `switch`에 맞췄다.
- `ArtistJpaRepository.findBySpotifyId`는 없어서 추가했다.
- `CatalogDetailService.getArtist` → `SpotifyHttpClient`는 HTTP·응답 오류를 `CustomException(SPOTIFY_EXCEPTION)`으로 던진다.
- Artist 상세 API(`GET /api/catalog/artists/{id}`)는 변경하지 않았고 DB 쓰기가 없다(ADR-032 유지). 최소 import는 저장 POST에서만 하므로 ADR-031(대체됨)·ADR-032와 충돌하지 않아 새 ADR은 작성하지 않았다.

### 사용자 결정 (2026-12-08)
- Plan의 "이미 있는 Artist는 이미지가 비어 있을 때만 채운다"와 테스트 "있는 Artist는 호출 0회"가 충돌해 확인했다. 결정: 이미지가 있는 기존 Artist는 Spotify 호출 0회, 이미지가 없는 기존 Artist(credit으로 생긴 것)는 Spotify 1회 조회로 비어 있을 때만 채운다. 이 조회가 실패하면 이미지 없이 저장을 계속한다.

### 구현
- 도메인: `CatalogImageUrl`(Album·Artist 공통 이미지 정규화. `AlbumEntity`의 기존 규칙을 옮겨 중복을 막았다), `ArtistEntity.imageUrl`·`create(name, spotifyId, imageUrl)`·`hasImage`·`fillImageUrlIfMissing`, `SavedCatalogSubjectType.ARTIST`, `SavedCatalogEntity.artist`·`forArtist`·`@Check` 갱신, `ExceptionCode.ARTIST_NOT_FOUND`.
- 선택 경로: `ArtistSelectionService`(트랜잭션 밖 조회·Spotify 호출, 생성 경합은 `CatalogDuplicateException(ARTIST)` 뒤 재조회), `CatalogArtistWriteService`(짧은 쓰기 트랜잭션: 생성·이미지 채움). `UserTagItemCommandService`·`UserTagItemTransactionalWriter`에 ARTIST 분기.
- 조회: `UserTagQueryService`·`CollectionQueryService`의 catalog id 조회와 상세 항목에 ARTIST 분기, `findCollectionItems`에 `left join fetch s.artist`, `CollectionPreviewQuery`에 `artist` left join.
- API: `GET /api/catalog/artists/{spotifyArtistId}/collections`(및 `/count`), Swagger `allowableValues`·설명·오류 코드 갱신.
- DDL: `init_schema.sql`, `migrations/COLLECTION-005.md`.

### Plan과 다르게 구현한 부분
- `ArtistSelectionService.select`는 `ArtistDetail` 같은 모델 대신 Catalog Artist PK(`long`)를 반환한다. 저장에 필요한 값이 PK뿐이다.
- `ARTIST_NOT_FOUND` 오류 코드를 추가했다(선택 직후 Artist가 지워진 경우만 해당. Track/Album의 `TRACK_NOT_FOUND`/`ALBUM_NOT_FOUND`와 같은 위치).
- 기존 `UserTagControllerTest`의 "ARTIST 저장은 400" 단언은 이번 명세 변경으로 뒤집히므로 알 수 없는 값(`PLAYLIST`) 400으로 바꾸고 ARTIST 허용 테스트를 추가했다.

### 마지막 단계 점검 결과
| 경로 | visibility | 쿼리 수 |
| --- | --- | --- |
| 카탈로그별 카드·건수(ARTIST) | 기존 JPQL의 `t.visibility = PUBLIC` 그대로(subject 무관) | catalog id 1회가 Artist 조회로 바뀔 뿐 +0 |
| 컬렉션 상세 | 기존 소유자/PUBLIC 검사 그대로 | `s.artist`를 fetch join에 추가, +0 |
| 미리보기(카드·좋아요 목록 공통 `summarize`) | 이미 걸러진 태그 id만 조회 | 같은 native SQL 1회, +0 |
| 내 태그 목록 | 소유자 전용(PRIVATE 포함, 의도) | +0 |
쿼리 수는 `CollectionQueryJpaTest`의 Artist 케이스로 고정했다(목록 ≤5, 상세 ≤6, 미등록 1).

### 검증
Claude는 Gradle·verify를 실행하지 않았고 `git diff --check`와 diff 검토만 했다. 사용자 실행 대기: `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`. Oracle DDL 실제 적용은 미확인이다.
- 2026-12-08 1차 사용자 테스트: 544개 중 1개 실패(`SavedCatalogEntityTest.PK가_없는_Catalog로는_저장_카탈로그를_만들지_않는다`). 테스트 결함이다. Mockito mock은 `Long` getter에 `0L`을 돌려줘 NPE가 나지 않았다. 영속화 전 실제 `ArtistEntity`(PK null)로 바꿨다. 재실행 대기.

## Closure Record

- 2026-12-08 사용자가 테스트 수정 후 재검증이 모두 통과했다고 전달하고 완료 처리를 요청해 `plans/completed/`로 이동했다. Claude는 Gradle·verify를 실행하지 않았고 `git diff --check`와 diff 검토만 했다. 명령별 출력은 전달받지 않았다. Oracle DDL 실제 적용은 미확인이다.
