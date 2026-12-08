# TagNote React API 계약 기준선

이 문서는 최신 서버 worktree를 정적으로 조사한 도메인·API별 기록이다. 실행 서버 계약을 검증한 결과가 아니며, 구현 범위는 해당 active Plan을 따른다. 새 세션의 읽기 순서와 계약 대조 규칙은 `agents/client/AGENTS.md`를 따른다.

## 근거와 갱신 규칙

- 참조 서버: `D:\p\tag-your-story`의 `migration-server` worktree(`feature/migration-server`). 이 문서의 항목은 작성 당시 그 worktree에서 확인한 정적 기록이다. 이후 작업에서는 **그 worktree의 현재 코드**를 다시 확인한다. 이 클라이언트 worktree 안의 서버 코드를 최신 기준으로 사용하지 않는다.
- 근거 순서: 최신 서버 worktree의 공개 `*Api.java` 문서 → 구현 Controller → Request/Response DTO → 인증 필터·예외 처리·관련 ADR. 공개 `*Api`가 없는 도메인은 그 사실을 표시한다.
- 실행 서버의 OpenAPI와 실제 HTTP 응답은 이 문서 작성 시 확인하지 않았다. 이 환경에서 Swagger 접속을 시도하지 않는다. 사용자가 curl 응답을 전달하면 별도의 실행 근거로 기록한다. 정적 문서와 Controller/DTO 또는 실행 응답이 충돌하면 임의로 선택하지 말고 보고한다.
- 공개 API를 추가·수정·삭제하는 작업에서는 이 문서의 해당 endpoint·메서드·인증·요청·응답·오류 및 근거 날짜를 같은 변경에서 갱신한다. 삭제된 API는 호출자 확인 후 계약 목록에서 제거하거나 제거 사실을 기록한다. 명시되지 않은 endpoint, 응답 필드, 인증 동작은 계약으로 취급하지 않는다.
- 2026-12-08 COLLECTION-005 갱신 근거: `domain/usertag/UserTagApi.java`·`CollectionApi.java` → Controller → DTO 정적 대조. `POST /api/user-tags/items`·`GET /api/users/me/user-tags`의 `ARTIST` 허용, Artist 공개 컬렉션 목록·count API 추가, 미리보기·상세 항목의 Artist 표현을 반영했다. 실행 응답은 미검증이다.
- 2026-12-04 COLLECTION-004 갱신 근거: 서버에서 `domain/board`, `domain/boardusertag`, `domain/file`, `CommentApi`/`CommentController`, `LikeApi`/`LikeController`와 DTO를 삭제했다(ADR-041). 아래 "제거된 API" 절 참고. 남은 `CollectionApi`·`UserTagLikeApi` 설명의 Board 대체 문구만 정리했으며 남은 API의 계약 변화는 없다. 정적 코드 기준, 실행 응답은 미검증이다.
- 2026-12-04 COLLECTION-003 갱신 근거: `domain/comment/UserTagCommentApi.java`, `domain/like/UserTagLikeApi.java`, `domain/usertag/UserTagApi.java`·`CollectionApi.java` → Controller → DTO 정적 대조. 실행 응답은 미검증이다.
- 2026-10-27 갱신 근거: 현재 접근 가능한 `/mnt/d/p/tag-your-story` 서버의 Catalog/Comment/Notification/User `*Api.java` → Controller/DTO → 관련 서비스와 예외 처리 코드를 정적으로 대조했다. 지정된 `migration-server` worktree 및 실행 서버의 Swagger/HTTP 응답은 확인하지 못했으므로 아래 신규·변경 항목을 배포 검증 완료 계약으로 간주하지 않는다.
- 서버 파일 경로의 기준은 `tagnote-api/src/main/java/com/tagnote/api/`이다. 아래 `domain/...`, `oauth/...`, `filter/...`는 이 경로에 상대적이다.

## 공통 wire 계약

- 성공 응답: `{ "success": true, "response": ... }`. `response`의 내부 구조는 API별 DTO를 확인한다.
- Controller 예외: `{ "success": false, "response": { "exceptionCode", "message", "status" } }`. JWT 필터/인가 오류: wrapper 없는 `{ "exceptionCode", "message", "status" }`. `CustomExceptionManager`와 `CustomExceptionDeniedHandler` 근거다. token 만료·위변조·invalid refresh는 실제 HTTP 401이며 다른 custom error는 HTTP 200일 수 있다. `status` 필드와 HTTP status를 혼동하지 않는다.
- 인증 요청은 `Authorization` 헤더의 JWT를 읽는다. `JwtAuthorizationFilter`는 `Authorization` 쿼리 파라미터도 읽는다. 일반 cookie를 API 인증에 사용하는 동작은 확인되지 않았다. 로그인/OAuth가 발행한 token cookie를 React가 저장소로 옮기는 것은 별도 클라이언트 동작이다.
- UI page가 1-based라도 API page가 0-based인 경로는 service 또는 mapper 한 곳에서 변환한다. 아래에서 명시하지 않은 page 기준은 추측하지 않는다.
- React 호출은 `tag-note-react/src/services/`, 인증 공유 상태는 `src/store/authStore.js`, 브라우저 저장소는 `src/utils/`를 통한다. 실제 호출자와 임시 alias를 확인한 후에만 제거한다.

## 인증 · 사용자

근거: `domain/user/UserApi.java`, `UserController.java`, `domain/auth/EmailLoginApi.java`, `EmailSignupApi.java`와 각 Controller/DTO, `oauth/GoogleOauthOpenApi.java`, OAuth handler, `filter/JwtAuthorizationFilter.java`, `agents/server/decisions/ADR-015-google-immediate-account-and-canonical-auth.md`.

`AUTH-EMAIL-001` 착수 시 지정된 `migration-server` worktree는 현재 경로에서 찾지 못했다. 2026-10-26 사용자가 제공한 LOCAL 계정·이메일 로그인·가입 계약을 작업 근거로 사용하고, 접근 가능한 `/mnt/d/p/tag-your-story`의 `EmailLoginApi`/`EmailSignupApi` → Controller/DTO → 서비스·예외 코드를 정적으로 대조했다. 그 서버 트리를 지정 worktree의 최신 상태라고 간주하지 않으며 실행 응답도 미검증이다.

- `POST /api/auth/login` — 공개. email/password 입력, 성공 `response.userId`, `response.nickname` 및 token cookie. `AUTH-EMAIL-001`에서 React 이메일 로그인 화면/서비스를 구현했다. 실행 응답은 미검증이다.
- `GET /api/auth/email-availability?email=` — 공개. email 사용 가능 여부 조회. 현재 React 호출 없음.
- `POST /api/auth/signup/email/start` — 공개. email/password/passwordConfirm 입력, `challengeId` 반환. `AUTH-EMAIL-001`에서 React 호출을 구현했다. 실행 응답은 미검증이다.
- `POST /api/auth/signup/email/resend` — 공개. `challengeId` 입력. `AUTH-EMAIL-001`에서 React 호출을 구현했다. 실행 응답은 미검증이다.
- `POST /api/auth/signup/email/confirm` — 공개. `challengeId`와 6자리 code 입력, `userId`/`nickname` 및 token cookie. `AUTH-EMAIL-001`에서 React 호출을 구현했다. 실행 응답은 미검증이다.
- 사용자 제공 LOCAL 계정 규칙: 가입 UI는 email/password/passwordConfirm만 받고 nickname은 서버가 자동 생성한다. 이메일은 trim·소문자화, 최대 255자이며 Gmail 점/+ 주소를 합치지 않는다. 비밀번호는 8자 이상, 영문자·숫자를 각각 포함하고 UTF-8 72바이트 이하이다. 코드는 10분 유효, 재발송은 60초 대기 및 최초 발송 포함 최대 5회다. 실행 서버 응답으로 검증한 사실은 아니다.
- `GET /oauth2/authorization/google` — 공개. Google 동의 화면으로 302 redirect. Request body 없음.
- `GET /login/oauth2/code/google?code=&state=` — Google 서버가 호출하는 callback. 성공·실패 모두 frontend로 302 redirect한다. 기존·신규 Google 사용자는 성공 시 즉시 ACTIVE USER이며 Authorization/RefreshToken cookie를 받는다. 실패 redirect의 `error_code`는 `GOOGLE_EMAIL_UNVERIFIED`, `GOOGLE_IDENTITY_INVALID`, `GOOGLE_EMAIL_CONFLICT_LOCAL`, `GOOGLE_EMAIL_CONFLICT_GOOGLE`, `USER_INACTIVE`, `GOOGLE_SIGNUP_CONFLICT` 중 하나다. 로컬 서버 redirect 설정은 `http://localhost:5173/token`으로 React callback route와 일치시켰다. 실제 브라우저 redirect와 cookie 전달은 미검증이다.
- `GET /api/user/me` — USER AccessToken 인증. 요청 body·query 없음. 현재 인증된 활성 사용자의 저장된 닉네임만 `{ "success": true, "response": { "nickname": "..." } }`로 반환한다. 내부 userId/email 등은 응답에 없다. JWT 필터가 요청마다 DB에서 ACTIVE ROLE_USER를 확인하고 principal에 넣은 닉네임을 반환하므로 추가 프로필 조회 쿼리는 없다. 만료·위변조 token/탈퇴 계정은 기존 필터의 401, 미인증은 403, 없는 계정은 404 정책을 따른다. React Google callback은 cookie 동기화 뒤 이를 호출해 이전 계정의 로컬 닉네임을 갱신한다. 2026-10-27 현재 서버 코드·Swagger 명세 기준이며 실행 응답은 미검증이다.
- `POST /api/user/reissue/accessToken` — 별도 Authorization 헤더 없이 `{ "refreshToken": "..." }`, 성공 `response.newAccessToken`. `UserApi`는 `GOOGLE_RELOGIN_REQUIRED`를 HTTP 401로 문서화하지만 `CustomExceptionManager` 구현은 이 코드를 HTTP 200 wrapped error로 반환한다. 충돌로 유지한다.
- `POST /api/user/reissue/refreshToken` — USER 인증. `response.newRefreshToken`; 이전 refresh token 무효화. React `authService`에 함수가 있으나 실제 호출자는 별도 확인한다.
- `POST /api/user/logout` — USER 인증. 서버 refresh token을 제거하지만 access token은 만료 전까지 유효하다. React는 logout 후 로컬 상태도 clear한다.
- `PATCH /api/user/me/nickname` — USER 인증. nickname 1~20자, 공백 불가; `response.nickname`. 기존 pending 가입의 대체 endpoint가 아니다.
- `DELETE /api/user/me` — USER 인증. 탈퇴 및 cookie 만료. React 마이 페이지에서 확인 후 호출한다.
- 내가 좋아요한 목록은 `GET /api/users/me/liked-collections`(아래 COLLECTION-003 절)다. `GET /api/users/me/liked-boards`는 2026-12-04 COLLECTION-004에서 제거됐다.
- 내 태그 목록은 `GET /api/users/me/user-tags`(아래 UserTag 컬렉션 절)를 사용한다.
- `/api/user/register`와 `/api/user/check-registration` — 최신 Controller에 없다. 전자는 ADR-015에서 제거했다. React `authService` 및 `NicknamePage`에 과거 호출이 남아 있으므로 M2-2에서 실제 호출자를 확인해 정리한다. pending user → nickname 등록은 현재 서버 계약이 아니다.

## Catalog · Track

근거: `domain/catalog/CatalogSearchApi.java`, `CatalogImportApi.java`, 각 Controller/DTO; `domain/tracks/TrackApi.java`, `TrackController.java`와 DTO.

- `GET /api/catalog/search?keyword=&page=` — 공개. `keyword`와 0-based `page` 필수. `type` 생략 시 TRACK/ALBUM/ARTIST를 Spotify Search 한 요청으로 조회하며, 현재 page에서 타입당 최대 10건(합계 최대 30건)을 정렬한다. `response.totalCount`는 세 타입의 Spotify total 합계다.
- `GET /api/catalog/search?keyword=&page=&type=TRACK|ALBUM|ARTIST` — 공개. 선택적 `type`을 지정하면 3-page window에서 해당 타입 최대 30개를 모아 동일 Spotify ID 중복을 제거하고 정렬한다. Album 후보는 Spotify `q=album:{keyword}`, `type=album` 제목 필터 검색을 사용하며 Track·Artist는 일반 keyword 검색을 사용한다. `response.items`는 요청 타입의 현재 page 최대 10건, `response.totalCount`는 첫 window의 해당 검색 Spotify total 참고 값이다. 타입별 page는 독립적 0-based, 허용 범위 0~100이다. `type`이 허용 값 밖·빈 문자열이거나 page 범위 밖이면 HTTP 400이다. React 검색 화면은 2026-10-28 이후 이 타입별 API 대신 screen API를 사용한다. Album 제목 필터는 모든 정확 제목을 첫 page에 보장하지 않으며 제목 외 정보만으로 찾던 Album을 줄일 수 있다. 서버 코드·Swagger 정적 계약 기준, 실행 미검증.
- 2026-10-27 홈 기본 검색은 `/tracks?keyword=`로 이동한다. (2026-10-29 클라이언트 경로는 `/search?keyword=`로 변경되었고, 서버 API 경로는 동일하다.) 당시 세 영역은 타입별 `/api/catalog/search`를 호출했으나 2026-10-28 screen API 단일 호출로 전환했다. 화면에서 사용하지 않던 React `trackService`의 `/api/tracks` 검색 메서드는 제거했다. 실행 서버 응답은 아직 확인하지 않았다.
- 두 검색의 항목 필드는 `subjectType`, `spotifyId`, `title`, nullable `artistName`, `albumName`, `imageUrl`이다. 이미지가 없으면 `NO_IMAGE`다. TRACK/ALBUM/ARTIST의 nullable 필드 의미는 타입마다 다르다. Spotify 오류는 기존 예외 처리에 따라 HTTP 200의 `success=false`, `response.exceptionCode=SPOTIFY_EXCEPTION`, `response.status=503`일 수 있다. 검색은 Catalog 저장이나 enrichment를 실행하지 않는다.
- `GET /api/catalog/search/screen?keyword=&trackPage=0&albumPage=0&artistPage=0` — 공개. 세 page는 독립적이고 0-based, 기본값 0, 크기 10, 허용 범위 0~100이다. `response.tracks`, `response.albums`, `response.artists`는 각각 `items`, 참고용 Spotify `totalCount`, `hasNext`를 포함한다. item 필드는 기존 Catalog 검색 항목과 같다. 서버는 Track·Artist 일반 검색과 Album `album:` 제목 필터 검색의 연속 3페이지로 타입별 최대 30개 후보를 모아 동일 Spotify ID 중복을 제거하고 정렬한 뒤 선택 page 최대 10개만 반환한다. 첫 window cache miss는 최대 6회 Spotify 검색을 수행한다. `hasNext`는 totalCount 변동을 사용하지 않으며 window 끝이 차 있으면 다음 빈 page를 한 번 조회할 수 있다. 클라이언트는 그때 직전 page를 유지한다. 오류는 page 입력 HTTP 400 또는 기존 `SPOTIFY_EXCEPTION` wrapped error다. React `TracksPage`는 이 API를 단일 요청으로 사용하고 `catalogSearchService`에서 UI page를 0-based로 변환한다. 2026-10-28 서버 코드·Swagger 정적 계약 기준, 실행 미검증.
- `GET /api/catalog/albums/{spotifyAlbumId}` — 공개. Spotify Album ID로 상세 메타데이터를 조회한다. `response`는 `spotifyId`, `title`, `imageUrl`, nullable `releaseDate`, nullable `totalTracks`, nullable `releaseType` (`ALBUM`/`COMPILATION`/`SINGLE_EP`), Spotify 순서의 `artists[{spotifyId,name}]`이다. `releaseType`은 Spotify compilation을 우선 보존하고, Spotify single 또는 album의 6곡 이하·총 재생 시간 30분 미만을 `SINGLE_EP`로 묶는다. Spotify metadata가 부족하거나 분류용 추가 Track 페이지 조회가 실패하면 null이다. 이미지가 없으면 `NO_IMAGE`다. 저장·enrichment는 실행하지 않는다. 2026-10-29 서버 코드·Swagger 정적 계약 기준이며 실행 응답은 미검증이다.
- `GET /api/catalog/artists/{spotifyArtistId}` — 공개. Spotify Artist ID로 상세 메타데이터를 조회한다. `response`는 `spotifyId`, `name`, `imageUrl`, `genres`이며 팔로워 수는 없다. 이미지가 없으면 `NO_IMAGE`, 장르가 없으면 빈 목록이다. 저장·enrichment는 실행하지 않는다. Spotify 조회 실패는 두 상세 API 모두 기존 정책에 따라 HTTP 200의 `success=false`, `response.exceptionCode=SPOTIFY_EXCEPTION`, `response.status=503`일 수 있다. 2026-10-27 서버 코드·Swagger 정적 계약 기준이며 실행 응답은 미검증이다.
- `GET /api/catalog/artists/{spotifyArtistId}/albums?page=` — 공개. `page`는 선택적 0-based, 기본값 0, 크기 10. Spotify 기본 포함 범위(Album, Single, Compilation, Appears On)와 순서를 유지한다. `response.items` 필드는 `spotifyId`, `title`, `imageUrl`, nullable `releaseDate`, nullable `releaseType` (`ALBUM`/`COMPILATION`/`SINGLE_EP`)이다. Album 상세와 동일한 분류 규칙을 사용하며, Spotify `album` 항목은 곡 수·재생 시간 확인을 위해 Album Track을 추가 조회할 수 있다. 개별 분류 조회 실패나 metadata 부족 시 해당 항목의 `releaseType`만 null이다. `response.totalCount`는 Spotify total이고 이미지 부재 시 `NO_IMAGE`다. DB 조회·저장·enrichment는 실행하지 않는다. 2026-10-30 서버 코드·Swagger 정적 계약 기준이며 실행 응답은 미검증이다.
- `GET /api/catalog/artists/{spotifyArtistId}/albums?releaseType=ALL|ALBUM|SINGLE_EP|COMPILATION&page=0` — 공개. `releaseType` 명시 시 `page`는 분류 후 목록의 0-based 페이지(크기 10)다. HTTP 200 `response.items`는 선택 유형의 최대 10건, `totalCount`는 실제 수집된 항목 중 선택 유형의 건수이며 `classificationComplete`, `unclassifiedCount`를 포함한다. Spotify 원본 offset 창이 짧을 수 있으므로 `ALL.totalCount`는 원본 Spotify `total`보다 작을 수 있다. 분류 불가 항목은 ALL에만 포함된다. 인덱스 구축 중 HTTP 202, `Retry-After: 1`, `response.status=BUILDING`이며 재요청한다. 원본 목록 수집 실패는 기존 `SPOTIFY_EXCEPTION` wrapped error다. 빈·허용 밖 `releaseType`과 음수 page는 HTTP 400이다. React Artist 화면은 탭과 현재 page만 서버에 보내며 전체 원본 목록을 스캔하지 않는다. 2026-11-02 서버 코드·Swagger 정적 계약 기준, 실행 미검증.
- `GET /api/catalog/albums/{spotifyAlbumId}/tracks?page=` — 공개. `page`는 선택적 0-based, 기본값 0, 크기 10. Spotify 디스크·트랙 순서의 `response.items`는 `spotifyId`, `title`, nullable `artistName`, `discNumber`, `trackNumber`, `durationMs`를 포함한다. `response.totalCount`는 Spotify total이다. 두 목록 모두 음수·정수가 아닌 page·offset 범위 초과는 HTTP 400, Spotify 장애는 기존 `SPOTIFY_EXCEPTION` wrapped error를 따른다. 저장·enrichment는 실행하지 않는다. 2026-10-27 서버 코드·Swagger 정적 계약 기준이며 실행 응답은 미검증이다.
- 2026-10-28 React `CatalogSubjectPage`는 위 Artist·Album 상세와 관련 목록 4개 endpoint를 `catalogDetailService`로 호출한다. 접근 가능한 `tagnote-api`의 공개 `CatalogDetailApi` → Controller → DTO를 재확인했다. 지정된 `migration-server` worktree 및 실행 응답은 확인하지 못했다.
- 2026-10-28 React의 Track·Album·Artist 상세 브라우저 주소는 `/{type}/{spotifyId}/{nameSlug}` 형식이다. `slug`는 클라이언트 표시용이고 API 요청에는 포함하지 않는다. 서버 조회는 기존 ID 기반 endpoint를 사용한다.
- `POST /api/catalog/import` — 공개. `{ "subjectType": "TRACK|ALBUM", "spotifyId": "..." }`; `response.subjectType`과 해당 `track` 또는 `album`. ARTIST import는 지원하지 않는다. 부분 provider 실패 시 성공한 import 결과를 버리지 않는 서버 정책이 있다.
- `GET /api/catalog/tracks/{spotifyTrackId}/tags`, `GET /api/catalog/albums/{spotifyAlbumId}/tags` — 공개, path에 Spotify ID를 전달한다. body·query는 없다. 저장 결과만 읽으며 외부 요청이나 계산을 시작하지 않는다. 성공 응답은 `response.systemTags`, `previewTags[{name,source}]`, `tagDisplayStatus=CONFIRMED|PREVIEW|EMPTY`다. HIDDEN은 제외한다. 확정 태그가 없으면 검증 전 preview를 최대 5개 제공한다. 미등록 대상은 HTTP 200, `success=false`, `response.exceptionCode=TRACK_NOT_FOUND|ALBUM_NOT_FOUND`, `response.status=404`다.
- **2026-11-24 태그 항목 계약** — 두 GET의 `response.systemTags[]`, import POST의 `response.track.systemTags[]` 또는 `response.album.systemTags[]`는 `{tagId,name,score,tagType,origin,genreGraphNodeId}`이다. `tagType`은 저장된 `GENRE|STYLE|SCENE|COUNTRY|ERA|UNCLASSIFIED`다. `origin=TRACK`은 Track 자체 결과(수동 설정 포함), `ALBUM`은 Album 자체 또는 Track이 Album에서 상속한 결과다. 2026-11-25 추가된 `genreGraphNodeId`는 장르 지도 JSON의 노드 ID(`musicbrainz:genre:<MBID>`)이며 지도 MBID가 없으면 null이다. 타입과 독립적이며 앨범 상속 태그에도 적용한다. preview에는 노드 ID가 없으며 source는 외부 제공자를 뜻한다. 미분류 이름을 장르로 간주하지 않는다. 서버 코드·Swagger 기준, 실행 검증 대기.
- **Track 상세 연동** — 화면 진입 시 Track import POST를 시작하고, 상세 메타데이터의 `spotifyAlbumId`가 확인되면 Album 태그 GET을 독립 호출한다. Album의 저장된 장르를 ‘앨범 장르 기반’으로 먼저 표시한다. POST에서 `origin=TRACK`인 표시 가능한 직접 장르를 받으면 교체한다. 늦은 Album GET은 직접 장르를 덮어쓰지 않는다. 직접 장르가 없거나 POST 실패 시 Album 표시를 유지한다. Album ID 부재·미등록·빈 결과는 Track 요청을 막지 않는다. POST에 최종 결과가 포함되어 후속 Track GET은 선택 사항이다. 이미 저장된 직접 장르도 POST 전에 표시하려면 동일 Track ID의 읽기 전용 GET을 독립 호출할 수 있다. 이는 클라이언트 연동 지침이다.
- `GET /api/tracks?keyword=&page=` — 공개, page 0-based. `response.trackDataList`, `totalCount`. 현재 `trackService`가 사용한다.
- `GET /api/tracks/{trackId}` — 공개. `response`는 기존 `trackId`, `artistName`, `title`, `albumName`, `imageUrl`에 nullable `spotifyArtistId`, `spotifyAlbumId`를 더한다. Artist ID는 표시하는 첫 Artist, Album ID는 같은 Track의 Album이다. 같은 Spotify Track 단건 응답에서 읽으며 DB 조회나 추가 Spotify 호출은 없다. `trackService`가 사용하며 ID가 있으면 Track 화면의 이름에서 각 상세 경로로 이동한다. 2026-10-29 서버 코드·Swagger 정적 계약 기준이며 실행 응답은 미검증이다.
- `GET /api/tracks/ranking` — 공개. Redis 검색 횟수 점수 역순의 `response.keywordList`, 최대 10개. 현재 `trackService`가 사용한다. 2026-10-29 서버 코드·Swagger 정적 계약 기준이며 실행 응답은 미검증이다.
- `POST /api/tracks/import` — 공개, `spotifyTrackId` 입력. deprecated이며 현재 React 직접 호출은 발견되지 않았다. 신규 Catalog 구현에서 재사용하지 않는다.

## 제거된 API (COLLECTION-004)

2026-12-04 COLLECTION-004(ADR-041)에서 서버가 아래 API를 삭제했다. 호출하면 매핑이 없다(정적 코드 기준, 실행 응답 미검증). React `boardService.js`·`commentService.js`·`fileService.js`·`likeService.js`에 아직 호출이 남아 있으며, 클라이언트 전환은 별도 클라이언트 Plan에서 다룬다.

| 제거된 API | 대체 |
| --- | --- |
| `POST /api/boards`, `PATCH /api/boards`, `DELETE /api/boards/{boardId}` | `POST /api/user-tags/items`, `PATCH /api/saved-catalogs/{savedCatalogId}`, `DELETE /api/user-tags/{userTagId}/items/{savedCatalogId}` |
| `GET /api/boards/{trackId}`, `GET /api/boards/albums/{albumId}` | `GET /api/catalog/{tracks\|albums}/{spotifyId}/collections` |
| `GET /api/boards/count/{trackId}`, `GET /api/boards/count/albums/{albumId}` | `.../collections/count` |
| `GET /api/boards?boardId=`, `GET /api/boards/auth/{boardId}` | `GET /api/user-tags/{userTagId}` (`tag.mine`) |
| `GET /api/boards/user-tags?userTagName=` | 대체 없음 |
| `GET /api/board-user-tags/recent` | 대체 없음 |
| `/api/comments/**` | 아래 COLLECTION-003 절의 태그 댓글 API |
| `POST/DELETE /api/likes`, `GET /api/likes/status/{boardId}`, `POST/DELETE /api/boards/{boardId}/likes` | `/api/user-tags/{userTagId}/likes`, `.../likes/me` |
| `GET /api/users/me/liked-boards` | `GET /api/users/me/liked-collections` |
| `/api/files/**` (업로드·수정·메인 이미지·목록·삭제) | 대체 없음. 첨부 이미지 기능 제거, 메모는 텍스트만 |

오류 코드 `BOARD_NOT_FOUND`, `BOARD_ACCESS_DENIED`, `INVALID_BOARD_SUBJECT`, `LIKE_ALREADY_EXISTS`, `FILE_STORAGE_UNAVAILABLE`도 서버에서 삭제됐다.

## Notification

`domain/notification/NotificationApi.java` → Controller/DTO 기준. 2026-12-04 COLLECTION-004부터 `COMMENT`·`LIKE` 알림의 `contentId`는 항상 태그 ID 숫자 문자열이다(Board 알림 제거).

- `GET /api/notification/subscription` — USER, `text/event-stream`. 연결마다 `init` 이벤트의 data `subscribe`를 보낸다. 이후 `Notification` 이벤트 data는 `{notificationId, contentId, pubNickname, type, isRead}` JSON이며 `type`은 `LIKE|COMMENT`다. 전체 User 객체·email·userKey는 포함하지 않는다. heartbeat는 SSE comment이고 알림 이벤트가 아니다. 재접속 replay/event ID는 없으므로 누락분은 목록 API로 조회한다. 실시간 전달 범위는 단일 서버 인스턴스다. JWT 필터의 `Authorization` query 지원은 코드로 확인했지만 cookie만으로 연결하는 모드는 확인되지 않았다.
- `GET /api/notification?page=` — USER. 필수 0-based page, 5건씩 최신순. `notificationId`, `contentId`, `pubNickname`, `type`, `isRead` 목록. 탈퇴한 발행자의 표시 이름은 `탈퇴한 사용자`다.
- `PATCH /api/notification` — USER. body `{ "notificationId": number }`로 본인 알림을 읽음 처리한다. `NOTIFICATION_NOT_FOUND`, `NO_READ_PERMISSION`은 기존 wrapped `response.exceptionCode` 오류 체계를 따른다.
- `GET /api/notification/count` — US ER. `response.count`는 읽음 여부와 무관한 **전체 알림 수**다. 미읽음 수 API로 해석하지 않는다.
- `PATCH /api/notification/all` — USER. 전체 읽음 처리.

## UserTag 컬렉션 (COLLECTION-001)

2026-12-03 서버 `domain/usertag/UserTagApi.java` → `UserTagController` → DTO 정적 계약 기준. 실행 응답은 미검증이다. 모두 USER 인증 필요(미인증 HTTP 403). 2026-12-03 `CustomExceptionDeniedHandler` 재확인: 실제 HTTP 403의 `exceptionCode=NO_PERMISSION`은 인증 진입 안내 대상이고, HTTP 200의 논리 `USER_TAG_ACCESS_DENIED`(403)는 태그 권한 오류다. 도메인 오류는 기존 정책대로 HTTP 200, `success=false`, `response.exceptionCode`/`response.status`이고, 요청 validation 실패만 HTTP 400이다.

- `POST /api/user-tags/items` — body `{subjectType: "TRACK"|"ALBUM"|"ARTIST", spotifyId, memo?, userTagIds?: number[], newUserTags?: [{name, visibility?: "PUBLIC"|"PRIVATE"}]}`. `userTagIds`·`newUserTags` 중 하나 이상 필수, memo 최대 500자. 필요 시 Catalog import 후 저장한다. `newUserTags` 이름이 이미 내 태그면 그 태그를 재사용하고 visibility는 바꾸지 않는다(신규 기본 PUBLIC). memo 미전달/null이면 기존 메모 유지, 값이면 교체, `""`이면 삭제. `response`: `{savedCatalogId, memo, userTags: [{userTagId, name, visibility, result: "CREATED"|"ALREADY_SAVED"}]}`. 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403), `TRACK_NOT_FOUND`/`ALBUM_NOT_FOUND`/`ARTIST_NOT_FOUND`, `SPOTIFY_EXCEPTION`(503). `ARTIST`(2026-12-08 COLLECTION-005)는 시스템 태그 수집 없는 최소 import다: Catalog에 없으면 Spotify Artist를 조회해 이름·이미지로 만들고, 이미 있는데 이미지가 없으면 Spotify를 조회해 채운다(이 이미지 조회 실패는 저장을 막지 않는다). `POST /api/catalog/import`의 ARTIST 미지원은 그대로다.
- `GET /api/users/me/user-tags?subjectType=&spotifyId=` — 두 query는 선택이며 함께 전달한다. `subjectType`은 `TRACK`|`ALBUM`|`ARTIST`(ARTIST는 COLLECTION-005). `response.userTags[]`: `{userTagId, name, visibility, itemCount, saved}`(비공개 포함, 최근 생성 순). 대상 전달 시 `saved`는 boolean이고 `response.savedCatalog`는 `{savedCatalogId, memo}` 또는 null(저장 전·Catalog 미존재). 대상 미전달 시 `saved`·`savedCatalog`는 null. import하지 않는다. 하나만 전달하면 `INVALID_SAVED_CATALOG_SUBJECT`(400).
- `PATCH /api/user-tags/{userTagId}` — body `{name?, visibility?}` 중 하나 이상. `response`: `{userTagId, name, visibility}`. 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403), `USER_TAG_NAME_DUPLICATED`(409).
- `PATCH /api/saved-catalogs/{savedCatalogId}` — body `{memo}`. null 또는 `""`이면 메모 삭제. 메모는 카탈로그 단위라 이 카탈로그가 담긴 모든 태그에 같은 메모가 보인다. `response`: `{savedCatalogId, memo}`. 오류: `SAVED_CATALOG_NOT_FOUND`(404), `SAVED_CATALOG_ACCESS_DENIED`(403).
- `DELETE /api/user-tags/{userTagId}/items/{savedCatalogId}` — 해당 태그에서만 제거. 마지막 태그였다면 저장 카탈로그와 메모도 삭제된다. 빈 `ApiResult`. 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403), `USER_TAG_ITEM_NOT_FOUND`(404).
- 카탈로그별 공개 컬렉션 목록·컬렉션 상세는 아래 COLLECTION-002 절, 태그 삭제·댓글·좋아요는 COLLECTION-003 절을 본다.

## UserTag 공개 컬렉션 조회 (COLLECTION-002)

2026-12-04 서버 `domain/usertag/CollectionApi.java` → `CollectionController` → DTO 정적 계약 기준. 실행 응답은 미검증이다. PUBLIC 태그만 공개 조회에 노출된다. page는 0-based(생략 시 0), 크기 8, 음수면 HTTP 400. 기본 정렬은 그 태그에 저장된 시각 desc, 동률은 저장 id desc. 날짜는 `LocalDateTime` 직렬화.

- `GET /api/catalog/tracks/{spotifyTrackId}/collections?page=&order-type=` · `GET /api/catalog/albums/{spotifyAlbumId}/collections?page=&order-type=` · `GET /api/catalog/artists/{spotifyArtistId}/collections?page=&order-type=`(COLLECTION-005) — 공개. `order-type`은 `SAVED_AT`(기본) 또는 `LIKE`(2026-12-04 COLLECTION-003 추가: 태그 좋아요 수 desc, 동률은 저장 시각 desc·저장 id desc). 그 외 값은 HTTP 400. `response`: `{collections: [{userTagId, name, ownerNickname, itemCount, likeCount, memo, savedAt, previewItems: [{subjectType, spotifyId, title, imageUrl}]}], totalCount}`. `likeCount`는 COLLECTION-003에서 추가됐다. `ownerNickname`은 탈퇴 계정이면 `탈퇴한 사용자`. `memo`는 태그 소유자의 이 카탈로그 메모(없으면 null). `previewItems`는 태그의 최신 저장순 0~4개, `subjectType`은 `TRACK`|`ALBUM`|`ARTIST`, `imageUrl`은 Track이면 소속 Album 커버, Artist면 아티스트 이미지이며 없으면 null. Artist 항목의 `title`은 아티스트명이다. Catalog에 없는 카탈로그는 빈 목록과 0.
- 카드 렌더링 규칙(클라이언트): 미리보기가 4개 미만이면 빈 칸을 회색으로 채우고, 1개면 분할 없이 크게 표시한다.
- `GET /api/catalog/tracks/{spotifyTrackId}/collections/count` · `GET /api/catalog/albums/{spotifyAlbumId}/collections/count` · `GET /api/catalog/artists/{spotifyArtistId}/collections/count`(COLLECTION-005) — 공개. `response`: `{count}`.
- `GET /api/user-tags/{userTagId}?page=` — 인증 선택. `response`: `{tag: {userTagId, name, visibility, ownerNickname, itemCount, likeCount, mine}, items: [{savedCatalogId, subjectType, spotifyId, title, artistNames, imageUrl, memo, savedAt}], totalCount}`. `mine`은 비로그인이면 false. Artist 항목(COLLECTION-005)은 `subjectType=ARTIST`, `title`=아티스트명, `artistNames=[]`, `imageUrl`=아티스트 이미지(없으면 null)다. `likeCount`는 COLLECTION-003에서 추가됐고 PRIVATE 태그(소유자 조회)는 0이다. 조회자의 좋아요 여부는 상세에 없으므로 로그인 사용자는 `GET /api/user-tags/{userTagId}/likes/me`를 따로 호출한다. PRIVATE 태그에서는 이 API가 `USER_TAG_NOT_FOUND`다. PRIVATE 태그는 소유자만 조회하고, 없는 태그·타인 PRIVATE 태그는 모두 HTTP 200, `success=false`, `exceptionCode=USER_TAG_NOT_FOUND`(404)다. 토큰을 보내지 않으면 비로그인이지만, 만료·위변조 토큰을 보내면 비로그인으로 처리되지 않고 JWT 필터의 wrapper 없는 HTTP 401 오류가 난다.

## UserTag 댓글·좋아요·삭제 (COLLECTION-003)

2026-12-04 서버 `domain/comment/UserTagCommentApi.java`, `domain/like/UserTagLikeApi.java`, `domain/usertag/UserTagApi.java` → Controller → DTO 정적 계약 기준. 실행 응답은 미검증이다(ADR-040).

공통 규칙:
- 댓글·좋아요는 PUBLIC 태그에서만 동작한다. 없는 태그와 PRIVATE 태그(소유자 포함)는 HTTP 200, `success=false`, `exceptionCode=USER_TAG_NOT_FOUND`(404)다.
- 태그가 PRIVATE이 되면 댓글·좋아요가 숨겨지고 공개 좋아요 수는 0이 된다. PUBLIC으로 돌아오면 그대로 복구된다.
- 도메인 오류는 HTTP 200, `success=false`다. 요청 validation 실패와 음수 page만 HTTP 400이고, 미인증은 HTTP 403이다.
- 예외: 댓글 작성자는 PRIVATE 태그에서도 자기 댓글을 수정·삭제할 수 있다.
- 쓰기 API의 사용자 상태 오류: `USER_NOT_FOUND`(404), `USER_INACTIVE`(403), `ACCOUNT_WITHDRAWN`(401).
- 인증 선택 API는 토큰이 없으면 비로그인(`mine=false`)으로 처리한다. 만료되거나 위변조된 토큰은 비로그인으로 처리되지 않고 JWT 필터 오류가 난다.

댓글 응답 객체 `UserTagComment`: `{commentId, parentId (최상위면 null), nickname (탈퇴 계정은 '탈퇴한 사용자'), content, createdAt, updatedAt (수정 전이면 createdAt과 같음), mine}`.
`mine`은 로그인 조회자가 그 댓글 작성자이면 true이고, 비로그인과 다른 사용자는 false다. 수정·삭제 버튼 표시에 쓴다.

- `GET /api/user-tags/{userTagId}/comments?page=` — 인증 선택. 게시 상태 최상위 댓글을 작성 시각 desc(동률 id desc)로, 0-based page당 20건 반환한다. 대댓글 본문은 포함하지 않는다.
  - `response`: `{comments: [{comment: UserTagComment, replyCount}], totalCount}`.
- `GET /api/user-tags/{userTagId}/comments/{commentId}/replies?page=` — 인증 선택. 게시 상태 대댓글을 작성 시각 asc(동률 id asc)로, page당 5건 반환한다.
  - `response`: `{replies: UserTagComment[], totalCount}`.
  - 없는 댓글, 다른 태그의 댓글, 지운 댓글, 대댓글을 지정하면 `COMMENT_NOT_FOUND`(404).
- `GET /api/user-tags/{userTagId}/comments/count` — 공개. `response.count`는 게시 상태 최상위 댓글 수와, 부모가 게시 상태인 게시 상태 대댓글 수의 합이다.
- `POST /api/user-tags/{userTagId}/comments` — USER. body `{content (필수, 공백 불가, 최대 255자), parentId?}`.
  - `parentId`가 있으면 같은 태그의 게시 상태 최상위 댓글에 1단계 대댓글을 단다.
  - `response`는 작성한 `UserTagComment`(`mine=true`).
  - 오류: `COMMENT_NOT_FOUND`(404, 부모가 없거나 다른 태그이거나 지워짐), `INVALID_COMMENT_PARENT`(400, 부모가 대댓글).
  - 알림: 다른 사용자가 최상위 댓글을 달면 태그 소유자에게 `COMMENT` 알림이 간다. 대댓글과 자기 태그 댓글은 알림이 없다.
- `PATCH /api/user-tag-comments/{commentId}` — USER, 작성자만. body `{content}`. `response`는 수정된 `UserTagComment`.
  - 태그가 PRIVATE이어도 작성자는 자기 댓글을 수정·삭제할 수 있다.
  - 오류: `COMMENT_NOT_FOUND`(404, 없거나 지운 댓글), `COMMENT_ACCESS_DENIED`(403, 작성자 아님).
- `DELETE /api/user-tag-comments/{commentId}` — USER, 작성자만. 소프트 삭제이며 빈 `ApiResult`를 반환한다.
  - 최상위 댓글을 지우면 그 대댓글도 목록과 count에서 숨겨진다.
  - 오류는 PATCH와 같다.
- `POST /api/user-tags/{userTagId}/likes` — USER. 멱등이다. 이미 좋아요했으면 수를 바꾸지 않고 성공하며 409는 없다.
  - `response`: `{liked: true, likeCount}`.
  - 자기 태그에도 좋아요할 수 있다. 다른 사용자의 새 좋아요이면 소유자에게 `LIKE` 알림이 간다.
- `DELETE /api/user-tags/{userTagId}/likes` — USER. 멱등이다. `response`: `{liked: false, likeCount}`.
- `GET /api/user-tags/{userTagId}/likes/me` — USER. `response`: `{liked, likeCount}`.
- `GET /api/users/me/liked-collections?page=` — USER. 좋아요한 PUBLIC 컬렉션을 좋아요한 시각 desc(동률 좋아요 id desc)로, 0-based page당 8건 반환한다. 음수 page는 HTTP 400이다.
  - `response`: `{collections: [{userTagId, name, ownerNickname, itemCount, likeCount, likedAt, previewItems: [{subjectType, spotifyId, title, imageUrl}]}], totalCount}`.
  - 카탈로그 문맥이 없어서 `memo`·`savedAt`은 없다. PRIVATE으로 바뀐 태그는 목록과 수에서 빠진다.
- `DELETE /api/user-tags/{userTagId}` — USER, 소유자만. 하드 삭제이며 되돌릴 수 없고, 빈 `ApiResult`를 반환한다.
  - 함께 삭제되는 것: 태그의 항목, 댓글, 좋아요, 이 태그의 `COMMENT`·`LIKE` 알림. 다른 태그에 남지 않은 저장 카탈로그는 메모와 함께 삭제된다.
  - 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403).
- 알림: `COMMENT`·`LIKE` 알림의 `contentId`는 태그 ID 숫자 문자열이다. Board 알림은 COLLECTION-004에서 제거됐다.
- 제거된 Board API(COLLECTION-004) 대체 대응:

  | Board API | 대체 API |
  | --- | --- |
  | `/api/comments/{boardId}/{page}` | `GET /api/user-tags/{id}/comments` |
  | 답글 목록 | `.../comments/{commentId}/replies` |
  | 댓글 count | `.../comments/count` |
  | 작성·답글 작성 | `POST .../comments` |
  | 수정·삭제 | `PATCH`·`DELETE /api/user-tag-comments/{commentId}` |
  | 작성 가능 댓글 ID | 각 댓글의 `mine` |
  | 좋아요·취소·상태 | `/api/user-tags/{id}/likes`, `.../likes/me` |
  | `liked-boards` | `liked-collections` |

## 현재 React 대조와 미확정 사항

- 조사 당시 API 호출은 `src/services/apiClient.js`, `authService.js`, `trackService.js`, `boardService.js`, `commentService.js`, `fileService.js`, `likeService.js`, `notificationService.js`, `userTagService.js`에 있었다. 타입별 검색 작업에서 `catalogSearchService.js`를 추가했다. 서비스 밖의 직접 `fetch`/`EventSource`는 발견되지 않았다. 실제 호출자와 alias 사용은 각 Plan 착수 시 다시 확인한다.
- React의 access 재발급은 refresh token을 Authorization 헤더에도 보내며 `newAccessToken` 외의 필드도 허용한다. 최신 `UserApi`/DTO와 차이가 있다.
- React 알림 상태의 `unreadCount`에는 현재 `/api/notification/count`의 전체 알림 수를 넣는다. 서버 count는 읽지 않은 알림 수가 아니므로 UI 표시 의미를 별도로 검토해야 한다.
- `TokenPage`, `HomePage`, `NicknamePage`에는 제거된 pending 사용자 등록 흐름이 남아 있다. `/api/user/register`, `/api/user/check-registration`의 새 대체 endpoint를 가정하지 않는다.
- `UserApi`의 `GOOGLE_RELOGIN_REQUIRED` HTTP 401 문서와 `CustomExceptionManager`의 HTTP 200 구현은 충돌한다. Google OAuth의 로컬 redirect 설정은 2026-10-26 React `/token` 경로에 맞췄으며, 실제 redirect와 cookie 동작은 브라우저에서 검증하지 않았다.
- SSE cookie 인증, 태그 Comment·Like·Notification·User Tag의 실행 schema·status는 미확정이다. 각 `*Api.java` 명세가 있으나 실행 응답은 별도로 검증하지 않았다. 해당 API 사용 시 정적 근거와 사용자 제공 curl 응답을 구분한다.
