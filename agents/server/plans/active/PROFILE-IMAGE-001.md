# PROFILE-IMAGE-001 · 사용자 프로필 사진 업로드와 조회

> 사용자 요청으로 `plans/active/`에 저장. 이 문서의 세부 설계와 수용 기준은 Human Review 대상이며, 구현은 승인 후 착수한다.

## 목표와 범위

로그인한 사용자가 자신의 프로필 사진 한 장을 등록하거나 교체할 수 있다. 서버가 원본의 가로세로 비율을 유지해 크기를 줄이고 압축한 뒤, 로컬 개발 환경은 D 드라이브에, 오라클 VM에서 실행되는 운영 환경은 Cloudflare R2에 저장한다. 상단 내비게이션, 마이페이지, 컬렉션 상세의 소유자 닉네임 옆, 댓글·대댓글의 작성자 영역에 필요한 URL을 기존 API로 제공한다. 이번 마일스톤의 산출물은 서버 구현, 운영 DB 변경 절차, Swagger와 클라이언트 API 계약이다.

ADR-014·015의 계정 식별 및 인증 기준, ADR-016의 탈퇴 비식별화, ADR-039·040의 컬렉션·댓글 공개 범위를 적용한다. ADR-041의 첨부 제거 대상은 게시물이며 사진의 소유 주체는 사용자 계정이다. `AUTH-ME-001`과 `server_spec.md` §5의 기존 `/me` 응답에는 `nickname`만 있다. 이 계획에서 승인받을 계약 변경은 `profileImageUrl` 추가이며, 구현 시 해당 명세도 갱신한다. 계정의 `user_key`나 Google `sub`는 객체 키와 URL에 포함하지 않는다.

## API 계약

| 화면 또는 동작 | API | 인증과 응답 |
| --- | --- | --- |
| 상단 내비게이션의 내 사진, 마이페이지 | `GET /api/user/me` | ACTIVE `ROLE_USER`. 기존 `response.nickname`에 `response.profileImageUrl` 추가 |
| 마이페이지에서 사진 등록·교체 | `PUT /api/user/me/profile-image` | ACTIVE `ROLE_USER`. Path·Query 파라미터 없이 `multipart/form-data`의 필수 `file` 파트 한 개. 성공 시 HTTP 200 및 `ApiResult.response.profileImageUrl` |
| 컬렉션 상세의 소유자 닉네임 옆 | `GET /api/user-tags/{userTagId}` | 기존 공개 범위와 `page` 유지. `response.tag.ownerProfileImageUrl` 추가 |
| 댓글·대댓글의 작성자 영역 | `GET /api/user-tags/{userTagId}/comments`, `GET /api/user-tags/{userTagId}/comments/{commentId}/replies` | 기존 PUBLIC 컬렉션 정책과 `page` 유지. 최상위 `response.comments[].comment`와 대댓글 `response.replies[]`에 `profileImageUrl` 추가 |
| 댓글·대댓글 작성 및 댓글 수정 직후 | `POST /api/user-tags/{userTagId}/comments`, `PATCH /api/user-tag-comments/{commentId}` | 기존 쓰기 권한과 요청 유지. 공통 댓글 DTO를 통해 `response.profileImageUrl` 추가 |

- 조회 URL은 nullable 문자열이다. 사진 미등록과 탈퇴 사용자에는 `null`을 내려주고 화면에서 기본 아이콘을 표시한다. 기존 닉네임 및 다른 응답 필드를 유지한다. 프런트는 업로드 응답으로 상단 내비게이션과 마이페이지의 내 사진을 갱신할 수 있다.
- URL은 최종 변환된 프로필 사진을 읽을 수 있는 공개 주소로 제안한다. 공개 컬렉션과 댓글에서 익명 사용자가 볼 수 있고, URL을 아는 사람은 파일에 직접 접근할 수 있다. 비공개 컬렉션의 조회 권한과 댓글 노출 정책은 기존 API에서 판단한다.
- 이미지 검증 실패는 새 `ExceptionCode` 후보 `PROFILE_IMAGE_INVALID`(논리 400), `PROFILE_IMAGE_UNSUPPORTED_FORMAT`(415), `PROFILE_IMAGE_TOO_LARGE`(413), 저장 실패는 `PROFILE_IMAGE_STORAGE_UNAVAILABLE`(503)로 문서화한다. 변환 처리 슬롯이 가득 찬 경우에는 `PROFILE_IMAGE_PROCESSING_BUSY`(503)로 재시도 가능함을 표시한다. 서비스의 `CustomException`은 기존 `ApiResult.success=false`, `response.exceptionCode/message/status` 규칙 및 `CustomExceptionManager`의 HTTP 상태 매핑을 따른다. 파일 파트 누락·개수 오류 및 서블릿 multipart 초과는 업로드 경계에서 응답을 매핑하고 실제 HTTP 400·413과 JSON 형태를 테스트로 고정한다. 프록시에서도 앱의 multipart 한도에 맞추고, 프록시가 먼저 거부할 때의 실제 응답을 별도로 문서화한다.
- 인증 필터의 기존 오류 응답과 `NO_PERMISSION`, `USER_INACTIVE`, `USER_NOT_FOUND`, `ACCOUNT_WITHDRAWN`을 재사용한다. Swagger는 HTTP 상태와 본문의 논리 상태, OAuth redirect `error_code`와 JSON의 `exceptionCode`(기존 custom error code)를 구분한다. `UserApi`, `CollectionApi`, `UserTagCommentApi`와 DTO 설명, `tag-note-client/agents/client/api-contract.md`를 같이 갱신한다.

## 이미지 처리 기준 제안

- JPEG·PNG 한 장을 받는다. 요청 파일 최대 20 MiB, 원본 최대 48 MP(48,000,000 픽셀). Multipart 요청 한도는 헤더와 경계 문자열 공간을 포함해 21 MiB로 둔다. 브라우저가 보낸 파일명이나 MIME으로 판단하지 않고, 실제 포맷과 이미지 헤더를 확인한다. 빈 파일, 손상 파일, 애니메이션 이미지와 미지원 포맷은 거부한다.
- 전체 픽셀을 디코딩하기 전에 너비·높이와 픽셀 수를 `long`으로 검사한다. 큰 이미지는 디코더의 서브샘플링을 적용해 디코딩 메모리를 줄이고, 한 인스턴스가 동시에 처리하는 이미지 수에 상한을 둔다. 입력 바이트 한도와 픽셀 한도 안에 있는 큰 사진은 자동으로 축소·압축한다.
- JPEG EXIF 방향을 먼저 반영하고, 긴 변을 최대 512px로 줄인다. 작은 이미지는 확대하지 않는다. 투명 PNG는 흰색 배경에 합성한다. 결과를 JPEG로 재인코딩하며 EXIF·GPS 등 원본 메타데이터와 원본 바이트는 버린다. 품질 0.85에서 시작해 200 KiB 이내가 될 때까지 품질, 필요하면 크기를 유한 횟수로 낮춘다. 결과 바이트 크기를 확인한 다음에만 저장한다. 원형 표시는 각 화면에서 처리한다.

## 저장소와 데이터 모델

- `users.profile_image_key`를 nullable 컬럼으로 추가한다. 사용자의 현재 사진 한 장을 가리키는 값이며 기존 계정과 신규 가입의 초기값은 NULL이다. 서버가 `profile-images/<UUID>.jpg` 형식의 키를 매 업로드마다 새로 생성한다. 길이가 제한된 컬럼에 저장하며 별도 파일 테이블이나 FK는 필요하지 않다. Oracle nullable `VARCHAR2` 운영 DDL을 `agents/server/migrations/PROFILE-IMAGE-001.md`에 기록해 JPA `validate` 이전에 적용할 수 있게 하고, H2 부팅·테스트 경로도 확인한다.
- 공통 URL 변환은 설정된 공개 주소와 키를 조합한다. 조회 시 파일 존재 확인이나 R2 요청을 추가하지 않는다. 교체 때 URL이 달라지므로 기존 URL의 이미지가 새 사진을 가리는 일이 없다.
- `local` 프로필은 설정으로 덮어쓸 수 있는 `D:/tagnote/profile-images`를 기본 후보로 사용한다. WSL에서 서버를 실행하면 `/mnt/d/tagnote/profile-images`로 설정한다. 저장 경로를 루트 아래의 서버 생성 키로 제한하고 같은 파일시스템의 임시 파일에서 최종 파일로 게시한다. 정적 읽기 경로는 `local`에서만 등록하며 공개 주소는 프런트에서 접근할 수 있는 로컬 API 주소로 설정한다. 테스트는 임시 디렉터리를 쓴다.
- `prod` 프로필은 R2 Standard의 프로필 사진 전용 버킷에 저장한다. AWS SDK v2 `S3Client`에 R2 S3 엔드포인트와 `auto` 리전을 설정하고 `PutObject`·`DeleteObject`를 사용한다. 버킷으로 범위를 제한한 Object Read & Write 자격증명을 환경 변수로 주입하고 서버에서만 쓴다. JPEG `Content-Type`, 유한한 캐시 TTL 및 SDK 타임아웃을 설정한다. 읽기 URL은 전용 공개 커스텀 도메인으로 제공하며 `r2.dev`는 개발용으로 둔다. R2 엔드포인트의 SDK 체크섬 호환성과 운영 도메인의 실제 응답은 배포 전 확인한다. [S3 호환 API](https://developers.cloudflare.com/r2/api/s3/api/) · [R2 인증](https://developers.cloudflare.com/r2/api/tokens/) · [공개 버킷](https://developers.cloudflare.com/r2/buckets/public-buckets/)

## 구현 순서와 일관성

1. `UserEntity`의 사진 키와 운영 DDL을 추가한다. Application은 사진 업로드·교체 흐름을 조율하고, Infrastructure는 변환 라이브러리와 파일시스템·R2 어댑터를 구현한다. Controller는 인증된 사용자 ID와 multipart 입력을 전달하고 응답을 매핑한다.
2. 전체 오케스트레이션에 트랜잭션을 붙이지 않는다. 검증·변환·새 객체 저장을 먼저 끝내고, 별도 쓰기 트랜잭션에서 `ActiveUserWriteGuard`로 사용자 행을 잠가 계정 상태를 다시 확인한다. 잠근 행의 기존 사진 키를 읽고 새 키로 교체한다. 동일 사용자의 동시 업로드는 마지막으로 커밋된 키가 유효하다. 요청 재시도로 새 키를 만들 수 있으며, 응답 유실 시 `/api/user/me`로 현재 사진을 확인할 수 있다.
3. 성공적으로 커밋된 뒤 교체된 기존 객체를 삭제한다. DB 변경이 확실히 롤백됐다면 저장해 둔 새 객체를 삭제한다. 저장 응답이나 커밋 결과가 모호하면 현재 참조 여부를 확인할 수 있을 때까지 삭제를 보류한다. 탈퇴는 같은 사용자 행 잠금과 기존 비식별화 트랜잭션 안에서 사진 키를 NULL로 만들고, 커밋 후 객체를 삭제한다. 저장소 작업을 기다리는 동안 DB 트랜잭션을 유지하지 않는다.
4. 삭제 실패와 중단으로 발생할 수 있는 고아 객체는 운영 로그에 키와 실패 단계를 남긴다. 복구 시 유예 시간이 지난 후보를 현재 DB 참조 및 진행 중인 업로드와 대조한 뒤 정리하는 절차를 운영 문서에 둔다. 자동 정리 배치는 이 마일스톤 범위 밖이다. 삭제된 공개 URL도 캐시 TTL 동안 응답할 수 있으므로 짧은 TTL을 설정하고 즉시 회수가 필요한 경우 운영 절차에 캐시 purge를 포함한다.
5. `/me`는 `JwtAuthorizationFilter`가 이미 읽는 현재 사용자 데이터에서 사진 키를 `PrincipalDetails`로 함께 넘긴다. 컬렉션 상세는 `findWithOwnerByUserTagId`, 댓글·대댓글은 기존 작성자 fetch join을 재사용한다. 댓글 작성·수정 응답에도 같은 작성자 매핑을 사용한다. URL은 API DTO 변환 경계에서 생성하고 객체 키나 계정 식별자를 새로 응답에 포함하지 않는다.

## 수용 기준과 검증

- 큰 JPEG와 PNG는 설정 한도 안에서 업로드되며 출력은 방향·비율을 보존한 최대 512px, 최대 200 KiB JPEG다. 투명 PNG, EXIF 회전, 작은 입력, 빈 파일, MIME 위조, 손상, 픽셀 한도 및 파일 크기 경계값을 테스트한다.
- 미인증·다른 계정 지정 시도·비활성·탈퇴 계정은 사진을 바꿀 수 없다. 프로필 수정·탈퇴와 업로드가 경합해도 현재 DB가 가리키는 사진은 정리 과정에서 삭제되지 않는다. 저장 실패·DB 롤백·삭제 실패를 각각 재현하고 기존 사진 조회와 신규 객체 정리 결과를 확인한다.
- 업로드 직후 `/me`, 컬렉션 상세, 기존 댓글과 대댓글이 같은 최신 URL을 반환한다. 사진 없는 계정은 NULL, 탈퇴자는 기존 표시명 `탈퇴한 사용자`와 NULL이다. 댓글·컬렉션 조회의 접근 권한, 정렬, 페이징, 기존 응답 값을 보존하고 사진 필드 때문에 추가 SELECT 또는 N+1이 생기지 않는지 확인한다.
- API 계약 테스트로 multipart·인증·오류 매핑과 JSON 필드 위치를 확인한다. 로컬에서는 임시 디렉터리를 쓴 테스트와 D 드라이브 실제 저장·읽기를 확인한다. 배포 전에는 R2 연결, 공개 도메인의 JPEG 응답·캐시 헤더, 객체 교체 및 탈퇴 시 삭제, Oracle DDL 선적용과 서버 기동을 확인한다.
- 구현 후 사용자가 아래 명령과 환경별 확인을 수행한다. 결과 및 Human Review가 모두 통과하면 `progress.md`를 갱신하고 이 Plan을 `plans/completed/`로 이동한다.

```bash
./gradlew test
./gradlew check
./scripts/verify.sh
```
