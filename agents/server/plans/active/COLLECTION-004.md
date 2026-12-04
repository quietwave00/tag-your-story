# COLLECTION-004 · Board 제거

- 2026-12-04 Human Review 승인 및 active 저장(사용자 요청으로 003·005와 함께 미리 작성). 구현은 사용자 착수 지시로 새 세션에서 시작한다(미착수).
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
