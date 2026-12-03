# RunQuest 배포 및 운영 매뉴얼

| 항목 | 내용 |
| --- | --- |
| 문서 버전 | 1.2 (앱 v0.6.0 기준, 2026-12-01) |
| 대상 | 사용자(설치·업데이트), 개발자·운영자(빌드·릴리스·Firebase 운영) |
| 관련 문서 | [README](../README.md) · [API 명세서](api-spec.md) · [개인정보 처리방침](../PRIVACY.md) |

## 1. 사용자 설치·업데이트
### 1.1 설치
1. 휴대폰 브라우저로 저장소의 **Releases** 페이지를 열고 최신 `RunQuest-vX.Y.Z.apk`를 받는다.
2. 받은 파일을 연다. "출처를 알 수 없는 앱" 경고가 나오면 그 브라우저(또는 파일 앱)에 설치를 허용한다.
3. 설치 후 앱을 열고 **시작 동의**(필수 3개, 신체 정보는 선택) → **Google 계정으로 시작하기** → 닉네임 설정 → 기록을 어디에 둘지 고른다 → (동의했다면) 신체 정보를 입력하고 이름·직업·외형을 골라 캐릭터를 만든다.
4. 권한: 위치(필수, "정확한 위치"), 알림(러닝 중 상태 표시), 신체 활동(걸음 수 검사, 선택).

### 1.2 업데이트
- v0.3.0부터 모든 버전이 같은 정식 키로 서명된다. **새 APK를 지우지 않고 그대로 설치**하면 기록이 유지된 채 업데이트된다.
- v0.3.x에서 v0.4.0 이상으로 올리면 처음 열 때 캐릭터 만들기 화면이 나오고, 기존 기록·경험치·골드·아이템은 그때 만드는 첫 캐릭터가 물려받는다.
- v0.4.x에서 v0.5.0 이상으로 올리면 처음 열 때 시작 동의 화면이 나온다(DB v8 자동 마이그레이션, 기록 유지). v0.6.0은 처리방침의 공개 정보(랭킹·월드보스)가 바뀌어 동의를 한 번 더 묻는다.
- v0.2.0 이하(임시 디버그 키 서명)에서 올라올 때만 한 번 지우고 설치해야 한다. 로그인해 동기화한 기록은 다시 로그인하면 복원된다.

### 1.3 처음 사용하기
| 하고 싶은 일 | 방법 |
| --- | --- |
| 달리기 | 러닝 탭 → (선택) 이번 목표 고르기 → `모험 시작` → 끝나면 `종료` |
| 화면 끄고 달리기 | 그대로 화면을 꺼도 기록된다. 상단 알림에서 일시정지·재개 |
| 기록 보기 | 기록 탭: 주간·월간 그래프, 최고 기록, 러닝 목록 → 상세(경로·1km 구간) |
| 장비 바꾸기 | 인벤토리 탭에서 아이템 선택 → 장착·잠금·강화·추가 옵션·판매. `일괄 판매`로 등급별 정리, `합성`으로 같은 등급·착용 레벨 9개를 다음 등급 1개로 |
| 일일 던전 | 그날 달린 뒤 전투 탭 `던전` → `입장하기` → `⚔️ 전투 시작` (하루 한 번, 보상: 옵션 부여석·골드·장비) |
| 월드보스 | 전투 탭 `월드보스`에서 이번 주 피해·순위 확인, 다음 주에 `보상 받기` |
| 랭킹 | 기록 탭 `랭킹`: 월간·주간·일간 거리, 전투력, 레벨 × 전체/직업, 전체/친구 |
| 다른 직업 키우기 | 캐릭터 탭 왼쪽 위 `캐릭터 (n)` → `새 캐릭터 만들기`(최대 6개), 목록에서 골라 바꾸기 |
| 외형 바꾸기 | 캐릭터 탭 `외형 바꾸기` (직업은 바꿀 수 없음) |
| 친구 추가 | 소셜 탭 → 친구 코드 입력 |
| 테마·음성·개인정보·계정 | 설정 탭 |

## 2. 개발 환경 구성
| 항목 | 내용 |
| --- | --- |
| 필수 도구 | Android Studio(최신), JDK 17, Android SDK 35 |
| 저장소 | `git clone https://github.com/JHK0826/RunQuest.git` |
| Firebase 설정(선택) | Firebase 콘솔에서 받은 `google-services.json`을 `app/`에 둔다 (커밋 금지). 없으면 로컬 전용 모드로 빌드 |
| 빌드 | `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk` |
| 테스트 | `./gradlew testDebugUnitTest` (자동 테스트 235개, 가상 테스트 32개 포함) |
| 보안 규칙 테스트 | `cd tools/rules-test && npm install && npm test` (Node.js 18+, Java 11+). Firebase 에뮬레이터에서 `firestore.rules`의 허용·거부 21가지를 확인, 로그인 불필요 |
| 화면 캡처 갱신 | `./gradlew recordRoborazziDebug` → `docs/screenshots/` |
| 보고서 다시 만들기 | `python3 docs/report/build_report.py` (python-docx, Pillow 필요), 산출물 DOCX는 `python3 docs/report/build_deliverables.py` (pandoc 추가 필요) |
| Firestore 보안 규칙 배포 | `bash tools/deploy_firebase.sh` (Node.js 18+, 프로젝트 ID 는 `app/google-services.json` 에서 읽음, `--check` 는 문법 검사만) |
| 픽셀 아트 다시 만들기 | `python3 tools/pixel_sprites.py` (Pillow 필요) → 상자·코인·아이템 아이콘·보스 6종(`tools/pixel_bosses.py`) `res/drawable-nodpi`, `docs/images/pixel_items.png`·`pixel_bosses.png`. 캐릭터·관문 아이콘은 앱 코드 `ui/art/`가 그림 |

에뮬레이터에서 러닝을 흉내 내려면 디버그 빌드를 설치하고, 에뮬레이터 확장 컨트롤 → Location → Routes에서 경로를 재생한다(릴리스 빌드는 모의 위치를 거부).

## 3. 릴리스 절차
1. `app/build.gradle.kts`의 `appVersionName`을 올린다. `versionCode`는 `MAJOR×10000 + MINOR×100 + PATCH`로 자동 계산된다.
2. `CHANGELOG.md`의 `[Unreleased]` 내용을 새 버전 절(`## [X.Y.Z] - 날짜`)로 옮긴다.
3. Pull Request를 만들고 CI(빌드·테스트)가 통과하면 `main`에 병합한다.
4. GitHub **Actions → Release APK → Run workflow**를 `main`으로 실행한다.
5. 확인: Release 페이지에 `RunQuest-vX.Y.Z.apk`(이름에 `-debug` 없음)가 붙고, 노트 끝에 서명 인증서 SHA-256이 적혔는지, 작업 기록에 `Firebase 설정 포함`이 찍혔는지 본다.

| GitHub Actions secret | 용도 |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` | 정식 서명 |
| `GOOGLE_SERVICES_JSON` | `google-services.json`의 base64 값 (계정 기능 포함 빌드) |

## 4. 서명 키 관리
- 키 생성: `bash tools/make_release_keystore.sh ~/runquest-release-key` → `runquest-release.jks`, `secrets.txt` (저장소 밖에 생성, 덮어쓰기 방지)
- 키 파일과 `secrets.txt`는 **두 곳 이상에 백업**한다(비밀번호 관리자, 암호화한 외장 저장소 등).
- **키를 잃어버리면** 같은 앱으로 업데이트할 수 없어, 모든 사용자가 앱을 지우고 다시 설치해야 한다.
- 키·비밀번호·`google-services.json`·`keystore.properties`는 절대 커밋하지 않는다(`.gitignore`에 등록됨).

## 5. Firebase 운영
| 작업 | 방법 |
| --- | --- |
| 보안 규칙 게시 | `bash tools/deploy_firebase.sh` (또는 Firestore Database → 규칙 → [`firestore.rules`](../firestore.rules) 내용 붙여 넣기 → 게시) |
| 서명 지문 등록 | 프로젝트 설정 → 내 앱(com.runquest.app) → 디지털 지문 추가 (정식 키·디버그 키의 SHA-1·SHA-256) |
| 가입자 확인 | Authentication → 사용자 |
| 사용량 확인 | Firestore Database → 사용량, 프로젝트 개요 → 사용량 및 결제 (무료 요금제 한도 확인) |
| 보안 규칙 시험 | Firestore → 규칙 → 규칙 플레이그라운드 (인증 uid를 바꿔 다른 사용자 문서 접근이 거부되는지 확인) |

![Authentication → 로그인 방법: Google 제공업체 사용 설정됨](screenshots/console/02_auth_sign_in.png)

*Authentication → 로그인 방법: Google 제공업체 사용 설정됨*

![Firestore Database → 규칙: 왼쪽은 게시 기록(별표가 지금 적용 중인 규칙), 오른쪽은 게시된 규칙(저장소의 firestore.rules)](screenshots/console/04_firestore_rules.png)

*Firestore Database → 규칙: 왼쪽은 게시 기록(별표가 지금 적용 중인 규칙), 오른쪽은 게시된 규칙(저장소의 firestore.rules)*

## 6. 관리자 작업 (Firebase 콘솔)
RunQuest에는 별도 관리자 웹이 없다. 아래 작업은 Firebase 콘솔에서 프로젝트 소유자가 직접 한다.

### 6.1 비정상 랭킹·월드보스 기록 삭제
1. Firestore Database → 데이터 → `rankings` → 보드 문서(예: `dist_W2026-49_ALL`, `power_ALL`) → `entries`, 또는 `world_boss` → 이번 주 키(예: `W2026-49`) → `entries`
2. `value`(거리 m·전투력·레벨) 또는 `damage`가 비정상적으로 큰 항목(예: 한 주 300km = 300,000 이상)을 찾는다.
3. 그 문서를 삭제한다(같은 uid의 다른 보드 항목도 확인). 같은 사용자가 반복하면 6.3으로 계정을 정지한다. 앱이 다음 동기화 때 값을 다시 올리므로, 원인이 기기 데이터면 계정 정지가 필요하다.

![Firestore Database → 데이터 → rankings: 랭킹 보드 목록(거리 일 D·주 W·월 M, 레벨, 전투력 × 전체 ALL·직업별). 보드를 고르면 오른쪽에 entries 컬렉션이 보인다](screenshots/console/03_firestore_data.png)

*Firestore Database → 데이터 → rankings: 랭킹 보드 목록(거리 일 D·주 W·월 M, 레벨, 전투력 × 전체 ALL·직업별). 보드를 고르면 오른쪽에 entries 컬렉션이 보인다*

### 6.2 부적절한 닉네임 조치
`public_profiles/{uid}`, `users/{uid}`, 지금 기간 `rankings/{board}/entries/{uid}`, 이번 주 `world_boss/{week}/entries/{uid}`의 `nickname` 필드를 적절한 값으로 고친다.

### 6.3 계정 정지
Authentication → 사용자 → 해당 계정 메뉴 → **계정 사용 중지**. 정지된 계정은 다시 로그인할 수 없다.

![Authentication → 사용자: 가입자 목록과 계정 메뉴(비밀번호 재설정·계정 사용 중지·계정 삭제). 이메일·사용자 UID는 가렸다](screenshots/console/01_auth_users.png)

*Authentication → 사용자: 가입자 목록과 계정 메뉴(비밀번호 재설정·계정 사용 중지·계정 삭제). 이메일·사용자 UID는 가렸다*

### 6.4 데이터 삭제 요청 처리
- 사용자는 앱의 계정 화면 → **계정 삭제**로 직접 지울 수 있다.
- 직접 처리할 때: `users/{uid}`와 하위 컬렉션(heroes·runs·items·quests·achievements·friends), `public_profiles/{uid}`, `friend_codes`의 해당 코드, `rankings`·`world_boss`·`leaderboards`의 해당 uid 항목(지난 기간 포함)을 지우고, Authentication에서 사용자를 삭제한다.

## 7. 장애 대응 · 자주 묻는 질문
| 증상 | 원인과 조치 |
| --- | --- |
| Google 로그인 실패·"로그인이 취소되었습니다" | 정식 키 SHA-1·SHA-256이 Firebase에 없음 → 5장 지문 등록 후 `google-services.json`을 다시 받아 `GOOGLE_SERVICES_JSON` secret 갱신 |
| 랭킹이 비어 있음·권한 오류 | v0.6.0 보안 규칙(`rankings`)이 배포되지 않음 → `bash tools/deploy_firebase.sh` |
| 던전에 다시 들어가고 싶음 | 하루 한 번만 입장할 수 있다(계정 공통, 0시에 다시 열림). 그날 더 달릴 계획이면 달린 뒤 입장하도록 안내 |
| 로그인 화면이 안 나옴 | `GOOGLE_SERVICES_JSON` 없이 빌드됨 → secret 등록 후 새 버전 릴리스 |
| 동기화가 안 됨 | 네트워크 확인 후 계정 화면 `지금 동기화`. 콘솔 규칙이 게시되었는지 확인 |
| 거리가 이상하게 짧음 | 정확도 25m 초과·시속 23km 초과 구간·걸음 없는 이동은 제외됨. 기록 상세의 필터 결과 확인. 좌표는 칼만 필터로 다듬고 5m 이상 움직여야 더하므로, 마지막 5m 미만 이동은 거리에 들어가지 않음 |
| 화면을 끄면 기록이 멈춤 | 일부 제조사의 배터리 최적화 → 설정 → 앱 → RunQuest → 배터리 → 제한 없음 |
| 업데이트 설치 실패 | 서명이 다른 APK(v0.2.0 이하) 위에 설치 → 한 번 지우고 설치 |
| CI 실패 | Actions 로그 확인. 테스트 실패면 원인 수정, 네트워크 오류면 한 번 다시 실행 |

## 8. 보안·개인정보 운영 원칙
- 개인정보 처리방침은 `PRIVACY.md`와 앱 안 문서(`app/src/main/res/raw/privacy_policy.md`)를 항상 같게 고친다(자동 테스트가 일치 여부 확인).
- 공개되는 정보는 닉네임·지금 캐릭터의 레벨·칭호·직업·친구 코드와, 랭킹 참여 시 랭킹 값(일간·주간·월간 거리, 전투력, 레벨)과 월드보스 피해·러닝 횟수뿐이며, 경로·신체 정보는 다른 사용자에게 보이지 않는다.
- 처리방침이나 동의 내용을 바꾸면 `domain/Consent.kt`의 `ConsentPolicy.VERSION`을 올려 다음 실행 때 다시 동의를 받는다.
- 기기 백업에는 기록 DB와 설정만 포함하고 로그인 정보는 제외한다.
