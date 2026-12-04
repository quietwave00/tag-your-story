# COLLECTION-002 기준 DDL

## Purpose

공개 컬렉션 카드·상세의 커버 이미지를 위해 `album.image_url`을 추가한다. Track 커버는 소속 Album의 값을 쓴다. 아래는 Oracle(`ddl-auto: validate`) 환경의 기준 DDL이다. H2 local은 `tagnote-core/src/main/resources/db/init_schema.sql`과 Hibernate DDL을 사용한다.

외부 API 호출은 없다. 컬럼은 nullable이므로 기존 row는 null로 남는다.

## Oracle DDL

```sql
alter table album add (image_url varchar2(1000 char));
```

## 기존 row

- 운영 오픈 전이므로 개발 DB를 재생성하면 다음 import부터 채워진다.
- 재생성하지 않는 경우, 기존 Album은 같은 Album의 Track을 다시 import할 때 비어 있으면 채워진다(`AlbumEntity.fillImageUrlIfMissing`). 이미 저장된 Track을 다시 선택하는 경로는 import를 하지 않으므로 채워지지 않는다. 별도 backfill은 이 마일스톤 범위 밖이다.

## Rollback

```sql
alter table album drop column image_url;
```
