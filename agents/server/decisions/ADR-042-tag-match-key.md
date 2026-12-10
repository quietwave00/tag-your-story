# ADR-042 — 구분자를 무시하는 태그 매칭 키

## Decision

`tag`에 `match_key` 컬럼(not null, non-unique, index `(match_key, status)`)을 둔다. 값은 정규화 이름에서 공백과 `-`를 모두 뺀 문자열이다(`bossa nova`, `bossa-nova`, `bossanova` → `bossanova`). 규칙은 `NormalizedTagName.matchKey()` 한 곳에 둔다. 장르 시드 SQL만 `REGEXP_REPLACE(normalized_name, '[ -]', '')`로 같은 값을 계산하고, 테스트로 두 결과가 같은지 확인한다. 구분자만으로 된 이름은 빈 키 대신 정규화 이름을 키로 쓴다.

System Tag bootstrap 매칭 순서는 승인 alias → `normalized_name` 정확히 일치 → `match_key` 일치 → 신규 생성 후보다. 키 일치는 키 하나에 ACTIVE 태그가 정확히 하나일 때만 MATCHED다. 둘 이상이면 매칭하지 않고 기존처럼 신규 생성 후보가 된다.

변형 표기용 alias 행이나 새 `AliasSource` 값은 만들지 않는다.

## Reason

Last.fm `Bossanova`와 장르 지도 `bossa nova`처럼 표기만 다르면, mbid 없는 새 태그가 생겨 장르 지도와 연결이 끊긴다. `normalized_name`은 하이픈 등 의미 있는 punctuation을 보존해야 하므로 정규화 규칙을 넓히지 않고 별도 키로 흡수한다.

MusicBrainz에서 `hyper techno`(1990s)와 `hypertechno`(2020s)는 서로 다른 장르이고 관계도 다르다. 키가 같다고 합치면 장르 지도가 왜곡되므로 키는 유일하지 않게 두고, 충돌하면 자동 매칭하지 않는다.

## Consequence

변형 표기는 기존 태그로 매칭되고 표시명은 기존 태그 이름이다. 원문은 `ExternalTagObservation`에 남는다. ADR-037의 시드 재사용 규칙(mbid 또는 mbid 없는 `normalized_name` 일치)과 alias 충돌 검사는 그대로다. 시드는 `match_key`를 함께 저장·갱신한다.

키 충돌이 있는 이름은 원문 `normalized_name`으로 새 태그가 생기고, 이후에는 정확히 일치 단계에서 매칭된다. 한 배치·동시 수집에서 같은 키의 변형이 각각 새로 생성되는 경우는 통합하지 않는다. 그 뒤로 그 키는 충돌로 취급된다. preparedMatches 없는 `ObservationWriteService.matchNewObservations`는 alias만 사용한다. 기존 데이터 이관은 하지 않는다. Oracle은 `db/tag_match_key_oracle.sql`을 적용한다.
