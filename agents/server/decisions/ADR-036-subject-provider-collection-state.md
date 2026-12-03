# ADR-036 · Track과 Album의 제공자별 수집 상태

## Decision

ADR-029의 Album 전용 상태·원본 복사본 및 ADR-010의 빈 결과 marker를 tag_collection_state로 대체한다. Track 또는 Album 하나와 제공자 하나가 수집 단위다. 완료된 조회의 근거는 Observation에 저장한다. 성공·빈 결과·없는 대상은 재사용하며 실패·시간 초과는 다음 import에서 재시도한다.

## Reason

대상 전체의 완료 marker와 이미 존재하는 projection만으로는 다른 제공자의 실패를 구분할 수 없다. 같은 Album의 곡들이 공유하는 근거와 각 Track의 직접 근거를 독립적으로 조회하고 재시도할 필요가 있다.

## Consequence

일괄 상태 조회 후 필요한 제공자만 호출한다. DB에서 소유권 token과 만료 시각을 검사하고 성공 결과와 완료 상태를 함께 커밋한다. Album 단위로 결과 쓰기를 직렬화해 상속 변경과 Track 계산의 경합을 방지한다. 실패 시 다음 import에서 다시 시도할 수 있다. ADR-032의 동기 HTTP 계약을 유지한다.
