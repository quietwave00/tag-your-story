# TAG-MATCH-KEY-001 · 태그 매칭 키(`tag.match_key`)

> 2026-12-08 Human Review 승인, active 저장. 구현은 사용자 지시 후 시작한다.

## Context

외부 태그와 장르 지도의 이름 표기가 다르면 연결이 끊긴다. 예를 들어 Last.fm은 `Bossanova`, 장르 지도는 `bossa nova`다.

- 매칭(`TagBootstrapService.prepare`)은 승인된 alias → `normalized_name` 정확히 일치 순서로 태그를 찾는다.
- `TagNameNormalizer`는 NFKC, 소문자 변환, 공백 압축만 한다. 그래서 `bossanova`는 실패하고, mbid 없는 새 태그가 생긴다.
- mbid가 없으니 `SystemTagResponse.genreGraphNodeId`가 null이 되고, 지도로 연결되지 않는다.

해결 방향(사용자 결정, 2026-12-08):
- `tag`에 매칭용 키 컬럼 하나를 추가한다.
- 장르 시드와 enrichment 태그 생성이 같은 규칙으로 키를 저장한다.
- 매칭에 키 일치 단계를 하나 더한다.
- 별도 alias 행이나 새 `AliasSource` 값은 만들지 않는다.
- 운영 전이므로 기존 데이터 이관은 하지 않는다. 개발 DB는 H2이고 재시작마다 재생성된다.

## 사용자 결정 (2026-12-08)

- 변형 alias 행 생성 대신 `tag.match_key` 방식을 쓴다.
- `hyper techno`(1990s)와 `hypertechno`(2020s)는 MusicBrainz에서 서로 다른 장르이고 관계도 다르므로 합치지 않는다.
  - 키가 겹치는 것을 허용한다(non-unique).
  - 키가 둘 이상의 태그를 가리키면 매칭하지 않고 기존 동작을 따른다.

## 범위

### 1. 키 규칙 (domain, 한 곳)

- `NormalizedTagName`(또는 `TagNameNormalizer`)에 `matchKey()`를 추가한다.
- 규칙: 정규화 이름에서 공백과 `-`를 모두 제거한다.
  - `bossa nova`, `bossa-nova`, `bossanova` → `bossanova`
  - `post-rock`, `post rock` → `postrock`
- 이 함수 외에 키 규칙을 다른 곳에 중복하지 않는다. 시드 SQL만 예외인데, 일치 여부를 테스트로 고정한다(아래 3번).

### 2. 스키마·Entity

- `TagEntity`에 `matchKey`(`match_key varchar(255) not null`)를 추가한다.
  - 생성자에서 `normalizedName`과 함께 계산한다. 생성 경로는 `TagEntity.create` 하나다.
  - non-unique index `idx_tag_match_key_status (match_key, status)`를 둔다.
- `init_schema.sql`을 갱신한다.
- 새 Oracle DDL `db/tag_match_key_oracle.sql`을 만든다. 형식은 기존 `tag_mbid_oracle.sql`과 같게 한다.
- H2는 Hibernate DDL을 쓴다.

### 3. 장르 시드 SQL

- 기존 `…5c2684b8….local.sql`(H2 MERGE)과 `…prod.sql`(Oracle `seed_genre`)의 INSERT·UPDATE에 `match_key`를 추가한다.
  - 값은 `REGEXP_REPLACE(normalized_name, '[ -]', '')`로 계산한다.
  - 두 파일은 생성기 없이 git 미추적 상태로 관리되고 있으므로 직접 수정한다.
- 기존 태그 재사용 조건(mbid 또는 mbid 없는 `normalized_name` 일치)과 alias 충돌 검사는 유지한다.

### 4. 매칭 단계 추가 (`TagBootstrapService.prepare` 한 곳)

- 순서: 승인 alias → `normalized_name` 정확히 일치 → **`match_key` 일치(새 단계)** → 신규 생성 후보.
- 앞 두 단계에서 매칭되지 않은 이름의 키를 모아 `TagJpaRepository.findByMatchKeyIn(keys)`로 한 번에 조회한다(N+1 없음).
- 키 하나에 ACTIVE 태그가 정확히 하나면 MATCHED다.
  - 0개면 기존과 같이 신규 생성 후보가 된다.
  - 2개 이상이면 매칭하지 않고 기존과 같이 신규 생성 후보가 된다(`hyper-techno` 같은 경우). 새 태그는 원문 `normalized_name`으로 만들어지고, 다음부터는 정확히 일치 단계에서 매칭된다.
- 진단 이벤트에 `matchKeyMatched` 건수를 추가한다.

## 범위 밖

- `ObservationWriteService.matchNewObservations`(preparedMatches 없는 alias 전용 경로)는 기존 동작을 유지한다.
- 한 수집 배치 안에서 서로 다른 변형(`bossanova`, `bossa-nova`)이 동시에 신규 생성되는 경우의 통합. 동시 수집으로 키가 같은 태그 두 개가 생기는 경우도 마찬가지다.
  - 운영 전 드문 경우다. 이 경우 이후 키 매칭이 2개 이상이 되어 정확히 일치 단계로만 매칭된다.
- MusicBrainz 공식 장르 alias, `&`↔`and`·`rnb` 같은 구분자 외 변형, 관리자 alias.
- 기존 데이터 이관. 표시 이름과 API 계약도 바꾸지 않는다. Swagger 변경도 없다.

## 동작 변화

변형 표기가 들어오면 기존 태그로 매칭된다. 표시명은 기존 태그 이름이다(`#Bossanova` → `#bossa nova`). 원문은 `ExternalTagObservation`에 남는다.

## 테스트

- 키 규칙 단위 테스트
  - `bossa nova`/`bossa-nova`/`bossanova` 동일
  - `post-rock`/`post rock` 동일
  - 단어 하나짜리 이름은 그대로
  - `hyper techno`/`hypertechno` 키 충돌
- `TagEntity` 테스트: 생성 시 `matchKey`가 계산된다.
- `TagBootstrapServiceTest`
  - 장르 태그 `bossa nova`가 있으면 Last.fm `Bossanova` 입력이 MATCHED되고 새 태그를 만들지 않는다.
  - 정확히 일치가 키 일치보다 우선한다(`hypertechno` 입력 → `hypertechno` 태그).
  - 키가 2개 태그를 가리키면 신규 생성 후보가 된다.
  - 키 조회는 쿼리 1회다.
- `LocalGenreTagSeedTest`(batch, H2)
  - 시드 적재 후 2,222개 전부 `match_key`가 Java `matchKey()` 결과와 같다. SQL과 Java 규칙의 일치를 여기서 보장한다.
  - 기존 재실행·충돌 검증은 유지한다. 테스트의 `CREATE TABLE tag`에 컬럼을 추가한다.
- `TagJpaRepository`/JPA 테스트: `findByMatchKeyIn`.

## 문서

- ADR-042 `ADR-042-tag-match-key.md`
  - 구분자 무시 매칭 키
  - 키 충돌 시 매칭하지 않는 정책
  - 장르를 합치지 않는 이유(hyper techno 사례)
  - ADR-037의 재사용 규칙은 유지
- `server_tag_feature_architecture.md`: 매칭 순서에 키 단계를 추가한다.
- `progress.md`: 이번 마일스톤 기록.
- `current_state.md`: 해당 부분이 있으면 갱신한다.

## 검증 (사용자 실행)

1. `./gradlew test`
2. `./gradlew check`
3. `./scripts/verify.sh`
4. 수동 확인: 로컬 기동 → Last.fm `Bossanova`가 붙는 앨범 상세 → `#bossa nova` 클릭 시 장르 지도 노드로 연결

## 구현 기록 (2026-12-08)

- Plan에 없던 경계 처리 두 가지
  - `matchKey()`는 구분자만으로 된 이름(`-` 등)에 빈 문자열 대신 정규화 이름을 돌려준다. Oracle에서 빈 문자열이 NULL이 되어 NOT NULL 제약에 걸리는 것을 막는다. 시드 2,222개에는 해당 이름이 없고 `LocalGenreTagSeedTest`가 일치를 확인한다.
  - `db/tag_match_key_oracle.sql`은 컬럼 추가 → 기존 행 키 채움(`UPDATE`) → NOT NULL → index 순서다. 행이 있는 테이블에 NOT NULL 컬럼을 바로 추가할 수 없어서다. 데이터 이관 범위를 넓힌 것은 아니다.
- 시드 MERGE/프로시저의 갱신 조건(`WHEN MATCHED AND ...`)은 바꾸지 않았다. 키는 `normalized_name`에서 정해지므로 기존 조건으로 충분하다.
- `current_state.md`에는 해당 부분이 없어 갱신하지 않았다.
- 검증: `git diff --check`만 실행. Gradle·verify.sh는 사용자 실행 대기.

## 완료 기록

- 2026-12-19 사용자가 테스트 통과를 확인하고 완료 처리를 요청해 `plans/completed/`로 이동했다. `./gradlew test`, `./gradlew check`, `./scripts/verify.sh`는 Codex가 직접 실행하지 않았으며 명령별 결과는 전달받지 않았다. Last.fm `Bossanova`에서 장르 지도로 연결되는 수동 확인 및 Oracle DDL 실제 적용은 미확인이다.
