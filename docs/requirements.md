# RunQuest 요구사항 정의서

| 항목 | 내용 |
| --- | --- |
| 과제명 | GPS 기반 RPG형 게이미피케이션 러닝 어플리케이션 개발 |
| 문서 버전 | 1.2 (앱 v0.6.0 기준, 2026-12-01) |
| 근거 문서 | 프로젝트 수행 계획서(2026년 10월 21일 제출), [README](../README.md), [CHANGELOG](../CHANGELOG.md) |
| 관련 문서 | [UI/UX 설계서](ui-ux-design.md) · [DB 설계서](database-design.md) · [API 명세서](api-spec.md) · [테스트 케이스](test-plan.md) |

## 1. 목적과 범위
GPS로 측정한 러닝 거리·속도를 경험치로 바꿔 가상 캐릭터를 성장시키는 Android 앱의 요구사항을 정의한다.
수행계획서의 6단계 계획에서 나온 요구사항(**계획**)과, 개발 중 추가한 요구사항(**추가**)을 구분해 적고,
각 요구사항이 어디에 구현되었고 어떤 테스트로 확인하는지 연결한다.

- 대상 플랫폼: Android 8.0(API 26) 이상, 대상 버전 Android 15(API 35)
- 사용자: 혼자 러닝을 하는 일반 사용자 / 운영자: 개발자(Firebase 콘솔로 운영)
- 범위 밖: iOS 앱, 관리자 웹, 서버 푸시 알림, 플레이스토어 정식 출시 (7장 향후 과제)

## 2. 기능 요구사항
우선순위: **필수**(수행계획서 핵심 기능) / **권장**(추가 기능).
검증 열의 `F-`·`I-`·`U-`·`C-`·`P-`·`S-`·`R-`는 [실기기 테스트 케이스](test-plan.md) ID이고, `…Test`는 자동 테스트 클래스다.

### 2.1 계획 요구사항 (수행계획서 1~5단계)
| ID | 요구사항 | 상세 내용 | 단계 | 우선순위 | 구현 위치 | 검증 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| FR-01 | 위치 권한 처리 | 정확한 위치 권한을 요청하고, 거부 시 필요한 이유와 설정 방법을 안내한다. | 1 | 필수 | `ui/run/RunScreen` | F-04 | 완료 |
| FR-02 | 현재 좌표 표시 | 대기 화면에서 현재 위도·경도·정확도와 GPS 신호 상태(좋음·보통·약함)를 보여 준다. | 1 | 필수 | `RunScreen`, `data/location/LocationClient` | F-05, TrackingSessionTest | 완료 |
| FR-03 | 러닝 제어 | 러닝을 시작·일시정지·재개·종료하고, 종료 전에 확인 창을 띄운다. 10m 미만은 저장하지 않는다. | 2 | 필수 | `domain/TrackingSession`, `service/TrackingController` | F-07, F-14, TrackingSessionTest | 완료 |
| FR-04 | 거리·시간·페이스 측정 | 좌표 간 하버사인 거리를 누적하고, 일시정지를 뺀 운동 시간과 평균 페이스를 실시간 표시한다. | 2 | 필수 | `TrackingSession`, `domain/GeoUtils` | F-08, P-01, TrackingSessionTest, ExperienceTest | 완료 |
| FR-05 | 백그라운드 추적 | 화면이 꺼지거나 다른 앱을 써도 Foreground Service로 위치를 계속 수집하고, 알림에 거리·시간·페이스를 표시하며 알림에서 일시정지·재개한다. | 3 | 필수 | `service/RunTrackingService` | R-01, U-05 | 완료 |
| FR-06 | 기록 저장 | 종료한 러닝(경로·거리·시간·보상)을 기기 DB에 한 트랜잭션으로 저장한다. | 3 | 필수 | `data/repository/RunRepository`, Room | F-13, RunRepositoryTest | 완료 |
| FR-07 | 기록 목록·상세 | 러닝 목록과 상세(경로 지도, 기록, 보상, 필터 결과)를 보여 주고 삭제할 수 있다. | 3 | 필수 | `ui/history` | F-15, ScreenshotTest | 완료 |
| FR-08 | 경험치 산정 | 경험치 = 거리(km) × 100 × 페이스 배율(×0.5~×2.0, 페이스 구간별). | 4 | 필수 | `domain/Experience` | F-13, ExperienceTest | 완료 |
| FR-09 | 레벨·칭호·능력치 | 누적 경험치로 레벨(최대 99)·칭호(6단계 + 직업)를 정하고, 직업·레벨로 능력치 5종(힘·민첩·지력·의지·지구력)을, 장비를 더해 세부 스테이터스와 전투력을 계산한다. | 4 | 필수 | `domain/Experience`, `domain/Classes`, `domain/Rewards` | F-17, ExperienceTest, QuestAndRewardTest | 완료 |
| FR-10 | 부정 사용 방지 필터 | 정확도 25m 초과 좌표, 시간 역행, 모의 위치(릴리스)를 버리고, 시속 약 23km(6.5m/s) 초과 구간은 차량·자전거로 보고 거리에서 뺀다. 통과한 좌표는 칼만 필터로 흔들림을 다듬어 경로·거리에 쓰고, 다듬은 좌표 기준 5m 미만 이동은 더하지 않는다. | 4 | 필수 | `domain/LocationFilter`, `domain/GpsSmoother` | S-01, S-02, LocationFilterTest | 완료 |
| FR-11 | 캐릭터 화면 | 직업·칭호 단계·외형별 캐릭터 그림(픽셀 아트), 레벨·칭호·경험치 바, 스테이터스·세부 스테이터스·패시브·전투력, 장착 장비, 개인 기록을 보여 준다. | 5 | 필수 | `ui/character` | F-17, ScreenshotTest | 완료 |
| FR-12 | 퀘스트 | 일일 4개·주간 4개 퀘스트의 진행도를 보여 주고, 완료 시 보상 경험치를 기간당 한 번만 준다. 일일 던전·월드보스 보상도 같은 방식(퀘스트 완료 기록)으로 한 번만 준다. | 5 | 필수 | `domain/Quests`, `ui/quest` | F-18, QuestAndRewardTest, RunRepositoryTest | 완료 |
| FR-13 | 업적 | 업적 18개를 조건 달성 시 해금하고 날짜를 기록한다. | 5 | 필수 | `domain/Achievements` | F-18, QuestAndRewardTest | 완료 |
| FR-14 | 지도 경로 표시 | OpenStreetMap 지도에 현재 위치를 따라가며 경로를 그리고, 기록 상세에서 전체 경로를 보여 준다. 지도를 끌면 따라가기를 멈춘다. | 5 | 필수 | `ui/components/RouteMap` | F-05, F-15, U-03, RouteDiffTest | 완료 |

### 2.2 추가 요구사항
| ID | 요구사항 | 상세 내용 | 우선순위 | 구현 위치 | 검증 | 상태 |
| --- | --- | --- | --- | --- | --- | --- |
| FR-15 | 신체 정보·칼로리 | 첫 러닝 전에 키·몸무게·출생 연도·성별을 입력받아 소모 칼로리(MET×몸무게×시간), BMI(대한비만학회 기준), 기초대사량(Mifflin-St Jeor)을 계산한다. | 권장 | `domain/Body`, `ui/components/ProfileDialog` | F-06, F-17, CaloriesTest | 완료 |
| FR-16 | 골드·아이템 | 유효 거리 500m마다 골드·아이템을 추첨하고(골드 55%·아이템 30%·꽝 15%), 장비 6부위·22종·5등급 아이템(착용 레벨 구간마다 재질이 바뀜)을 장착·강화(+10)·판매한다. 방어구·장신구에는 `힘과 지력의` 같은 수식어(15종)가 붙어 추가 능력치를 준다. | 권장 | `domain/Loot`, `domain/Items`, `ui/inventory` | F-12, F-19, LootAndItemTest, ItemRepositoryTest | 완료 |
| FR-17 | 로그인·계정 관리 | Google 계정으로 로그인(Firebase Authentication)하고, 닉네임 설정·변경, 로그아웃, 계정 삭제를 지원한다. 설정 파일이 없으면 로그인 없이 쓰는 로컬 전용 모드로 동작한다. | 권장 | `data/account`, `ui/account` | F-02, F-03, F-22, AccountDomainTest | 완료 |
| FR-18 | 클라우드 동기화 | 러닝·아이템·캐릭터·퀘스트·업적을 Cloud Firestore에 저장하고, 오프라인 중 저장분은 연결 후 올린다. 다른 기기에서 로그인하면 복원한다. | 권장 | `data/sync` | I-01~I-05, FirestoreMappersTest, LocalDataStoreTest | 완료 |
| FR-19 | 친구 | 소셜 탭에서 6자리 친구 코드로 친구를 추가·삭제하고, 친구 목록(레벨·칭호·직업)을 보여 준다. 랭킹은 FR-37. | 권장 | `data/social`, `ui/social` | F-21, AccountDomainTest | 완료 |
| FR-20 | 강제 종료 복구 | 러닝 중 상태를 계속 저장하고, 앱이 종료된 뒤 다시 열면 일시정지 상태로 복원한다. 기록 저장에 실패해도 러닝을 되돌려 다시 저장할 수 있다. | 권장 | `service/TrackingManager`, `data/tracking/ActiveRunStore` | R-02, RecoveryTest | 완료 |
| FR-21 | 1km 구간 기록 | 1km 경계를 지난 시각을 보간해 구간 시간을 기록하고, 상세 화면에 구간 표·속도 막대(최고 구간 강조)를 보여 준다. | 권장 | `TrackingSession`, `ui/history/SplitsCard` | F-10, TrackingFeaturesTest | 완료 |
| FR-22 | 자동 일시정지 | 10초 동안 움직임이 없으면 자동 일시정지하고 다시 움직이면 재개한다. 기다린 시간은 운동 시간에서 뺀다. GPS 신호가 약한 동안은 멈췄는지 알 수 없으므로 시간을 계속 세고, 신호가 돌아오면 그사이 멈춰 있던 시간을 뺀다. | 권장 | `TrackingSession` | F-11, TrackingFeaturesTest | 완료 |
| FR-23 | 음성 안내 | 1km 구간, 목표 절반·달성, 자동 일시정지·재개, 희귀 이상 아이템 획득을 한국어 음성으로 알린다. | 권장 | `service/VoiceCoach`, `domain/VoiceScript` | F-09, F-10, TrackingFeaturesTest, GoalsTest | 완료 |
| FR-24 | 걸음 수 검사 | 걸음 센서로 케이던스를 기록하고, 걸음 없이 빠르게 이동한 구간(자전거 등)을 거리에서 뺀다. | 권장 | `domain/CadenceGuard`, `data/sensor` | S-03, TrackingFeaturesTest | 완료 |
| FR-25 | 러닝 목표 | 거리(3·5·10km·하프)·시간(20~60분) 목표를 고르고, 진행률·남은 양을 표시하며 달성 여부를 보상 창에 보여 준다. | 권장 | `domain/Goals`, `RunScreen` | F-09, GoalsTest | 완료 |
| FR-26 | 통계·최고 기록 | 최근 8주/6개월 거리 그래프와 최고 기록(최장 거리, 연속 1km·5km·10km 최고 시간)을 보여 주고, 기록 갱신 시 알린다. | 권장 | `domain/Stats`, `ui/history/StatsCards` | F-16, StatsTest, RunRepositoryTest | 완료 |
| FR-27 | 개인정보 설정 | 경로·신체 정보 클라우드 저장, 랭킹 참여를 사용자가 선택하고, 이미 올린 경로를 지울 수 있다. 처리방침을 앱 안에서 보여 준다. | 권장 | `data/settings`, `ui/settings` | I-06, PrivacyTest | 완료 |
| FR-28 | 화면 테마 | 시스템 설정·라이트·다크 테마를 고르고, 다크 모드에서는 지도도 어둡게 그린다. | 권장 | `ui/theme/Theme` | F-20, U-02, ThemeContrastTest, AppSettingsTest | 완료 |
| FR-29 | 캐릭터 만들기·직업 | 처음 시작할 때 신체 정보(성별·키·몸무게)와 이름을 입력하고, 직업 6종(기사·전사·궁수·마법사·도적·사제)과 외형(피부·얼굴·머리 모양·머리 색·복장 색)을 고른다. 직업마다 주/부 능력치와 패시브 스킬이 다르고, 직업은 바꿀 수 없으며 외형은 바꿀 수 있다. | 권장 | `domain/Classes`, `domain/Hero`, `ui/character/HeroScreens`, `ui/art/CharacterArt` | F-06, F-23, F-25, CharacterArtTest, QuestAndRewardTest, ScreenshotTest | 완료 |
| FR-30 | 캐릭터 여러 개 | 캐릭터를 최대 6개 만들어 바꿔 가며 키운다. 레벨·골드·아이템·러닝 기록은 캐릭터별, 퀘스트·업적·친구는 계정 공통이며 클라우드에 함께 동기화한다. | 권장 | `data/repository/CharacterRepository`, `data/sync`, Room v7 | F-24, I-08, RunRepositoryTest, LocalDataStoreTest, FirestoreMappersTest | 완료 |
| FR-31 | 시작 동의 | 처음 실행할 때(로그인보다 먼저) `[필수] 개인정보 처리방침`·`[필수] 위치정보 수집·이용`·`[필수] 만 14세 이상`, `[선택] 신체 정보 수집·이용` 동의를 받고, 동의 날짜·버전을 기기와 계정 설정에 저장한다. 동의 내용 버전이 오르면 다시 묻고, 신체 정보 동의는 설정에서 철회(기기·클라우드 삭제)할 수 있다. | 권장 | `domain/Consent`, `ui/account/ConsentScreen` | F-26, ConsentTest, PrivacyTest, AppSettingsTest | 완료 |
| FR-32 | 인벤토리 관리 | 아이템 잠금(판매 불가), 등급을 골라 일괄 판매(장착·잠금 제외, 개수·골드 미리 보기), 정렬(등급순·전투력 상승순·최신순)과 전투력 표시를 제공한다. | 권장 | `domain/Inventory`, `ui/inventory` | F-27, AffixAndInventoryTest, ItemRepositoryTest | 완료 |
| FR-33 | 장비 합성 | 같은 등급·같은 착용 레벨 장비 9개로 다음 등급 장비 1개를 만든다(전설 제외). 재료를 직접 넣거나 `자동 넣기`하고, 만들 장비의 부위·종류를 고른다. 장착·잠금 장비는 재료에서 뺀다. | 권장 | `domain/Inventory`(Synthesis), `ui/inventory/SynthesisScreen` | F-28, AffixAndInventoryTest, ItemRepositoryTest | 완료 |
| FR-34 | 추가 옵션 | 옵션 부여석 1개 + 골드로 능력치 5종 중 하나를 무작위로 붙이고(수치 = [1~4] × 등급 배율 × 레벨 보정), 붙은 옵션은 `옵션 변경`(능력치만)·`수치 변경`(수치만)으로 다시 뽑는다. | 권장 | `domain/ItemOptions`, `ui/inventory` | F-29, DungeonAndOptionTest, ItemRepositoryTest | 완료 |
| FR-35 | 일일 던전 | 하루 한 번 던전에 입장해 `전투 시작`을 누르면 오늘 달린 거리(모든 캐릭터) × 지금 전투력으로 1~6관문을 순서대로 돌파하는 연출을 보여 주고, 결과(`o-o-o-x-x-x`)와 돌파한 관문의 보상(옵션 부여석·골드·6관문 장비)을 준다. 보상은 전투 시작 순간 저장한다. | 권장 | `domain/Dungeon`, `data/repository/DungeonRepository`, `ui/quest/DungeonScreen` | F-30, I-10, DungeonAndOptionTest, DungeonRepositoryTest, ScreenshotTest | 완료 |
| FR-36 | 주간 월드보스 | 모든 사용자가 함께 때리는 체력 무한대 보스(매주 6종 순환). 이번 주 피해 = 이번 주 총 거리 × 지금 전투력으로 순위를 매기고, 이번 주 총 피해·참여 인원·피해 순위 Top 10·내 순위를 보여 주며, 다음 주에 순위 보상을 한 번 받는다. | 권장 | `domain/Raid`, `data/repository/RaidRewardRepository`, `ui/quest/RaidScreen` | F-31, I-09, RaidTest, RaidRewardRepositoryTest, RunRepositoryTest | 완료 |
| FR-37 | 랭킹 5종 × 직업별 | 기록 탭에서 월간·주간·일간 거리, 전투력, 레벨 랭킹을 전체 또는 직업별로, 전체(상위 50)·친구로 보고 내 순위를 보여 준다. 랭킹 참여를 끄면 내 항목을 지운다. | 권장 | `domain/social/Rankings`, `ui/social/LeaderboardScreen` | F-32, I-03, RankingsTest | 완료 |
| FR-38 | 화면 구성·보스 그림 | 하단 탭 두 줄 8칸(러닝·캐릭터·인벤토리·전투 / 퀘스트·기록·소셜·설정)과 탭 안의 위쪽 탭(전투: 던전·월드보스, 기록: 내 기록·랭킹)으로 화면을 나누고, 던전·월드보스 보스 6종을 캐릭터와 같은 그림체의 픽셀 아트로 보여 준다. | 권장 | `ui/navigation`, `tools/pixel_bosses.py` | U-01, ScreenshotTest | 완료 |

## 3. 비기능 요구사항
| ID | 구분 | 요구사항 | 기준 | 검증 | 상태 |
| --- | --- | --- | --- | --- | --- |
| NFR-01 | 정확성 | GPS 거리 측정 오차가 작아야 한다. | 거리를 아는 코스에서 오차율 5% 이내 | P-01 | 실기기 확인 |
| NFR-02 | 연속성 | 화면이 꺼져도 기록이 끊기지 않아야 한다. | 30분 이상 화면 꺼짐 상태에서 경로·거리 연속 | R-01 | 실기기 확인 |
| NFR-03 | 성능 | 앱이 빠르게 실행되고 장시간 러닝에도 버벅이지 않아야 한다. | 실행 2초 이내, 1시간 러닝 중 조작 지연 없음 | P-02, P-04 | 실기기 확인 |
| NFR-04 | 배터리 | 러닝 중 배터리 소모가 과하지 않아야 한다. | 1시간 러닝에 15% 이하 | P-03 | 실기기 확인 |
| NFR-05 | 호환성 | 다양한 Android 버전에서 동작해야 한다. | Android 8.0~15, Android 13+ 알림 권한, 14+ 위치 서비스 유형 | C-01~C-05 | 실기기 확인 |
| NFR-06 | 보안 | 본인 데이터만 읽고 쓸 수 있어야 하고, 부정 기록을 막아야 한다. | Firestore 보안 규칙, 모의 위치 차단, 정식 서명 APK | S-01~S-07 | 구현 완료 |
| NFR-07 | 개인정보 | 위치·신체 정보의 수집 목적과 범위를 알리고 사용자가 선택할 수 있어야 한다. | 처리방침(PRIVACY.md·앱 안), 시작 동의(필수·선택), 선택 업로드, 백업 범위 제한 | F-26, I-06, PrivacyTest, ConsentTest | 구현 완료 |
| NFR-08 | 안정성 | 비정상 종료·저장 실패에도 기록이 사라지지 않아야 한다. | 강제 종료 후 복원, 저장 실패 시 재시도 | R-02, RecoveryTest | 구현 완료 |
| NFR-09 | 유지보수성 | 구조가 명확하고 변경을 자동으로 검증해야 한다. | MVVM, 순수 Kotlin 도메인, 자동 테스트 235개, CI | CI 전 커밋 통과 | 구현 완료 |
| NFR-10 | 접근성 | 누구나 읽기 쉬운 화면이어야 한다. | 글자 대비 4.5:1·그래픽 3:1(WCAG), 색만으로 구분하지 않기, 다크 모드 | ThemeContrastTest, U-02, U-06 | 구현 완료 |
| NFR-11 | 비용 | 운영 비용 없이 서비스할 수 있어야 한다. | 오픈소스 지도(OSM), Firebase 무료 요금제, GitHub Actions | — | 구현 완료 |

## 4. 제외 범위와 향후 과제
| 항목 | 제외 이유 | 향후 계획 |
| --- | --- | --- |
| 관리자 웹 | 개인 운동 앱으로 일상적인 관리 업무가 없고 수행계획서 범위 밖. Firebase 콘솔로 운영 | 랭킹 부정 기록 관리용 관리자 웹 |
| 서버 푸시 알림(FCM) | 수행계획서 범위 밖 | 공지·퀘스트 리마인더 알림 |
| 랭킹 서버 검증 | Cloud Functions가 유료 요금제 필요 | Cloud Functions로 랭킹·월드보스 값 검증 |
| 플레이스토어 출시 | 개인 개발자 계정은 12명 이상 비공개 테스트를 14일 연속 진행해야 출시 신청 가능 | 비공개 테스트 후 정식 출시 |
| iOS | Android 네이티브로 개발 | 수요에 따라 검토 |

## 5. 요구사항 추적 요약
| 구분 | 개수 | 구현 | 구현률 |
| --- | --- | --- | --- |
| 계획 기능 요구사항 (FR-01~FR-14) | 14 | 14 | 100% |
| 추가 기능 요구사항 (FR-15~FR-38) | 24 | 24 | 100% |
| 비기능 요구사항 (NFR-01~NFR-11) | 11 | 구현 7, 실기기 확인 4 | — |
