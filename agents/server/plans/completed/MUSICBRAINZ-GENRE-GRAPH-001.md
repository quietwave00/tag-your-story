# MUSICBRAINZ-GENRE-GRAPH-001 — 1단계: HTML 수집과 관계 정규화

> 상태: 2026-11-12 사용자 검증 확인 및 명시적 완료 요청으로 completed 이동. 아래는 이전 구현 이력이다.

> 이력:  2026-11-10 사용자 요청으로 기존 통합 Plan을 3개 active 문서로 분리했다. 사용자가 이 Plan의 구현을 지시하여 착수했다. 수집·정규화 코드와 테스트를 작성했으며 사용자 실행 검증 대기 상태다.

## 단계 연결

1. [001 — 수집·정규화](MUSICBRAINZ-GENRE-GRAPH-001.md)
2. [002 — DB 저장·정적 JSON](../active/MUSICBRAINZ-GENRE-GRAPH-002.md)
3. [003 — 신규 장르·관계 증분 확장](MUSICBRAINZ-GENRE-GRAPH-003.md)

최종 목표는 **HTML 수집 → 정규화·검증 → DB 저장 → 동일 그래프의 정적 JSON 생성**과 이후 신규 장르·관계 추가다. 각 단계는 별도 승인·구현·사용자 검증 단위다.

## 목표

`https://musicbrainz.org/genres`와 장르 상세 HTML에서 안정적인 노드 identity와 원본 방향 그래프를 추출한다. DB 저장 및 최종 JSON export는 002에서 구현한다.

## 착수 전 조사

- `agents/server/server_spec.md`, `server_tag_feature_architecture.md`, `current_state.md`, `conventions.md`, `progress.md`와 ADR 목록을 확인한다. 특히 ADR-010/027/030/033의 System Tag 생성·타입 정책과 `server_tag_feature_architecture.md`의 `tag_parent` 관리자 승인·DAG 규칙을 읽는다.
- 현행 코드/DB에 `tag_parent`가 실제로 있는지, Oracle/H2 스키마·migration 관리 방식·기존 Tag identity와 정규화 규칙을 조사한다. 설계 문서의 테이블 목록을 구현 완료로 간주하지 않는다.
- 사용자가 지정한 구현 경로는 HTML 스크래핑이다. 전체 순회 전에 소수 장르로 파서와 운영 비용을 확인한다. 대량 수집이 사이트 제한이나 안정성 문제에 걸리면 [공식 PostgreSQL 덤프](https://metabrainz.org/datasets/postgres-dumps) 추출을 대안으로 검토하고 경로 변경을 보고한다. 공식 JSON 덤프의 entity 목록에는 Genre가 없다. 웹 API의 genre lookup은 관계 `inc`를 지원하지 않는다.
- 페이지 스크래핑을 선택하면 실행 시점의 [robots.txt](https://musicbrainz.org/robots.txt)와 사이트 이용 조건을 확인한다. 현재 robots.txt의 범용 `Crawl-delay: 2`와 허용/금지 경로를 반영하고, 식별 가능한 User-Agent, 단일 요청 속도 제한, 503/429 대기·재시도 상한, 중단/재개 체크포인트를 설계한다. 상세 페이지의 DOM 구조와 링크/라벨은 변경될 수 있으므로 표본 파서를 먼저 검증한다.

## 구현 순서

1. 기존 MusicBrainz client와 요청 gate, batch 진입점 및 테스트 방식을 조사한다. 기존 enrichment 동작을 변경해야 한다면 먼저 특성화 테스트를 작성한다.
2. `house`, `deep house`, 영향·융합 관계의 양쪽 페이지와 관계 없는 페이지를 표본으로 확보한다. HTML fixture와 출처·확인 시각을 기록하고 실제 DOM에 맞춰 파서를 정한다.
3. 목록·상세 parser를 구현한다. MBID·원문 이름·URL·원본 관계 라벨을 추출하고, 정상 빈 관계와 파싱 실패를 구별한다. 알 수 없는 라벨과 잘못된 MBID는 진단에 남긴다.
4. Domain에서 관계 방향 정규화와 중복 제거를 구현한다. `subgenre of`/`subgenres`는 부모 → 하위 장르, `influenced by`/`influenced genres`는 영향 제공 → 영향 수용, `fusion of`/`has fusion genres`는 구성 장르 → 융합 장르(`FUSION`)로 정규화한다. 원문 근거는 보존한다.
5. Infrastructure HTTP adapter에 식별 가능한 User-Agent, 실행 시 robots 확인, 요청 간격, timeout, 429/503 대기와 재시도 상한을 적용한다. 재시도도 요청 제한을 거친다. Application은 수집을 조율하며 외부 HTTP 동안 DB transaction을 열지 않는다.
6. 동일 서비스에서 표본과 전체 목록을 처리할 수 있는 입력 범위를 제공한다. 이번 단계에서는 표본만 실행하고 전체 수집은 002의 저장·export 검증 후 수행한다.
7. fixture 기반 parser·정규화·요청 제한 테스트와 표본 결과 보고서를 작성한다. 자동 테스트는 실제 사이트를 호출하지 않는다.

## 002·003에 전달할 데이터 계약

- 노드는 MBID를 identity로 사용하고 파일용 ID는 `musicbrainz:genre:{MBID}`로 정한다. DB PK·배열 순서·이름에 의존하지 않는다.
- 노드와 edge를 분리한다. edge identity는 `(source, target, type)`이며 여러 부모를 허용한다. 고정 장르 enum·깊이·단일 parent 구조를 사용하지 않는다.
- 원문 이름·URL·출처·수집 시각, 관계 원문 라벨과 양쪽 페이지 근거, 성공·실패·미확인 상태를 전달한다. 중복 edge의 출처 근거를 버리지 않는다.
- cycle·자기참조·dangling MBID를 임의 수정하지 않는다. 002의 그래프 보고서가 이를 판별할 수 있도록 원본을 보존한다.
- 향후 MBID 없는 장르에도 namespace 기반 ID를 추가할 수 있게 하되 로컬 등록·병합 정책은 후속 결정이다.

## Acceptance Criteria

- 같은 관계의 양쪽 표시는 동일한 방향 edge 한 건으로 정규화되며 영향·융합 관계가 SUBGENRE로 섞이지 않는다.
- 동명·다른 MBID를 구별하고 중복 입력에도 노드·edge 집합이 동일하다.
- 다중 부모, 관계 없는 페이지, DOM 오류, 알 수 없는 라벨, 잘못된 참조에 대한 fixture 테스트를 작성한다.
- 요청 제한·재시도 상한·중단 처리와 부분 성공 보존을 검증한다.
- 표본 MBID·이름·방향·중복·누락을 기록하고, 002에서 사용할 데이터 계약을 확정한다.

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

- 2026-11-10: 수집·정규화 모델, HTML parser, 독립 HTTP adapter, 표본/전체 범위 Application service, DB 없이 실행하는 sample 진입점 및 fixture 테스트를 작성했다.
- 2026-11-12: 사용자 지적에 따라 표본 실행에서 MBID 사전 입력 의존성을 제거했다. 인자 없이 실행하면 목록에서 첫 10개 고유 장르를 선택한다. 목록은 한 번 조회하며 자동 선택·직접 지정은 같은 수집 경로를 사용한다. 사용자 실행 검증은 대기 중이다.
- 실제 HTML 표본을 확보해 원문 구조와 관계 방향을 정적으로 확인했다. 새 Java 수집기 실행과 테스트·빌드는 사용자 실행 대기다. DB·최종 JSON·전체 수집은 002 범위이며 미실행이다.
- [표본 조사·실행 안내](../../MUSICBRAINZ-GENRE-GRAPH-001-samples.md)를 참고한다. 완료 판정 및 completed 이동은 사용자 검증 결과를 받은 뒤 수행한다.

## 완료 기록 — 2026-11-12

사용자가 앞서 안내한 검증을 확인했다고 답하고 001의 completed 처리를 명시적으로 요청했다. 이를 사용자 검증 확인 근거로 완료 처리했다. 개별 실행 로그나 전체 test/check/verify.sh 실행 여부는 별도로 전달받지 않았으므로 해당 명령의 통과를 추가로 주장하지 않는다. 002 구현 착수도 함께 지시했다.
