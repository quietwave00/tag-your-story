# COLLECTION-004 · Board 제거

- 2026-12-04 Human Review 승인 및 active 저장(사용자 요청으로 003·005와 함께 미리 작성). 2026-12-04 구현. 2026-12-04 사용자 테스트 완료 확인 후 completed 이동.
- 선행: COLLECTION-003 완료. 클라이언트가 컬렉션 API로 전환했는지 사용자에게 확인한 뒤 착수한다.

## Context

001~003으로 Board의 기능(글 작성, 목록·건수, 상세, 댓글, 좋아요, 알림)이 모두 태그 컬렉션으로 옮겨졌고, Board API는 002·003에서 deprecated로 표시됐다. ADR-039에 따라 이번 단계에서 Board를 제거한다. 운영 오픈 전이므로 데이터는 이관하지 않고 개발 DB를 재생성한다.

## 사용자 결정 (2026-12-04)

- **파일 기능:** 게시물 첨부 이미지 기능을 제거한다. 메모는 텍스트만 받는다. `files` 테이블, File API, 관련 배치를 Board와 함께 제거한다.
- **스토리지:** 이미 업로드된 실제 파일의 정리 방식은 착수 시 기존 배치(`DeleteFileFromStorageStepConfig`, `DeleteFileFromDBStep`)를 확인해 정한다. 일회성 정리 절차를 migration 문서에 적거나, 정리하지 않기로 하면 그 사실을 기록한다.

## 범위 (제거 대상 인벤토리, 2026-12-04 조사 기준)

| 영역 | 대상 |
| --- | --- |
| API | `api/domain/board`(BoardApi·Controller·DTO), `api/domain/boardusertag`, `api/domain/file`, `api/domain/comment`의 Board용 API, `api/domain/like`의 Board용 API(liked-boards 포함) |
| core | `core/domain/board`, `core/domain/boardusertag`, `core/domain/file`, `core/domain/comment`의 Board 댓글, `core/domain/like`의 `LikeEntity`(board_like), `application/board`, `application/comment`·`application/like`의 Board 경로, `infrastructure/persistence/board`, `infrastructure/persistence/like`의 Board 쿼리 |
| batch | `DeleteFileFromStorageStepConfig`, `DeleteFileFromDBStep`와 이를 쓰는 Job |
| DB | `board`, `board_user_tag`, `comments`, `board_like`, `files` 테이블(`init_schema.sql`). Oracle drop DDL은 `migrations/COLLECTION-004.md`에 둔다 |
| 알림 | Board `contentId`를 가정하는 코드와 문서. 003 이후 알림 대상은 태그다 |
| 테스트 | Board·BoardUserTag·File·Board 댓글·Board 좋아요 테스트와 fixture(`BoardFixture` 등) |
| 문서 | `server_spec.md`의 Board·File·Board 댓글/좋아요 절, `api-contract.md`의 Board 절, `current_state.md` |

- 001에서 Board 작성 경로가 쓰던 `UserTagService.makeUserTagList(owner, names)`는 호출자가 사라지면 제거하고 `makeUserTags`만 남긴다.
- 003에서 만든 태그 댓글·좋아요는 이름이 `user_tag_*`라 영향이 없다. 공유하던 클래스가 있으면 Board 의존만 걷어낸다.
- `TrackApi`의 기존 deprecated import 등 Board와 무관한 deprecated는 건드리지 않는다.

## 진행 순서
1. **참조 인벤토리 재확인:** `grep`으로 `Board|board_id|BoardUserTag|FileEntity|board_like|comments`를 main·test·batch·docs 전체에서 찾아 위 표와 대조한다. 표에 없는 참조는 보고한다.
2. **제거:** API → application → domain/infrastructure → batch → schema 순으로 지운다. 단계마다 컴파일 의존이 끊기지 않게 한다.
3. **ADR 작성:** ADR-041을 쓴다. 내용은 Board·파일 기능 제거이고, ADR-013(Board Catalog subject)을 대체한다.
4. **잔여 참조 점검:** 제거 후 다시 grep한다. Swagger 그룹, 보안 설정, 설정 파일(`application*.yml`의 file/storage 설정)도 확인한다.

## 범위 밖
Artist(005), 클라이언트 소스 변경(계약 문서만 갱신), 새 기능 추가.

## 착수 전 재확인 (미리 작성된 Plan)
- 003에서 댓글·좋아요 코드를 Board와 공유했는지, 새로 분리했는지에 따라 제거 대상을 조정한다.
- 클라이언트(React)가 아직 Board API를 쓰는지 `api-contract.md`와 사용자 확인으로 점검한다. 쓰고 있으면 착수 전에 보고한다.
- File 스토리지 설정(로컬/클라우드)과 배치 Job 구성을 확인한다.

## 테스트
- 제거 대상 테스트를 삭제한다.
- 남은 테스트가 Board 없이 통과하는지 사용자 실행으로 확인한다.
- `ddl-auto` 스키마 검증이 통과해야 한다. `init_schema.sql`과 Entity가 일치해야 한다.
- 컬렉션(001~003) 테스트는 그대로 통과해야 한다.

## 문서
`server_spec.md`, `current_state.md`, `api-contract.md`(tag-note-client worktree), `migrations/COLLECTION-004.md`, ADR-041, `progress.md`.

## 검증 (사용자 실행)
```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

## 구현 기록 (2026-12-04)

### 착수 전 재확인 결과
- 003의 댓글·좋아요는 Board와 공유 클래스가 거의 없었다. 공유는 `CommentStatus`(태그 댓글이 사용)와 `CommonEventPublisher`·`Notification`(태그 알림 메서드)뿐이어서 Board 메서드만 걷어냈다.
- 클라이언트: `tag-note-react/src/services/boardService.js`·`commentService.js`·`fileService.js`·`likeService.js`가 아직 제거 대상 API를 호출한다. 사용자 지시("작업 후 결정 사항 보고")와 오픈 전 상태를 고려해 서버 제거를 진행했고 보고 사항으로 남긴다. 클라이언트 소스는 수정하지 않았다.
- 스토리지: `FileStorageClient` 구현은 `UnsupportedFileStorageClient`뿐이었다(업로드 항상 실패, 삭제 no-op). 정리할 실제 파일이 없어 일회성 정리 절차를 두지 않고 `migrations/COLLECTION-004.md`에 기록했다. `application*.yml`에 file/storage 설정은 없었다.
- 보안 설정은 경로별 규칙이 없고(`anyRequest().permitAll()` + `@PreAuthorize`), Swagger 그룹 설정도 없어 변경하지 않았다.

### 표에 없던 참조 (보고)
- `ExceptionCode`의 Board·파일 전용 코드 5개(`BOARD_NOT_FOUND`, `BOARD_ACCESS_DENIED`, `INVALID_BOARD_SUBJECT`, `LIKE_ALREADY_EXISTS`, `FILE_STORAGE_UNAVAILABLE`)와 `CustomExceptionManager`의 `LIKE_ALREADY_EXISTS` HTTP status 분기. 호출자가 없어져 삭제했다.
- `CacheSpec.FILE`(`FileEntity` 캐시). 삭제했다.
- `CollectionApi`·`UserTagLikeApi` Swagger 설명의 "Board API를 대체한다" 문구. 가리키는 API가 없어져 문구만 지웠다(계약 변화 없음).
- `SubjectTagResolvedJpaRepository.findVisibleBySubjectsWithTag`와 그 테스트(`Board_bulk_...`). main 호출자가 Board뿐이었다. 사용자 결정으로 삭제했다.
- `GET /api/boards/user-tags?userTagName=`(ADR-003 공개 태그명 조회)와 `GET /api/board-user-tags/recent`는 대체 API가 없다. ADR-041에 기록했다.
- 태그 댓글 코드 주석의 "기존 Board 댓글 규칙" 문구(`UserTagCommentEntity`, `UserTagCommentCommandService`, `UserTagCommentQueryService`)는 출처 설명이라 남겼다.

### 변경 요약
- 삭제(main): `api/domain/board`, `api/domain/boardusertag`, `api/domain/file`, `CommentApi`·`CommentController`와 Board 댓글 DTO 7개, `LikeApi`·`LikeController`와 DTO(`LikeBoardRequest`, `UnLikeRequest`, `LikeCountResponse`, `LikedBoardResponse`, `LikeStatusResponse`), `application/board`, `CommentCommandService`, `LikeCommandService`·`LikeQueryService`·`LikedBoardItem`·`LikedBoardPage`, `core/domain/board`·`boardusertag`·`file`, `CommentEntity`·`comment/repository`·`comment/service`, `LikeEntity`·`like/dto`, `persistence/board`, `LikeJpaRepository`, batch `DeleteFileJobConfig`·listener·parameter·step·`CustomItemWriter`·`FileListRowMapper`(빈 `JobLauncherConfig`는 유지).
- 수정(main): `CommonEventPublisher`·`Notification`의 Board 알림 메서드 제거, `UserTagService.makeUserTagList` 제거, `CacheSpec.FILE` 제거, `ExceptionCode`·`CustomExceptionManager`, Swagger 문구 2곳, `init_schema.sql`에서 5개 테이블 제거.
- 테스트: Board·BoardUserTag·File·Board 댓글·Board 좋아요 테스트와 fixture 삭제(`BoardControllerTest`, `CommentControllerTest`, `LikeControllerTest`, `application/board/*`, `CommentCommandServiceTest`, `LikeCommandServiceTest`, `domain/board/*`, `domain/boardusertag/*`(`UserTagFixture` 포함), `CommentServiceTest`, `CommentFixture`, `persistence/board/*`, `persistence/like/*`). `UserTagJpaRepositoryTest`에서 Board 테스트 2개와 helper 제거, `UserTagJpaTestConfiguration`·`UserTagReactionJpaTestConfiguration`에서 Board 스캔 제거, `UserTagServiceTest`를 `makeUserTags` 기준으로 전환(검증 내용 유지).
- 문서: ADR-041, `migrations/COLLECTION-004.md`, `server_spec.md`, `current_state.md`(상단 메모), `api-contract.md`.

### 정적 점검
- main·test 전체에서 존재하지 않는 `com.tagnote` import가 없음을 스크립트로 확인했다. 컴파일·테스트는 실행하지 않았다.

### 사용자 결정 (2026-12-04, 구현 후 보고에 대한 답)
1. 클라이언트(React) 전환은 나중에 별도로 작업한다. 서버 제거는 그대로 진행한다.
2. 태그 이름 기준 공개 조회(`/api/boards/user-tags`, `/api/board-user-tags/recent`)의 대체 API는 아직 필요 없다.
3. `findVisibleBySubjectsWithTag`와 `Board_bulk_...` 테스트를 삭제한다(반영 완료).
4. Board·파일 전용 오류 코드 5개 삭제를 승인한다.
5. 개발 DB는 H2로 서버 재시작마다 다시 만들어지므로 별도 DB 정리·DDL 적용은 필요 없다.

### 완료 기록 (2026-12-04)
- 사용자가 테스트 완료를 전달했다. 이를 검증 근거로 Plan을 `plans/completed/`로 이동했다. `test`·`check`·`verify.sh` 명령별 출력은 전달받지 않았다.
- 클라이언트(React) 전환은 범위 밖이며 나중에 별도 작업으로 한다.
