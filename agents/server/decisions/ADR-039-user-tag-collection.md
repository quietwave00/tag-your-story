# ADR-039 — 커스텀 태그 컬렉션

## Decision

UserTag는 핀터레스트 보드처럼 사용자가 소유하는 카탈로그 컬렉션이다.

- UserTag는 `visibility(PUBLIC|PRIVATE)`를 가진다. 신규 태그 기본값은 PUBLIC이다. 공개 조회에는 PUBLIC 태그만 노출하고, PRIVATE 태그는 소유자만 조회한다.
- 메모는 태그별이 아니라 카탈로그별이다. 사용자가 저장한 카탈로그(`saved_catalog`)는 사용자당 카탈로그 1건이며 메모 1개를 가진다. 메모가 `board.content`를 대체한다. 여러 태그에 저장해도 메모는 하나이고, 수정하면 모든 태그에서 같은 메모가 보인다.
- 태그는 `user_tag_item`으로 저장 카탈로그를 담는다. 태그 소유자와 저장 카탈로그 소유자는 같아야 한다.
- DB는 `saved_catalog`의 NOT NULL 키 `UNIQUE(user_id, subject_type, subject_id)`와 `user_tag_item`의 `UNIQUE(user_tag_id, saved_catalog_id)`로 중복을 막고, `track_id`·`album_id` FK와 CHECK로 subject 일관성을 보장한다.
- 저장 카탈로그가 마지막 태그에서 제거되면 메모와 함께 삭제한다.
- 같은 카탈로그가 공개 태그와 비공개 태그에 함께 담기면 메모는 공개 태그 조회에서 노출된다.
- 댓글·좋아요·관련 알림의 대상은 Board가 아니라 태그(컬렉션)다(COLLECTION-003).
- Board는 컬렉션 항목으로 대체한다. Board 제거는 COLLECTION-004에서 수행하며, 그 전까지 기존 Board API는 유지한다.
- Artist subject는 COLLECTION-005에서 Artist Catalog 선택 경로와 함께 허용한다.
- 운영 오픈 전이므로 기존 Board 데이터는 이관하지 않고 개발 DB를 재생성한다.

## Reason

글 작성을 "카탈로그를 내 태그에 저장"으로, 글 목록을 "이 카탈로그가 저장된 공개 태그 컬렉션"으로 바꾸는 기획 변경이다. 기존 Board도 메모 1개에 태그 N개가 붙지만, 같은 카탈로그에 Board를 여러 개 쓸 수 있어 "사용자당 카탈로그 메모 1개"를 보장하지 못하고, 태그 단위 공개 설정과 태그 단위 댓글·좋아요를 표현할 수 없다.

nullable FK만으로 composite unique를 걸면 Oracle(NULL이 섞여도 나머지 값이 같으면 중복으로 판정)과 H2 MySQL 모드(NULL을 서로 다른 값으로 판정)의 동작이 달라진다. 그래서 중복 판정용 NOT NULL 키를 별도로 둔다.

## Consequence

- ADR-002·003의 owner-scoped `(user_id, name)` exact-name identity와 find-or-create 정책은 유지한다. "게시글에 연결되는 UserTag 소유자 = 게시글 작성자" 규칙은 "항목 작성자 = 태그 소유자"로 바뀐다.
- ADR-003의 공개 태그명 조회는 PUBLIC 태그만 대상으로 바뀐다(COLLECTION-002).
- ADR-013(Board Catalog subject)은 COLLECTION-004 완료 시 대체된다. 이 ADR은 그 전환 방향을 확정한다.
- ADR-016: 탈퇴 사용자의 PUBLIC 컬렉션은 공개를 유지하고, PRIVATE 컬렉션은 비공개를 유지한다.
- 태그 삭제 정책은 댓글·좋아요 처리와 함께 COLLECTION-003에서 결정한다.
- 상세 실행 단위는 `progress.md`의 커스텀 태그 컬렉션 로드맵과 각 COLLECTION Plan을 따른다.
