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
