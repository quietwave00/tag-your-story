# MUSICBRAINZ-GENRE-GRAPH-003 — 장르 그래프 조회·관리 API

> 상태: 2026-11-24 사용자 완료 처리 요청에 따라 completed로 이동한 종료 기록. 기존 계획은 Human Review 대기·구현 미착수 상태이며, 구현·수용 기준·검증 통과를 의미하지 않는다. 관리자 화면은 후속 클라이언트 작업이다.

## 목표와 선행 조건

일반 사용자는 MusicBrainz 장르와 관계를 그래프로 탐색한다. 관리자는 같은 그래프 화면에서 장르와 관계를 추가한다. 이번 서버 마일스톤은 **조회 API와 관리자 쓰기 API**를 제공한다.

- [001 수집·정규화](../completed/MUSICBRAINZ-GENRE-GRAPH-001.md), [002 전체 JSON·INSERT 산출](../completed/MUSICBRAINZ-GENRE-GRAPH-002.md)을 입력 기준으로 삼는다. 002 결과는 노드 2,222개, 관계 3,538개, `schemaVersion=1`이다.
- 002 SQL의 실제 DB 적용과 Oracle 호환성은 미확인이다. API 구현 전에 `mbg_*` 스키마와 기준 전체 스냅샷을 **웹 애플리케이션이 연결하는 DB**에 적용하고 검증한다. 파일 산출만으로 API의 데이터가 준비됐다고 간주하지 않는다.
- 웹 `local` 프로파일의 메모리 H2 설정은 유지한다. API 로컬 검증에서는 같은 웹 프로세스에 스키마와 기준 스냅샷을 적재한다. 별도 batch 프로세스와 메모리 DB를 공유한다고 가정하지 않는다.
- [ADR-034](../../decisions/ADR-034-musicbrainz-genre-graph-snapshots.md)의 원본 스냅샷은 불변으로 유지한다. 관리자 추가분의 별도 저장 규칙은 [ADR-035 초안](../../decisions/ADR-035-admin-genre-graph-overlay.md)을 Human Review에서 확정한다.

## 데이터와 변경 규칙

1. MusicBrainz 원본 노드·관계와 관리자 추가분을 구분한다. MBID 없는 관리자 장르는 `local:genre:{UUID}` ID와 `ADMIN` 출처를 사용한다. 실제 MBID가 확인된 경우에만 `musicbrainz:genre:{MBID}`를 쓴다. 같은 이름을 자동 병합하거나 가짜 MBID를 만들지 않는다.
2. 관리자 관계는 MusicBrainz 또는 관리자 노드를 참조할 수 있다. 관계 유형은 `SUBGENRE`, `INFLUENCES`, `FUSION`으로 제한하고 방향·근거를 보존한다. 다중 부모를 허용하고 자기참조·cycle은 진단으로 표시한다. 외부 그래프에는 내부 taxonomy의 DAG 제약을 일률적으로 적용하지 않는다.
3. 원본 `mbg_*` 스냅샷을 수정하지 않는다. 관리자 노드·관계는 별도 테이블과 변경 이력에 저장하고, 조회 시 원본 버전과 관리자 revision을 합성한다. 한 응답의 노드·관계는 하나의 합성 `graphVersion`에 속한다. 기존 정적 JSON의 `schemaVersion=1` 의미는 유지하고 API 응답 버전은 따로 정의한다.
4. 같은 요청 재시도는 중복 노드·관계를 만들지 않는다. DB unique/FK와 기준 `graphVersion` 비교로 동시 편집을 검증한다. 입력 누락은 삭제로 해석하지 않는다. 삭제·방향 변경·병합은 별도 명시적 기능으로 남긴다.
5. 관리자 추가는 외부 장르 탐색 데이터에만 적용한다. System Tag, `tag_parent`, Assertion, Resolver의 승인으로 자동 전파하지 않는다.

## API 계약 초안

기존 `ApiResult` 성공 응답과 `error_code`/`custom_error_code` 예외 형식을 따른다. 경로·DTO는 Human Review에서 확정한다. Controller는 Application Service만 호출한다. Swagger는 별도 `*Api` interface에 작성하고 실제 구현 시 클라이언트 API 계약 문서를 함께 갱신한다.

| Endpoint | 인증 | 요청 | 응답 및 용도 |
| --- | --- | --- | --- |
| `GET /api/genre-graph` | 공개 | 선택 `graphVersion` | `schemaVersion`, 합성 `graphVersion`, `baseGraphVersion`, `adminRevision`, `nodes`, `edges`, `completeness`. 최초 전체 그래프 렌더링. |
| `GET /api/genre-graph/neighborhood` | 공개 | 필수 `nodeId`, 선택 `depth`(기본 1, 상한 지정), 선택 `graphVersion` | 중심·인접 노드와 관계, 적용 버전, 잘림 여부. 확대 탐색. |
| `GET /api/genre-graph/nodes` | 공개 | 선택 이름 검색어, 페이지·크기, `graphVersion` | ID·이름·출처·연결 수를 담은 검색 결과. 연결 대상 선택. |
| `POST /api/admin/genre-graph/nodes` | 관리자 | 필수 `name`, 선택 `musicBrainzMbid`, 필수 `expectedGraphVersion`와 요청 중복 방지 키 | 생성된 node ID, 출처, 새 합성 `graphVersion`. MBID가 없으면 로컬 장르. |
| `POST /api/admin/genre-graph/edges` | 관리자 | 필수 `sourceId`, `targetId`, `type`, `reason`, `expectedGraphVersion`, 요청 중복 방지 키 | 생성된 edge ID와 새 합성 `graphVersion`. 방향은 source → target. |

- 노드 DTO는 `id`, `name`, `source`, `externalId`(nullable), `url`(nullable), 수집/관리 상태를 포함한다. 관계 DTO는 `id`, `source`, `target`, `type`, `origin`, 원본 `evidence` 또는 관리자 `reason`을 포함한다. 필드 의미·필수 여부·제약을 Swagger에 적는다.
- 최초 전체 응답은 002 전체 그래프를 보여주되 크기·응답 시간을 계측한다. 확대 탐색과 검색은 제한된 범위만 반환한다. 조회 도중 버전이 섞이거나 노드 없는 edge가 반환되지 않아야 한다.
- 현재 코드에는 `ROLE_ADMIN` 발급·검증 경로가 없다. 권한 주체를 확정하기 전에는 쓰기 API를 열지 않는다. 인증 실패·권한 부족, 입력 오류, 없는 참조, 중복 관계, 오래된 버전, 저장 실패를 기존 오류 체계로 문서화한다.

## 구현 순서와 화면 계약

1. 관리자 권한의 신뢰 가능한 발급·검증 경로와 기준 스냅샷의 DB 적재 절차를 확정하고 002 SQL 적용을 검증한다.
2. 관리자 노드·관계 및 변경 이력의 Oracle/H2 DDL, unique/FK 제약을 작성한다. 원본 DB 읽기·관리자 저장은 Infrastructure에, 버전 합성·검증은 Application/Domain에 둔다.
3. 공개 조회 API, 관리자 생성 API, DTO, Swagger interface 및 클라이언트 계약 문서를 구현한다. DB commit 후 같은 버전의 조회가 보이게 하고 중복·충돌을 검증한다. 합성 JSON 재출력은 후속 작업이다.
4. 후속 관리자 UI는 그래프 화면에서 장르 검색/선택 → 새 장르 입력 또는 기존 장르 선택 → 관계 유형·방향·사유 확인 → 저장 → 반환 버전으로 재조회하는 흐름이다. 일반 사용자는 조회만 한다. `tag-note-client/tag-note-react/src/`는 현재 사용자 지시로 Codex 수정이 제한되어 있어 이 계획에서는 화면 요구와 API 계약만 정의한다. 화면 구현은 별도 명시적 요청이 있을 때 착수한다.

## Acceptance Criteria

- 기준 스냅샷을 적재한 웹 DB에서 전체 그래프·인접 그래프·검색 결과가 같은 버전의 유효한 노드/edge로 반환된다. 원본 출처·방향·다중 부모가 보존된다.
- 관리자만 로컬 장르와 기존/신규 장르 사이 관계를 추가한다. 추가 후 조회에 반영되고 원본 스냅샷과 내부 `tag_parent`는 그대로다.
- 같은 요청 재시도, 동명·다른 MBID, 기존 edge, 없는 참조, 자기참조/cycle, 오래된 버전, 동시 추가를 검증한다. 오류 시 반쪽 관계와 중복 배포 버전이 남지 않는다.
- 익명/일반 사용자의 쓰기 차단, Swagger·DTO·오류 형식 일치, 전체 그래프 크기 및 인접 조회의 제한·성능을 확인한다.
- Oracle/H2 스키마와 기준 데이터 적재, 사용자 실행 테스트 결과, diff·아키텍처 리뷰를 확인한 뒤 completed로 이동한다.

## 범위와 검증

오프라인 증분 입력, 정기 재수집, 관계 삭제·병합, 합성 JSON/INSERT 재출력, System Tag 매핑과 `tag_parent` 승인, 클라이언트 화면 구현은 이번 서버 마일스톤 밖이다. 화면 요구는 위 API 계약에 반영한다. 명세·ADR 충돌은 구현 전에 보고하고 Human Review를 거친다.

테스트 코드는 구현 시 작성한다. 빌드·테스트·자동 검증은 사용자만 실행한다.

```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

이번 수정은 문서 변경이다. 코드·DDL·DB 적재·테스트 실행은 수행하지 않았다.


## 종료 기록 — 2026-11-24

- 사용자가 이 Plan의 완료 처리를 명시적으로 요청하여 `plans/completed/`로 이동했다. 기존 API 계획은 이력으로 보존한다.
- 확인한 Plan과 progress에는 Human Review 대기·구현 미착수로 기록되어 있고, 현재 API 소스에서 계획의 `/api/genre-graph` 및 `/api/admin/genre-graph` 구현을 확인하지 못했다. 이번 작업은 문서 종료 처리이며 서버 구현이나 설계 승인으로 간주하지 않는다.
- ADR-035는 Human Review 초안 상태를 유지한다. 관리자 권한, 별도 저장 계층, 합성 버전 및 API 계약의 확정·구현 완료를 주장하지 않는다.
- 기준 데이터의 웹 DB 적재, Oracle/H2 적용, API 동작·성능·동시성, 수용 기준 및 사용자 실행 검증 결과는 미확인이다. Codex는 빌드·테스트·자동 검증을 실행하지 않았다.
- 향후 구현을 재개할 때에는 관련 ADR과 실제 코드를 다시 확인하고, 작은 마일스톤으로 계획을 수립해 Human Review를 거친다.
