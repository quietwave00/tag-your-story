# ADR-035 — 관리자 장르 그래프 추가분과 합성 조회 (Human Review 초안)

## Decision

ADR-034의 `mbg_*` MusicBrainz 불변 스냅샷을 원본 계층으로 보존한다. 관리자 생성 장르와 관계는 별도의 영속 계층에 기록하고 공개 조회 API가 선택된 원본 graphVersion과 관리자 revision을 합성한다. 합성 결과에 별도 graphVersion을 부여해 한 응답 안의 노드와 관계가 같은 버전인지 식별한다.

MBID 없는 관리자 장르는 `local:genre:{UUID}`로 식별하며 MusicBrainz 장르 ID를 가장하지 않는다. 실제 MBID가 확인된 경우에만 `musicbrainz:genre:{MBID}`를 사용한다. 관리자 관계는 출처, 작성 주체, 사유와 시각을 보존한다. 삭제·병합은 별도 결정 전에는 제공하지 않는다.

관리자 쓰기는 검증된 관리자 권한에만 허용하고 기준 합성 버전 비교, DB unique/FK, 요청 중복 방지 키로 동시성·재시도를 처리한다. 원본 스냅샷이나 내부 System Tag의 `tag_parent`를 자동 수정하지 않는다.

## Reason

사용자는 수집 결과를 그래프로 보여주고 관리자가 같은 화면에서 새 장르와 연결을 추가하기를 원한다. 원본 스냅샷을 직접 변경하면 MusicBrainz 근거와 관리자 판단이 섞이고 ADR-034의 불변 export 검증이 깨진다. 별도 계층과 합성 버전으로 두 출처를 구분하면 공개 조회와 관리자 편집을 같은 그래프 UI에 제공할 수 있다.

## Consequence

관리자 계층의 Oracle/H2 schema, 권한 발급·검증, 합성 조회 API, 변경 이력, 새 버전 계약이 필요하다. 002의 `schemaVersion=1` 정적 JSON은 그대로 두며 합성 API 응답 계약은 별도로 정의한다. `local` 메모리 DB를 별도 batch 프로세스가 공유할 수 없으므로 웹 프로세스의 기준 데이터 적재 절차가 필요하다. 관리자 UI와 합성 JSON/SQL 파일 export는 별도 마일스톤이다.

이 초안은 ADR-034의 002 범위를 소급 변경하지 않는다. 구현 여부와 사용자 검증 상태는 progress 및 003 Plan에서 관리한다.
