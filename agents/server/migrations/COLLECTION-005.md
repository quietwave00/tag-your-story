# COLLECTION-005 기준 DDL

## Purpose

Artist를 컬렉션에 저장할 수 있게 `artist.image_url`과 `saved_catalog.artist_id`를 추가하고, `saved_catalog` CHECK에 ARTIST 분기를 넣는다(ADR-039). 아래는 Oracle(`ddl-auto: validate`) 환경의 기준 DDL이다. H2 local은 `tagnote-core/src/main/resources/db/init_schema.sql`과 Hibernate DDL을 사용한다.

외부 API 호출은 없다. 두 컬럼 모두 nullable이므로 기존 row는 null로 남는다. 실행 전 운영 DB가 CHECK constraint를 enforce하는지 확인한다.

## Oracle DDL

```sql
alter table artist add (image_url varchar2(1000 char));

alter table saved_catalog add (artist_id number(19));
alter table saved_catalog add constraint fk_saved_catalog_artist
    foreign key (artist_id) references artist (artist_id);
create index idx_saved_catalog_artist on saved_catalog (artist_id);

alter table saved_catalog drop constraint ck_saved_catalog_subject;
alter table saved_catalog add constraint ck_saved_catalog_subject check (
    (subject_type = 'TRACK' and track_id is not null and album_id is null and artist_id is null
        and subject_id = track_id)
    or (subject_type = 'ALBUM' and album_id is not null and track_id is null and artist_id is null
        and subject_id = album_id)
    or (subject_type = 'ARTIST' and artist_id is not null and track_id is null and album_id is null
        and subject_id = artist_id)
);
```

- 기존 TRACK·ALBUM row는 `artist_id`가 null이라 새 CHECK를 그대로 통과한다. CHECK 재생성 전에 아래 사전 확인으로 위반 row가 없는지 본다.
- Oracle은 FK 컬럼에 index를 자동 생성하지 않으므로 `idx_saved_catalog_artist`를 따로 만든다(COLLECTION-001의 track·album과 같은 방식).
- `subject_type`은 `varchar2(10 char)`이므로 `ARTIST`(6자)를 담는다.

## 사전 확인

```sql
select count(*) from saved_catalog
where not (
    (subject_type = 'TRACK' and track_id is not null and album_id is null and subject_id = track_id)
    or (subject_type = 'ALBUM' and album_id is not null and track_id is null and subject_id = album_id)
);
```

결과가 0이어야 한다.

## 기존 row

- 운영 오픈 전이므로 개발 DB는 재생성한다.
- 재생성하지 않는 경우, Track/Album credit으로 만들어진 기존 Artist의 `image_url`은 null이다. 사용자가 그 Artist를 컬렉션에 저장할 때 Spotify Artist 조회로 비어 있을 때만 채운다. 별도 backfill은 이 마일스톤 범위 밖이다.

## Verification

```sql
select column_name, data_length, nullable from user_tab_columns
where (table_name = 'ARTIST' and column_name = 'IMAGE_URL')
   or (table_name = 'SAVED_CATALOG' and column_name = 'ARTIST_ID');

select constraint_name, constraint_type, search_condition from user_constraints
where table_name = 'SAVED_CATALOG'
order by constraint_name;
```

애플리케이션 기동 시 `ddl-auto: validate`가 통과해야 한다. 이 문서의 Oracle 실행은 아직 검증되지 않았다.

## Rollback

ARTIST row가 남아 있으면 이전 CHECK를 다시 만들 수 없으므로 먼저 지운다.

```sql
delete from user_tag_item where saved_catalog_id in
    (select saved_catalog_id from saved_catalog where subject_type = 'ARTIST');
delete from saved_catalog where subject_type = 'ARTIST';

alter table saved_catalog drop constraint ck_saved_catalog_subject;
alter table saved_catalog add constraint ck_saved_catalog_subject check (
    (subject_type = 'TRACK' and track_id is not null and album_id is null and subject_id = track_id)
    or (subject_type = 'ALBUM' and album_id is not null and track_id is null and subject_id = album_id)
);
drop index idx_saved_catalog_artist;
alter table saved_catalog drop constraint fk_saved_catalog_artist;
alter table saved_catalog drop column artist_id;
alter table artist drop column image_url;
```

ARTIST 저장 카탈로그를 담은 태그의 댓글·좋아요는 태그 단위라 영향이 없다.
