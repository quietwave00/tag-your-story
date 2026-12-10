# Progress

- 2026-10-30: SPOTIFY-SDK-REMOVAL-001 완료 처리. 직접 HTTP·토큰 캐시·제한 재시도, SDK 제거, 검색/상세/import adapter와 fixture 테스트, ADR-023을 반영했다. 사용자가 `./gradlew test`, `./gradlew check`, `./scripts/verify.sh` 모두 완료했다고 확인했으며, 이를 검증 근거로 완료 처리했다.

## 커스텀 태그 컬렉션 로드맵 (2026-12-02)

Tag·Board 기획을 핀터레스트형으로 변경한다. 커스텀 태그(UserTag)가 공개/비공개 컬렉션이 되고, 글 작성은 카탈로그를 여러 태그에 저장하는 동작으로 바뀌고, 메모는 카탈로그마다 하나다. 댓글·좋아요는 태그에 단다. 결정은 [ADR-039](decisions/ADR-039-user-tag-collection.md)에 기록했다. 개발 DB는 재생성하고 기존 Board 데이터는 이관하지 않는다.

| 순서 | Plan | 상태 | 완료 목표 |
| --- | --- | --- | --- |
| 1 | [COLLECTION-001](plans/completed/COLLECTION-001.md) | 완료 (2026-12-03 사용자 완료 처리) | 태그 visibility, `saved_catalog`(카탈로그별 메모)와 `user_tag_item`(태그 연결), 다중 저장·내 태그 목록·태그 수정·메모 수정·태그에서 제거 API (Track/Album) |
| 2 | [COLLECTION-002](plans/completed/COLLECTION-002.md) | 완료 (2026-12-04 사용자 완료 처리) | 카탈로그별 공개 컬렉션 목록·건수, 컬렉션 상세, 태그명 공개 조회의 visibility 반영, `album.image_url`, Board API deprecated |
| 3 | [COLLECTION-003](plans/completed/COLLECTION-003.md) | 완료 (2026-12-04 사용자 검증 확인) | Comment·Like·Notification 대상을 태그로 이전(새 테이블), 좋아요 정렬·마이페이지 목록, 태그 하드 삭제 |
| 4 | [COLLECTION-004](plans/completed/COLLECTION-004.md) | 완료 (2026-12-04 사용자 테스트 확인) | Board·BoardUserTag·Board 댓글/좋아요 API/Entity/테이블 제거, 파일 기능 제거 |
| 5 | [COLLECTION-005](plans/completed/COLLECTION-005.md) | 완료 (2026-12-08 사용자 테스트 확인) | Artist 최소 import 선택 경로, `artist.image_url`, 항목 subject `ARTIST` |

- 2026-12-02: COLLECTION-001 Human Review 승인 및 active 저장. ADR-039 작성. production code 변경 없음.
- 2026-12-03: 사용자 정정으로 메모 단위를 태그별에서 카탈로그별로 변경. COLLECTION-001·ADR-039 수정. production code 변경 없음.
- 2026-12-03: COLLECTION-001 구현. `user_tag.visibility`, `saved_catalog`, `user_tag_item` Entity/DDL, `UserTagItemCommandService`·`UserTagItemTransactionalWriter`·`UserTagQueryService`, `UserTagApi`/`UserTagController` 5개 API, 오류 코드 6개, 단위·JPA·WebMvc 테스트, `server_spec.md`·`api-contract.md`·`migrations/COLLECTION-001.md`를 반영했다. `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`는 사용자 실행 대기다. 검증 통과 후 Plan을 completed로 이동한다.
- 2026-12-03: 사용자 요청으로 COLLECTION-001을 `plans/completed/`로 이동했다. 사용자가 `./gradlew test`, `./gradlew check`, `./scripts/verify.sh` 검증 결과를 확인했다고 전달했다. Oracle DDL 실제 적용은 별도 미확인이다. 다음 순서는 COLLECTION-002이며 착수 시 Plan Mode에서 상세 계획을 작성한다.
- 2026-12-04: COLLECTION-002 Human Review 승인 및 active 저장. 사용자 결정: 태그 카드 미리보기 최대 4개, 최신 저장순, 0-based page, `album.image_url` 추가, 타인 PRIVATE 상세는 404, 탈퇴 사용자 공개 컬렉션 유지, Board API deprecated, visibility 누락 점검은 구현 마지막 단계. production code 변경 없음.
- 2026-12-04: 사용자 요청으로 COLLECTION-003·004·005를 미리 작성해 active에 저장했다(Plan당 새 세션에서 순서대로 실행). "향후 Plan을 미리 작성하지 않는다" 규칙의 예외이며, 각 Plan의 "착수 전 재확인" 절을 착수 시 먼저 수행한다. 결정: 003은 추천안 13개 전부(새 테이블, PUBLIC만 댓글·좋아요, PRIVATE 전환 시 숨김, `like_count`, 태그 하드 삭제), 004는 파일 기능 제거, 005는 `artist.image_url`과 최소 import(enrichment 없음). production code 변경 없음.
- 2026-12-04: COLLECTION-002 구현. `album.image_url`(Spotify 대표 커버, Track은 Album 커버), `CollectionQueryService`·`CollectionPreviewQuery`(ROW_NUMBER native 1회), `CollectionApi`/`CollectionController` 5개 API(카탈로그별 목록·건수 Track/Album, 컬렉션 상세), 태그명 공개 조회·recent Board UserTag의 PUBLIC 필터, `BoardApi`·`BoardUserTagApi` deprecated, 테스트(`CollectionQueryJpaTest`, `CollectionControllerTest`, `AlbumEntityTest`, adapter·`CatalogJpaRepositoryTest`·`BoardJpaRepositoryTest` 추가분), `server_spec.md`·`api-contract.md`·`migrations/COLLECTION-002.md`. visibility 점검 결과 Board `userTagNameList`(assemble)는 작성자 수정 흐름 퇴보 우려로 미수정·협의 대기(Plan "구현 기록"). `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`는 사용자 실행 대기.
- 2026-12-04: 사용자가 검증 결과를 확인했다고 전달하고 완료 처리를 요청해 COLLECTION-002를 `plans/completed/`로 이동했다. Board `userTagNameList` PRIVATE 노출은 수정하지 않고 004 Board 제거로 해소하기로 사용자가 결정했다. 다음 순서는 COLLECTION-003이다.
- 2026-12-04: COLLECTION-003 구현. ADR-040. `user_tag.like_count`와 새 테이블 `user_tag_comment`·`user_tag_like`(Entity·`init_schema.sql`·`migrations/COLLECTION-003.md`). `PublicUserTagGuard`, 태그 댓글 command/query service, 좋아요 writer·facade·query service, `UserTagDeletionService`(하드 삭제, 고아 saved_catalog 500개 단위 정리, 태그 알림 삭제). `UserTagCommentApi`·`UserTagLikeApi` 10개 API와 `DELETE /api/user-tags/{id}`, 컬렉션 목록 `order-type=SAVED_AT|LIKE`, 카드·상세 `likeCount`. `CommentApi`·`LikeApi` deprecated. 오류 코드 `COMMENT_ACCESS_DENIED`·`INVALID_COMMENT_PARENT` 추가. 테스트: `UserTagReactionJpaTest`, Entity·facade 단위 테스트, WebMvc(`UserTagCommentControllerTest`, `UserTagLikeControllerTest`, 기존 Collection/UserTag Controller 테스트 갱신). `server_spec.md`·`api-contract.md` 반영. visibility·삭제 누락 점검 결과는 Plan "구현 기록"에 있다. `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`는 사용자 실행 대기다.
- 2026-12-04: COLLECTION-003 협의 반영. 사용자 결정 네 가지: 고아 알림은 그대로 둔다, 작성자는 PRIVATE 태그에서도 자기 댓글을 수정·삭제할 수 있다, 컬렉션 상세의 `liked`는 제거한다(클라이언트가 `likes/me`를 따로 호출), 태그 행 잠금은 태그 삭제에만 쓴다(좋아요는 조건부 원자 UPDATE, `UserTagEntity` `@DynamicUpdate`). ADR-040, `server_spec.md`, `api-contract.md`, Plan 구현 기록을 갱신했다. 검증은 사용자 실행 대기다.
- 2026-12-04: COLLECTION-003 완료. 1차 테스트에서 `LikeJpaRepositoryTest` 2개가 실패했다(테스트 EntityScan 누락). 설정을 고친 뒤 사용자가 테스트 결과를 확인했다고 전달해 Plan을 `plans/completed/`로 이동했다. 명령별 출력과 Oracle DDL 실제 적용은 확인하지 않았다. 다음 순서는 COLLECTION-004이며, 착수 시 Plan의 "착수 전 재확인" 절을 먼저 수행한다.
- 2026-12-04: COLLECTION-004 구현. ADR-041(ADR-013 대체). Board·BoardUserTag·Board 댓글(`comments`)·Board 좋아요(`board_like`)·첨부 파일(`files`, `/api/files`, 파일 삭제 배치)의 API·application·domain·infrastructure·테이블·테스트를 제거했다. `CommonEventPublisher`·`Notification`의 Board 알림 메서드, `UserTagService.makeUserTagList`, `CacheSpec.FILE`, Board·파일 전용 오류 코드 5개를 지웠다. 실제 스토리지가 없어 파일 정리 절차는 두지 않았다(`migrations/COLLECTION-004.md`). React 서비스 4개가 아직 제거된 API를 호출하며 클라이언트 전환은 나중에 별도로 한다(사용자 결정). 사용자 결정으로 Board 전용이던 `findVisibleBySubjectsWithTag`도 삭제했고, 개발 DB는 H2 재생성이라 DDL 적용은 없다. `server_spec.md`·`current_state.md`·`api-contract.md` 반영. `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`는 사용자 실행 대기다.
- 2026-12-04: COLLECTION-004 완료. 사용자가 테스트 완료를 전달해 Plan을 `plans/completed/`로 이동했다. 명령별 출력은 전달받지 않았다. 클라이언트 전환은 나중에 별도로 한다. 다음 순서는 COLLECTION-005이며, 착수 시 Plan의 "착수 전 재확인" 절을 먼저 수행한다.
- 2026-12-08: COLLECTION-005 구현. `artist.image_url`(Album과 공통 정규화 `CatalogImageUrl`), `saved_catalog.artist_id` FK·index·CHECK ARTIST 분기, `ArtistSelectionService`(enrichment 없는 최소 import, 트랜잭션 밖 Spotify 조회)·`CatalogArtistWriteService`, 저장·내 태그·공개 컬렉션 조회의 ARTIST 분기, `/api/catalog/artists/{id}/collections`(및 `/count`), `ARTIST_NOT_FOUND`. 사용자 결정: 이미지 있는 기존 Artist는 Spotify 호출 0회, 이미지 없는 기존 Artist는 1회 조회로 채우고 실패해도 저장 계속. 테스트·`server_spec.md`·`api-contract.md`·`migrations/COLLECTION-005.md` 반영. 새 ADR 없음(ADR-039 범위). `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`는 사용자 실행 대기.
- 2026-12-08: COLLECTION-005 완료. 1차 테스트에서 `SavedCatalogEntityTest` 1건이 실패했다(Mockito mock의 `Long` getter가 0L을 반환하는 테스트 결함). 테스트를 고친 뒤 사용자가 재검증 통과를 전달해 Plan을 `plans/completed/`로 이동했다. 명령별 출력과 Oracle DDL 실제 적용은 확인하지 않았다. 커스텀 태그 컬렉션 로드맵(COLLECTION-001~005)이 모두 완료됐다.

## 태그 매칭 키 (2026-12-08)

- [TAG-MATCH-KEY-001](plans/completed/TAG-MATCH-KEY-001.md) Human Review 승인 및 active 저장. enrichment 태그와 장르 지도 이름의 표기 차이(`Bossanova`↔`bossa nova`)를 `tag.match_key`(공백·하이픈 제거 키)로 매칭한다. 사용자 결정: 변형 alias 행·새 `AliasSource` 대신 키 컬럼 방식, `hyper techno`/`hypertechno`는 합치지 않고 키 충돌 시 매칭하지 않음. production code 변경 없음.
- 2026-12-08: TAG-MATCH-KEY-001 구현. ADR-042. `NormalizedTagName.matchKey()`(공백·`-` 제거, 구분자만 있는 이름은 정규화 이름 유지), `TagEntity.matchKey`·index `idx_tag_match_key_status`, `TagJpaRepository.findByMatchKeyIn`, `TagBootstrapService.prepare`의 키 일치 단계(미해결 이름 키를 1회 조회, ACTIVE 1개일 때만 MATCHED, 진단 `matchKeyMatched`). `init_schema.sql`, 새 `db/tag_match_key_oracle.sql`(컬럼 추가 → 기존 행 키 채움 → NOT NULL → index), 장르 시드 local/prod SQL의 INSERT·UPDATE에 `match_key` 추가. 테스트: `NormalizedTagNameTest`, `TagEntityTest`, `TagBootstrapServiceTest` 4건, `TaxonomyJpaRepositoryTest`, `LocalGenreTagSeedTest`(2,222개 키가 Java 규칙과 일치). `server_tag_feature_architecture.md` 매칭 순서 갱신.
- 2026-12-19: TAG-MATCH-KEY-001 완료. 사용자가 테스트 통과를 확인하고 완료 처리를 요청해 Plan을 `plans/completed/`로 이동했다. 명령별 실행 결과, 장르 지도 수동 확인 및 Oracle DDL 실제 적용은 미확인이다.

## 태그 수집 상태 통합 (2026-11-24)

- [TAG-COLLECTION-001](plans/completed/TAG-COLLECTION-001.md) 승인. 기존 태그 계산 마이그레이션 초안을 대체하고 대상·제공자별 수집 재사용과 부분 실패 재시도로 범위를 한정했다. Track/Album 근거를 모두 유지한다.
- 2026-12-03: 사용자 요청으로 `plans/completed/`로 이동했다. 사용자가 `./gradlew test`, `./gradlew check`, `./scripts/verify.sh` 검증 결과를 확인했다고 전달했다. 성능 비교 수치는 기입되지 않았다.

- MusicBrainz 장르 그래프: 001 완료. 002는 2026-11-13 사용자 확인으로 공식 덤프 기반 전체 JSON·Oracle INSERT 파일 확보 후 completed 이동했다. graphVersion `5c2684b8-f38e-4c56-a3a1-a56d2a79814a`, 노드 2,222개·관계 3,538개. SQL의 실제 DB 적용·Oracle 호환성·전체 test/check/verify 결과는 미확인이고 completed 문서에 한계를 기록했다. HTML 수집은 브라우저 검증 페이지로 중단되어 공식 덤프 경로를 사용했다. 003은 2026-11-24 사용자 완료 처리 요청으로 completed에 종료 기록을 보관했다. 계획의 구현·수용 기준·검증 통과를 의미하지 않으며, 관리자 화면은 후속 클라이언트 작업이다.
  - [MUSICBRAINZ-GENRE-GRAPH-001](plans/completed/MUSICBRAINZ-GENRE-GRAPH-001.md): HTML 수집·정규화 완료 기록.
  - [MUSICBRAINZ-GENRE-GRAPH-002](plans/completed/MUSICBRAINZ-GENRE-GRAPH-002.md): 전체 JSON·INSERT 파일 산출 및 사용자 확인으로 종료. 실행·적용 검증의 미확인 항목은 완료 기록에 명시.
  - [MUSICBRAINZ-GENRE-GRAPH-003](plans/completed/MUSICBRAINZ-GENRE-GRAPH-003.md): 사용자 요청으로 종료한 공개 그래프 조회·관리자 생성 API 계획. 기록상 구현 미착수이며 사용자 검증 결과는 미확인이다. [ADR-035](decisions/ADR-035-admin-genre-graph-overlay.md)는 초안 상태를 유지하며, 향후 구현은 별도 계획과 Human Review가 필요하다.

- 2026-11-09 사용자 요청으로 이전 active Plan 네 개를 모두 `plans/completed/`에 종료 기록으로 옮겼다. 사용자 실행 검증이나 수용 기준 통과로 간주하지 않으며, 각 문서의 Closure Record에 미확인 항목을 남겼다.

- [ENRICHMENT-DIAGNOSTICS-001](plans/completed/ENRICHMENT-DIAGNOSTICS-001.md): 진단·Album 근거 재사용·MusicBrainz fallback·Last.fm 자동 태그 생성의 구현 기록을 보관했다. Replay 및 전체 검증, 임시 진단 설정 원복과 운영 migration 적용은 미확인이다. ADR-027의 자동 생성은 새 ADR-030과 충돌하므로 후속 마이그레이션에서 조정한다.

- [CATALOG-SUBJECT-TAGS-001](plans/completed/CATALOG-SUBJECT-TAGS-001.md): 태그 전용 GET 및 제공자 0개 완료 marker 보강 구현 기록을 보관했다. 사용자 실행 검증과 실제 제공자 설정 확인은 미확인이다.

- [SPOTIFY-SDK-REMOVAL-001](plans/completed/SPOTIFY-SDK-REMOVAL-001.md): 사용자 확인으로 `test`·`check`·`verify.sh` 완료를 기록하고 completed로 이동했다.

- [CATALOG-ARTIST-ALBUM-INDEX-001](plans/completed/CATALOG-ARTIST-ALBUM-INDEX-001.md): 아티스트별 Redis 스냅샷, 단일 빌드 조율, 유형별 페이지·건수 및 HTTP 202 구현 기록을 보관했다(ADR-024). 사용자 실행 검증·리뷰는 미확인이다.

- [CATALOG-ARTIST-ALBUM-RELEASE-TYPE-001](plans/completed/CATALOG-ARTIST-ALBUM-RELEASE-TYPE-001.md): Artist Album 목록의 nullable `releaseType`, ADR-022, 계약 및 테스트 작성 기록을 보관했다. 사용자 실행 검증은 미확인이다.

- [SEARCH-RANK-LIMIT-001](plans/completed/SEARCH-RANK-LIMIT-001.md): 사용자 확인으로 검색어 랭킹 상위 10개 변경의 테스트 확인 및 완료 요청을 받았다. Redis `0..9`, 테스트·Swagger·API 계약을 정적으로 재검토하고 completed로 이동했다. `check`·`verify.sh` 명령별 결과는 미확인이다.

- [CATALOG-TRACK-DETAIL-LINKS-001](plans/completed/CATALOG-TRACK-DETAIL-LINKS-001.md): 사용자 확인으로 Track 상세 ID와 클라이언트 링크의 테스트 확인 및 완료 요청을 받았다. 코드·계약을 정적으로 재검토하고 completed로 이동했다. `check`·`verify.sh`·클라이언트 lint/build 명령별 결과는 미확인이다.

- [CATALOG-RELEASE-TYPE-001](plans/completed/CATALOG-RELEASE-TYPE-001.md): 사용자 확인으로 Album 상세 발매 유형의 테스트 확인 및 완료 요청을 받았다. ADR-021·분류 규칙·응답 계약을 정적으로 재검토하고 completed로 이동했다. `check`·`verify.sh` 명령별 결과는 미확인이다.

- [CATALOG-SEARCH-TITLE-001](plans/completed/CATALOG-SEARCH-TITLE-001.md): Album 후보에 Spotify `album:` 제목 필터를 적용하고 Track·Artist 일반 검색을 유지한다. 화면용·타입별 검색은 같은 window를 사용하며 cache key를 버전 변경했다. ADR-020, Swagger, Server Spec, API 계약 및 관련 테스트를 갱신했다. 2026-10-28 사용자 결과 검증과 완료 요청으로 completed 처리했다. Codex는 Gradle·verify.sh를 실행하지 않았고 명령별 출력은 전달받지 않아 개별 통과 여부는 미확인이다.

- [CATALOG-DETAIL-001](plans/completed/CATALOG-DETAIL-001.md): Album·Artist 상세와 하위 목록, 화면용 통합 검색 응답 및 기존 타입별 검색의 3-page window 연결을 구현했다(ADR-018/019). 2026-10-28 사용자 확인으로 완료 처리했다. Codex는 Gradle·verify.sh를 실행하지 않았고 명령별 출력은 전달받지 않아 개별 통과 여부는 미확인이다. slug 작업 요청은 사용자 지시에 따라 일시 중지했다.

- [CATALOG-SEARCH-002](plans/completed/CATALOG-SEARCH-002.md): 선택적 `type=TRACK|ALBUM|ARTIST` 검색, Spotify 단일 타입 요청, 타입별 결과·total, Swagger·Server Spec·테스트를 작성했다. 기존 통합 검색과 `GET /api/tracks`는 유지한다. 2026-10-27 사용자 확인으로 완료 처리했다. Codex는 검증 명령을 실행하지 않았고 명령별 출력은 전달받지 않아 개별 통과 여부는 미확인이다.

- [AUTH-ME-001](plans/completed/AUTH-ME-001.md): 인증 사용자 닉네임 조회 API와 Google callback 조회를 구현하고 Swagger·클라이언트 계약을 갱신했다. 사용자 실행에서 발견된 컴파일 오류와 익명 principal SpEL 오류를 수정했으며, 2026-10-27 사용자 확인으로 완료 처리했다. 최종 검증 명령별 출력은 전달되지 않아 개별 통과 여부는 미확인이다.
- [NOTIFICATION-REF-001](plans/completed/NOTIFICATION-REF-001.md): 단일 서버 SSE 전달 경계를 Application port와 Infrastructure transport로 분리하고 다중 연결·heartbeat·최소 payload·재접속 조회를 구현했다. 2026-10-27 사용자 확인으로 완료 처리했다. 최종 검증 명령별 출력은 전달되지 않아 개별 통과 여부는 미확인이다.
- [COMMENT-REF-001](plans/completed/COMMENT-REF-001.md): 기존 8개 Comment API 계약을 특성화하고 최상위 댓글·답글 작성의 Board/User 조회 조율을 Application 서비스로 이동했다. Swagger interface와 요청·응답 Schema를 추가하고 저장·알림·조회 정책을 유지했다. 2026-10-26 사용자가 테스트 결과 확인 및 완료 처리를 요청했다. Codex는 검증 명령을 실행하지 않았고 `test`·`check`·`verify.sh`의 개별 출력은 전달받지 않아 명령별 통과 여부는 미확인으로 기록했다.
- [LIKE-REF-001](plans/completed/LIKE-REF-001.md): 기존 Like API 호환, DB unique·atomic counter 정합성, 마이페이지 좋아요 목록, Swagger와 migration runbook을 구현했다. 최초 테스트에서 발견된 status JSON 필드 `liked` 불일치를 정정했고, 2026-10-26 사용자가 확인 완료 및 완료 처리를 요청했다. 최종 검증 명령별 출력과 운영 migration 적용 결과는 전달되지 않아 완료 기록에 미확인으로 남겼다.

## User/Auth 마이그레이션 로드맵 (2026-10-14)

기존 `AUTH-001-proposal.md`를 독립 Plan으로 분할해 구현했으며, 2026-10-20 사용자가 AUTH-001~008 전체 테스트 완료와 Human Review 완료 처리를 확인했다. 모든 Auth Plan을 `plans/completed/`로 이동했다. 프론트 구현은 서버 단계와 별도로 진행한다.

| 순서 | Plan | 상태 | 완료 목표 |
| --- | --- | --- | --- |
| 1 | [AUTH-001](plans/completed/AUTH-001.md) | completed | ACCESS/REFRESH 타입 분리, Redis refresh 검증, 로그아웃 폐기 |
| 2 | [AUTH-002](plans/completed/AUTH-002.md) | completed | 정규화 이메일·provider identity·DB unique·기존 데이터 migration |
| 3 | [AUTH-003](plans/completed/AUTH-003.md) | completed | Google 즉시 가입, 형용사+동물+숫자 nickname, GUEST/PENDING_USER 제거 |
| 4 | [AUTH-004](plans/completed/AUTH-004.md) | completed | 메일 발송 adapter와 안전한 가입 challenge 저장 기반 |
| 5 | [AUTH-005](plans/completed/AUTH-005.md) | completed | 자체 이메일 가입·중복 확인·6자리 confirm |
| 6 | [AUTH-006](plans/completed/AUTH-006.md) | completed | 정규화 이메일·비밀번호 로그인 |
| 7 | [AUTH-007](plans/completed/AUTH-007.md) | completed | 닉네임 변경 API |
| 8 | [AUTH-008](plans/completed/AUTH-008.md) | completed | 탈퇴 API, 계정 비식별화, 게시글·댓글 공개 유지 |

공통 결정: 서버 이메일 `trim`+소문자화, Google/자체 계정 자동 연결 금지, 이미 Google로 가입한 이메일에 provider 안내 오류, 가입 전 이탈 시 DB 계정 없음, 닉네임 자동 생성과 변경 허용, 탈퇴 후 게시글·댓글 공개 유지. 관련 결정은 ADR-014~016과 서버 명세에 정렬했다.

- 2026-10-20: AUTH-001~008 완료.
  - 사용자가 `plans/active/` 전체 구현의 테스트 완료를 확인하고 Human Review 완료 처리를 요청했다.
  - JWT 타입 경계와 refresh token 검증·갱신·로그아웃 폐기, Google 즉시 가입, LOCAL 이메일 가입·로그인, 닉네임 변경, 회원 탈퇴·비식별화·공개 콘텐츠 보존을 완료했다.
  - SMTP와 Redis 가입 challenge, 이메일 인증 코드, Access/Refresh `Set-Cookie`, 토큰 갱신 전후 무효화 동작을 포함한 API 검증 결과를 확인했다.
  - 사용자 확인을 최종 검증 근거로 AUTH-001~008을 `plans/completed/`로 이동했다. 실행 명령별 원문 출력은 별도로 첨부되지 않았다.

- 2026-10-15: 사용자 요청으로 AUTH-003 구현 착수. ADR-015, Google 즉시 가입·canonical 인증·pending 역할 제거, OAuth Swagger 및 Oracle nickname migration runbook과 테스트를 작성했다. AUTH-002 사용자 재검증·운영 migration 결과와 AUTH-003 테스트/검증 결과는 아직 전달받지 못했으므로 Plan은 active에 둔다.

- 2026-10-16: 사용자 요청으로 AUTH-004 구현 착수. 내부 SMTP 발송과 Redis 가입 challenge, HMAC 코드 검증값, 재발송·실패 제한·발송 장애 보상, 설정·runbook 및 테스트를 작성했다. 사용자 실행 검증 결과 대기 중이며 Plan은 active에 둔다.
- 2026-10-16: 사용자 요청으로 AUTH-005 구현 착수. 이메일 가입 API, BCrypt 및 LOCAL 계정 저장, Redis 확인 선점·멱등 복구, 가용성 조회 제한, Swagger와 테스트를 작성했다. AUTH-004 및 AUTH-005 사용자 실행 검증 결과 대기 중이며 Plan은 active에 둔다.
- 2026-10-16: 사용자 요청으로 AUTH-006 구현 착수. LOCAL 로그인과 Redis 요청·실패 제한, 기존 token/cookie 경로 연결, Swagger와 테스트 코드를 작성했다. 기존 쿠키 전달과 CSRF 비활성화 정책은 유지했다. 사용자 실행 검증 결과 대기 중이며 Plan은 active에 둔다.
- 2026-10-16: 사용자 요청으로 AUTH-007 구현 착수. 인증 사용자 본인 닉네임 변경, DB unique 충돌 처리, USER 캐시 무효화, Swagger와 테스트 코드를 작성했다. 사용자 실행 검증 결과 대기 중이며 Plan은 active에 둔다.
- 2026-10-16: 사용자 요청으로 AUTH-008 구현 착수. ADR-016, 탈퇴 API와 식별자 tombstone, 쿠키/Redis 정리, 공개 작성자명·쓰기 상태 검사, Swagger, 운영 runbook 및 테스트 코드를 작성했다. 사용자 실행 검증 결과 대기 중이며 Plan은 active에 둔다.

- 2026-10-14: BOARD-TRACK-TAG-001 사용자 요청으로 completed 이동.
  - Board가 Catalog Track 또는 Album 중 정확히 하나를 FK로 참조하도록 ADR-013, JPA mapping, 기준 DDL과 migration runbook을 정렬했다.
  - Spotify `trackId`/`albumId` 기반 인증 Board 작성과 owner write 검증, 익명 조회 및 visible resolved System Tag bulk 조회를 구현했다.
  - Board HTTP endpoint를 Application command/query/write 경계로 전환하고 기존 Track API 호환 및 신규 Album 목록/count API를 유지했다.
  - 최초 JPA slice context의 누락된 `ArtistEntity` scan을 보완했으며, 사용자가 테스트 완료를 확인하고 Plan 완료 처리를 요청했다.
  - 전체 `test`, `check`, `scripts/verify.sh`의 개별 출력과 운영 DB migration preflight 결과는 전달받지 않아 Plan closure record에 미확인으로 남겼다.

- 2026-09-28: CATALOG-ALBUM-IMPORT-001 사용자 요청으로 completed 이동.
  - 통합 검색의 `subjectType`/`spotifyId`를 받는 Catalog import API와 Album 전용
    Spotify metadata/Catalog/enrichment/resolved tag 경로를 추가했다. 기존 Track import는 유지한다.
  - Album 빈 결과 완료 marker와 기준 DDL을 추가해 반복 선택에서 재수집을 피한다.
  - API 라우팅과 Album 선택 테스트를 추가했다. 최신 Gradle 및 전체 검증 결과는 전달받지 못했다.
  - 기존 `/api/tracks/import`는 호환 경로로 유지하고 Swagger/Java에서 deprecated로 표시했다.
  - MusicBrainz Album의 edition title을 첫 검색에 정규화하고 원문 fallback, 유일성/연도 유지 테스트를 추가했다.
  - 검증 결과를 완료로 주장하지 않고 미확인 상태를 Plan closure note에 남겼다.

- 2026-09-28: ENRICHMENT-MATCHING-001 사용자 요청으로 completed 이동.
  - 같은 ISRC의 MusicBrainz 복수 Recording은 metadata 허용 범위를 통과한 후보 중
    유일한 최소 duration 차이를 선택하도록 ADR-012와 matching test를 추가했다.
  - Discogs 검색을 canonical Album title, 제한된 box set base title, Track title 순서의
    search plan으로 분리하고 `release_title`/`track` query와 단계별 unique 검증을 구현했다.
  - 최신 Gradle 테스트·전체 검증 결과는 전달받지 못했다. Plan closure note에 미확인 상태를 남겼다.

- 2026-09-28: CATALOG-IMPORT-002 사용자 요청으로 completed 이동.
  - 이번 사용자 실행의 전체 `test`, `check`, `scripts/verify.sh` 성공을 확인했다.
  - 별도 Acceptance Criteria의 31 Observation DB execution 목표와 query baseline 기록·리뷰는 아직 확인되지 않았다. 미확인 상태를 Plan closure note에 남겼다.

- 2026-09-22: ALBUM-MBID-001 완료.
  - 사용자 요청으로 Album Release Group MBID 컬럼·index·attach/cache 제거를 승인했다.
  - ADR-011, 기준 DDL, Album 장르 observation 보존 경로와 관련 테스트를 갱신했다. 운영 오픈 전이므로 삭제 migration 문서는 두지 않는다.
  - 사용자가 전체 `test`, `check`, `scripts/verify.sh` 성공을 확인했다. 정적 diff 검토 후 Plan을 `plans/completed/`로 이동했다.

- 2026-09-22: TAG-BOOTSTRAP-001 완료.
  - seedless System Tag 생성, Observation evidence metadata, 0건 완료 marker,
    raw preview 및 API/Swagger 연결을 작성했다.
  - 대상 테스트와 migration runbook을 추가했다.
  - 첫 사용자 테스트에서 완료 marker의 제한된 JPA test context 매핑, 동시 Tag slug
    unique 복구, SQL 계측 assertion 오류를 확인해 수정했다. 재검증 결과 대기 중이다.
  - 재실행에서 JDBC batch 5건과 동시 import가 통과했다. 남은 2건은 Observation
    조회를 canonical Tag 조회로 함께 세던 테스트 계측 조건을 수정했다.
  - 사용자가 전체 `test`, `check`, `scripts/verify.sh` 성공을 확인했다. 정적 diff 검토 후 Plan을 `plans/completed/`로 이동했다.

- 2026-09-18: CATALOG-SEARCH-001 완료.
  - Spotify Track/Album/Artist 통합 검색, provider-neutral adapter, 결정적 ranking,
    분리된 Swagger API 및 회귀 테스트를 완료했다.
  - 사용자 실행 대상 테스트와 전체 `test`, `check`, `scripts/verify.sh` 통과를 확인했고,
    실행 기록을 `plans/completed/CATALOG-SEARCH-001.md`로 이동했다.

- 2026-09-18: ENRICHMENT-001 완료.
  - MusicBrainz/Discogs/Last.fm 외부 enrichment, exact matching, provider-local partial
    success, 병렬 collector 및 Catalog external identity write를 기존 tag pipeline에 연결했다.
  - 사용자 실행 대상 테스트와 전체 `test`, `check`, `scripts/verify.sh` 통과를 확인했고,
    실행 기록을 `plans/completed/ENRICHMENT-001.md`로 이동했다.

- 2026-09-18: ENRICHMENT-PERF-001 완료.
  - enrichment write sequence/JDBC batching, H2 schema, Oracle migration runbook 및 Catalog
    생성 snapshot 최적화를 완료했다.
  - 사용자 실행 대상 테스트와 전체 `test`, `check`, `scripts/verify.sh` 통과 및 Oracle
    migration review를 확인했고, 실행 기록을 `plans/completed/ENRICHMENT-PERF-001.md`로 이동했다.

- 2026-09-18: CATALOG-IMPORT-002 Human Review 승인.
  - 최초 Catalog read fast path는 유지하고, Spotify metadata 이후 write service의 Track 재조회는 제거하는 optimistic create 마일스톤을 승인.
  - `uk_track_spotify_id`, `uk_album_spotify_id`, `uk_artist_spotify_id`의 알려진 duplicate만 복구 대상으로 제한하고, Track canonical read 또는 부모 충돌 후 1회 create 재시도를 적용하기로 결정.
  - ADR-009와 `plans/active/CATALOG-IMPORT-002.md`를 추가했으며 production code와 자동 검증은 미실행.

- 2026-08-11: `board`, `search`, `user`, `spotify`, `track` 현재 구현 baseline 분석 완료.
  - `agents/server/current_state.md`에 package 구조, 호출 흐름, Entity 관계, public API, spec 충돌, 보호 동작, characterization test 제안 정리.
  - production code 변경 없음.
- 2026-08-11: characterization test baseline 구현 시작.
  - 추가 테스트:
    - `tagnote-api/src/test/java/com/tagnote/api/domain/board/BoardControllerTest.java`
    - `tagnote-api/src/test/java/com/tagnote/api/domain/tracks/TrackControllerTest.java`
    - `tagnote-api/src/test/java/com/tagnote/api/domain/user/UserControllerTest.java`
    - `tagnote-api/src/test/java/com/tagnote/api/support/WebMvcMethodSecurityTestConfig.java`
    - `tagnote-core/src/test/java/com/tagnote/domain/board/service/BoardFacadeTest.java`
    - `tagnote-core/src/test/java/com/tagnote/domain/board/service/BoardServiceCharacterizationTest.java`
    - `tagnote-core/src/test/java/com/tagnote/domain/tracks/service/TrackServiceTest.java`
    - `tagnote-core/src/test/java/com/tagnote/domain/user/service/UserServiceTest.java`
    - `tagnote-core/src/test/java/com/tagnote/domain/tracks/util/SearchKeywordTrackerTest.java`
  - production code 변경 없음.
  - `./gradlew test` 실행을 시도했으나 현재 실행 환경에 `JAVA_HOME`과 `java`가 없어 검증이 차단됨.
- 2026-08-11: Search Strangler Refactoring 계획 수립 완료.
  - `SEARCH-REF-001`에 기존 `GET /api/tracks` behavior를 유지하며 Search Application use case와 Spotify Infrastructure 경계를 만드는 최소 milestone을 정리.
  - Track 상세/랭킹, Catalog JPA 모델, Track Import, public API 변경은 후속 milestone로 제외.
  - production code 변경 없음.
  - 현재 실행 환경에 `JAVA_HOME`과 `java`가 없어 `./gradlew test`, `./gradlew check` 검증은 실행할 수 없음.
- 2026-08-12: SEARCH-REF-001 완료.
  - 기존 `GET /api/tracks`를 `TrackSearchService`와 provider/recorder port 경유로 전환.
  - Spotify SDK 검색 결과 mapping을 `SpotifyTrackSearchAdapter`로 격리하고 기존 HTTP response contract 유지.
  - 검색 경로의 legacy `TrackService.search`와 불필요한 read-only transaction 경계를 제거.
  - 신규 Search 테스트, 기존 Track characterization tests, 전체 Gradle `check`, `scripts/verify.sh` 통과.
  - 갱신된 API 명세 규칙에 따라 Springdoc 2.5.0과 `TrackApi` Swagger interface를 추가하고 Track 검색/상세/랭킹 contract 및 Search response schema를 문서화.
  - Acceptance Criteria, scope diff review 및 사용자 기능 확인 완료.
  - 실행 기록을 `agents/server/plans/completed/SEARCH-REF-001.md`로 이동.
- 2026-08-20: SEARCH-RANK-001 완료.
  - 검색어 기록/랭킹 조회 포트를 분리하고 Redis 구현체를 Infrastructure로 이동.
  - `TrackService`가 concrete Redis 구현체 대신 `SearchKeywordRankingReader`에 의존하도록 변경.
  - 대상 core 테스트와 랭킹 Controller 회귀 테스트 통과.
  - 전체 `test`, `check`, `scripts/verify.sh` 통과.
  - 실행 기록을 `agents/server/plans/completed/SEARCH-RANK-001.md`로 이동.
- 2026-08-20: CATALOG-001 완료.
  - 공개 `POST /api/tracks/import`와 Swagger contract를 추가하고 validation 오류를 HTTP 400으로 정렬.
  - Spotify Track/Album Artist 전체 credit을 provider-neutral metadata로 변환하여 내부 Artist, Album, Track 및 연결 Entity로 저장.
  - 외부 Spotify 호출과 짧은 Catalog write transaction을 분리하고 Spotify ID unique 제약 기반 멱등성/동시성 복구 구현.
  - 단방향 LAZY 관계, Artist credit EntityGraph 조회, Catalog PK/FK/unique/index 및 multi-artist ADR/명세 정렬 완료.
  - 동일 Track 및 공유 Album/Artist 병렬 Import 통합 테스트를 포함한 전체 `test`, `check`, `scripts/verify.sh` 통과.
  - 실행 기록을 `agents/server/plans/completed/CATALOG-001.md`로 이동.
- 2026-08-31: USER-TAG-001 요구사항 및 구현 계획 정렬.
  - 개인 커스텀 UserTag를 전역 공유 ID가 아닌 `(user_id, normalized_name)` 사용자 소유 identity로 정의.
  - 같은 이름이라도 사용자별로 다른 UserTag ID를 생성하고, 같은 사용자 내부에서만 기존 ID를 재사용하도록 ADR-002와 Server Spec 정렬.
  - 기존 공개 태그명 Board 조회는 단일 ID 선택 대신 normalized name에 해당하는 모든 사용자별 UserTag를 조회하도록 계획.
  - 기존 공유 데이터 migration, composite unique/FK, 동시성, N+1 및 API 회귀 검증을 `plans/active/USER-TAG-001.md`에 명시.
  - production code 변경 없음.
- 2026-09-01: USER-TAG-001 완료.
  - ADR-003으로 ADR-002의 normalization identity를 대체하고 UserTag를 `(user_id, name)` exact-name identity로 재정의.
  - 사용자 입력 이름을 변형 없이 보존하고 같은 이름으로 작성된 여러 Track의 Board를 플레이리스트형으로 조회하도록 명세와 active plan 수정.
  - UserTag normalization 컬럼·타입·서비스와 unique 충돌 자동 재시도를 제거하고 exact name bulk find-or-create 및 공개 조회로 전환.
  - owner/name unique, binary collation, BoardUserTag owner 불변식, migration runbook과 관련 테스트를 갱신.
  - 사용자 실행 테스트와 전체 `test`, `check`, `scripts/verify.sh` 통과를 확인.
  - 관련 범위 정적 diff 검토를 통과하고 migration 절차를 `agents/server/migrations/USER-TAG-001.md`에 기록.
  - 실행 기록을 `agents/server/plans/completed/USER-TAG-001.md`로 이동.
- 2026-08-31: TAG-CORE-001 완료.
  - 기존 `UserTag`와 분리된 System Tag taxonomy의 `Tag`, `TagAlias` 모델 및 DB 제약을 구현.
  - merge/alias 상태 불변식, Unicode 기반 이름 정규화, approved alias exact matching과 unmatched/ambiguous 결과를 구현.
  - Catalog 내부 PK 기반 `SubjectRef(TRACK | ALBUM)`와 Tag를 fetch join하는 bulk alias 조회를 추가하고 단일 쿼리로 N+1 부재를 검증.
  - 대상 테스트, 전체 `test`, `check`, `scripts/verify.sh`와 TAG-CORE-001 범위 diff 검사를 통과.
  - 전역 `git diff --check`는 이번 범위 밖의 기존 CRLF 작업 트리 변경 때문에 실패했으며, 해당 사용자 변경은 수정하지 않음.
  - 실행 기록을 `agents/server/plans/completed/TAG-CORE-001.md`로 이동.
- 2026-08-31: TAG-CORE-002 완료.
  - MusicBrainz/Discogs provider-neutral raw tag를 유실 없이 저장하는 `ExternalTagObservation`과 내부 taxonomy 근거인 `TagAssertion` 모델을 구현.
  - approved alias exact unique match만 MATCHED 및 자동 APPROVED assertion으로 승격하고 unmatched/ambiguous 값은 NEW로 보존.
  - Catalog 내부 PK 기반 Subject 단건 검증, observation/alias/assertion bulk 조회, DB composite unique 기반 멱등성과 rollback 후 1회 재시도를 구현.
  - 단방향 LAZY 관계, FK/unique/index, 입력 크기에 비례하지 않는 재처리 SELECT 및 동시 처리 중복 방지를 검증.
  - 대상 테스트와 WSL OpenJDK 17 전체 `test`, `check`, `scripts/verify.sh`, TAG-CORE-002 범위 diff 검사를 통과.
  - 전역 `git diff --check`는 이번 범위 밖의 기존 CRLF 작업 트리 변경 때문에 실패했으며, 해당 사용자 변경은 수정하지 않음.
  - 실행 기록을 `agents/server/plans/completed/TAG-CORE-002.md`로 이동.
- 2026-08-31: TAG-CORE-002 persistence conflict translation 후속 개선 완료.
  - DB unique constraint 이름 해석을 Application orchestration에서 Infrastructure translator로 이동.
  - Observation/Assertion duplicate 의미 예외만 제한적으로 재시도하고 retry warn 로그에 Subject와 conflict type을 기록.
  - 테스트 코드 갱신 후 사용자 실행 테스트 통과를 확인하고 Plan을 `plans/completed/TAG-CORE-002.md`로 이동.
- 2026-08-31: TAG-CORE-003 완료.
  - approved direct assertion을 ACTIVE canonical Tag로 결정하고 동일 Tag의 `max(confidence)` 및 설정 기반 minimum score를 적용하는 Resolver를 구현.
  - `SubjectTagResolved` projection의 AUTO insert/update/obsolete delete와 `MANUAL_FIXED`/`HIDDEN` 보존을 구현.
  - canonical merge cycle 실패 정책, 단방향 LAZY 관계, bulk 조회, DB FK/unique/index 및 unique 충돌 rollback 후 1회 재시도를 구현.
  - Track/Album direct resolution, 멱등성, N+1 부재, 수동 상태 보존 및 동시 실행 테스트를 포함한 전체 테스트와 검증 통과를 사용자 실행 결과로 확인.
  - MusicBrainz/Discogs HTTP 수집과 Album → Track inheritance는 후속 마일스톤 범위로 유지.
  - 실행 기록을 `agents/server/plans/completed/TAG-CORE-003.md`로 이동.
- 2026-08-31: TAG-CORE-004 완료.
  - Album approved direct assertion을 현재 Track의 inherited assertion으로 전파하고 `inherited_from_assertion_id` lineage를 보존.
  - Album → Track 상속 confidence에 `album-to-track-inheritance-weight=0.85`를 적용하고, stale inherited assertion diff insert/update/delete를 구현.
  - Track resolution에서 direct assertion과 inherited assertion을 함께 Resolver 입력으로 구성하되 같은 canonical Tag의 direct evidence를 inherited보다 우선하도록 구현.
  - inherited-only 결과는 `INHERITED_FROM_ALBUM` reason으로 `SubjectTagResolved`에 저장하고, AUTO-managed projection cleanup에 포함.
  - inherited assertion self-FK cascade delete, 단방향 LAZY 관계, fetch join 기반 고정 쿼리 및 unique 충돌 rollback 후 1회 재시도 경계를 유지.
  - 대상 테스트와 전체 검증 통과를 사용자 실행 결과로 확인.
  - 실행 기록을 `agents/server/plans/completed/TAG-CORE-004.md`로 이동.
- 2026-08-31: TAG-SLICE-001 완료.
  - `POST /api/tracks/import`를 Track 선택 Application 흐름에 연결하여 Catalog import/재사용, provider-neutral external tag 수집, Observation/Assertion, Album 상속, Resolver 및 resolved 상세 조회를 조율.
  - Fake External Tag와 고정 confidence는 통합 테스트 fixture에만 유지하고 production provider 목록이 비어 있는 구조를 구현.
  - import 응답에 `systemTags(tagId, name, score)`를 가산적으로 추가하고 Swagger contract, HIDDEN 제외, MANUAL_FIXED 노출 및 결정적 정렬을 반영.
  - 반복 선택 시 기존 resolved projection을 재사용하고, 동시 최초 선택에서도 Catalog/Observation/Assertion/Resolved row가 하나로 수렴하도록 검증.
  - 사용자 실행 대상 테스트와 전체 검증 통과를 확인하고 실행 기록을 `agents/server/plans/completed/TAG-SLICE-001.md`로 이동.
- 2026-09-01: ENRICHMENT-001 provider 범위 정렬.
  - MusicBrainz/Discogs에 Last.fm Track/Album community top tag provider를 추가하도록 Server Spec, System Tag 아키텍처와 active plan을 갱신.
  - ADR-004로 `LASTFM` source, `COMMUNITY_TAG` evidence, count gate-only 정책과 기존 Resolver `max(confidence)` 유지 결정을 기록.
  - Last.fm API key, exact entity validation, deterministic external reference, executor 크기 3, fixture/partial-success 테스트 범위를 Plan에 반영.
  - production code 변경 및 구현 검증 없음. ENRICHMENT-001은 Human Review 대기 상태 유지.
- 2026-09-15: ENRICHMENT-PERF-001 Human Review 승인.
  - ExternalTagObservation/TagAssertion/SubjectTagResolved의 `IDENTITY` PK를 allocation 50 sequence로 전환하고 JDBC batch size 50을 적용하는 범위를 승인.
  - Oracle/H2 sequence `INCREMENT BY 50` 일치, 기존 ID 이상의 안전한 시작 block, identity column migration preflight를 필수 수용 기준으로 확정.
  - 대상 Entity에 `@Version`이 없어 `batch_versioned_data`는 추가하지 않고, 현재 flush 구조에서 `order_inserts/order_updates`도 측정 근거 없이 활성화하지 않도록 결정.
  - Album/Track Observation transaction 통합은 risk 대비 추가 효과가 작아 보류하고, 신규 Catalog 생성 snapshot 반환으로 직후 재조회를 제거하는 범위를 포함.
  - ADR-008과 `plans/active/ENRICHMENT-PERF-001.md`를 추가했으며 구현과 자동 검증은 미실행.
