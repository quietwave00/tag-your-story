# TAG-COLLECTION-001 · Track/Album 태그 수집 상태 통합

- 2026-11-24 Human Review 승인. 구현 후 사용자 검증 대기.
- 2026-12-01 정적 코드 리뷰 결과를 반영해 범위를 변경했다(아래 "2026-12-01 변경" 참고). 같은 날 사용자 구현 요청으로 변경 범위를 승인했다. 구현 후 사용자 검증 대기.

## 목표

같은 Track·Album의 성공한 외부 요청을 재사용하고 실패한 제공자만 다음 import에서 재시도한다. 동기 POST, 읽기 전용 태그 GET, Track 직접·Album 상속 및 수동 태그 정책을 유지한다.

예산 초과·프로세스 중단·진입 경로 차이 때문에 수집 결과가 잘못 확정되거나 이후 요청이 연쇄로 시간 초과되지 않게 한다.

## 설계와 범위

### 기존 승인 범위

- System Tag 테이블 8개 중 두 완료 marker와 Album provider 저장소를 대상·제공자별 tag_collection_state로 통합한다. 원본 문자열과 evidence는 Observation에 보존한다.
- Track은 MusicBrainz·Last.fm, Album은 활성 제공자별로 수집한다. 같은 Album을 선택한 모든 요청이 같은 상태를 사용한다. 정상 완료, 미발견, 빈 결과를 재사용하고 실패·시간 초과만 재시도한다.
- 외부 HTTP와 DB transaction을 분리한다. 작업 소유권은 만료 후 재획득할 수 있다. 저장 직전 token을 검증하고 근거·projection·완료 상태를 하나의 transaction으로 반영한다.
- 개발 DB는 재생성한다. Oracle 및 H2에서 대상 FK와 제공자별 유일성을 보장한다. 기존 자료 이관은 이번 범위에서 필요하지 않다.
- 저장 결과 우선 응답과 비동기 점진 공개는 후속 마일스톤이다. ADR-032 변경 및 API 계약 검토가 필요하다.

### 2026-12-01 변경 (리뷰 반영, 승인)

아래 네 항목은 기존 수용 기준("만료·저장 실패", "실패 제공자 재시도")을 충족하는 데 직접 필요해 이번 범위에 포함한다. ADR-032·036의 결정은 바꾸지 않는다.

1. **예산을 넘긴 작업이 공유 executor를 점유하지 않게 한다**
   - 현재 문제: `ExternalEnrichmentCollector`의 `CompletableFuture.cancel(true)`는 실행 중인 스레드를 중단하지 않는다. 시간 초과된 provider 작업이 전역 고정 3-thread 풀을 계속 점유하고, 뒤 요청의 작업은 큐에서 예산을 모두 소모한다.
   - 변경: 모든 외부 요청은 시작 전에 남은 예산을 검사하고, 부족하면 호출하지 않고 TIMEOUT으로 끝낸다. MusicBrainz request gate 대기도 남은 예산을 넘기면 호출 없이 TIMEOUT으로 끝낸다. 이미 시작된 요청은 connect/read timeout 안에서 끝나도록 둔다(3번에서 결과를 보존한다).
   - executor 크기와 큐 정책은 바꾸지 않는다. 바꿀 필요가 측정으로 확인되면 보고 후 결정한다. (2026-12-02 측정 후 변경 5로 결정)
2. **lease 만료 시간을 응답 예산 기준으로 맞추고 대기 방식을 바꾼다**
   - 현재 문제: `JdbcTagCollectionState`의 lease가 300초로 고정되어 있다. 프로세스가 중단되면 5분 동안 같은 Album의 모든 import가 12초 예산을 채운 뒤 TIMEOUT이 된다. 대기자는 50ms마다 Album 행 `SELECT … FOR UPDATE`를 실행해 결과 저장과 잠금을 경합한다.
   - 변경: lease는 `total-first-load-budget-ms`에 여유 시간을 더한 설정값으로 둔다. 대기자는 잠금 없이 상태만 조회하고, 조회 간격은 백오프로 늘린다. 소유권 획득·저장 시점에만 Album 행을 잠근다.
3. **예산 이후 도착한 성공 결과를 보존한다**
   - 현재 문제: `TagCollectionService`가 HTTP 결과를 받은 뒤 예산이 0이면 결과를 TIMEOUT으로 바꿔 저장해, 다음 import에서 같은 호출을 반복한다.
   - 변경: lease token이 유효하면 실제 결과(SUCCESS/EMPTY/NOT_FOUND)를 저장한다. 현재 요청의 응답에는 반영하지 않아도 된다. token 검증 실패 시 쓰기 차단은 유지한다.
4. **곡에서 진입한 MusicBrainz Album 수집에 검색 fallback을 둔다**
   - 현재 문제: `collectAlbumFromTrack`가 Recording 연결 Release Group을 유일하게 매칭하지 못하면 앨범명 검색 없이 NOT_FOUND를 던진다. 이 상태가 재사용되어 이후 Album 상세 진입에서도 재검색하지 않는다. 진입 경로에 따라 같은 Album의 결과가 달라진다.
   - 변경: 유일 매칭 실패 시 남은 예산이 있으면 `collectAlbum`의 canonical/원제 검색 경로로 이어간다. 예산이 부족해 fallback을 수행하지 못하면 NOT_FOUND가 아니라 TIMEOUT으로 기록해 재시도 대상으로 남긴다.

### 2026-12-02 변경 (측정 결과 반영, 승인)

5. **MusicBrainz provider 작업을 전용 executor에서 실행한다**
   - 근거: `TagCollectionScenarioTest`(신규 곡 4개 동시 import, 예산 1.5초, gate 간격 0.3초) 실행 결과, MusicBrainz 작업 3개가 예산 안의 gate 대기로 공유 3-thread executor를 모두 점유했다. Discogs·Last.fm(각 50ms) branch 5건이 TIMEOUT되었고 그중 4건은 시작조차 못 했다. 변경 1은 예산을 넘는 대기만 끊으므로 이 문제를 막지 못한다.
   - 변경: `tag.enrichment.musicbrainz.executor-size`(기본 2)로 MusicBrainz 전용 executor를 두고, 나머지 provider는 기존 `executor-size` executor를 쓴다. MusicBrainz는 gate가 요청을 직렬화하므로 스레드를 늘려도 처리량이 늘지 않는다. 2개로 둔 것은 늦게 끝나는 진행 중 요청이 다음 import의 MusicBrainz branch를 막지 않게 하기 위함이다.
   - 결정 경위: executor 크기 확대(동시 import 수가 늘면 재발), gate 비동기 예약(구조 변경이 커 별도 마일스톤) 대신 이 안을 사용자가 선택했다.

### 2026-12-01 구현 기록 (사용자 검증 대기)

- 변경 1: `EnrichmentDeadline`에 작업 스레드 연결(`bind`/`requireActive`)을 추가하고 `ExternalEnrichmentCollector`가 provider 실행 동안 예산을 연결한다. Discogs·Last.fm client는 요청 시작 전, MusicBrainz request gate는 대기 전에 예산을 검사한다. gate는 대기가 남은 예산을 넘으면 slot을 소비하지 않고 TIMEOUT을 던진다. client port 시그니처는 바꾸지 않았다.
- 변경 2: `tag.enrichment.collection-lease-margin-ms`(기본 10000)를 추가하고 lease를 `total-first-load-budget-ms + margin`으로 계산한다. `TagCollectionState.availability`(잠금 없는 조회)와 50→400ms 백오프 대기를 추가했다.
- 변경 3: `TagCollectionService`에서 예산 만료 시 결과를 TIMEOUT으로 바꾸던 처리를 제거했다. token이 유효하면 실제 결과를 저장한다.
- 변경 4: `MusicBrainzExternalTagProvider.collectAlbumFromTrack`가 유일 매칭 실패 시 `collectAlbum` 검색으로 이어가고, 예산 부족이면 TIMEOUT을 던진다.
- 변경 5(2026-12-02): `ExternalEnrichmentCollector`가 MusicBrainz provider를 `musicBrainzEnrichmentExecutor`에, 나머지를 기존 executor에 제출한다. `ExternalEnrichmentConfig`에 전용 executor bean, `application-tag.yml`에 `musicbrainz.executor-size: 2`를 추가했다.
- 측정(2026-12-02, 변경 5 이전 코드): 같은 Album 시나리오는 첫 import 1508ms(TIMEOUT), 두 번째 423ms. 늦은 Album 결과 SUCCESS 저장, 모든 대상 HTTP 1회. 신규 곡 4개 동시 시나리오는 p95 1539ms, executor probe 2ms, MusicBrainz 3회. Discogs·Last.fm branch 5건이 큐 대기로 TIMEOUT되었고 재import 시 완료 branch 재호출 0회. 변경 5 이후(2026-12-02, `TagCollectionScenarioTest`·`ExternalEnrichmentCollectorTest` 통과): 신규 곡 4개 동시 시나리오는 Discogs·Last.fm 12개 branch 전부 SUCCESS, 응답 716/1020/1268/1329ms(p95 1329ms, 이전 전부 약 1539ms), MusicBrainz 5회(gate 한도), MusicBrainz TIMEOUT 3건은 재import 시 그 3건만 재호출. 같은 Album 시나리오는 첫 import 1505ms, 두 번째 831ms, 모든 대상 HTTP 1회. 두 번째 응답의 423→831ms 차이는 대기 조회 backoff(최대 400ms) 시점 차이로, 늦은 결과 저장 후 다음 조회까지의 지연이다.
- 테스트: `TagCollectionServiceTest`·`TagCollectionScenarioTest`(신규), `ExternalEnrichmentCollectorTest`(전용 executor 분리), `JdbcTagCollectionStateTest`, `MusicBrainzRequestGateTest`, `EnrichmentDeadlineTest`, `MusicBrainzExternalTagProviderTest` 갱신. Gradle 실행 결과는 미확인.

### 범위 제외 (후속 마일스톤 후보)

이번 Plan에서 구현하지 않는다. 착수할 때 각각 별도 Plan과 Human Review를 거친다. ADR 표시가 있는 항목은 기존 결정을 바꾸므로 새 ADR이 먼저 필요하다.

| 후보 | 내용 | ADR |
| --- | --- | --- |
| 재조회 기한 | EMPTY·NOT_FOUND의 영구 재사용 대신 상태·발매일 기준 재조회 기한. 신보가 발매 직후 빈 결과로 고정되는 문제 | ADR-036 변경 필요 |
| Last.fm 제목 fallback | Track error 6(NOT_FOUND) 시 canonical 제목 재조회, Album canonical 제목 fallback 추가 | 불필요 |
| MusicBrainz 호출 병합 | `/recording/{id}` 두 번 호출을 `inc` 병합으로 1회로 축소(신규 곡당 약 1.1초 절감). fixture로 응답 구조 확인 필요 | 불필요 |
| 매칭 정규화·alias | `hip-hop`/`hip hop`, `drum & bass`/`drum and bass` 등 표기 변형 매칭. MusicBrainz 장르 alias 적재 또는 매칭 전용 비교 키 | alias 정책 결정 필요 |
| 타입 승격 규칙 | Last.fm이 먼저 만든 `UNCLASSIFIED` 태그가 이후 명시적 genre/style 근거로 승격되지 않는 순서 의존 문제(ADR-033 위반) | ADR-033 후속 결정 |
| Last.fm 단독 근거 | `seen live` 등 Last.fm 단독 `UNCLASSIFIED` 태그가 최소 점수를 넘어 Album 전체 곡에 상속되는 문제, ADR-030 표시 규칙의 서버/클라이언트 위치 확인 | ADR-027 변경 필요 |
| 출처 일치 점수 | 최댓값 대신 출처별 상한을 둔 일치 가산(noisy-OR 등). 진단 로그로 효과 검증 후 결정 | ADR-004 후속 결정 |
| 상속 재계산 범위 | Album 결과 저장 시 Album 잠금 안에서 모든 Track을 순차 재계산하는 N+1 구조. 이미 계산된 Track만 갱신하거나 일괄 처리 | 불필요 |
| 계층 정리 | `TagCollectionService`의 `SubjectTagResolvedJpaRepository` 직접 의존(진단 출력용) 제거 | 불필요 |
| 수집 출처 확대 | 신곡·국내 곡 coverage 보완용 추가 제공자 및 아티스트 단위 근거 | 새 ADR 필요 |

## 수용 기준

| 상황 | 기대 결과 |
| --- | --- |
| 같은 곡 반복·동시 import | 성공한 branch의 반복 HTTP 0회, 동시 최초 branch당 1회 |
| 같은 앨범의 두 곡 | Album 요청 공유, Track 직접 근거 별도 유지 |
| 실패 제공자 재시도 | 기존 성공 결과 보존, 실패 branch만 재호출 |
| 만료·저장 실패 | 이전 token 쓰기 차단, 결과와 완료 상태 동시 rollback |
| 응답 호환 | systemTags·previewTags·tagDisplayStatus와 Board 조회, 수동 고정·숨김 유지 |
| 성능 | 같은 fixture와 동시성에서 전후의 외부 호출 수, 최초·반복·동시 import p50/p95 비교 |
| 예산 부족 시 호출 생략 (변경 1) | 남은 예산이 요청 최악 시간보다 작으면 HTTP 0회, 해당 branch TIMEOUT 기록. 앞 요청이 시간 초과돼도 뒤 요청의 provider 작업이 큐 대기로 예산을 소진하지 않음 |
| lease 만료 (변경 2) | 소유자가 결과를 저장하지 않고 사라지면 lease 설정 시간 이후 다른 요청이 소유권을 재획득. 대기 중에는 Album 행 잠금 조회를 반복하지 않음 |
| 늦은 결과 보존 (변경 3) | 예산 이후 도착한 결과를 token이 유효하면 실제 상태로 저장하고, 다음 import에서 같은 branch HTTP 0회 |
| MusicBrainz executor 분리 (변경 5) | 신규 곡 동시 import에서 MusicBrainz gate 대기와 무관하게 Discogs·Last.fm branch가 예산 안에 SUCCESS |
| 곡 진입 Album fallback (변경 4) | Recording 연결 Release Group 유일 매칭 실패 시 검색 경로로 매칭되면 Album 근거 저장. 예산 부족이면 TIMEOUT으로 기록되어 다음 import에서 재시도 |

## 테스트 (작성·갱신 대상)

- `TagCollectionService`: 예산 이후 성공 결과 저장, lease 상실 시 쓰기 차단 유지, 대기자 백오프 조회.
- `JdbcTagCollectionStateTest`: 설정 기반 lease 만료와 재획득, 잠금 없는 상태 조회.
- `ExternalEnrichmentCollectorTest`: 예산 부족 시 provider 호출 생략, 앞 요청 시간 초과 뒤 후속 요청의 정상 수집.
- `MusicBrainzExternalTagProvider` 테스트: `collectAlbumFromTrack`의 검색 fallback 성공, 예산 부족 시 TIMEOUT 기록.
- MusicBrainz request gate: 대기 시간이 남은 예산을 넘으면 호출 없이 TIMEOUT.
- 기존 동시성 테스트(`ObservationProcessingConcurrencyTest`, `TagResolutionConcurrencyTest`, `TagInheritanceConcurrencyTest`)의 회귀 확인.

## 검증

사용자가 전체 test, check, scripts/verify.sh 및 성능 비교를 수행한 뒤 결과를 기록한다. 현재 실행 결과 미확인.

```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```

### 응답 시간 측정 절차

이전 코드와 새 코드에 같은 Spotify·제공자 HTTP fixture, 응답 지연, JVM 설정을 사용한다. 서로 다른 Track ID를 한 줄씩 적은 ids.txt를 준비한다. 각 시나리오 전에 로컬 DB와 fixture 호출 카운터를 초기화하고 동일한 별도 ID로 JVM을 예열한다. 다음 명령의 scenario를 first, repeat, concurrent로 바꿔 각각 실행한다.

```bash
python3 scripts/measure-tag-import.py ids.txt --scenario concurrent --clients 4
```

측정기는 성공한 import의 p50/p95(ms)를 출력한다. repeat는 각 ID를 한 번 예열한 뒤 다음 요청만 측정한다. concurrent는 같은 ID에 네 요청을 보낸다. fixture 서버에서 제공자·대상별 HTTP 호출 수를 함께 기록한다. 비교 수치는 사용자 실행 후 기입한다.

변경 1~3의 시나리오는 `TagCollectionScenarioTest`로 검증한다. 실제 `TagCollectionService`·collector·3-thread executor·MusicBrainz gate·JDBC 수집 상태(H2)를 쓰고 provider HTTP만 고정 지연 fixture로 둔다. 실행 시 `[scenario ...]` 줄에 응답 시간, p95, 상태, 대상별 HTTP 호출 수가 출력된다.

- 서로 다른 신규 Track 4개 동시 import(예산 1.5초, gate 간격 0.3초): Discogs·Last.fm branch 전부 SUCCESS(변경 5), 예산 밖 HTTP 시작 0회, MusicBrainz 호출 수가 예산 내 gate slot 수 이하, import 반환 직후 공유 executor 즉시 사용 가능, 미완료 branch는 TIMEOUT으로 남고 재import 시 완료 branch 재호출 0회.
- 첫 요청 시간 초과 직후 같은 Album의 다른 Track import(MusicBrainz Album 지연 1.8초 > 예산 1.5초): 두 번째 Track의 직접 branch가 큐 대기 없이 SUCCESS, 늦게 도착한 Album 결과가 SUCCESS로 저장되고 Album HTTP는 provider별 1회.

## Closure Record

- 2026-12-03 사용자 완료 처리 요청으로 `plans/completed/`로 이동했다.
- 2026-12-03 사용자가 `./gradlew test`, `./gradlew check`, `./scripts/verify.sh` 검증 결과를 확인했다고 전달했다. 이를 검증 근거로 완료 처리한다. 성능 비교 수치(p50/p95, 시나리오 출력)는 전달받지 않아 이 문서에 기입되지 않았다.
