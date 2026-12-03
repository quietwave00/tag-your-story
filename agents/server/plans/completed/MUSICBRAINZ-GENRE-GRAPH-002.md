# MUSICBRAINZ-GENRE-GRAPH-002 — 2단계: DB 저장과 정적 JSON 생성

> 상태: 2026-11-13 사용자 산출물 확인 및 completed 처리 요청으로 종료. 공식 덤프 기반 전체 JSON·INSERT SQL 생성 확인. DB 적용과 전체 검증 명령 결과는 미확인.

## 단계 연결

1. [001 — 수집·정규화](../completed/MUSICBRAINZ-GENRE-GRAPH-001.md)
2. [002 — DB 저장·정적 JSON](MUSICBRAINZ-GENRE-GRAPH-002.md)
3. [003 — 신규 장르·관계 증분 확장](MUSICBRAINZ-GENRE-GRAPH-003.md)

최종 목표는 **HTML 수집 → 정규화·검증 → DB 저장 → 동일 그래프의 정적 JSON 생성**과 이후 신규 장르·관계 추가다. 각 단계는 별도 승인·구현·사용자 검증 단위다.

## 선행 조건과 목표

001의 수집·정규화 검증 완료가 선행 조건이다. 수집한 그래프를 DB에 저장하고, 프로그램 실행이나 DB 연결 없이 사용할 수 있는 동일 내용의 `musicbrainz-genre-graph.json`을 생성한다.

## 저장 모델과 관계 보존

| 데이터 | 최소 내용 | 제약/의미 |
| --- | --- | --- |
| 외부 장르 노드 | MusicBrainz genre MBID, 원문 이름, 상세 URL, 수집 시각 | MBID가 identity. 이름만으로 병합하지 않음 |
| 외부 관계 edge | 양 끝 MBID, 관계 유형, 방향, 원본 URL/출처, 수집 시각 | `(출발 MBID, 도착 MBID, 유형)` 중복 방지. 원본을 재수집할 수 있어야 함 |
| 수집 상태 | 목록 스냅샷 식별자, 장르별 성공/실패, 마지막 성공 시각 | 부분 실패와 완전한 수집을 구별. 재실행 가능 |
| 내부 매핑 | 외부 MBID ↔ 내부 `tag_id`, 매핑 근거/검토 상태 | 후속 마일스톤. 동일 이름 자동 연결 금지 |

- `subgenre of: house`가 `deep house` 페이지에 있으면 **`house → deep house` (`SUBGENRE`)**로 정규화한다. `house` 페이지의 `subgenres: deep house`는 같은 edge의 반대쪽 표시이므로 한 건만 저장한다.
- `influenced by`와 그 역표시인 `influenced genres`는 **영향을 준 장르 → 영향을 받은 장르** (`INFLUENCES`)로, `fusion of`는 별도 유형으로 저장한다. 이 관계들을 부모·자식으로 해석하지 않는다. 원본에 표시된 관계 유형과 정규화 방향을 함께 추적한다. MusicBrainz의 [장르 간 관계 유형](https://musicbrainz.org/relationships/genre-genre)을 기준으로 샘플을 양쪽 페이지에서 검산한다.
- 저장은 단일 `parent_id` 트리로 제한하지 않는다. `SUBGENRE`만 계층 후보인 방향 그래프이며, 원본에 여러 부모가 있으면 모두 보존한다. cycle·자기참조·사라진 edge와 dangling MBID는 검증 보고서에 기록하고 임의 수정하지 않는다. 화면에서 트리 형태가 필요하면 이 그래프의 검증된 일부를 투영한다.
- 수집된 전체 외부 장르를 곧바로 `ACTIVE` System Tag로 seed하거나 Track/Album Assertion으로 만들지 않는다. 현재 `tag_parent`는 관리자 승인 관계라는 설계이므로, 원본 edge의 자동 승인과 `tag_parent` 투영은 충돌 검토 후 별도 ADR/Plan에서 결정한다.

## 정적 JSON 계약

- 필수 산출물은 DB의 노드·관계 데이터, `musicbrainz-genre-graph.json`, 수집·그래프 검증 보고서다. JSON은 DB에서 확정된 그래프 버전을 읽어 생성하는 배포 가능한 데이터 파일이다.
- JSON에는 `schemaVersion`, `graphVersion`, 수집 범위와 완전성 상태, `nodes`, `edges`를 포함한다. 노드에는 안정적인 `id`, 원문 이름, 출처, 외부 ID, 원본 URL을 담고, edge에는 `source`, `target`, `type`, 출처 근거를 담는다. 필요한 수집 시각과 원본 관계 라벨도 보존한다.
- 파일의 노드 ID는 DB의 자동 증가 PK나 배열 위치에 의존하지 않는다. MusicBrainz 노드는 `musicbrainz:genre:{MBID}` 형식을 사용하며 이름 변경이나 재출력으로 ID를 바꾸지 않는다. DB에서는 MBID identity와 unique 제약을 유지한다.
- 노드 ID 및 `(source, target, type)` 순서로 결정적으로 정렬한다. 같은 그래프 버전을 다시 출력하면 실행 시각 같은 가변 메타데이터 때문에 파일 내용이 바뀌지 않게 한다.
- export 도중 데이터가 바뀌어 노드와 edge가 서로 다른 버전에서 섞이지 않도록 동일 버전의 일관된 읽기를 보장한다. 참조 대상 노드가 파일에 모두 존재하는지 검사한다. 상세 확인에 실패한 참조 노드는 미확인 상태를 명시한다.
- 건수뿐 아니라 노드 ID·이름·출처와 edge 집합·근거가 해당 DB 버전과 같은지 검증한 뒤 임시 파일을 최종 파일로 원자적으로 교체한다. export 실패 시 기존 정상 파일을 보존하고, DB와 파일의 버전 불일치를 보고한다. export만 재실행할 수 있어야 한다.
- 부분 수집 파일은 완전한 전체 그래프와 구분해 저장하고 완전성 상태를 명시한다. 실패한 수집으로 기존 정상 전체 파일을 덮어쓰지 않는다. 그래프의 cycle 등 원본 이상과 수집 완전성은 별도로 보고한다.
- 파일 저장 위치와 보관·배포 절차를 구현 runbook에 명시한다. JSON schema 계약과 작은 예제 fixture를 저장소에 포함한다.

## 착수 시 상세화할 구현 범위

1. 최소 Oracle/H2 스키마와 migration runbook을 작성한다. 노드·edge·출처 근거·수집 상태에 PK/unique/FK/index를 적용하고, 기존 데이터와 분리한다. export가 동일 버전의 노드·edge를 읽을 수 있는 버전 경계는 이 단계에서 구현한다.
2. 표본·전체 수집의 저장 경로를 통일한다. 외부 HTTP와 짧은 저장 transaction을 분리하고 페이지 결과와 성공 체크포인트를 함께 commit한다. bulk 조회·저장으로 불필요한 SELECT를 방지한다.
3. 중단 후 재개, 실패 페이지 재시도, 중복 실행 차단과 멱등 저장을 구현한다. 부분 수집을 완전한 수집과 구분하고 누락을 삭제로 해석하지 않는다. 재처리 시 다른 페이지의 성공 근거를 보존한다.
4. DB 버전에서 JSON을 export하고 내용 일치 검증 후 원자적으로 파일을 교체한다. JSON schema 계약·예제 fixture·출력 위치와 export 재시도 절차를 제공한다.
5. 노드·유형별 edge 수, 중복 제거, 실패·미확인 참조, 역방향 검산, cycle·자기참조·다중 부모 보고서를 생성한다.
6. 표본 DB 적재·export 검증 통과 후 동일 경로로 전체 수집하고 DB·JSON·검증 보고서를 확보한다. 운영 DDL 적용 및 실행 결과는 별도로 기록한다.

## Acceptance Criteria

- 같은 입력 재적재에 노드·edge가 중복되지 않는다. 중단 후 재개와 실패 재시도에서 성공 데이터가 보존된다.
- FK·unique·동시 실행 방어와 외부 HTTP 중 transaction 부재를 검증한다.
- DB와 JSON의 같은 graphVersion에서 노드·edge 집합과 출처 근거가 일치한다. JSON 단독 로드 테스트는 DB·외부 HTTP 없이 관계를 복원한다.
- 결정적 출력, 참조 무결성, export 실패 시 정상 파일 보존, 부분 수집 파일 구분을 검증한다.
- 표본 및 전체 수집 결과와 완전성 상태를 보고한다. 부분 수집을 전체 수집 완료로 표시하지 않는다.
- 실제 신규 장르의 증분 변경 명령은 003에서 구현한다. 이 단계에서 안정적인 ID·분리된 node/edge·버전별 export 구조를 확보한다.

## 공통 경계와 검증 절차

- 태그 재계산 Plan과 독립적으로 진행한다. 기존 import API, Tag/Assertion/Resolved 데이터는 변경하지 않는다.
- 내부 System Tag 매핑, `tag_parent` 승인, 시각화, 관리자 UI·공개 API, 정기 재수집 scheduler는 범위 밖이다. 외부 관계를 저장했다는 사실은 내부 taxonomy 승인을 의미하지 않는다.
- 각 단계 착수 전 서버 명세·태그 아키텍처·conventions·current_state·progress 및 관련 ADR(특히 ADR-010/027/030/033)을 확인한다. 충돌은 보고하고 임의로 재해석하지 않는다.
- 구현자는 테스트를 작성하고 diff를 검토한다. 사용자만 아래 명령을 실행하며, 전달받은 결과와 수용 기준·리뷰 통과를 확인한 뒤 해당 Plan을 completed로 이동하고 progress.md를 갱신한다. 다음 단계 문서의 선행 단계 링크도 completed 경로로 갱신한다.

```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

- 초기 초안 이후 아래 구현 기록대로 코드·DDL·테스트를 작성했다. 실제 수집·최종 JSON 생성·운영 DDL은 미실행이다.

## 구현 기록 — 2026-11-12

- 001 완료 처리는 사용자의 검증 확인 및 명시적 완료 요청을 근거로 한다.
- `GenreGraphSnapshot`을 추가했다. graphVersion·목록 snapshot identity·고정 수집 시각과 불변 Result를 묶는다. node/edge identity, 참조 무결성, 모든 노드의 상세 확인 상태, 관계 양 끝 페이지의 출처 근거를 검사한다.
- node ID·edge tuple·evidence·page state·diagnostic 순서를 고정한다. 원본 cycle·자기참조는 제거하지 않는다. 표본 및 미확인 참조는 전체 완료로 판정하지 않는다.
- `GenreGraphSnapshotTest`에 순서 독립성, 양쪽 근거 보존, 부분 수집, 중복·누락 거절, 자기참조 보존을 작성했다. 해당 버전의 테스트는 이후 사용자가 확인했다. 이번 추가 변경은 재검증 대기다.
- 다음 구현 범위: Oracle/H2 버전별 node/edge/evidence/page-state 스키마, 짧은 페이지별 commit 및 실행 소유권, 실패 재개, 확정 버전 export와 원자 교체, JSON schema/fixture, 그래프 보고서 및 runbook. 현재 모델 추가만으로 DB 저장·JSON 산출물이 구현됐다고 간주하지 않는다.

사용자 대상 검증 명령:

```bash
./gradlew :tagnote-core:test --tests '*GenreGraphSnapshotTest'
```

## 저장·export 구현 기록

- 사용자의 “테스트 확인했어”는 직전 안내한 `GenreGraphSnapshotTest`의 확인으로 기록했다. 이후 변경과 신규 테스트 통과로 확대 해석하지 않는다.
- [ADR-034](../../decisions/ADR-034-musicbrainz-genre-graph-snapshots.md): 기존 002 범위 내에서 page checkpoint와 불변 publication, DB 소유권 token, export 계약을 구체화했다.
- `GenreGraphStore`/`DurableGenreGraphService`: 표본·전체의 공통 경로, 목록 snapshot 고정, 성공 페이지 skip, 실패·중단 재개, retained evidence 보존. HTTP는 store transaction 밖에서 실행한다.
- `JdbcGenreGraphStore`: 독립 `mbg_*` Oracle/H2 스키마, 시작 시 대상 page checkpoint 일괄 생성, 페이지별 상태·결과 atomic update, PK/FK·batch insert, 실행 token fencing. 상세 페이지마다 전체 목록을 다시 조회하지 않는다.
- 확정 버전은 하나의 transaction으로 node/edge/evidence/state를 저장하고 역조회 equality를 확인한다. 동일 버전 동일 입력은 no-op이며 다른 입력은 거절한다. 재개 후에는 새 버전을 발행한다.
- `GenreGraphDocument`/`GenreGraphExporter`: namespace ID, 결정적 정렬, 고정 metadata, offline 복원 및 DB equality 검증, 임시 파일 fsync·atomic move, export 디렉터리 잠금, 부분 파일 분리, export 단독 재실행.
- `GenreGraphReport`: 유형별 건수, evidence 중복 합침, 실패·미확인, 역방향 근거·방향 검산, cycle 강연결 성분, 다중 부모·자기참조. 재시도에서 사라진 관계는 retained 상태로 `RELATION_ABSENT_ON_RETRY`를 보고하며 수집 완전성과 별도로 취급한다.
- `genreGraph` Gradle 진입점: `sample`, `full`, `resume`, `export`, `owner`, `recover`. scheduler나 서버를 시작하지 않는다.
- JSON schema와 합성 fixture, DB/재개/rollback/FK/중복 실행/export 실패·결정성/오프라인 복원/그래프 보고서 테스트를 추가했다.
- [migration 및 실행 runbook](../../migrations/MUSICBRAINZ-GENRE-GRAPH-002.md)에 환경변수·표본 우선 검증·전체 수집·복구·배포 절차와 미실행 항목을 기록했다.
- 공개 API/Swagger, 내부 Tag/Assertion/Resolved, 003 증분 기능은 변경하지 않았다.
- 신규 자동 검증·운영 DDL·실제 표본 및 전체 수집은 사용자 실행 대기다. 전체 수집 결과와 JSON 산출물이 확보되기 전에는 completed로 이동하지 않는다.

```bash
./gradlew :tagnote-core:test --tests '*GenreGraphSnapshotTest' --tests '*DurableGenreGraphTest' --tests '*GenreGraphOfflineTest' --tests '*GenreGraphReportTest'
./gradlew test
./gradlew check
./scripts/verify.sh
```

## 2026-11-13 datasource 설정 변경

사용자 요청에 따라 별도 `GENRE_GRAPH_JDBC_URL`·`GENRE_GRAPH_DB_USER`·`GENRE_GRAPH_DB_PASSWORD` 입력을 제거했다. 장르 그래프 명령은 웹의 Spring `application.yml`과 동일한 datasource/profile을 읽는 최소 컨텍스트를 사용한다. 웹 서버·batch job·scheduler는 시작하지 않는다. `PHASE` 또는 `-PappProfile`로 웹과 같은 profile을 지정한다. 웹의 local DB는 프로세스 내부 메모리 H2이므로 별도 JVM에서 공유할 수 없어 명확한 오류로 거절한다. `GenreGraphDataSourceConfigurationTest`와 실행 안내를 갱신했다. 사용자 실행 검증 대기다.

## 2026-11-13 local DB 공유 수정

사용자 지적으로 local profile이 메모리 H2인 상태에서 별도 프로세스의 DB 공유를 거절한 설계를 수정했다. 웹 local datasource를 `${user.home}/tagnote-local-db` 파일 H2와 `AUTO_SERVER=TRUE`로 변경하고 장르 명령의 local 차단을 제거했다. local 명령은 멱등 H2 그래프 스키마를 준비한다. 웹과 명령은 동일한 `application-datasource.yml`을 읽는다. 이전 메모리 DB에서의 자동 데이터 이관은 없으며 웹 재시작 후 새 설정이 적용된다. local 표본·전체 저장은 명령에서 JSON도 자동 출력하며, export 명령으로 기존 DB 버전을 재출력할 수 있다. local datasource 영속성 테스트를 갱신했고 사용자 실행 검증은 대기다.

사용자 웹 실행에서 H2가 `AUTO_SERVER=TRUE`와 `DB_CLOSE_ON_EXIT=FALSE` 조합을 거절했다. 메모리 H2 시절의 `DB_CLOSE_ON_EXIT` 옵션을 local 파일 DB URL에서 제거하고 회귀 검사를 추가했다. 수정 후 사용자 실행 검증 대기다.

## 2026-11-13 local DB 변경 철회

사용자가 웹 local DB의 파일 변경을 승인하지 않았음을 지적했다. `application-datasource.yml`을 기존 `jdbc:h2:mem:tagnote`로 복원하고 파일 DB 전용 bootstrap 및 local 저장 안내를 철회했다. 별도 Gradle 프로세스가 웹 메모리 DB를 공유할 수 없으므로 현재 local 장르 저장 명령은 지원되지 않는다. 이를 지원하려면 웹 프로세스 내 실행 경로나 별도 H2 서버 연결 설계를 명시적으로 정해야 한다.

사용자 요청으로 `GenreGraphDataSourceConfigurationTest`를 삭제하고 실행 안내에서 해당 테스트 명령을 제거했다.

## 2026-11-13 사용자 목표 변경: 로컬 전체 파일 확보

사용자가 현 시점의 목표를 운영 DB 직접 적재에서 로컬 전체 MusicBrainz 수집 후 JSON과 전체 INSERT 쿼리 파일 확보로 변경했다. 파일 DB·웹 local DB 변경 없이 실행하도록 독립 `genreGraphOffline full` 명령을 추가했다. `GenreGraphCollectionService.collectAll()`의 HTML 수집·정규화 결과를 기존 Snapshot/Document 계약으로 검증하고 버전별 JSON과 `mbg_*` Oracle INSERT SQL을 생성한다. Node·edge·evidence·page state·graph header를 파일에 반영한다. 수집이 완전하지 않으면 부분 JSON만 생성하고 SQL은 만들지 않는다. `OfflineGenreGraphFilesTest`와 [실행 안내](../../migrations/MUSICBRAINZ-GENRE-GRAPH-002-offline.md)를 작성했다.

이 오프라인 경로는 현재 메모리의 단일 수집 실행이며 중단 후 재개는 지원하지 않는다. 기존 DB 기반 checkpoint 경로는 별도로 남아 있으나 웹 local 메모리 DB에 연결되지 않는다. 전체 수집 결과, 신규 테스트, 생성 SQL의 실제 DB 적용은 사용자 실행 결과 대기다. 사용자가 요청한 파일 산출물 확보 전에는 완료 판정을 하지 않는다.

## 2026-11-13 HTML 목록 차단과 공식 덤프 대안

사용자 실제 `genreGraphOffline full` 실행이 `Genre list DOM missing`으로 종료됐다. 같은 URL을 조사해 HTTP 200 본문이 장르 목록이 아닌 `Verifying your browser` 페이지임을 확인했다. parser가 이를 명시적 오류로 진단하도록 하고 fixture 테스트를 추가했다. 사이트 검증을 우회하지 않는다. 전체 데이터 확보라는 현재 목표를 위해 공식 PostgreSQL full dump에서 `genre`, `l_genre_genre`, `link`, `link_type`을 읽는 `genreGraphDump` 대안을 추가했다. 실제 덤프 다운로드·실행은 미수행이며 fixture 테스트와 사용자 검증 대기다. 실덤프의 관계 근거는 HTML 양쪽 페이지가 아니라 dump link type 원문임을 runbook에 명시했다.

## 완료 기록 — 2026-11-13

사용자가 `genreGraphDump` 실행 후 JSON과 INSERT 파일을 확인하고 정상 처리됐다고 알려주었으며, 이 Plan의 completed 처리를 명시적으로 요청했다. 생성 산출물의 정적 검토 결과:

- `graphVersion`: `5c2684b8-f38e-4c56-a3a1-a56d2a79814a`
- JSON: `tagnote-batch/data/genre-graph/musicbrainz-genre-graph-5c2684b8-f38e-4c56-a3a1-a56d2a79814a.json` — `schemaVersion=1`, `scope=FULL`, `completeness=COMPLETE`, `interrupted=false`, 노드 2,222개, edge 3,538개, evidence 3,538개.
- SQL: 같은 이름의 `.sql` — `mbg_run` 1건, `mbg_graph` 1건, `mbg_node` 2,222건, `mbg_edge` 3,538건, `mbg_evidence` 3,538건과 `COMMIT` 확인. SQL과 JSON graphVersion 동일.
- JSON 검증 보고서: 실패·미확인 노드 0개, 방향 불일치 0개. `reciprocalMissing` 3,538건은 덤프가 관계당 단일 방향 근거를 제공하기 때문에 발생한다. HTML 양쪽 페이지 검산 결과가 아니며, 실제 관계 3,538건의 누락이라는 뜻은 아니다. 다중 부모 8개, `INFLUENCES` cycle 성분 3개는 원본 그래프 진단으로 보존했다.
- `MusicBrainzDumpGenreReaderTest`의 현재 로컬 XML 결과는 2 tests, 0 failures, 0 errors다. 신규 전체 `./gradlew test`, `./gradlew check`, `./scripts/verify.sh` 결과는 전달받지 못했다. Codex는 실행하지 않았다.
- 생성된 Oracle INSERT의 실제 DB 적용, Oracle SQL 호환성 및 DB↔JSON 사후 일치 검증은 미실행/미확인이다. 따라서 이번 완료 기록은 사용자가 확정한 **로컬 전체 JSON·INSERT 파일 확보**를 기준으로 한다. 원래 Plan의 운영 DB 적용·실데이터 검증 완료를 뜻하지 않는다.

다음 단계 003의 오프라인 증분 변경은 아직 설계 초안이며 구현하지 않았다.
