# TagNote React Frontend Roadmap

## 문서 역할과 현재 상태

- 이 문서는 클라이언트 마일스톤의 **순서와 의존성**을 관리한다. 아키텍처·시각 언어는 `agents/client/frontend_spec.md`, `design_spec.md`, 세션 규칙은 `agents/client/AGENTS.md`, 도메인별 서버 계약은 `agents/client/api-contract.md`를 따른다.
- 갱신일: 2026-12-08. 대상: `tag-note-react/`. 기존 React 구현은 유지하며 작은 마일스톤으로 진행한다.
- 완료 기반: Vitest 테스트 명령, `I18N-001` 한국어/영어 전역 UI 다국어화, Header 메뉴 재구성, `M2-1` API 오류와 access token 재발급 정합성, `M2-2` OAuth 쿠키와 인증 수명주기 정합성, `M2-3` 인증 필요 mutation의 로그인 유도.
- `M2-1`~`M2-3`은 구현을 마쳤고 사용자가 완료를 확인해 `completed/`에 기록했다. M3 이후 순서와 컬렉션 전환의 선행 관계는 아래에서 관리한다.
- 2026-11-16 사용자 지시로 `AUTH-EMAIL-001`, `M4-1`, `M4-2`, `M4-3`, `MY-PAGE-001`, `UI-REFINEMENT-001`의 관리 상태를 완료로 변경하고 `completed/`에 보관한다. 실행 테스트·lint·build와 브라우저·실행 서버 검증 결과는 전달받지 않았으므로 통과로 기록하지 않는다. 세부 이력과 남은 검증 항목은 각 Plan에 남긴다.
- 2026-12-01 사용자 지시로 [GENRE-GRAPH-UI-001.md](completed/GENRE-GRAPH-UI-001.md), [TRACK-ALBUM-GENRES-001.md](completed/TRACK-ALBUM-GENRES-001.md), [DETAIL-GENRE-PREVIEW-001.md](completed/DETAIL-GENRE-PREVIEW-001.md)의 관리 상태를 완료로 변경하고 `completed/`에 보관한다. 실행 테스트·lint·build와 브라우저 검증 결과는 전달받지 않았으므로 통과로 기록하지 않는다. 아래 세 항목의 "검증 대기" 표기는 완료 처리 이전 이력이다.
- 2026-12-08 사용자 지시로 USER-TAG-CLIENT-001·002를 관리상 완료 처리했다. 002의 구현은 001의 드롭다운에 통합되어 있다. 실행·화면 검증 결과는 각 완료 Plan에 기록한다. 003은 구현 미착수다.
- 2026-12-03 사용자 요청으로 UserTag 컬렉션의 전체 요구를 번호별 세 마일스톤으로 사전 문서화했다. [전체 계획과 요구사항 대응](active/USER-TAG-CLIENT-README.md)에 근거·계약 위험·제외 범위를 기록한다. 001은 개별 구현 지시를 받아 착수했으며, 최신 사용자 지시로 001·002 동작은 드롭다운 범위에 통합했고, 003은 별도 구현 지시 후 착수한다.
- 2026-11-25 사용자 승인으로 Track·Album 상세 태그의 장르 미리보기를 구현했다. 후속 사용자 요청에 따라 목록 패널을 마우스 근처에 고정되는 지도 창으로 변경했다. 기존 Canvas·중앙 이동·지도/좌표 캐시를 재사용하며 첫 클릭 지연 로딩과 직접 이웃·오류 처리를 유지한다. 후속 디자인 요청으로 상단 안내·하단 select를 제거했다. 이후 배경 blur를 3px로 줄이고 헤더 glass 효과를 제거해 지도와 같은 단색 배경으로 맞췄다. 사용자 test·lint·build와 화면 검증 대기다.
- 2026-11-24 사용자 승인으로 장르 그래프 좌표 사전 계산·메모리 캐시를 같은 active Plan에 추가했다. 단계적 그리기·Canvas 병렬 로딩은 후속 판단으로 남기며 사용자 실행·성능 검증 후 완료 상태를 결정한다.
- 2026-11-16 Human Review 및 구현 지시로 장르 그래프의 정적 JSON 공개 탐색을 선행 구현했다. 검색·필터·Canvas·관계 패널·URL 복원과 테스트 코드를 반영했으며 사용자 실행·화면 검증 대기다. API 연결·관리자 편집은 별도 후속 범위다.
- API 계약 목록은 M1 마일스톤 대신 `agents/client/api-contract.md`에 유지한다. 각 Plan 착수 시 해당 API를 최신 서버 worktree에서 다시 확인하고 문서·구현 충돌을 보고한다.

## 마일스톤 순서

1. **M2-1 — API 오류와 access token 재발급 정합성**
   - Plan: [completed/M2-1-api-error-and-reissue.md](completed/M2-1-api-error-and-reissue.md)
   - 상태: 2026-10-26 사용자 검증 완료.
2. **M2-2 — OAuth 쿠키와 인증 수명주기 정합성**
   - Plan: [completed/M2-2-oauth-and-auth-lifecycle.md](completed/M2-2-oauth-and-auth-lifecycle.md)
   - 상태: 2026-10-26 사용자 완료 확인. 실행 로그와 실제 Google 브라우저 callback 검증 근거는 미수령.
3. **M2-3 — 인증 필요 mutation의 로그인 유도**
   - Plan: [completed/M2-3-protected-mutation-navigation.md](completed/M2-3-protected-mutation-navigation.md)
   - 상태: 2026-10-26 사용자 완료 확인. 재실행 로그와 개별 검증 결과는 미수령.
4. **M3 — App shell과 디자인 토큰 정렬**
   - 선행: 없음. M2와 독립적으로 계획할 수 있다.
5. **M4 — 홈과 Catalog 통합 검색**
   - 선행: M3.
6. **M5 — Board 호출 정리와 공개 컬렉션 조회**
   - COLLECTION-CLIENT-001~003. 기존 Track·Album·Artist 상세를 바탕으로 진행한다.
7. **M6 — 내 태그와 컬렉션 소유자 관리**
   - USER-TAG-CLIENT-003, COLLECTION-CLIENT-004. 상세 라우트와 기존 저장 기능 검증이 선행한다. 기존 Board 작성·파일 범위는 COLLECTION-004에 따라 폐기한다.
8. **M7 — 컬렉션 댓글·답글·좋아요**
   - COLLECTION-CLIENT-005·006. 선행: M2, 컬렉션 읽기 상세.
9. **M8 — 알림 및 마이페이지 좋아요 전환**
   - COLLECTION-CLIENT-007. 기존 알림 SSE를 유지하고 컬렉션 상세 링크와 좋아요 목록을 연결한다.
10. **M9 — Contact, 접근성 및 출시 검증**
    - 선행: M3~M8. 공개 태그명 검색·최근 Board 태그는 대체 API가 없다.

M3 이후의 상세 범위와 수용 기준은 실제 착수할 작은 단위의 Plan에서 정의하고 Human Review를 받는다. 구현·테스트·빌드 검증과 `completed/` 이동은 각 Plan 및 루트 `AGENTS.md`의 사용자 검증 규칙을 따른다.

## UserTag 컬렉션 — 사용자 요청으로 사전 작성한 마일스톤

서버 COLLECTION 번호와 클라이언트 Plan 번호는 별개다. 001·002는 기존 저장 작업이다. 003은 002 검증과 컬렉션 읽기 상세 이후 진행한다. 컬렉션 전환 순서와 개별 의존성은 [전환 Plan 인덱스](active/COLLECTION-CLIENT-README.md)를 따른다. 기존 React 상세·인증·마이 페이지를 기반으로 각각 착수한다.

| 순서 | Plan | 범위 | 선행 | 상태 |
| --- | --- | --- | --- | --- |
| 1 | [USER-TAG-CLIENT-001](completed/USER-TAG-CLIENT-001-save-dialog.md) | 검색·알약 드롭다운·즉시 저장/해제·메모·태그 생성 모달 | 없음 | 관리상 완료, 수정 후 사용자 검증 미확인 |
| 2 | [USER-TAG-CLIENT-002](completed/USER-TAG-CLIENT-002-memo-and-removal.md) | 공유 메모·저장 해제 | 001 | 001에 통합, 관리상 완료, 사용자 검증 미확인 |
| 3 | [USER-TAG-CLIENT-003](active/USER-TAG-CLIENT-003-my-tags.md) | 내 태그 목록·이름·공개 범위 편집·상세 진입 | 002, COLLECTION-CLIENT-002 | 초안 작성, 구현 승인 대기 |

각 Plan은 공통 오류·인증·ko/en·접근성·회귀 테스트·사용자 검증을 포함한다. API 계약은 `api-contract.md`에서 관리한다.

2026-12-08 컬렉션 전환은 001의 레거시 호출 정리부터 시작한다. Artist 저장(COLLECTION-CLIENT-008)은 기존 USER-TAG-CLIENT-001·002 사용자 검증 후 별도로 진행할 수 있다. 신규 Plan과 갱신된 003은 개별 구현 지시 대기다.
