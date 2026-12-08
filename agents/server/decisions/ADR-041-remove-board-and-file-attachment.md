# ADR-041 — Board와 첨부 파일 기능 제거

## Decision

ADR-039·040에 따라 Board의 기능이 태그 컬렉션으로 옮겨졌으므로 Board와 그에 딸린 기능을 제거한다(COLLECTION-004). 이 ADR은 ADR-013(Board Catalog subject)을 대체한다.

- **제거 대상:** Board(`board`), Board–UserTag 연결(`board_user_tag`), Board 댓글(`comments`), Board 좋아요(`board_like`), 첨부 파일(`files`)의 Entity·Repository·Service·API·테이블. API는 `/api/boards/**`, `/api/board-user-tags/**`, `/api/comments/**`, `/api/likes/**`, `/api/users/me/liked-boards`, `/api/files/**`다.
- **첨부 파일:** 게시물 첨부 이미지 기능을 대체 없이 제거한다. 메모(`saved_catalog.memo`)는 텍스트만 받는다(2026-12-04 사용자 결정). 파일 삭제 배치 Job(`DELETE_FILE_JOB`)과 `FileStorageClient`도 제거한다.
- **스토리지:** 실제 스토리지 구현이 없었으므로(`UnsupportedFileStorageClient`만 존재, 업로드는 항상 실패) 정리할 실제 파일이 없다. 일회성 정리 절차는 두지 않는다.
- **알림:** `COMMENT`·`LIKE` 알림의 `contentId`는 항상 태그 ID다. Board를 가정한 알림 생성 코드를 지운다.
- **오류 코드:** Board·Board 좋아요·파일 전용 코드 `BOARD_NOT_FOUND`, `BOARD_ACCESS_DENIED`, `INVALID_BOARD_SUBJECT`, `LIKE_ALREADY_EXISTS`, `FILE_STORAGE_UNAVAILABLE`을 지운다.
- **UserTag 정책:** ADR-002·003의 `(user_id, name)` exact-name identity와 find-or-create는 유지한다. Board 작성 경로가 쓰던 이름 목록 진입점(`makeUserTagList`)은 지우고 `makeUserTags`만 남긴다.
- **데이터:** 운영 오픈 전이므로 이관하지 않고 개발 DB를 재생성한다(ADR-039). 기존 DB를 유지할 때의 Oracle DDL은 `migrations/COLLECTION-004.md`에 둔다.

## Reason

001~003으로 글 작성(카탈로그 저장), 목록·건수(공개 컬렉션 조회), 상세(컬렉션 상세), 댓글, 좋아요, 알림이 모두 태그 컬렉션으로 옮겨졌다. Board를 남겨 두면 같은 기능의 두 모델이 공존하고, 알림 `contentId`의 의미가 둘로 갈리며, PRIVATE 태그 이름이 Board 응답으로 노출되는 문제(COLLECTION-002 기록)가 남는다.

첨부 이미지는 실제 스토리지가 연결된 적이 없어 동작한 적이 없는 기능이고, 컬렉션 모델에는 첨부 대상(게시물)이 없다.

## Consequence

- ADR-013은 대체된다. 카탈로그 subject 규칙(Track 또는 Album 중 정확히 하나, Spotify ID 공개 경계)은 `saved_catalog`(ADR-039)가 이어받는다.
- ADR-003의 공개 태그명 조회 `GET /api/boards/user-tags?userTagName=`과 `GET /api/board-user-tags/recent`는 대체 API 없이 사라진다. 현재는 필요하지 않다(2026-12-04 사용자 결정). 필요해지면 새 Plan에서 다룬다.
- 클라이언트(React)의 Board·Comment·Like·File 서비스 호출은 서버에서 매핑이 없어 실패한다. 클라이언트 전환은 나중에 별도 클라이언트 작업으로 한다(2026-12-04 사용자 결정).
- Board 목록 전용이던 `SubjectTagResolvedJpaRepository.findVisibleBySubjectsWithTag`(System Tag bulk 조회)도 지운다(2026-12-04 사용자 결정).
- 개발 DB는 H2로 서버 재시작마다 다시 만들어지므로 데이터 정리가 필요 없다. 유지되는 Oracle DB가 생기면 `migrations/COLLECTION-004.md`의 DDL을 쓴다.
