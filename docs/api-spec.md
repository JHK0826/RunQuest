# RunQuest API 명세서

| 항목 | 내용 |
| --- | --- |
| 문서 버전 | 1.1 (앱 v0.4.0 기준, 2026-11-30) |
| 서버 구성 | 자체 서버 없음 — Firebase(BaaS): Authentication + Cloud Firestore |
| 관련 파일 | [`firestore.rules`](../firestore.rules), `app/src/main/java/com/runquest/app/data/{account,sync,social}/` |
| 관련 문서 | [DB 설계서](database-design.md) · [배포 및 운영 매뉴얼](operations-manual.md) |

## 1. 개요
RunQuest는 직접 운영하는 REST 서버가 없다. 앱이 **Firebase Android SDK로 Cloud Firestore 문서를 직접 읽고 쓰며**,
서버 쪽 권한 검사는 **Firestore 보안 규칙**이 맡는다. 따라서 이 문서의 "API"는 다음 세 가지다.

1. 인증 흐름 (Google 로그인 → Firebase Authentication)
2. Firestore 데이터 명세(문서 경로·필드)와 앱 동작별 읽기·쓰기 작업
3. 보안 규칙과 외부·기기 API

![시스템 구성](images/architecture.png)

## 2. 인증
| 단계 | 처리 | 구현 |
| --- | --- | --- |
| 1 | Credential Manager로 Google 계정 선택 창을 띄운다 (`GetGoogleIdOption`, 서버 클라이언트 ID = `google-services.json`의 웹 클라이언트 ID) | `AuthRepository` |
| 2 | 받은 Google ID 토큰으로 `GoogleAuthProvider.getCredential(token)` 생성 | `AuthRepository` |
| 3 | `FirebaseAuth.signInWithCredential()` → Firebase 사용자 `uid` 발급 | `AuthRepository` |
| 4 | 첫 로그인이면 첫 설정(닉네임·데이터 선택·개인정보) 후 동기화, 이후 모든 요청은 Firebase SDK가 ID 토큰을 붙여 보낸다 | `SessionViewModel` |
| 로그아웃 | 미전송 기록을 먼저 보낸 뒤(최대 8초 대기) `signOut()`, 기기 데이터 삭제 | `AccountViewModel` |
| 계정 삭제 | Firestore 개인·공개 데이터 삭제 → `FirebaseUser.delete()` | `CloudSyncRepository`, `SocialRepository` |

- 정식 서명 APK의 SHA-1·SHA-256을 Firebase 프로젝트에 등록해야 Google 로그인이 된다.
- `google-services.json`이 없는 빌드는 로그인 없이 기기 DB만 쓰는 로컬 전용 모드로 동작한다.

## 3. Firestore 데이터 명세
![Firestore 구조](images/firestore.png)

### 3.1 개인 데이터 (본인만 읽기·쓰기)
**`users/{uid}`** — 사용자 문서

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| nickname | string | 닉네임 (1~12자) |
| friendCode | string | 내 친구 코드 (6자리) |
| character | map | `activeHeroUuid`(지금 캐릭터), 신체 정보 `heightCm`·`weightKg`·`birthYear`·`sex`(업로드 선택), v0.3 이하 호환용 `name`·`totalXp`·`gold`·`createdAt` |
| privacy | map | `uploadRoutes`, `uploadBodyInfo`, `joinLeaderboard` (기기 간 개인정보 설정 공유) |
| updatedAt | number | 마지막 갱신 시각 (epoch ms) |

**`users/{uid}/heroes/{heroUuid}`** — 캐릭터 (v0.4.0, 최대 6개)

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| uuid | string | 캐릭터 uuid (문서 ID와 같음) |
| name | string | 캐릭터 이름 (최대 12자) |
| characterClass | string | `KNIGHT` `WARRIOR` `ARCHER` `MAGE` `ROGUE` `PRIEST` |
| skin, face, hairStyle, hairColor, outfit | number | 외형 선택 번호 |
| totalXp, gold | number | 누적 경험치, 보유 골드 |
| createdAt, lastPlayedAt | number | 만든 시각, 마지막 사용 시각 |

**`users/{uid}/runs/{runUuid}`** — 러닝 기록

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| uuid | string | 러닝 uuid (문서 ID와 같음) |
| startedAt, endedAt | number | 시작·종료 시각 |
| distanceMeters | number | 유효 거리 |
| activeMillis | number | 운동 시간 |
| xpEarned, paceMultiplier | number | 경험치, 페이스 배율 |
| rejectedPoints, flaggedDistanceMeters | number | 필터 결과 |
| caloriesKcal | number \| null | 소모 칼로리 |
| goldEarned, itemsFound | number | 전리품 |
| route | array\<string\> | 경로 구간별 Google Encoded Polyline (경로 업로드를 끄면 없음) |
| splits | array\<map\> | 1km 구간 `{distanceMeters, durationMillis}` |
| steps | number \| null | 걸음 수 |
| heroUuid | string \| null | 달린 캐릭터 (v0.4.0) |

**`users/{uid}/items/{itemUuid}`** — `uuid`, `templateId`, `rarity`, `level`, `strength`, `endurance`, `agility`, `willpower`, `intelligence`, `heroUuid`, `enhanceLevel`, `equipped`, `acquiredAt`, `sourceRunUuid`

**`users/{uid}/quests/{questId_periodKey}`** — `questId`, `periodKey`, `completedAt`, `rewardXp`

**`users/{uid}/achievements/{id}`** — `id`, `unlockedAt`

**`users/{uid}/friends/{friendUid}`** — `addedAt`

### 3.2 공유 데이터 (로그인한 사용자 누구나 읽기, 본인 문서만 쓰기)
| 경로 | 필드 | 설명 |
| --- | --- | --- |
| `public_profiles/{uid}` | nickname, level, title, characterClass, friendCode | 친구 목록·랭킹에 보이는 공개 프로필 (지금 캐릭터 기준) |
| `friend_codes/{code}` | uid | 친구 코드 → 사용자. 처음 만들 때만 쓸 수 있고 수정 불가 |
| `leaderboards/{weekKey}_{CLASS}/entries/{uid}` | nickname, level, distanceMeters, runCount, updatedAt | 직업별 주간 랭킹 항목 (weekKey = 그 주 월요일 기준 키, CLASS = 직업, 예: `W2026-49_ARCHER`). 같은 직업 캐릭터가 여럿이면 거리를 합쳐 한 줄. v0.3 이하가 쓰던 `leaderboards/{weekKey}`는 더 쓰지 않음 |

## 4. 앱 동작별 작업
| 동작 | 읽기·쓰기 | 방식 |
| --- | --- | --- |
| 러닝 저장 | `runs/{uuid}`, 그 러닝의 `items`, 이번에 받은 `quests`·`achievements`, 지금 캐릭터 `heroes/{uuid}`(XP·골드) 쓰기 → 직업별 주간 랭킹·공개 프로필 갱신 | WriteBatch (오프라인이면 기기에 쌓았다가 전송) |
| 러닝 삭제 | `runs/{uuid}` 삭제 | delete |
| 아이템 장착·강화·판매 | `items/{uuid}` 쓰기·삭제 + `heroes/{uuid}`(골드) 갱신 | WriteBatch |
| 캐릭터 만들기·바꾸기·외형·이름 변경 | `heroes/{uuid}` 전체, `users/{uid}.character.activeHeroUuid` → 공개 프로필 갱신 | set(merge) |
| 신체 정보 변경 | `users/{uid}.character` | set(merge) |
| 주간 랭킹 갱신 | 캐릭터가 있는 직업마다 `leaderboards/{week}_{CLASS}/entries/{uid}` set, 랭킹 참여를 끄거나 이번 주 기록이 없으면 delete | set / delete |
| 전체 랭킹 조회 | 고른 직업의 `leaderboards/{week}_{CLASS}/entries` orderBy(distanceMeters, desc) limit 50 | query |
| 친구 랭킹 조회 | 친구 uid 목록으로 `entries` whereIn(documentId) (30개씩 나눠 조회) | query |
| 친구 코드 만들기 | 무작위 6자리 코드로 `friend_codes/{code}` 트랜잭션 생성(이미 있으면 다시 뽑음) | transaction |
| 친구 추가·삭제 | `friend_codes/{code}` 읽기 → `users/{uid}/friends/{friendUid}` set / delete | get, set, delete |
| 닉네임 변경 | `users/{uid}`, `public_profiles/{uid}`, 이번 주 랭킹 항목(직업별 전부) 갱신 | set(merge), update |
| 첫 로그인·지금 동기화 | 기기 전체 업로드(400건씩 나눈 WriteBatch) 후 클라우드 전체 내려받기 | batch, get |
| 이미 올린 경로 삭제 | 모든 `runs` 문서의 `route` 필드 삭제 | update(FieldValue.delete) |
| 계정 삭제 | 개인 컬렉션 6개(heroes·runs·items·quests·achievements·friends)·사용자 문서·공개 프로필·친구 코드·이번 주 랭킹 항목(직업별 전부) 삭제 | batch delete |

- 네트워크 작업은 30초 제한을 두고, 넘기면 "서버에 연결하지 못했습니다…" 메시지(`SyncException`)로 다시 시도하게 한다.
- 러닝 저장 같은 일상 쓰기는 Firestore 오프라인 캐시에 먼저 기록되어, 연결되면 자동 전송된다.

## 5. 보안 규칙
전체 내용: [`firestore.rules`](../firestore.rules)

| 경로 | 읽기 | 쓰기 | 검사 |
| --- | --- | --- | --- |
| `users/{uid}` 와 하위 전체 | 본인 | 본인 | `request.auth.uid == uid` |
| `public_profiles/{uid}` | 로그인 사용자 | 본인 (생성·수정·삭제) | nickname 문자열 1~12자 |
| `friend_codes/{code}` | 로그인 사용자 | 생성: 본인 uid로만 / 삭제: 코드 주인 | 코드 6자리, 수정 불가 |
| `leaderboards/{week}/entries/{uid}` (`{week}` 자리에 `W2026-49_ARCHER` 같은 직업별 키도 들어감) | 로그인 사용자 | 본인 (생성·수정·삭제) | nickname ≤ 12자, 0 ≤ distanceMeters < 1,000,000, runCount ≥ 0 정수 |

> 한계: 랭킹 값은 앱이 직접 쓰므로 규칙은 범위만 검사한다. 서버 검증(Cloud Functions)은 향후 과제다.

## 6. 외부·기기 API
| API | 용도 | 설정 |
| --- | --- | --- |
| Fused Location Provider (Play services location 21.3.0) | 러닝 중 위치 | `PRIORITY_HIGH_ACCURACY`, 1초 간격(최소 0.5초), 대기 화면은 3초 |
| 걸음 센서 (`TYPE_STEP_COUNTER`) | 걸음 수·케이던스, 걸음 없는 이동 검사 | 신체 활동 권한, 없으면 검사 생략 |
| Android TextToSpeech | 한국어 음성 안내 | 말하는 동안 오디오 포커스(다른 소리 잠깐 줄임) |
| Foreground Service (`location` 유형) | 화면이 꺼져도 위치 수집, 상태 알림 | Android 14+ `FOREGROUND_SERVICE_LOCATION` |
| OpenStreetMap 타일 (osmdroid 6.1.20) | 지도 | HTTPS, User-Agent에 앱 ID, 저작권 표시, 캐시 최대 100MB |
| Credential Manager 1.3.0 + Google ID | Google 계정 선택 | 2장 인증 참고 |

## 7. 사용 권한
| 권한 | 용도 | 필수 |
| --- | --- | --- |
| ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION | GPS 거리 측정 | 필수 |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_LOCATION | 화면 꺼짐 상태 기록 | 필수 |
| POST_NOTIFICATIONS (Android 13+) | 러닝 상태 알림 | 권장 |
| ACTIVITY_RECOGNITION (Android 10+) | 걸음 수 검사·케이던스 | 선택 |
| INTERNET, ACCESS_NETWORK_STATE | 지도 타일, 로그인·동기화 | 필수 |
