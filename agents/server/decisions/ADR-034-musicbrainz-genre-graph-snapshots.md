# ADR-034 — 외부 장르 그래프의 수집 체크포인트와 불변 배포 버전

## Decision

MUSICBRAINZ-GENRE-GRAPH-002의 외부 그래프를 내부 Tag taxonomy와 분리된 `mbg_*` 테이블에 저장한다. 명시적으로 실행하는 offline JDBC adapter를 사용하며 서버의 JPA scan이나 기존 enrichment 경로에 연결하지 않는다.

수집 run은 목록 snapshot·선택 범위·시작 시각을 고정한다. 각 페이지의 retained 결과, 마지막 성공 시각, 현재 실패/성공 상태를 하나의 CLOB 체크포인트로 같은 짧은 transaction에서 저장한다. 재개는 같은 run의 성공 페이지를 건너뛰고 실패·부분·미확인 페이지만 다시 요청한다. 부분 결과와 재시도에서 사라진 관계는 삭제하지 않고 출처 근거와 진단을 보존한다.

확정 graphVersion은 node·edge·evidence와 페이지 상태를 한 transaction으로 insert한다. node identity는 버전 내 MBID, edge identity는 버전 내 `(source,target,type)`다. 동일 버전의 재저장은 같은 내용일 때만 허용한다. 확정된 버전은 갱신하지 않으므로 export의 여러 SELECT가 같은 버전의 데이터를 읽는다. 한 run을 재개해 확정하면 새 graphVersion을 발행하며 기존 부분 버전도 보관한다.

수집 소유권은 singleton DB row의 UUID token으로 획득한다. HTTP 대기 동안 DB transaction/connection을 잡지 않는다. 각 저장 transaction은 소유권 row를 잠그고 token을 확인한다. 자동 만료는 없으며 비정상 종료 시 운영자가 이전 프로세스 종료를 확인하고 정확한 token으로 해제한다. 이전 token의 후속 commit은 차단한다. 같은 DB의 수집기는 직렬화되지만 다른 DB나 기존 enrichment의 요청 한도까지 공유하지는 않는다.

JSON에는 고정 버전 시각과 출처를 담고, 정렬한 결과를 임시 파일에 기록한 뒤 단독 역직렬화·DB equality 검증 후 같은 디렉터리에서 atomic move한다. 실패 시 비원자적 교체로 fallback하지 않는다. 부분 결과는 버전별 별도 파일로 저장한다. cycle·다중 부모·자기참조 및 재시도에서 사라진 관계 진단은 수집 완전성과 별개다.

## Reason

DB 연결 없이 사용하는 JSON과 DB의 출처 근거가 같은 버전에 속해야 한다. mutable graph를 export 도중 읽으면 서로 다른 시점의 node/edge가 섞일 수 있다. 페이지별 짧은 저장과 불변 publication을 분리하면 HTTP transaction 부재, 중단 복구, export 단독 재실행을 함께 보장할 수 있다.

명시적인 offline 실행에는 scheduler·lease heartbeat를 추가하지 않는다. 자동 만료 후 아직 실행 중인 수집기가 겹치는 상황을 피하고, 수동 복구의 token 검증으로 이전 실행의 저장을 차단한다.

## Consequence

영속 DB에는 독립 schema를 먼저 적용해야 한다. 기존 웹 local 메모리 H2는 별도 오프라인 프로세스가 공유할 수 없으며 해당 경로의 지원은 후속 설계가 필요하다. run 체크포인트 CLOB은 Java record 계약과 함께 관리하며, 향후 호환되지 않는 변경에는 migration이 필요하다. DB 버전은 append-only이므로 보관 용량을 관리해야 하며 자동 정리는 이번 범위 밖이다. 프로세스 비정상 종료 후 운영자의 명시적 소유권 복구가 필요하다.

내부 System Tag 매핑, tag_parent 승인, 공개 API, 자동 scheduler, 신규 장르의 증분 변경은 포함하지 않는다. 003은 이 버전 구조를 재사용할 수 있지만 아직 구현하지 않는다. 구현 여부와 사용자 검증 상태는 progress와 active Plan에 기록한다.
