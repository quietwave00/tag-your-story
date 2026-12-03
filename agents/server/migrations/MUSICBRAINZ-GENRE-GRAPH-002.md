# MUSICBRAINZ-GENRE-GRAPH-002 — 저장·재개·export 실행 안내

## 적용 상태

코드·DDL·테스트를 작성했다. 운영 DDL, 표본/전체 DB 수집, 최종 배포 JSON 생성은 미실행이다. 기존 `GenreGraphSnapshotTest`에 대한 사용자 확인만 받았으며 아래 신규 통합 테스트와 datasource 설정 테스트는 실행 대기다. 이 문서는 실행 결과 보고서가 아니다.

## Schema와 DB 설정

DB 담당자가 `tagnote-core/src/main/resources/db/genre_graph_schema.sql`을 대상 영속 DB에 한 번 적용한다. Oracle DDL은 암묵적으로 commit되므로 테이블 이름 충돌과 CREATE TABLE/INDEX 권한을 먼저 확인한다. 부분 적용 후 전체 파일을 무조건 재실행하지 말고 적용된 객체를 확인한다. 기존 테이블·데이터는 변경하지 않는다.

`mbg_lock`, `mbg_run`, `mbg_page`, `mbg_graph`, `mbg_node`, `mbg_edge`, `mbg_evidence`가 대상이다. 그래프 버전·MBID·관계 tuple에 PK를 두고 run/graph/node/edge/evidence FK 및 역참조 index를 둔다. Oracle/H2 호환 타입을 사용하며 CLOB은 JDBC character stream으로 저장한다. H2 테스트는 Oracle mode다. 실제 Oracle 실행 검증은 별도로 필요하다.

장르 그래프 명령은 웹 애플리케이션과 같은 `application.yml` → `application-datasource.yml`의 `spring.datasource` 설정을 읽는다. 장르 그래프 전용 JDBC URL/사용자/암호 환경변수는 입력하지 않는다. 웹이 `prod`로 실행된다면 같은 프로필과 기존 `DB_USERNAME`·`DB_PASSWORD` 환경을 사용하는 위치에서 실행한다. 웹 Docker 이미지의 `PHASE` 환경변수가 설정되어 있으면 Gradle 작업에 자동 전달된다. 별도 shell에서는 `-PappProfile=prod`를 명시한다.

```bash
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='sample 10'
```

출력 디렉터리는 `GENRE_GRAPH_OUTPUT`으로 지정할 수 있고 기본값은 JavaExec 작업 디렉터리의 `./data/genre-graph`다. 웹의 `local` 프로필은 기존 `jdbc:h2:mem:tagnote` 메모리 DB다. 웹 프로세스 내부 DB이므로 별도의 `genreGraph` Gradle 프로세스가 같은 DB에 접속할 수 없다. 파일 DB로 임의 변경했던 수정은 사용자 지적으로 되돌렸다. 로컬 웹 DB에 그래프를 저장하는 방법은 웹 프로세스 안에서 명시적으로 실행하는 경로 또는 H2의 별도 서버 연결 설계가 필요하며, 현재 명령은 이를 지원하지 않는다.

## 사용자 검증과 실행 순서

```bash
./gradlew :tagnote-core:test --tests '*GenreGraphSnapshotTest' --tests '*DurableGenreGraphTest' --tests '*GenreGraphOfflineTest' --tests '*GenreGraphReportTest'
./gradlew test
./gradlew check
./scripts/verify.sh
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='sample 10'
```

표본은 목록에서 첫 10개 고유 장르를 선택한다. `sample 1`부터 `sample 10`까지 같은 저장·export 경로다. 시작 직후 출력되는 `runId`, 저장 후 `graphVersion`과 output 경로를 기록한다. 원문 상세를 확인하지 않은 참조는 `UNCONFIRMED`이며, 표본은 성공했어도 `PARTIAL` 파일로 분리한다. `collectedAt`은 상세가 있으면 최근 retained 상세 시각, 상세가 없으면 목록/참조에서 처음 관측한 시각이다. `status`가 상세 확인 여부를 결정한다.

표본 DB와 JSON의 node/edge/evidence 및 `validation` 보고서를 확인한 뒤에만 같은 경로로 전체를 실행한다:

```bash
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='full'
```

전체 성공 파일은 `musicbrainz-genre-graph.json`, 부분 파일은 `musicbrainz-genre-graph.partial-{graphVersion}.json`이다. `FULL/COMPLETE`는 목록 진단 없음, 모든 발견 노드의 상세 성공, 중단 없음이 필요하다. `RELATION_ABSENT_ON_RETRY`는 원본 관계 이상으로 별도 기록하며 수집 실패로 간주하지 않는다. `validation`에는 유형별 edge 수, evidence 수, evidence를 한 edge로 합친 수, 실패·미확인 목록, 자기참조, 다중 부모, 유형별 cycle의 강연결 성분, 양쪽 상세 성공인데 반대쪽 근거가 없는 관계, 원문 라벨 방향 불일치가 담긴다. 동일 페이지 안의 완전히 같은 중복은 정규화되어 evidence 집계에서 제외된다. run의 원본 목록과 page checkpoint도 DB에 보관한다.

## 중단·실패 복구

```bash
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='resume RUN_UUID'
```

재개는 같은 목록 snapshot을 사용하며 성공 페이지는 재요청하지 않는다. 실패 상태 갱신으로 retained 성공·부분 관계를 삭제하지 않는다. 재개 후 새 graphVersion을 발행하고 기존 확정 버전은 보존한다. `start`의 목록 저장 이전에 실패했다면 run이 없으므로 sample/full을 다시 실행한다.

프로세스 강제 종료로 소유권이 남으면 다음 명령으로 token을 확인한다. **이전 수집 프로세스가 종료됐는지 먼저 확인한다.** 그 뒤 출력된 token으로만 복구하고 resume한다:

```bash
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='owner'
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='recover OWNER_UUID'
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='resume RUN_UUID'
```

자동 lease 만료가 없으므로 정상 실행을 자동으로 빼앗지 않는다. recover는 예상 token이 다르면 거절하며, 이전 token의 DB 저장은 차단한다. 같은 IP에서 다른 DB의 crawler나 기존 enrichment와 동시에 수집하지 않는다. 기존 robots 확인·요청 간격·재시도 제한을 유지한다.

## Export만 재시도·보관·배포

```bash
./gradlew :tagnote-batch:genreGraph -PappProfile=prod --args='export GRAPH_VERSION_UUID'
```

이 명령은 HTTP를 호출하지 않는다. 확정 버전에서 노드·edge·근거를 읽고 정렬하며 임시 파일 역직렬화 결과를 다시 DB 버전과 비교한다. 파일을 flush한 뒤 atomic move하며 지원되지 않는 파일시스템에서는 실패한다. 기존 정상 파일은 보존하며 오류의 DB graphVersion으로 export만 재시도한다. 해당 디렉터리의 OS 파일 잠금으로 동시 export를 차단한다. `.genre-graph-export.lock` 파일이 남아 있는 것 자체는 잠금 중이라는 뜻이 아니다.

JSON 안의 `validation`이 해당 버전의 검증 보고서다. 실제 데이터 파일과 runId/graphVersion/실행 로그를 함께 보관한다. 배포 전 파일의 graphVersion을 확인하며, 오래된 버전 export를 명시적으로 실행하면 전체 파일이 그 버전으로 바뀔 수 있다. 자동 최신 버전 선택·삭제 정책은 없다. 검증한 파일을 별도 배포 저장소에 복사하고, 부분 파일을 전체 파일 이름으로 변경하지 않는다.

JSON Schema: `agents/server/schemas/musicbrainz-genre-graph.schema.json`.
작은 합성 예제: `tagnote-core/src/test/resources/musicbrainz/genregraph/graph-example.json`.
예제의 MBID는 테스트 전용이며 실제 MusicBrainz 데이터 산출물이 아니다. Java offline loader는 ID·참조·완전성·보고서의 일치를 검증한다. Schema 검증만으로는 DB equality나 cross-reference 검증을 대신할 수 없다.

출처는 node URL과 edge pageUrl/rawLabel로 보존한다. 배포 시 MusicBrainz 출처 및 [공식 데이터 라이선스 안내](https://musicbrainz.org/doc/About/Data_License)를 함께 제공한다. 공식 안내는 core(CC0)와 supplementary(CC BY-NC-SA 3.0)를 구분한다. 장르/장르 관계 필드가 어느 범주인지 확정하지 않은 상태에서 전체 파일에 임의로 CC0를 부여하지 않는다. 공개 배포 전 해당 데이터 범주를 확인한다.

## 실제 실행 기록 (사용자 결과 대기)

| 항목 | 상태 |
| --- | --- |
| 기존 Snapshot 단위 테스트 | 사용자 확인 |
| 신규 DB/재개/export/보고서 테스트 | 미실행 |
| 전체 test/check/verify | 이번 변경 결과 미확인 |
| prod 운영 DDL | 미적용 |
| local 메모리 H2 공유 경로 | 미구현 |
| 표본 DB/JSON/보고서 | 미생성 |
| 전체 DB/JSON/보고서 | 미생성 |
