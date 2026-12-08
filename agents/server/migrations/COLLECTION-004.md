# COLLECTION-004 기준 DDL

## Purpose

Board와 그에 딸린 기능을 제거한다(ADR-041). `board`, `board_user_tag`, `comments`, `board_like`, `files` 테이블을 지운다. 아래는 Oracle(`ddl-auto: validate`) 환경의 기준 DDL이다. H2 local은 `tagnote-core/src/main/resources/db/init_schema.sql`과 Hibernate DDL을 사용하며, 이 테이블들은 `init_schema.sql`에서 이미 빠졌다.

운영 오픈 전이므로 데이터는 이관하지 않는다(ADR-039). 현재 개발 DB는 H2이고 서버 재시작마다 다시 만들어지므로 이 문서의 DDL을 적용할 일이 없다(2026-12-04 사용자 확인). 유지되는 Oracle DB가 생겼을 때만 적용한다. Oracle DDL은 자동 commit된다.

`notification`은 구조를 바꾸지 않는다. 남아 있는 Board 알림(`content_id`가 UUID인 `COMMENT`·`LIKE`)은 아래 정리 SQL로 지운다.

## Preflight

```sql
-- 지울 테이블 확인
select table_name from user_tables
where table_name in ('BOARD', 'BOARD_USER_TAG', 'COMMENTS', 'BOARD_LIKE', 'FILES');

-- 다른 테이블이 이 테이블들을 참조하지 않아야 한다(아래 다섯 테이블끼리의 FK만 나와야 한다)
select c.table_name, c.constraint_name, p.table_name as referenced_table
from user_constraints c
join user_constraints p on p.constraint_name = c.r_constraint_name
where c.constraint_type = 'R'
  and p.table_name in ('BOARD', 'BOARD_USER_TAG', 'COMMENTS', 'BOARD_LIKE', 'FILES');

-- 지울 Board 알림 건수. 태그 알림의 content_id는 숫자 문자열이다.
select count(*) from notification
where type in ('COMMENT', 'LIKE')
  and not regexp_like(content_id, '^[0-9]+$');
```

## Oracle DDL

자식 테이블부터 지운다.

```sql
delete from notification
where type in ('COMMENT', 'LIKE')
  and not regexp_like(content_id, '^[0-9]+$');
commit;

drop table board_user_tag purge;
drop table board_like purge;
drop table files purge;
drop table comments purge;
drop table board purge;
```

- `purge`를 쓰면 휴지통에 남지 않아 Flashback으로 되돌릴 수 없다. 되돌릴 가능성이 있으면 `purge`를 빼고 실행한 뒤 확인 후 `purge recyclebin;`을 실행한다.
- 시퀀스나 identity가 테이블에 붙어 있으면 테이블과 함께 지워진다. 별도 시퀀스를 만들었다면 preflight에서 `user_sequences`로 확인해 함께 지운다.

## 스토리지 정리

첨부 파일 업로드는 실제 스토리지에 연결된 적이 없다. 서버의 `FileStorageClient` 구현은 `UnsupportedFileStorageClient` 하나였고, 업로드는 항상 `FILE_STORAGE_UNAVAILABLE`로 실패했으며 삭제 배치(`DELETE_FILE_JOB`)의 스토리지 삭제는 로그만 남기는 no-op이었다. 따라서 지울 실제 파일이 없고 일회성 스토리지 정리 절차는 두지 않는다. `files` 테이블에 행이 남아 있어도 가리키는 실제 파일은 없다.

## Rollback

데이터 이관을 하지 않으므로 롤백은 코드와 스키마를 COLLECTION-003 시점으로 되돌리는 것이다. 테이블 DDL은 COLLECTION-003 시점 `init_schema.sql`과 `migrations/BOARD-TRACK-TAG-001.md`, `migrations/LIKE-REF-001.md`를 기준으로 다시 만든다. 지운 행은 백업에서만 복구할 수 있다.
