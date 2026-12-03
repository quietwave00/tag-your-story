# MUSICBRAINZ-GENRE-GRAPH-002 — 로컬 전체 수집 파일 생성

사용자 목표: 웹 local DB나 prod DB에 연결하지 않고 MusicBrainz 전체 장르·관계를 수집해 JSON과 전체 INSERT 쿼리 파일을 확보한다. `genreGraphOffline`은 Spring context를 시작하지 않고 DB 자격 증명을 읽지 않는다.

## 실행

먼저 작은 표본의 JSON 경로를 확인한다. 표본은 SQL을 생성하지 않는다.

```bash
./gradlew :tagnote-core:test --tests '*OfflineGenreGraphFilesTest'
./gradlew :tagnote-batch:genreGraphOffline --args='sample'
```

전체 수집:

```bash
./gradlew :tagnote-batch:genreGraphOffline --args='full'
```

Gradle JavaExec의 작업 디렉터리는 `tagnote-batch`다. 명령은 실제 절대 경로를 `json=` 및 `sql=`로 출력한다. 기본 파일은 `tagnote-batch/data/genre-graph/musicbrainz-genre-graph-{graphVersion}.json`과 같은 이름의 `.sql`이다. 실행 시점의 전체 수집에는 MusicBrainz robots 확인, 요청 간 최소 2초 간격과 제한된 재시도가 적용된다. 페이지 수에 따라 오래 걸릴 수 있다. 이 경로는 현재 메모리의 단일 실행이므로 프로세스 중단 후 같은 run의 체크포인트 재개는 제공하지 않는다.

상세 조회 실패, 파싱 진단, 중단 또는 목록 밖 미확인 참조가 있으면 해당 버전의 부분 JSON만 기록하고 SQL은 생성하지 않는다. 이때 명령은 비정상 종료해 전체 성공으로 오해하지 않게 한다. 부분 JSON의 `completeness`, `nodes[].status`, `diagnostics`, `validation`에서 원인을 확인한다. 성공한 전체 결과의 JSON은 `scope=FULL`, `completeness=COMPLETE`다.

## SQL 적용 계약

SQL은 **외부 MusicBrainz 장르 그래프**의 `mbg_run`, `mbg_graph`, `mbg_node`, `mbg_edge`, `mbg_evidence` 순으로 INSERT를 작성한다. 노드·관계·양쪽 페이지 출처 근거·상태·수집 시각을 포함한다. 내부 System Tag의 `tag`, `tag_parent`, Assertion 테이블은 건드리지 않는다. 장르 전체를 내부 승인 태그로 자동 전환하는 기능은 이 범위가 아니다.

대상은 Oracle용 `tagnote-core/src/main/resources/db/genre_graph_schema.sql` 스키마이며, SQL 파일 실행 전 스키마 적용이 필요하다. SQL*Plus/SQLcl 명령 `SET DEFINE OFF`와 오류 시 `ROLLBACK`을 포함한다. 같은 파일의 재실행은 PK 충돌로 실패하며 `COMMIT` 전에 rollback한다. 이미 반영된 버전을 재실행하지 않는다. `mbg_run`은 frozen import를 위한 최소 row여서 이 SQL만 적용한 run에는 `genreGraph resume`을 사용하지 않는다. 재수집과 증분 갱신은 별도 경로다.

출력된 JSON과 SQL의 `graphVersion`은 같으며 JSON은 파일을 다시 읽어 검증한다. 한 버전의 파일명을 재사용하지 않는다. SQL은 실제 운영 DB에서 실행하지 않았고 Oracle 호환성은 사용자 적용 결과로 확인해야 한다. 배포 전 MusicBrainz 출처·라이선스를 확인한다.

## 검증 상태

- 파일 생성 코드·오프라인 fixture 테스트 작성 완료.
- 테스트·실제 MusicBrainz 전체 수집·생성 SQL의 Oracle 적용은 사용자 실행 대기.

## 웹이 브라우저 검증 페이지를 반환할 때: 공식 덤프 경로

2026-11-13 실제 `genreGraphOffline full` 실행은 `/genres` 목록 대신 제목이 `Verifying your browser`인 HTML을 받아 중단됐다. 파서는 이제 이 응답을 명시적으로 보고한다. HTTP 200 응답이라도 장르 목록으로 인정하지 않는다. 차단을 우회하거나 빈 목록으로 취급하지 않는다.

대안으로 [MetaBrainz 공식 PostgreSQL full dump](https://metabrainz.org/datasets/postgres-dumps)의 `mbdump.tar.bz2`에서 `genre`, `l_genre_genre`, `link`, `link_type` 네 테이블을 추출해 같은 JSON·INSERT 파일을 생성하는 명령을 추가했다. 공개 full dump는 여러 GB 규모이므로 다운로드 전에 저장 공간과 시간을 확인한다. 각 파일은 PostgreSQL dump의 탭 구분 원문이어야 하며, 현재 MusicBrainz [스키마의 필드 순서](https://musicbrainz.org/doc/MusicBrainz_Database/Schema)를 기준으로 검증한다. JSON dump에는 Genre 엔티티가 없어 이 경로에 사용할 수 없다.

네 파일을 하나의 디렉터리에 둔 다음 실행한다. `DUMP_DIR`을 실제 추출 디렉터리 경로로 바꾼다.

```bash
./gradlew :tagnote-core:test --tests '*MusicBrainzDumpGenreReaderTest' --tests '*GenreHtmlParserTest'
./gradlew :tagnote-batch:genreGraphDump --args='DUMP_DIR'
```

덤프 관계 `l_genre_genre`는 `link`와 `link_type`을 결합한다. 지원되는 관계 유형 UUID는 공식 genre-genre의 `subgenre`, `influenced by`, `fusion of` 세 가지이며 알 수 없는 유형은 실패로 보고한다. 방향은 `subgenre`: entity0→entity1, 나머지 둘: entity1→entity0으로 정규화한다. Evidence는 덤프의 link type 원문 라벨에서 복원한 것이며 HTML 페이지를 실제 방문했다는 뜻이 아니다. `collectedAt`은 덤프 파싱 시각이다. 덤프 스냅샷 날짜는 사용자가 선택한 덤프 디렉터리/파일의 발행일로 별도 보관한다. 출력은 동일한 `tagnote-batch/data/genre-graph/`에 생성된다.

이 경로는 실덤프를 다운로드하거나 실행하지 않은 상태로, 합성 fixture 테스트와 실제 덤프 검증 결과를 구분한다.
