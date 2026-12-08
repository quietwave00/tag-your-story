# TagNote Server Spec

> 문서 역할: TagNote 서버 전체 상위 설계 명세  
> 태그 수집/정규화/Assertion/Resolver 상세 구현은 `agents/server/_tag_feature_architecture.md`를 우선 참조한다.

---

## 1. 목적

TagNote는 헤비 리스너를 위한 음악 정보/커뮤니티 서비스다.

다른 음악 커뮤니티와의 핵심 차별점은 **음악 메타데이터를 기반으로 장르/스타일/씬/국가/시대 정보를 구조화하고 Resolver를 통해 System Tag로 제공하는 것**이다.

태그는 명확히 두 종류로 분리한다.

- **System Tag**: 외부 음악 메타데이터 + 내부 taxonomy + Resolver를 통해 계산되는 구조화 태그
- **User Tag**: 사용자가 카탈로그를 담는 공개/비공개 커스텀 태그(컬렉션)

주요 기능:

- Spotify 기반 음악 검색
- Track / Album / Artist 내부 카탈로그 구축
- MusicBrainz / Discogs / Last.fm 기반 외부 태그 수집
- System Tag 계산 및 조회
- 카탈로그를 커스텀 태그(컬렉션)에 저장하고 카탈로그별 메모 작성
- 컬렉션 댓글 / 좋아요
- 알림
- 태그 기반 탐색

---

## 2. 개발 역할 및 원칙

당신은 TagNote 서버를 설계하고 구현하는 시니어 백엔드 엔지니어다.

구현 시 다음 원칙을 우선한다.

- Clean Code
- 읽기 쉬운 명명
- 명확한 책임 분리
- Layered Architecture
- DDD 관점의 도메인 모델링
- 과도한 추상화 방지
- 비즈니스 규칙을 Controller / Repository에 두지 않음
- DB 제약조건을 데이터 정합성의 최종 방어선으로 활용
- N+1 및 불필요한 SELECT 방지
- 불필요한 JPA 양방향 연관관계 지양
- 외부 API 장애가 전체 서비스 장애로 전파되지 않도록 설계
- 주요 쓰기 로직에서 동시성과 idempotency 고려
- MVP에서 Kafka / Microservice / Graph DB 등 과설계 지양

---

## 3. 아키텍처

Layered Architecture를 사용한다.

```text
Presentation
    ↓
Application
    ↓
Domain
    ↓
Infrastructure
```

실제 호출 구조:

```text
Controller
   ↓
Application Service
   ├─ Domain Entity / Domain Service
   ├─ Repository
   └─ External API Client
```

### Presentation

- Controller
- Request / Response DTO
- 요청 validation
- 인증 사용자 처리
- HTTP status / error mapping

### Application

- Use Case orchestration
- 트랜잭션 경계
- Repository 호출
- 외부 Client 호출 순서 제어
- Domain Service 실행

예:

```text
TrackSearchService
TrackImportService
UserTagItemCommandService
UserTagLikeCommandService
NotificationService
TagResolutionService
```

### Domain

- Entity
- Aggregate
- Value Object
- Domain Service
- 비즈니스 규칙

### Infrastructure

- JPA / DB
- Spotify Client
- MusicBrainz Client
- Discogs Client
- Last.fm Client
- Scheduler / Batch
- Cache
- 외부 응답 DTO / Mapper

---

## 4. 도메인

### 4.1 태그 기능

상세 구현:

```text
D:\p\tag-your-story\agents\server\_tag_feature_architecture.md
```

#### System Tag

음악 장르/스타일/씬/국가/시대 정규화용 태그.

```text
GENRE
STYLE
SCENE
COUNTRY
ERA
```

사용자 화면에서는 최종 계산 결과인 `subject_tag_resolved`를 조회한다.

#### User Tag

사용자가 만드는 공개/비공개 카탈로그 컬렉션(ADR-039). 카탈로그를 여러 태그에 저장하고, 메모는 사용자당 카탈로그마다 하나다. 댓글·좋아요 대상은 태그다(ADR-040).

> COLLECTION-004 (ADR-041): 게시글(Board)·BoardUserTag·Board 댓글/좋아요와 첨부 파일 기능을 제거했다. 글 작성은 카탈로그 저장(§21 "UserTag 컬렉션"), 글 목록은 공개 컬렉션 조회(§21 "UserTag 공개 컬렉션 조회")가 대체한다.

System Tag와 User Tag는 같은 테이블에 섞지 않는다.

---

## 5. User

```text
user

- user_id
- user_key
- email
- provider (`GOOGLE | LOCAL`)
- subject (GOOGLE의 안정적인 `sub`, LOCAL은 null)
- password_hash (LOCAL용 nullable, 이 단계에서는 생성하지 않음)
- nickname
- role
- user_status
- created_at
- updated_at
```

### Role

```text
USER
ADMIN
```

권장:

- 미인증 요청은 Spring Security anonymous로 처리
- Google 가입 즉시 ACTIVE USER row를 저장하고 USER 권한을 부여

### UserStatus

```text
ACTIVE
SUSPENDED
WITHDRAWN
```

### 제약 / 인덱스

```text
PK(user_id)
UNIQUE(user_key)
UNIQUE(email) -- trim + Locale.ROOT lowercase 정규화값
UNIQUE(provider, subject) -- GOOGLE subject, LOCAL subject는 null
UNIQUE(nickname)
INDEX(user_status)
```

현재 Google 계정의 `user_key`는 Google `sub` 그대로다. 기존 값과 `user_id`를 유지하고 `provider=GOOGLE`, `subject=user_key`로 backfill한다. `user_key`를 공개 UUID로 재해석하거나 API에 새로 노출하지 않는다. LOCAL 계정은 별도의 내부 `user_key`를 사용한다. 이메일은 서버의 단일 normalizer가 trim 후 `Locale.ROOT` lowercase로 저장·조회하며 점/`+` 별칭을 합치지 않는다. 이메일 일치만으로 Google과 LOCAL 계정을 자동 연결하지 않는다. Google 가입 시 nickname은 자동 생성하며 1~20자다. 기존 pending JWT는 거부하고 Google 재로그인을 안내한다.

인증된 사용자는 `GET /api/user/me`로 자신의 현재 닉네임을 조회할 수 있다. ROLE_USER AccessToken 인증이 필요하며 성공 응답은 `ApiResult.response.nickname` 하나다. Google OAuth redirect는 닉네임을 직접 반환하지 않으므로 클라이언트는 token cookie를 저장한 뒤 이 API로 현재 닉네임을 읽는다. 서버는 인증 필터가 DB에서 확인한 ACTIVE 사용자 principal의 닉네임을 사용한다.

### User ↔ UserTag

User에 `userTagList` 컬럼을 만들지 않는다.

```text
User 1
 ↑
 │ user_tag.user_id FK
 │
UserTag N
```

JPA에서도 양방향 컬렉션을 필수로 두지 않는다.

사용자의 태그(컬렉션) 목록은 Repository query로 조회한다.

---

## 6. Music Catalog

### Artist

```text
artist

- artist_id
- name
- spotify_id
- musicbrainz_id
- image_url
- created_at
- updated_at
```

제약:

```text
PK(artist_id)
UNIQUE(spotify_id)
INDEX(musicbrainz_id)
INDEX(name)
```

`image_url`(nullable, 최대 1000자)은 Spotify 대표 아티스트 이미지(`images[0]`)다. 빈 값·`NO_IMAGE`·길이 초과는 null로 저장한다(Album 커버와 같은 규칙). Track/Album import의 credit으로 생긴 Artist는 null이다. Artist를 컬렉션에 저장할 때(COLLECTION-005) 없는 Artist는 Spotify Artist 조회로 이름·이미지와 함께 만들고, 이미 있는 Artist는 이미지가 비어 있을 때만 Spotify 조회로 채운다. Artist는 시스템 태그 수집(enrichment) 대상이 아니다.

### Album

```text
album

- album_id
- title
- spotify_id
- release_year
- image_url
- created_at
- updated_at
```

Album은 Spotify ID로 식별한다. MusicBrainz Release Group ID는 Catalog Album에 저장하지 않으며, ALBUM 태그는 해당 subject의 visible resolved projection에서 읽는다. ADR-011을 따른다.

제약:

```text
PK(album_id)
UNIQUE(spotify_id)
INDEX(title)
```

Album Artist 전체는 `album_artist` 연결 테이블에 Spotify 표시 순서와 함께 저장한다.

`image_url`(nullable, 최대 1000자)은 Spotify 대표 커버(`images[0]`)다. 빈 값·`NO_IMAGE`·길이 초과는 null로 저장한다. 생성 시 저장하고, 기존 Album을 Track import에서 다시 만나면 비어 있을 때만 채운다. Track 커버는 소속 Album의 값을 쓴다(COLLECTION-002).

### Track

```text
track

- track_id
- title
- spotify_id
- musicbrainz_id
- isrc
- duration_ms
- album_id
- created_at
- updated_at
```

의미:

```text
track.musicbrainz_id
= MusicBrainz Recording MBID
```

제약:

```text
PK(track_id)
FK(album_id → album.album_id)
UNIQUE(spotify_id)
INDEX(musicbrainz_id)
INDEX(isrc)
INDEX(album_id)
INDEX(title)
```

Track Artist 전체는 `track_artist` 연결 테이블에 Spotify 표시 순서와 함께 저장한다.

### AlbumArtist

```text
album_artist

- album_artist_id
- album_id
- artist_id
- position
```

제약:

```text
PK(album_artist_id)
FK(album_id → album.album_id)
FK(artist_id → artist.artist_id)
UNIQUE(album_id, artist_id)
UNIQUE(album_id, position)
INDEX(artist_id, album_id)
```

### TrackArtist

```text
track_artist

- track_artist_id
- track_id
- artist_id
- position
```

제약:

```text
PK(track_artist_id)
FK(track_id → track.track_id)
FK(artist_id → artist.artist_id)
UNIQUE(track_id, artist_id)
UNIQUE(track_id, position)
INDEX(artist_id, track_id)
```

`position`은 Spotify Artist 배열의 0-based 표시 순서이며 `position=0`을 대표 Artist로 해석한다. 별도의 대표 Artist FK를 중복 저장하지 않는다. Album, Track, Artist에는 불필요한 양방향 Artist credit 컬렉션을 두지 않고 연결 Entity를 명시적 Repository query로 조회한다.

---

## 7. Board (제거됨)

COLLECTION-004(ADR-041)에서 제거했다. `board` 테이블과 Board API, Board 첨부 파일(`files`, `/api/files`)이 없다. 카탈로그에 대한 사용자 기록은 §8 SavedCatalog(메모)와 UserTagItem(태그 연결)이 맡는다.

---

## 8. UserTag

```text
user_tag

- user_tag_id
- user_id
- name
- visibility      PUBLIC | PRIVATE, NOT NULL, 기본 PUBLIC (COLLECTION-001)
- like_count      NOT NULL, 기본 0 (COLLECTION-003)
- created_at
- updated_at
```

제약:

```text
PK(user_tag_id)
FK(user_id → users.user_id)
UNIQUE(user_id, name)
INDEX(name, user_id)
INDEX(like_count)
```

`like_count`는 `user_tag_like` 행 수를 담는 denormalized counter이고, atomic UPDATE(`like_count + delta >= 0` 조건)로만 바꾼다. 공개 응답의 좋아요 수는 PRIVATE 태그에서 0이다(ADR-040).

### UserTagComment / UserTagLike (COLLECTION-003, ADR-040)

```text
user_tag_comment

- user_tag_comment_id
- user_tag_id
- user_id          작성자
- parent_id        NULL이면 최상위 댓글, 아니면 같은 태그의 최상위 댓글 (1단계)
- content          최대 255자
- status           POST | REMOVAL
- created_at
- updated_at

PK(user_tag_comment_id)
FK(user_tag_id → user_tag.user_tag_id)
FK(user_id → users.user_id)
FK(parent_id → user_tag_comment.user_tag_comment_id)
INDEX(user_tag_id, parent_id, created_at)
INDEX(parent_id)
```

```text
user_tag_like

- user_tag_like_id
- user_id
- user_tag_id
- created_at

PK(user_tag_like_id)
FK(user_id → users.user_id)
FK(user_tag_id → user_tag.user_tag_id)
UNIQUE(user_id, user_tag_id)
INDEX(user_id, created_at)
INDEX(user_tag_id)
```

- 댓글·좋아요는 PUBLIC 태그에서만 쓰고 읽는다. PRIVATE 태그는 소유자에게도 `USER_TAG_NOT_FOUND`이며, PUBLIC으로 돌아오면 그대로 복구된다. 예외로 댓글 작성자는 PRIVATE 태그에서도 자기 댓글을 수정·삭제할 수 있다.
- 댓글 삭제는 `REMOVAL` 소프트 삭제다. 지운 최상위 댓글의 대댓글은 목록과 수에서 숨긴다.
- 자기 태그 좋아요는 허용하고 알림은 보내지 않는다. 댓글 알림은 다른 사용자의 최상위 댓글에만 보낸다.
- 운영 DDL은 `agents/server/migrations/COLLECTION-003.md`.

### SavedCatalog / UserTagItem (COLLECTION-001, ADR-039)

UserTag는 사용자 소유 컬렉션이고, 사용자가 저장한 카탈로그(`saved_catalog`)를 `user_tag_item`으로 담는다. 메모는 태그별이 아니라 (사용자, 카탈로그) 단위로 하나다.

```text
saved_catalog

- saved_catalog_id
- user_id          NOT NULL
- subject_type     TRACK | ALBUM | ARTIST, NOT NULL
- subject_id       NOT NULL, 대상 Catalog 내부 PK (track_id, album_id 또는 artist_id와 같은 값)
- track_id         nullable
- album_id         nullable
- artist_id        nullable (COLLECTION-005)
- memo             nullable, 최대 500자
- created_at
- updated_at

user_tag_item

- user_tag_item_id
- user_tag_id      NOT NULL
- saved_catalog_id NOT NULL
- created_at
```

제약:

```text
FK(saved_catalog.user_id → users.user_id)
FK(saved_catalog.track_id → track.track_id)
FK(saved_catalog.album_id → album.album_id)
FK(saved_catalog.artist_id → artist.artist_id)
CHECK(saved_catalog: 세 FK 중 정확히 하나만 값이 있고 subject_type과 일치하며 subject_id = 그 FK)
UNIQUE(saved_catalog.user_id, subject_type, subject_id)
INDEX(saved_catalog.subject_type, subject_id)
INDEX(saved_catalog.artist_id)

FK(user_tag_item.user_tag_id → user_tag.user_tag_id)
FK(user_tag_item.saved_catalog_id → saved_catalog.saved_catalog_id)
UNIQUE(user_tag_item.user_tag_id, saved_catalog_id)
INDEX(user_tag_item.saved_catalog_id, user_tag_id)
INDEX(user_tag_item.user_tag_id, created_at)
```

- 중복 판정은 NOT NULL 키 `(user_id, subject_type, subject_id)`로 한다. nullable FK composite unique는 Oracle과 H2 MySQL 모드의 NULL 처리가 달라 쓰지 않는다.
- 태그 소유자 = 저장 카탈로그 소유자. `UserTagItemEntity.of`에서 검증한다.
- 메모 빈 문자열은 null로 저장하고 그 외 입력은 변형하지 않는다.
- 저장 카탈로그가 마지막 태그에서 제거되면 같은 트랜잭션에서 메모와 함께 삭제한다. 태그에 담기지 않은 저장 카탈로그는 두지 않는다.
- 같은 카탈로그가 공개·비공개 태그에 함께 담기면 메모는 공개 태그 조회(COLLECTION-002)에서 노출된다.
- 모든 관계는 단방향 LAZY ManyToOne이며 UserTag·SavedCatalog에 역방향 컬렉션을 두지 않는다.

`UserTag`는 전역 공유 taxonomy가 아니라 사용자별 플레이리스트형 개인 태그다.

- 같은 사용자가 정확히 같은 `name`을 반복 사용하면 기존 `user_tag_id`를 재사용한다.
- 서로 다른 사용자가 같은 `name`을 사용하면 서로 다른 `user_tag_id`를 생성한다.
- `name`은 trim, lowercase, Unicode normalization 또는 공백 축약 없이 입력값 그대로 저장하고 exact match로 판정한다.
- 대소문자, Unicode 표현 또는 공백이 다른 이름은 서로 다른 UserTag다.
- 운영 DB의 `name`은 case-sensitive binary collation을 사용해 exact unique/query 의미를 보장한다.
- 태그에 담는 저장 카탈로그의 소유자는 태그 소유자와 같아야 한다(§8 SavedCatalog / UserTagItem).
- System Tag의 `tag`, `tag_alias`, `subject_tag_resolved`와 Entity, Repository, Service, 테이블을 공유하지 않는다.

---

## 9. BoardLike (제거됨)

COLLECTION-004(ADR-041)에서 `board_like`와 Board 좋아요 API를 제거했다. 좋아요는 태그 단위 `user_tag_like`(§8 UserTagComment / UserTagLike)를 쓴다.

---

## 10. Notification
```text
notification

- notification_id
- publisher_user_id
- subscriber_user_id
- type
- target_type
- target_id
- is_read
- created_at
```

### NotificationType

```text
LIKE
SUBSCRIBED_TAG
SYSTEM
```

### NotificationTargetType

```text
USER_TAG
TAG
SYSTEM
```

```text
publisher_user_id = 좋아요를 누른 사용자
subscriber_user_id = 태그 소유자
type = LIKE
target_type = USER_TAG
target_id = user_tag_id
```

System 알림은 `publisher_user_id`가 NULL일 수 있다.

현재 구현은 `target_type` 없이 `type`(`COMMENT`·`LIKE`)과 `content_id`만 저장한다. COLLECTION-004(ADR-041)에서 Board 알림을 제거했으므로 `COMMENT`·`LIKE` 알림의 `contentId`는 항상 태그 ID(`String(user_tag_id)`)다(ADR-040). 태그를 삭제하면 그 태그의 `COMMENT`·`LIKE` 알림도 지운다.

제약:

```text
PK(notification_id)
FK(publisher_user_id → user.user_id) NULLABLE
FK(subscriber_user_id → user.user_id)

INDEX(subscriber_user_id, is_read, created_at)
INDEX(type, created_at)
INDEX(target_type, target_id)
```

---

## 11. Tag Subscription

`SUBSCRIBED_TAG` 알림을 사용할 경우 구독 관계가 필요하다.
시스템 태그만 구독 대상. 유저 태그는 구독 불가.

```text
tag_subscription

- tag_subscription_id
- user_id
- tag_id
- created_at
```

제약:

```text
PK(tag_subscription_id)
FK(user_id → user.user_id)
FK(tag_id → tag.tag_id)

UNIQUE(user_id, tag_id)
INDEX(tag_id, user_id)
```

흐름:

```text
사용자가 System Tag 구독
↓
해당 Tag로 resolved된 Track, Album이 발견(계산)되었을 때
↓
SUBSCRIBED_TAG 알림 후보 생성
```

---

## 12. System Tag 데이터

상세 구조와 Resolver 정책은 `D:\p\tag-your-story\agents\server_tag_feature_architecture.md`를 따른다.

핵심 테이블:

```text
tag
tag_alias
tag_parent
tag_association

external_tag_observation
tag_assertion
subject_tag_resolved
```

External enrichment의 다건 쓰기 테이블인 `external_tag_observation`, `tag_assertion`,
`subject_tag_resolved`는 각각 독립 database sequence를 사용한다. JPA
`allocationSize=50`, DB sequence `INCREMENT BY 50`, Hibernate JDBC batch size 50을
같이 유지하며 ID gap에는 비즈니스 의미를 부여하지 않는다. Catalog 및 그 밖의 기존
Entity의 ID 생성 전략은 이 정책의 대상이 아니다.

선택:

```text
subject_enrichment_status
external_entity_mapping
```

MVP 제외:

```text
label
review text extraction
artist profile inheritance
label profile inheritance
fusion UI
graph recommendation
```

---

## 13. 주요 플로우

### 13.1 Catalog 검색

```text
User
↓
GET /api/catalog/search?keyword=&page=&type=TRACK|ALBUM|ARTIST (type 선택)
↓
Spotify Search API (type 생략: Track + Album + Artist, type 지정: 선택 타입만)
↓
현재 page 후보 유사도 정렬
↓
subjectType과 Spotify ID가 포함된 검색 결과 반환
```

검색 결과 표시 단계에서는 내부 DB 저장이 필수가 아니다.

각 subject type에서 최대 10개씩 같은 page를 조회하므로 응답 후보는 최대 30개다. 정렬은 현재 page 후보 안에서 이름 exact match, prefix match, 이름 유사도, artist 유사도, Spotify 원본 순서를 사용한다. `totalCount`는 세 subject type total의 합이다.

선택적 `type=TRACK|ALBUM|ARTIST`를 지정하면 화면 검색과 같은 3-page window를 사용한다(ADR-019/020). Track·Artist는 일반 keyword와 `type=track,artist`, Album은 `q=album:{keyword}`와 `type=album`의 연속 3페이지를 조회한다. 해당 타입 최대 30개 후보의 동일 Spotify ID를 window 안에서 제거하고 기존 정렬 규칙을 적용한다. `items`는 요청한 타입의 현재 page 최대 10개이고 `totalCount`는 첫 window에서 얻은 해당 타입 Spotify total 참고 값이다. Album total은 제목 필터 검색의 total이다. `page`는 타입별 독립 0-based, 허용 범위 0~100이다. 허용되지 않은 type 또는 범위 밖 page는 HTTP 400이다. type을 생략하면 위 기존 통합 검색 동작을 유지한다.

기존 `GET /api/tracks?keyword=&page=` Track 전용 검색은 하위 호환을 위해 유지한다.

검색 결과 화면용 `GET /api/catalog/search/screen?keyword=&trackPage=0&albumPage=0&artistPage=0`은 별도 공개 읽기 API다. 세 page는 각각 선택적 0-based이고 기본값 0, 허용 범위는 0~100이다. 응답 `response.tracks`, `response.albums`, `response.artists`는 각각 `items`(최대 10개), `totalCount`, `hasNext`를 포함한다. 각 item은 기존 Catalog 검색 항목(`subjectType`, `spotifyId`, `title`, nullable `artistName`, nullable `albumName`, `imageUrl`)과 같다. 인증은 필요하지 않다.

화면 검색은 Spotify Search `limit=10`에서 Track·Artist 일반 keyword와 Album `album:` 제목 필터를 각 page offset에 한 번씩 조회해 3-page window의 각 타입 최대 30개 후보를 만든다. cache miss의 Spotify 검색은 최대 6회다. 같은 Spotify ID 중복을 window 안에서 제거하고 기존 이름 exact/prefix/유사도/원본 순서 정렬을 전체 window에 적용한 뒤 선택 page 10개만 응답한다. 같은 keyword와 3-page window의 정렬 결과는 Redis에 5분 보관해 화면의 해당 세 page가 동일한 후보 순서를 사용한다. 이전 일반 Album 검색 cache key는 재사용하지 않는다. 같은 서버 프로세스의 동시 cache miss도 하나의 조회로 합친다. 마지막 window는 offset 1000까지만 조회한다. `totalCount`는 첫 window의 Spotify 응답을 보존하는 참고 값이며, 다음 page 탐색에는 `hasNext`를 사용한다. Album total은 제목 필터 검색의 total이다. window가 정확히 차서 `hasNext=true`여도 다음 window가 비어 있을 수 있으며 그 경우 `items=[]`, `hasNext=false`로 종료한다. 클라이언트는 빈 다음 page를 표시하지 않고 직전 page를 유지해야 한다. page 음수·100 초과·정수 아님은 HTTP 400, Spotify 장애는 기존 `SPOTIFY_EXCEPTION` 응답이다. DB 저장·태그 계산·enrichment·DB transaction은 수행하지 않는다. 타입 생략 Catalog 검색 API의 동작은 유지한다.

### 13.2 Track 선택 / Import

```text
Spotify Track 선택
↓
spotify_id로 내부 Track 조회

존재
→ 기존 Track 사용

미존재
→ Spotify metadata 조회
→ Artist upsert
→ Album upsert
→ Track upsert
→ 외부 enrichment
```

정상적인 신규 Track 생성은 저장된 ID와 Catalog metadata로 구성한 in-memory snapshot을
반환해 생성 직후 Track/TrackArtist/AlbumArtist 재조회를 생략한다. 기존 Track 또는
unique 충돌 경로는 DB canonical state를 재조회하며, 기존 Album을 재사용하는 신규
Track의 Album artist credit도 기존 DB 값을 사용한다.

Track import 완료 후 커스텀 태그(컬렉션)에 저장 가능.

### 13.3 MusicBrainz Entity Matching

```text
Spotify Track
↓
ISRC / title / artist / duration
↓
MusicBrainz 검색
↓
Recording match
↓
track.musicbrainz_id 저장
↓
Release Group 확인
↓
ALBUM genre observation 수집(매칭 성공 시)
```

MusicBrainz 역할:

```text
Identity
Relationship
Tag Evidence
```

최종 장르 판단자는 아니다.

ISRC lookup이 복수 Recording을 반환하면 title, Artist와 설정된 duration tolerance를 먼저
적용한다. 복수 후보가 계속 남을 때 Spotify duration과의 절대 차이가 유일하게 가장 작은
후보만 확정하며, 최소 차이가 동률이면 매칭하지 않는다. ISRC가 없는 metadata fallback은
기존처럼 조건을 통과한 후보가 정확히 하나일 때만 확정한다.

ADR-026/028: ISRC 조회가 HTTP 404이면 제목·Artist metadata 검색으로
넘어간다. 이 경로에서 제목·Artist·재생 시간 검증을 통과한 Recording이 여러 개면
MusicBrainz 응답 순서의 첫 유효 후보를 선택한다. ISRC 조회의 복수 후보 판정과
ISRC 부재·기타 후보 미일치 후 metadata 검색의 유일 후보 규칙은 유지한다.

Discogs Album 검색은 canonical `release_title`, slash 목록형 trailing 괄호를 제거한
base `release_title`, `track` title 순서로 시도한다. 각 시도는 MASTER 후 RELEASE 순서이며,
Album title과 Artist 검증 뒤 정확히 하나인 후보만 확정한다. 복수 후보가 남으면 다음
검색으로 우회하지 않는다.

### 13.4 External Tag 수집

Album/provider 근거는 `(album_id, provider)` 상태와 함께 저장한다(ADR-029). 최초 Track은
Track 직접 근거와 Album 근거를 각각 조회하고, 같은 Album의 후속 Track은 완료된 Album
branch만 재사용한다. `FAILED`/`TIMEOUT` branch는 재시도하며, Album 근거가 새로 확정되면
기존 Track의 상속 projection을 다시 계산한다. 외부 HTTP 호출은 DB lease transaction 밖에서 수행한다.

```text
MusicBrainz / Discogs / Last.fm
↓
raw genre/style/community tag
↓
external_tag_observation
```

raw tag는 매칭 실패 여부와 관계없이 저장한다.

앨범·트랙의 확정 `systemTags[]`는 연결된 표준 태그의 MBID가 있으면
`genreGraphNodeId=musicbrainz:genre:<MBID>`를 반환한다. MBID가 없으면 null이다.
앨범 상속 및 저장 결과 조회에도 같은 규칙을 적용한다. 원본 `previewTags[]`는 이름과 출처만 제공한다.
장르 시드와 클라이언트 지도 JSON은 같은 graphVersion으로 배포한다.
시드의 정규화 이름이 다른 태그의 승인된 별칭이면 적재를 중단하고 해당 이름을 보고한다.

### 13.5 Matching

TAG-BOOTSTRAP-001/ADR-010 적용: 최초 import는 Album/Track 입력을 합쳐 approved alias와
ACTIVE canonical `tag.normalized_name`을 bulk 조회한다. alias가 ambiguous이면 fallback하지
않는다. 두 경로에서 매칭되지 않은 MusicBrainz 명시적 genre, Discogs 명시적 genre/style,
Last.fm community tag는 ACTIVE Tag로 생성하고 해당 subject에 APPROVED Assertion을 만든다.
ADR-033에 따라 신규 태그는 명시적 genre면 `GENRE`, 명시적 style이면 `STYLE`, community tag만 있거나
같은 생성 요청에 genre와 style이 함께 있으면 `UNCLASSIFIED`로 저장한다. 기존 매칭 태그의 타입은 유지한다.
아래 alias-only 흐름은
범용 Observation 처리와 기존 재매칭 경로에 해당한다.

ADR-027: identity 검증을 통과한 Last.fm 상위 5개 `COMMUNITY_TAG`도
미매칭이면 ACTIVE/UNCLASSIFIED System Tag를 생성한다. `UNCLASSIFIED`는 내부 type이며
화면에 표시할 태그 이름이 아니다. Last.fm Track/Album confidence와 Resolver 점수 기준은
유지한다. 기존 `NEW` Observation과 `EMPTY_COMPLETED` subject의 일괄 재처리는
이번 정책 변경 범위에 포함하지 않는다.

```text
external_tag_observation.normalized_name
↓
tag_alias.normalized_alias
↓
exact match
```

성공:

```text
MATCHED
```

실패:

```text
NEW
```

`NEW`는 음악 전체 처리 미완료가 아니라 raw tag 하나의 미해석 상태다.

### 13.6 Assertion

```text
MATCHED observation
↓
tag_assertion
```

Assertion의 의미:

```text
"왜 이 Subject에 이 Tag가 붙을 수 있는가?"
```

### 13.7 Resolver

```text
tag_assertion
+
inheritance rule
+
manual state
↓
TagResolver
↓
subject_tag_resolved
```

### 13.8 Track 상세 조회

`POST /api/tracks/import` 응답은 `systemTags` 외에 `previewTags(name, source)`와
`tagDisplayStatus(CONFIRMED | PREVIEW | EMPTY)`를 제공한다. visible resolved가 없을 때
`NEW` Observation만 중복 제거해 최대 5개 preview로 표시한다. preview는 검증 전 외부
표현이며 Tag ID/score가 없다. HIDDEN-only 결과는 raw preview로 우회 노출하지 않는다.
Track 직접 수집과 Album 수집은 각각 대상·제공자별로 완료를 기록한다(ADR-036).
SUCCESS, EMPTY, NOT_FOUND는 재사용하고 FAILED, TIMEOUT은 다음 import에서 재시도한다.
활성 제공자가 없으면 상태를 생성하지 않고 저장된 결과를 반환한다.

```text
Track
Album
Artist
subject_tag_resolved
↓
Response
```

화면에서 `tag_assertion`을 직접 조회하지 않는다.

### 13.9 카탈로그 저장 (COLLECTION-001)

```text
인증 User
↓
Track, Album 또는 Artist 선택
↓
선택한 Catalog subject 확보 (트랜잭션 밖. Artist는 enrichment 없이 최소 import, COLLECTION-005)
↓
소유자 user_id + 입력 name exact match 기준 UserTag find-or-create
↓
saved_catalog find-or-create (+ memo)
↓
user_tag_item 저장
```

### 13.10 공개 컬렉션 조회 (COLLECTION-002)

```text
Catalog subject
↓
이 subject를 담은 PUBLIC UserTag 카드
소유자 닉네임 / 항목 수 / 좋아요 수 / 메모 / 미리보기
↓
Response
```

### 13.11 Like (COLLECTION-003)

등록:

```text
user_tag.like_count + 1 (visibility = PUBLIC 조건부 atomic update)
↓
user_tag_like insert
↓
LIKE notification 생성 (자기 태그 제외, 커밋 후)
```

취소:

```text
user_tag.like_count - 1 (atomic update)
↓
user_tag_like delete
```

### 13.12 Notification Read

```text
PATCH /notifications/{id}/read
↓
is_read = true
```

본인 알림만 변경 가능하다.

---

## 14. Polymorphic Subject 처리

태그 기능은:

```text
subject_type + subject_id
```

를 사용한다.

일반 FK는 `subject_type`에 따라 대상 테이블이 달라지므로 직접 설정하지 않는다.

Observation / Assertion 생성 시 이미 조회하거나 생성한 Track / Album Entity로 `SubjectRef`를 만든다.

```java
Track track = trackRepository.findById(trackId)
    .orElseThrow();

SubjectRef subject = SubjectRef.track(track.getId());

tagAssertionService.create(subject, ...);
```

Album도 동일하다.

```java
Album album = albumRepository.findById(albumId)
    .orElseThrow();

SubjectRef subject = SubjectRef.album(album.getId());

tagAssertionService.create(subject, ...);
```

별도의 `existsById()`를 반복 실행하지 않는다.

```java
public record SubjectRef(
    SubjectType type,
    Long id
) {
    public static SubjectRef track(Long trackId) {
        return new SubjectRef(SubjectType.TRACK, trackId);
    }

    public static SubjectRef album(Long albumId) {
        return new SubjectRef(SubjectType.ALBUM, albumId);
    }
}
```

---

## 15. 트랜잭션 정책

### 외부 HTTP

외부 API 호출을 긴 DB 트랜잭션 안에 포함하지 않는다.

```text
외부 데이터 확보
↓
DB Transaction
↓
저장 / 계산
↓
commit
```

1. Spotify 검색
   → 검색 결과만 반환

2. 사용자 Track 선택

3. 내부 DB Track 확인

4. Track/Album/Artist가 없으면 저장
   → 짧은 Transaction

5. Spotify metadata 확보 후 MusicBrainz + Discogs + Last.fm 병렬 호출
   → Transaction 없음

6. 성공 결과 취합

7. @Transactional
   ├─ Observation 저장
   ├─ Alias Matching
   ├─ Assertion 저장
   ├─ Resolver 계산
   └─ Resolved 저장

8. COMMIT

9. resolved tag 포함 Response

### 카탈로그 저장

Track/Album 선택과 외부 enrichment, Artist 최소 import(Spotify Artist 조회)는 아래 transaction 전에 완료한다. Artist 생성·이미지 채움은 그 전에 별도의 짧은 쓰기 트랜잭션에서 한다.

하나의 트랜잭션:

```text
소유자 기준 UserTag find-or-create
+
saved_catalog find-or-create
+
user_tag_item insert
```

### Like

하나의 트랜잭션:

```text
user_tag.like_count atomic update
+
user_tag_like insert/delete
```

Notification은 초기에는 같은 use case에서 처리할 수 있으나 규모가 커지면 AFTER_COMMIT 이벤트로 분리한다.

---

## 16. 동시성 / Idempotency

### Track Import

```text
UNIQUE(artist.spotify_id)
UNIQUE(album.spotify_id)
UNIQUE(track.spotify_id)
```

동일 Spotify Track의 동시 최초 import를 DB unique constraint로 최종 방어한다.

### UserTag

```text
UNIQUE(user_tag.user_id, user_tag.name)
UNIQUE(saved_catalog.user_id, saved_catalog.subject_type, saved_catalog.subject_id)
UNIQUE(user_tag_item.user_tag_id, user_tag_item.saved_catalog_id)
```

컬렉션 쓰기(저장·태그 수정·메모 수정·태그에서 제거)는 `ActiveUserWriteGuard`의 사용자 행 잠금으로 같은 사용자 요청을 직렬화하고, 위 unique는 최종 방어선이다. 같은 (태그, 저장 카탈로그) 재요청은 오류 없이 `ALREADY_SAVED`로 응답한다.

전역 `UNIQUE(user_tag.name)`를 사용하지 않는다. 같은 name이라도 owner가 다르면 서로 다른 UserTag row가 정상 데이터다.

### UserTag 댓글·좋아요·삭제 (COLLECTION-003, ADR-040)

```text
UNIQUE(user_tag_like.user_id, user_tag_like.user_tag_id)
```

- 태그 행 `PESSIMISTIC_WRITE`는 태그 삭제만 쓴다. 삭제는 사용자 행(`ActiveUserWriteGuard`) → 태그 행 → 하위 행 순서로 잠근다.
- 좋아요·취소는 태그 행을 미리 잠그지 않는다.
  - 수 UPDATE를 좋아요 행 쓰기보다 먼저 한다.
  - 증가는 `visibility = PUBLIC` 조건부이고, 0행이면 `USER_TAG_NOT_FOUND`로 롤백한다.
- 댓글 작성은 PUBLIC 여부만 잠금 없이 확인한다. 수정·삭제는 댓글 행만 잠근다.
- `UserTagEntity`는 `@DynamicUpdate`라서 이름·visibility 변경이 `like_count`를 덮어쓰지 않는다.
- 좋아요 중복은 멱등 성공이다. 동시 중복이 unique에 막히면 트랜잭션 전체(수 증가 포함)가 롤백되고, 트랜잭션 밖 facade가 현재 상태를 다시 읽어 성공 응답을 준다.
- `like_count`는 atomic UPDATE로 바꾸고 0 아래로 내려가지 않는다. 취소는 좋아요 행이 있을 때만 감소하며, 태그가 그사이 PRIVATE이 되었어도 행 수와 맞추려고 감소한다.

### Tag Pipeline

Observation / Assertion / Resolved는 태그 기능 문서의 unique constraint를 유지한다.

Resolver는 동일 입력에 대해 반복 실행해도 동일 결과를 만들어야 한다.

---

## 17. JPA 조회 정책

기본:

```text
ManyToOne → LAZY 우선
OneToMany → LAZY
```

목록 조회에서는 필요한 경우:

```text
fetch join
projection
query DTO
```

를 사용한다.

다음과 같은 큰 컬렉션을 무조건 Entity에 양방향으로 들고 있지 않는다.

```text
User.userTags
UserTag.items
UserTag.likes
UserTag.comments
```

---

## 18. 삭제 정책

```text
User → WITHDRAWN
Notification → 일정 기간 보관 후 삭제 가능
System Tag → DEPRECATED 우선
UserTag → physical delete (COLLECTION-003)
UserTagComment → REMOVAL (soft delete)
UserTagLike → physical delete
```

UserTag 삭제(ADR-040)는 한 트랜잭션에서 그 태그의 COMMENT·LIKE 알림, 좋아요, 대댓글, 최상위 댓글, 항목을 지운 뒤, 다른 태그에 남지 않은 저장 카탈로그(메모 포함)와 태그를 지운다. 저장 카탈로그 정리는 Oracle IN 목록 한도 때문에 500개 단위로 나눈다.

---

## 19. Batch / Scheduler

### NEW Observation 재매칭

매일:

```text
NEW external_tag_observation
↓
approved tag_alias match
↓
MATCHED
↓
tag_assertion
↓
Resolver
```

### External Enrichment 재시도

대상:
subject_enrichment_status
```text
TIMEOUT
FAILED
```

`NOT_FOUND`는 빈번한 자동 재시도 대상에서 제외한다.

최초 enrichment 요청 내 MusicBrainz 필수 단계의 첫 `TIMEOUT` 또는 HTTP `503`은 전체 deadline과 요청 간격을 준수하며 공유 슬롯으로 1회만 즉시 재시도한다. optional Release Group 조회와 그 밖의 HTTP 실패는 해당 요청 내에서 재시도하지 않는다.

### Notification 정리

추후:
선택적으로 오래된 읽은 알림을 일정 기간 뒤 삭제한다.

---

## 20. API 공통 정책

Base:

```text
/api
```

Admin:

```text
/api/admin
```

ErrorCode 예:

```text
USER_NOT_FOUND
TRACK_NOT_FOUND
USER_TAG_NOT_FOUND
USER_TAG_ACCESS_DENIED
COMMENT_NOT_FOUND
TAG_NOT_FOUND
INVALID_USER_TAG
EXTERNAL_PROVIDER_TIMEOUT
EXTERNAL_PROVIDER_NOT_FOUND
```

외부 Provider의 raw error message를 사용자에게 그대로 노출하지 않는다.

---

## 21. API 초안

### Catalog 통합·타입별 검색

```http
GET /api/catalog/search?keyword={keyword}&page={page}
GET /api/catalog/search?keyword={keyword}&page={page}&type=TRACK|ALBUM|ARTIST
```

Response:

```json
{
  "items": [
    {
      "subjectType": "TRACK",
      "spotifyId": "spotify-id",
      "title": "Track",
      "artistName": "Artist",
      "albumName": "Album",
      "imageUrl": "..."
    }
  ],
  "totalCount": 42
}
```

`subjectType`은 `TRACK`, `ALBUM`, `ARTIST` 중 하나다. Album 결과는 `albumName`, Artist 결과는 `artistName`과 `albumName`이 null이다. 검색 GET은 내부 Catalog 저장이나 enrichment를 실행하지 않는다.

`type`은 선택적이며 생략하면 기존 통합 결과 최대 30개와 세 타입 total 합계를 반환한다. 지정하면 ADR-019/020에 따라 3-page window의 해당 타입 후보 최대 30개를 정렬하고 요청 page 최대 10개와 첫 window의 해당 타입 Spotify total 참고 값을 반환한다. Album은 `album:` 제목 필터를 사용한다. cache miss 시 최대 6회 Spotify Search HTTP 호출을 수행하며 잘못된 type 또는 타입별 page 0~100 범위 초과는 HTTP 400이다.

### Catalog Album·Artist 상세 메타데이터

```http
GET /api/catalog/albums/{spotifyAlbumId}
GET /api/catalog/artists/{spotifyArtistId}
```

두 API는 인증 없이 Spotify ID로 단건 상세를 조회하고 기존 `ApiResult` envelope에 결과를 반환한다. Album 응답은 `spotifyId`, `title`, `imageUrl`, `releaseDate`, `totalTracks`, nullable `releaseType`, Spotify 표시 순서의 `artists[{spotifyId,name}]`를 포함한다. `releaseType`은 `ALBUM`, `COMPILATION`, `SINGLE_EP` 중 하나다. Spotify `album_type=compilation`은 `COMPILATION`, `single`은 `SINGLE_EP`이고, `album`은 6곡 이하 또는 총 재생 시간 30분 미만이면 `SINGLE_EP`, 그 외 `ALBUM`이다(ADR-021). 전체 재생 시간 확인에 필요한 경우 Spotify Album Track 후속 페이지를 읽으며 30분 이상이 확인되면 중단한다. Spotify metadata가 부족해 분류할 수 없으면 null이다. Artist 응답은 `spotifyId`, `name`, `imageUrl`, `genres`를 포함하며 팔로워 수는 포함하지 않는다. 이미지가 없으면 `NO_IMAGE`, 장르가 없으면 빈 목록이다. `releaseDate`는 Spotify 원문으로 연도 또는 연월만 포함할 수 있다.

조회는 Catalog 저장, DB 조회, 태그 계산 및 enrichment 없이 Spotify 메타데이터만 사용한다. 분류를 위한 Spotify Album Track 추가 페이지 조회만 실패하면 이미 얻은 Album 상세를 반환하고 `releaseType`은 null로 둔다. Album Track 목록과 Artist Album 목록은 이 단건 응답에 포함하지 않는다. 최초 Spotify 상세 조회 실패는 기존 오류 체계의 `SPOTIFY_EXCEPTION`이며 현재 `CustomExceptionManager` 정책상 HTTP 200, `success=false`, `response.status=503`이다. 기존 `GET /api/tracks/{trackId}` 상세 계약은 유지한다.

### Catalog Artist Album·Album Track 목록

```http
GET /api/catalog/artists/{spotifyArtistId}/albums?page=0
GET /api/catalog/albums/{spotifyAlbumId}/tracks?page=0
```

두 목록 API는 인증 없이 Spotify ID로 조회하며 `page`는 선택적 0-based, 기본값 0, page size 10, Spotify offset `page * 10`이다. 응답은 기존 `ApiResult` envelope 안에 현재 page의 `items`와 Spotify `totalCount`를 둔다. 음수·정수가 아닌 page 또는 offset 계산 범위 초과는 HTTP 400이다. 빈 page는 `items=[]`와 Spotify total을 반환한다.

Artist Album 목록은 Spotify 기본 포함 범위(Album, Single, Compilation, Appears On)와 순서를 유지하고 로컬 필터링·중복 제거를 하지 않는다. 각 item은 `spotifyId`, `title`, `imageUrl`, `releaseDate`, nullable `releaseType`을 포함한다. `releaseType`은 Album 상세와 같은 `ALBUM`, `COMPILATION`, `SINGLE_EP` 분류(ADR-021/022)다. 목록의 `single`과 `compilation`은 Spotify 유형으로 즉시 분류하고, `album`은 Spotify Album Track 목록에서 전체 곡 수와 총 재생 시간을 확인한다. 6곡 이하이면 추가 페이지 없이 `SINGLE_EP`, 7곡 이상은 30분 이상이 확인되면 후속 페이지 조회를 중단한다. 개별 Track 조회 실패나 metadata 부족 시 해당 item의 `releaseType`만 null로 두고 나머지 목록은 반환한다. Album Track 목록은 Spotify 디스크·트랙 순서를 유지하고 각 item에 `spotifyId`, `title`, nullable `artistName`, `discNumber`, `trackNumber`, `durationMs`를 포함한다. 이미지가 없으면 `NO_IMAGE`다. 목록 GET도 Catalog 저장, DB 조회, 태그 계산 및 enrichment를 수행하지 않으며 최초 Spotify 목록 조회 장애는 기존 `SPOTIFY_EXCEPTION` 계약을 따른다.

Artist Album 목록에 `releaseType=ALL|ALBUM|SINGLE_EP|COMPILATION`을 명시하면 서버의 아티스트별 단일 인덱스에서 분류 후 0-based `page`(크기 10)를 조회한다(ADR-024/025). Spotify 원본 창은 `total`이 가리키는 offset 범위까지 순회하며, 한 창이 10건보다 적어도 다음 offset을 읽는다. HTTP 200의 기존 `ApiResult` 응답에는 `items`, 선택 유형에서 실제 수집된 항목의 `totalCount`, `classificationComplete`, `unclassifiedCount`가 있다. `ALL.totalCount`는 원본 창이 짧을 때 Spotify 원본 `total`보다 작을 수 있다. 분류 불가 항목은 `ALL`에 포함되지만 유형별 목록에서는 제외된다. 구축 중에는 HTTP 202, `Retry-After: 1`, `response.status=BUILDING`이며 클라이언트는 재요청한다. 목록 수집 실패는 기존 `SPOTIFY_EXCEPTION` 오류 계약이다. `releaseType` 생략 시 위 Spotify 원본 페이지·전체 건수 계약을 유지한다. 빈 값·허용되지 않은 유형 또는 음수 page는 HTTP 400이다. 완전한 Redis 스냅샷은 15분, 불완전한 스냅샷은 1분 캐시한다.

### Track Import

```http
POST /api/tracks/import
```

Request:

```json
{
  "spotifyTrackId": "spotify-id"
}
```

Response:

```json
{
  "trackId": 100,
  "title": "Track",
  "artist": {
    "artistId": 10,
    "name": "Artist"
  },
  "album": {
    "albumId": 20,
    "title": "Album"
  },
  "systemTags": [
    {
      "tagId": 1,
      "name": "Ambient",
      "score": 0.91
    }
  ],
  "enrichmentStatus": "SUCCESS"
}
```

### Catalog Subject Import

통합 검색 결과에서 선택한 `subjectType`과 `spotifyId`를 그대로 전달한다.

```http
POST /api/catalog/import
```

```json
{"subjectType":"ALBUM","spotifyId":"spotify-album-id"}
```

`subjectType`은 `TRACK` 또는 `ALBUM`이다. `ARTIST` import는 지원하지 않는다.
Track은 기존 Track 선택 흐름을 재사용하고, Album은 Spotify Album 상세 metadata로
Album/Artist Catalog를 생성 또는 재사용한 뒤 ALBUM subject의 external evidence와
resolved System Tag를 계산한다. Album import는 Track을 생성하지 않는다.

응답은 기존 `ApiResult` envelope 안의 `subjectType`, `track`, `album` 필드를 가진다.
`TRACK`이면 `track`만, `ALBUM`이면 `album`만 값이 있다. Album 응답은 Catalog
Album과 `systemTags`, `previewTags`, `tagDisplayStatus`를 포함한다. 기존
`POST /api/tracks/import` 계약은 유지하되 deprecated로 표시한다. 새 클라이언트는
`POST /api/catalog/import`를 사용한다. Album의 빈 결과도 제공자별로 재사용한다. 같은 Album에 속한 Track의 import와
Album 자체의 import는 동일한 Album 수집 상태와 저장된 근거를 공유한다(ADR-036).

### Track/Album 상세 화면의 태그 분리 조회

```http
GET /api/catalog/tracks/{spotifyTrackId}/tags
GET /api/catalog/albums/{spotifyAlbumId}/tags
```

두 API는 인증 없이 Spotify ID를 path parameter로 받고 기존 `ApiResult` envelope에
`systemTags`, `previewTags`, `tagDisplayStatus`만 반환한다. Track 요청은 TRACK subject의
visible resolved System Tag를, Album 요청은 ALBUM subject의 visible resolved System Tag를
읽는다. Track의 Album 상속과 HIDDEN 제외는 기존 Resolver/조회 정책을 따른다. 확정 결과가
없을 때만 검증 전 raw preview를 최대 5개 표시하며, 둘 다 없으면 빈 배열과 `EMPTY`를
반환한다. `systemTags` item은 `tagId`, `name`, `score`, `tagType`, `origin`, `previewTags` item은 `name`,
`source`다. `tagDisplayStatus`는 `CONFIRMED | PREVIEW | EMPTY`다.

Track 상세에서는 동기 import POST와 저장된 Album 태그 GET을 독립적으로 호출할 수 있다. Album GET은 상세 메타데이터의 Spotify Album ID를 사용한다. GET 및 import 응답에서 tagType은 저장된 TagType이고 origin은 TRACK 또는 ALBUM이다. Track의 Album 상속 결과는 ALBUM으로 표시한다. 표시 가능한 Track 직접 장르가 오면 먼저 표시한 Album 참고값을 교체한다.
태그 GET은 저장된 resolved/preview 결과만 조회하며 외부 HTTP, DB write, Resolver
계산을 수행하지 않는다. import 전 해당 Catalog Track/Album이 없으면 기존
`TRACK_NOT_FOUND`/`ALBUM_NOT_FOUND` 오류를 반환한다(현재 HTTP 200,
`success=false`, `response.status=404`). Catalog 대상이 있으나 표시할 태그가 없으면
빈 목록과 `EMPTY`를 반환한다. 별도 상세 API인
`GET /api/tracks/{trackId}`와 `GET /api/catalog/albums/{spotifyAlbumId}`는 태그 계산과
Catalog 저장 없이 기존 메타데이터 계약을 유지한다.

### Track 상세

```http
GET /api/tracks/{trackId}
```

인증 없이 Spotify Track ID로 상세를 조회한다. 기존 `TrackData` 필드 `trackId`, `artistName`, `title`, `albumName`, `imageUrl`에 nullable `spotifyArtistId`, `spotifyAlbumId`를 더한다. `spotifyArtistId`는 표시하는 첫 번째 Spotify Artist의 ID이고 `spotifyAlbumId`는 표시하는 Album의 ID다. 같은 Spotify Track 단건 응답에서 읽으므로 DB SELECT나 Spotify HTTP 호출을 추가하지 않는다. 이미지가 없으면 `NO_IMAGE`다. Spotify 조회 실패는 기존 `SPOTIFY_EXCEPTION` 응답 정책을 따른다.

공개 검색어 랭킹 `GET /api/tracks/ranking`은 Redis `search_keyword:` ZSET의 점수 역순 `0..9`를 읽고 기존 `ApiResult` envelope의 `response.keywordList`에 최대 10개 문자열을 반환한다. 조회 순서와 검색 시 score 증가 정책은 유지한다.

### Board·Like·File API (제거됨)

COLLECTION-004(ADR-041)에서 아래 API를 제거했다. 대체 API는 이 절의 UserTag 컬렉션·공개 컬렉션 조회·댓글·좋아요 API다.

```text
/api/boards/**                               → POST /api/user-tags/items, GET /api/catalog/{tracks|albums}/{spotifyId}/collections[/count], GET /api/user-tags/{userTagId}
/api/board-user-tags/recent                  → 대체 없음
/api/comments/**                             → /api/user-tags/{userTagId}/comments/**, /api/user-tag-comments/{commentId}
/api/likes/**, /api/boards/{boardId}/likes   → /api/user-tags/{userTagId}/likes[/me]
/api/users/me/liked-boards                   → GET /api/users/me/liked-collections
/api/files/**                                → 대체 없음 (첨부 이미지 기능 제거, 메모는 텍스트만)
```

### UserTag 검색

```http
GET /api/user-tags/search?q={keyword}
```

- 인증 사용자의 개인 UserTag만 검색한다.
- `(현재 user_id, name)` exact match 범위에서 조회하며 다른 사용자의 UserTag ID를 반환하지 않는다.

### UserTag 컬렉션 (COLLECTION-001)

모든 API는 USER 인증 필요. 오류는 기존 `CustomException` 정책대로 HTTP 200, `success=false`, `response.exceptionCode`/`response.status`로 표현하고, 요청 validation 실패만 HTTP 400이다.

```http
POST /api/user-tags/items
```

- body: `{subjectType: TRACK|ALBUM|ARTIST, spotifyId, memo?, userTagIds?: [Long], newUserTags?: [{name, visibility?}]}`. `userTagIds`와 `newUserTags` 중 하나 이상 필수. memo 최대 500자.
- Track/Album selection(필요 시 import·enrichment)을 트랜잭션 밖에서 먼저 수행하고, 실패하면 DB 쓰기 없이 오류를 반환한다.
- ARTIST(COLLECTION-005)는 enrichment 없는 최소 import다. Catalog에 없으면 트랜잭션 밖에서 Spotify Artist를 1회 조회해 이름·이미지로 `artist`를 만들고(조회 실패는 DB 쓰기 없이 `SPOTIFY_EXCEPTION`), 있으면 재사용한다. 기존 Artist의 이미지가 비어 있으면 Spotify를 1회 조회해 비어 있을 때만 채우며, 이 조회가 실패해도 이미지 없이 저장을 계속한다. 이미지가 있는 기존 Artist는 Spotify를 호출하지 않는다. 생성 경합(`uk_artist_spotify_id`)은 canonical row 재조회로 수렴한다(ADR-009).
- `newUserTags`는 ADR-003 exact-name find-or-create. 기존 내 태그면 재사용하고 visibility를 바꾸지 않는다. 신규 기본값 PUBLIC.
- 저장 카탈로그가 없으면 만들고 있으면 재사용한다. `memo`가 null/미전달이면 기존 메모 유지, 값이 있으면 교체, 빈 문자열이면 삭제.
- 응답: `{savedCatalogId, memo, userTags: [{userTagId, name, visibility, result: CREATED|ALREADY_SAVED}]}`. 순서는 `userTagIds` 다음 `newUserTags`, 같은 태그는 한 번.
- 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403, 타인 태그), `TRACK_NOT_FOUND`/`ALBUM_NOT_FOUND`/`ARTIST_NOT_FOUND`, `SPOTIFY_EXCEPTION`, 사용자 상태 오류.

```http
GET /api/users/me/user-tags?subjectType={TRACK|ALBUM|ARTIST}&spotifyId={spotifyId}
```

- 내 태그 전체(비공개 포함)와 `itemCount`를 `user_tag_id DESC`(최근 생성 순)로 반환한다.
- `subjectType`+`spotifyId`(둘 다 선택, 함께 전달)가 오면 태그별 `saved`와 `savedCatalog{savedCatalogId, memo}`를 함께 반환한다. import하지 않으며 Catalog에 없거나 저장 전이면 `saved`는 모두 false, `savedCatalog`는 null. 대상 미전달 시 `saved`는 null.
- 하나만 전달하면 `INVALID_SAVED_CATALOG_SUBJECT`(400).
- SELECT 수는 태그·항목 수와 무관하다(대상 없음 1회, 대상 있음 최대 4회).

```http
PATCH /api/user-tags/{userTagId}
```

- body `{name?, visibility?}` 중 하나 이상. 이름은 변형하지 않는다.
- 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403), `USER_TAG_NAME_DUPLICATED`(409, 내 다른 태그와 같은 이름).

```http
PATCH /api/saved-catalogs/{savedCatalogId}
```

- body `{memo}`. null 또는 빈 문자열이면 메모 삭제. 이 카탈로그가 담긴 모든 태그에서 같은 메모가 보인다.
- 오류: `SAVED_CATALOG_NOT_FOUND`(404), `SAVED_CATALOG_ACCESS_DENIED`(403).

```http
DELETE /api/user-tags/{userTagId}/items/{savedCatalogId}
```

- 해당 태그에서만 제거한다. 마지막 태그였다면 저장 카탈로그와 메모도 삭제한다.
- 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403), `USER_TAG_ITEM_NOT_FOUND`(404).
- 태그 삭제 API는 아래 "UserTag 댓글·좋아요·삭제 (COLLECTION-003)"를 본다.

### UserTag 공개 컬렉션 조회 (COLLECTION-002)

ADR-039. 공개 조회는 PUBLIC 태그만 노출한다. 오류는 기존 `CustomException` 정책(HTTP 200, `success=false`)이고, 음수 `page`만 HTTP 400이다. 페이지는 0-based, 크기 8. 정렬은 그 태그에 저장된 시각(`user_tag_item.created_at`) desc, 동률은 `user_tag_item_id` desc.

```http
GET /api/catalog/tracks/{spotifyTrackId}/collections?page=&order-type=
GET /api/catalog/albums/{spotifyAlbumId}/collections?page=&order-type=
GET /api/catalog/artists/{spotifyArtistId}/collections?page=&order-type=   (COLLECTION-005)
```

- 인증 불필요. 이 카탈로그를 담은 PUBLIC 태그 카드 `{collections: [...], totalCount}`.
- `order-type`(COLLECTION-003): `SAVED_AT`(기본, 위 정렬) 또는 `LIKE`(`user_tag.like_count` desc, 동률은 저장 시각 desc·`user_tag_item_id` desc). 그 외 값은 HTTP 400.
- 카드: `userTagId`, `name`, `ownerNickname`(탈퇴 계정은 "탈퇴한 사용자", ADR-016), `itemCount`, `likeCount`(COLLECTION-003), `memo`(그 소유자의 이 카탈로그 메모), `savedAt`, `previewItems[0..4]{subjectType, spotifyId, title, imageUrl}`(태그의 최신 저장순).
- 카드 렌더링(클라이언트): 미리보기 4개 미만이면 빈 칸을 회색으로, 1개면 분할 없이 크게 표시한다.
- Artist 항목(COLLECTION-005): `subjectType=ARTIST`, `title`은 아티스트명, `imageUrl`은 `artist.image_url`(없으면 null). 상세 항목의 `artistNames`는 빈 배열이다.
- Catalog에 없는 카탈로그는 import하지 않고 빈 목록과 0을 준다.
- SELECT 최대 5회(카탈로그 id 1, 카드 페이지 1, count 1, 태그별 항목 수 1, 미리보기 1). 미리보기는 `ROW_NUMBER() over (partition by user_tag_id ...)` native SQL 1회.

```http
GET /api/catalog/tracks/{spotifyTrackId}/collections/count
GET /api/catalog/albums/{spotifyAlbumId}/collections/count
GET /api/catalog/artists/{spotifyArtistId}/collections/count   (COLLECTION-005)
```

- 인증 불필요. `{count}`. SELECT 2회 이하.

```http
GET /api/user-tags/{userTagId}?page=
```

- 인증 선택(토큰 없음 = 비로그인). 만료·위변조 토큰은 비로그인으로 처리되지 않고 기존 인증 필터 오류가 난다.
- `{tag: {userTagId, name, visibility, ownerNickname, itemCount, likeCount, mine}, items: [{savedCatalogId, subjectType, spotifyId, title, artistNames[], imageUrl, memo, savedAt}], totalCount}`.
- PRIVATE 태그는 소유자만 조회한다. 다른 사용자·비로그인과 없는 태그는 모두 `USER_TAG_NOT_FOUND`(404)로 존재를 숨긴다.
- 탈퇴 사용자의 PUBLIC 컬렉션은 계속 공개한다.
- SELECT 최대 6회(태그+소유자 1, 항목 페이지 1, count 1, 아티스트 타입별 1). `itemCount`와 `totalCount`는 같은 count를 쓴다.
- `likeCount`(COLLECTION-003): PRIVATE 태그는 0이다. 조회자의 좋아요 여부는 상세에 넣지 않고 `GET /api/user-tags/{userTagId}/likes/me`로 따로 조회한다.
- 같은 경로의 `PATCH`(태그 수정)·`DELETE`(태그 삭제)는 인증 쓰기로 별도 Controller에 있다.

### UserTag 댓글·좋아요·삭제 (COLLECTION-003)

ADR-040. 오류는 기존 `CustomException` 정책(HTTP 200, `success=false`)이고, validation 실패와 음수 `page`만 HTTP 400이다. 없는 태그와 PRIVATE 태그는 소유자에게도 `USER_TAG_NOT_FOUND`(404)다.

```http
GET    /api/user-tags/{userTagId}/comments?page=                         인증 선택, 최상위 20개 desc + replyCount
GET    /api/user-tags/{userTagId}/comments/{commentId}/replies?page=     인증 선택, 대댓글 5개 asc
GET    /api/user-tags/{userTagId}/comments/count                         공개
POST   /api/user-tags/{userTagId}/comments                               USER, {content, parentId?}
PATCH  /api/user-tag-comments/{commentId}                                USER·작성자, {content}
DELETE /api/user-tag-comments/{commentId}                                USER·작성자, soft delete
POST   /api/user-tags/{userTagId}/likes                                  USER, 멱등 → {liked, likeCount}
DELETE /api/user-tags/{userTagId}/likes                                  USER, 멱등 → {liked, likeCount}
GET    /api/user-tags/{userTagId}/likes/me                               USER → {liked, likeCount}
GET    /api/users/me/liked-collections?page=                             USER, 8개, 좋아요 시각 desc
DELETE /api/user-tags/{userTagId}                                        USER·소유자, 하드 삭제
```

- 댓글 응답: `{commentId, parentId, nickname, content, createdAt, updatedAt, mine}`.
- 댓글 응답 `mine`: 로그인 조회자가 그 댓글 작성자이면 true, 비로그인과 다른 사용자는 false다. 수정·삭제 버튼 표시에 쓴다.
- 댓글 수정·삭제는 태그 visibility와 무관하게 작성자에게 허용한다.
- 댓글 오류: `COMMENT_NOT_FOUND`(404, 없거나 다른 태그이거나 지운 댓글), `INVALID_COMMENT_PARENT`(400, 대댓글에 답글), `COMMENT_ACCESS_DENIED`(403, 작성자 아님).
- liked-collections 카드: `{userTagId, name, ownerNickname, itemCount, likeCount, likedAt, previewItems}`. PUBLIC 태그만 보이며, SELECT는 최대 4회다.
- 태그 삭제 오류: `USER_TAG_NOT_FOUND`(404), `USER_TAG_ACCESS_DENIED`(403). 다른 사용자가 좋아요·댓글을 단 태그도 소유자가 삭제할 수 있다.

### 사용자 프로필

```http
GET /api/users/{userKey}
```

### 알림 목록

```http
GET /api/notifications
```

Query:

```text
cursor
size
unreadOnly
```

### 알림 읽음

```http
PATCH /api/notifications/{notificationId}/read
PATCH /api/notifications/read-all
```

### System Tag 구독

선택:

```http
POST   /api/tags/{tagId}/subscriptions
DELETE /api/tags/{tagId}/subscriptions
```

---

## 22. Admin API
### +) NEW Observation 재매칭과 관련된 기능인 Alias 승인 - 어드민 기능

```text
TagAliasApproved
↓
동일 normalized_name NEW observation 조회
↓
MATCHED
↓
Assertion
↓
Resolved 재계산
```

```http
POST  /api/admin/tags
POST  /api/admin/tags/{tagId}/aliases
PATCH /api/admin/tag-aliases/{aliasId}/approve
PATCH /api/admin/tag-aliases/{aliasId}/reject
POST  /api/admin/tags/{tagId}/merge

GET   /api/admin/external-tags/unmatched
```

추후:

```text
UserTag(컬렉션) hide
User suspend
System notification
```

---

## 23. 권한

### Anonymous

미인증 요청은 Catalog 검색, Track 상세, 공개 컬렉션 목록/상세와 컬렉션 댓글 조회가 가능하다. 카탈로그 저장, 댓글·좋아요 쓰기, Tag 구독, Notification은 USER 인증이 필요하다.

### USER

ACTIVE 상태의 USER만 일반 서비스 기능을 사용할 수 있다. JWT 인증 시 DB의 현재 role/status를 확인하며 장기 cache의 status로 권한을 복원하지 않는다.

---

## 24. 외부 Provider 장애 정책

### Spotify

검색과 Track Import의 핵심 provider.

Spotify metadata를 얻지 못하면 신규 Track Import는 실패할 수 있다.

### MusicBrainz / Discogs / Last.fm

Enrichment provider.

하나가 실패해도:

```text
성공한 provider 데이터
↓
Observation
↓
Assertion
↓
Resolver
↓
Partial Result
```

을 제공한다.

### Evidence Confidence 정책 결정 시점

`confidence`의 결합 방식과 노출 기준을 구현하는 것과, 외부 Provider 응답에 최초 `confidence`를 부여하는 것은 별개의 결정이다.

구현 순서상 정책 확정 시점은 다음과 같다.

```text
Tag Core
→ max(confidence), minimum score, inheritance 계산 구조 구현
→ First Vertical Slice
   - Fake External Tag에 테스트용 고정 confidence 사용 가능
   - production Provider 정책으로 간주하지 않음
→ [Policy Gate / Human Review]
   - MusicBrainz/Discogs/Last.fm evidence별 기본 confidence 확정
   - Entity Matching confidence와 Tag Evidence confidence의 결합 여부 확정
   - Provider vote/count 반영 여부 확정
→ External Enrichment 구현 착수
```

따라서 MusicBrainz/Discogs/Last.fm HTTP Adapter와 응답 매핑을 구현하기 전에 다음 항목이 Plan 또는 필요 시 ADR로 승인되어야 한다.

- Provider별 evidence 종류와 기본 confidence
- Entity Matching 통과 기준
- Entity Matching confidence를 Tag Evidence confidence에 곱할지 여부
- 외부 vote/count/popularity 반영 여부와 정규화 방식
- 누락되거나 신뢰할 수 없는 evidence의 제외 정책

정책 확정 전에는 실제 Provider 값을 임의로 하드코딩하지 않는다. First Vertical Slice의 Fake 값은 Observation → Assertion → Resolver → Track Detail 연결을 검증하기 위한 fixture로만 사용한다.

---

## 25. Cache

MVP에서는 DB read model을 우선 사용한다.

Redis는 필수 의존성이 아니다.

추후 후보:

```text
인기 Track 상세
Resolved Tag list
인기 컬렉션 목록
```

Cache는 source of truth가 아니다.

---

## 26. 패키지 구조

```text
com.tagnote
│
├─ presentation
│  ├─ user
│  ├─ track
│  ├─ usertag
│  ├─ tag
│  ├─ like
│  └─ notification
│
├─ application
│  ├─ user
│  ├─ catalog
│  ├─ usertag
│  ├─ taxonomy
│  ├─ enrichment
│  ├─ resolution
│  ├─ like
│  └─ notification
│
├─ domain
│  ├─ user
│  ├─ catalog
│  │  ├─ artist
│  │  ├─ album
│  │  └─ track
│  ├─ usertag
│  ├─ taxonomy
│  ├─ enrichment
│  ├─ resolution
│  ├─ like
│  └─ notification
│
├─ infrastructure
│  ├─ persistence
│  ├─ external
│  │  ├─ spotify
│  │  ├─ musicbrainz
│  │  └─ discogs
│  ├─ scheduler
│  └─ cache
│
└─ shared
   ├─ config
   ├─ exception
   ├─ security
   └─ util
```

---

## 27. MVP 범위

필수:

```text
User

Artist
Album
Track

System Tag pipeline

UserTag (컬렉션)
SavedCatalog (메모)
UserTagItem

UserTag Comment / Like

기본 Notification

Spotify search
Track detail
```

선택:

```text
System Tag subscription
Notification fan-out
Redis cache
```

2차 확장:

```text
User Follow
Report / Block
Label
Review extraction
Recommendation graph
User activity feed
```

---

## 28. 핵심 데이터 관계

```text
User
  │
  ├────< SavedCatalog >──── Track 또는 Album
  │
  ├────< UserTag
  │
  ├────< UserTagLike >──── UserTag
  │
  ├────< UserTagComment >── UserTag
  │
  ├────< Notification
  │
  └────< TagSubscription >──── SystemTag


UserTag
  │
  └────< UserTagItem >──── SavedCatalog


Track / Album
  │
  └──── ExternalTagObservation
             │
             ▼
        TagAssertion
             │
             ▼
     SubjectTagResolved
             │
             ▼
          SystemTag
```

---

## 29. 핵심 설계 원칙 요약

1. Spotify는 사용자 음악 검색의 단일 진입점이다.
2. Artist / Album / Track을 별도 Catalog Entity로 관리한다.
3. MusicBrainz는 Identity / Relationship / Tag Evidence 역할을 한다.
4. Discogs는 Album Genre / Style evidence를 보강한다.
5. Last.fm은 MusicBrainz MBID에 의존하지 않고 Spotify catalog의 대표 Artist/title로 Track / Album Community Tag evidence를 보강한다. exact edition Track의 tag가 비어 있으면 approved canonical title로 1회 fallback하며, provider count를 수집 gate나 confidence에 반영하지 않고 subject별 응답 상위 5개만 수집한다.
6. 외부 raw tag는 Observation에 보존한다.
7. System Tag와 User Tag를 분리한다.
8. Assertion은 근거이고 Resolved는 사용자 노출용 read model이다.
9. SavedCatalog는 Track 또는 Album 중 정확히 하나를 참조하며, 사용자당 카탈로그 1건과 메모 1개를 가진다.
10. 카탈로그의 System Tag는 대상 Track/Album의 visible resolved tag를 통해 조회한다.
11. UserTagItem은 UserTag와 같은 소유자의 SavedCatalog의 N:M 관계이며, UserTag identity는 입력값을 보존하는 `(user_id, name)` 단위다.
12. User가 UserTag 목록 FK를 소유하지 않는다.
13. Like 관계가 source of truth이고 `user_tag.like_count`는 조회용 counter다.
14. Notification은 `target_type + target_id`로 대상의 의미를 명시한다.
15. 외부 Provider 실패는 가능한 범위에서 partial success로 처리한다.
16. DB unique / FK / index를 데이터 정합성의 최종 방어선으로 사용한다.
17. MVP에서는 읽기 쉬운 Layered Architecture를 유지하고 과도한 인프라 추상화를 피한다.

## Spotify HTTP provider (ADR-023)

Spotify 호출은 서버 Infrastructure의 `SpotifyHttpClient`가 직접 수행한다. Client Credentials 토큰은 기존 Redis 키에 만료 여유를 두고 저장한다. Track·Catalog 검색, Track/Album/Artist 상세, Artist Album 및 Album Track 목록의 공개 API 계약은 유지한다. Artist Album 목록 원본의 `album_type`과 `total_tracks`를 읽어 6곡 이하 `album`은 Track 추가 조회 없이 발매 분류한다. 401은 토큰 갱신 후 1회, 429는 제한된 재시도 후 기존 `SPOTIFY_EXCEPTION` 계약으로 실패한다.
