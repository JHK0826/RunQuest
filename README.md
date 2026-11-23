# RunQuest

GPS 기반 RPG형 게이미피케이션 러닝 애플리케이션
(Development of a GPS-Based RPG-Style Gamified Running Application)

달린 거리와 속도를 GPS로 측정하고, 이를 경험치로 바꿔 캐릭터를 키우는 Android 앱입니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 언어 / UI | Kotlin, Jetpack Compose (Material 3) |
| 구조 | MVVM (ViewModel + StateFlow), 직접 만든 DI 컨테이너(`AppContainer`) |
| 위치 | Google Fused Location Provider (`play-services-location`) |
| 백그라운드 | Foreground Service (`foregroundServiceType="location"`) |
| 저장소 | Room (러닝 기록, 경로 좌표, 캐릭터, 퀘스트 보상, 업적) |
| 지도 | osmdroid (OpenStreetMap, API 키 필요 없음) |
| 테스트 | JUnit4 (도메인 로직 단위 테스트 30개) |

## 실행 방법

1. Android Studio (Ladybug 이상)에서 이 폴더를 엽니다.
2. Gradle Sync 후 `app` 구성을 실행합니다. (minSdk 26 / targetSdk 35)
3. 명령줄에서 빌드할 때:

```bash
./gradlew assembleDebug
```

```bash
./gradlew testDebugUnitTest
```

### 에뮬레이터에서 러닝 테스트하기

에뮬레이터의 **Extended Controls → Location → Routes**에서 경로를 만들고 재생 속도를 1x로 두면 달리는 상황을 흉내 낼 수 있습니다.
에뮬레이터 위치는 "모의 위치"로 잡히는데, **디버그 빌드는 모의 위치를 허용하고 릴리스 빌드는 거부**합니다(`BuildConfig.ALLOW_MOCK_LOCATION`).
재생 속도를 높이면 시속 23km를 넘어 부정 사용 필터에 걸리는 것도 확인할 수 있습니다.

## 프로젝트 구조

```
app/src/main/java/com/runquest/app/
├── domain/                  # 순수 Kotlin. Android에 의존하지 않아 JVM에서 바로 테스트 가능
│   ├── LocationFilter.kt    # 부정 사용 방지 / GPS 노이즈 필터
│   ├── TrackingSession.kt   # 시작·일시정지·재개·종료, 거리/시간 누적 상태 머신
│   ├── Experience.kt        # 경험치(거리 × 페이스 배율), 레벨, 칭호
│   ├── Quests.kt            # 일일/주간 퀘스트
│   ├── Achievements.kt      # 업적, 개인 기록(연속 일수 등)
│   ├── Rewards.kt           # 러닝 종료 시 보상 계산, 캐릭터 능력치
│   └── model/               # LatLng, LocationSample, RunSummary
├── data/
│   ├── db/                  # Room 엔티티, DAO, AppDatabase
│   ├── location/            # FusedLocationProviderClient → Flow
│   └── repository/          # RunRepository(저장+보상 지급), CharacterRepository
├── service/
│   ├── RunTrackingService.kt  # Foreground Service (위치 수집, 1초 타이머, 알림)
│   ├── TrackingManager.kt     # 서비스와 화면이 함께 보는 러닝 상태(StateFlow)
│   └── TrackingController.kt  # ViewModel → 서비스 제어
└── ui/                      # Compose 화면 + ViewModel
    ├── run/                 # 러닝: 지도, 현재 좌표, 실시간 기록, 보상 다이얼로그
    ├── character/           # 캐릭터: 레벨, 칭호, 능력치, 개인 기록
    ├── quest/               # 퀘스트·업적
    ├── history/             # 기록 목록, 상세(경로 지도)
    └── components/          # 공통 UI, osmdroid 지도
```

## 게임 규칙

### 경험치

`경험치 = 거리(km) × 100 × 페이스 배율` (평균 페이스 = 일시정지를 뺀 운동 시간 ÷ 거리)

| 구간 | 페이스 (분/km) | 배율 |
| --- | --- | --- |
| 질주 | 4'30" 미만 | ×2.0 |
| 고속 | 4'30" ~ 5'30" | ×1.6 |
| 러닝 | 5'30" ~ 7'00" | ×1.3 |
| 조깅 | 7'00" ~ 9'00" | ×1.0 |
| 걷기 | 9'00" 이상 | ×0.5 |

예) 5km를 30분(6'00"/km)에 달리면 500 × 1.3 = **650 XP**

### 레벨

레벨 n에서 n+1로 올라가는 데 `100 + 50 × (n − 1)` XP가 필요합니다(Lv1→2: 100, Lv9→10: 500). 최대 레벨은 99입니다.
칭호는 레벨에 따라 바뀝니다: 견습 러너(1) → 초보 모험가(5) → 숙련 전사(10) → 베테랑 기사(20) → 영웅(35) → 전설의 질주자(50)

### 능력치

능력치는 기록에서 계산합니다: 힘(누적 거리), 지구력(최장 거리), 민첩(최고 페이스), 의지(연속 일수·횟수).

### 퀘스트 · 업적

- 일일 퀘스트 3개(매일 0시 초기화), 주간 퀘스트 3개(매주 월요일 초기화). 러닝을 마칠 때 자동으로 판정하고 보상 XP를 줍니다. 같은 기간에는 한 번만 받습니다.
- 업적 15개: 첫 러닝, 5K/10K/하프, 누적 거리, 페이스, 연속 일수, 레벨

## 부정 사용 방지 필터 (`LocationFilter`)

| 검사 | 기준 | 처리 |
| --- | --- | --- |
| 모의 위치 | `Location.isMock` | 거부 (디버그 빌드는 허용) |
| 정확도 | 반경 25m 초과 | 거부 + "GPS 약함" 표시 |
| 시간 역행 | 이전 좌표보다 시각이 같거나 이름 | 거부 |
| 속도 | 계산 속도 또는 기기 보고 속도 > 6.5 m/s (≈23.4 km/h) | 거부 |
| 지속되는 고속 이동 | 속도 위반 3회 연속 | 차량·자전거로 판단: 그 이동 거리를 **제외 거리**로 기록하고 새 위치부터 다시 측정 |
| 제자리 흔들림 | 3m 미만 이동 | 거리에 더하지 않음 (기준점은 그대로 두어 천천히 움직여도 결국 누적됨) |

한두 번 튀는 좌표는 기준점을 유지한 채 무시하고, 고속 이동이 이어질 때만 기준점을 옮깁니다.
일시정지 후 재개하면 쉬는 동안 이동한 거리는 인정하지 않고 경로를 새 구간으로 시작합니다.

## 개발 단계 (수행 계획서 기준)

| 단계 | 내용 | 상태 |
| --- | --- | --- |
| 1 | 개발 환경, 위치 권한, 현재 좌표 표시 | ✅ |
| 2 | 러닝 시작/일시정지/종료, 거리·시간·페이스 측정 | ✅ |
| 3 | Foreground Service 백그라운드 추적, Room 저장, 기록 목록 | ✅ |
| 4 | 경험치·레벨 로직, 부정 사용 방지 필터, 단위 테스트 | ✅ |
| 5 | 캐릭터 화면, 퀘스트·업적, 지도 경로 표시 | ✅ |
| 6 | 실기기 테스트, 버그 수정, 보고서·발표 자료 | ⏳ |

## 알려진 한계 / 향후 과제

- 러닝 중 앱 프로세스가 시스템에 의해 강제 종료되면 진행 중인 기록이 사라집니다. 좌표를 DB에 바로바로 저장하면 해결할 수 있습니다.
- 속도만으로는 느린 자전거(시속 20km 이하)를 걸러내기 어렵습니다. 가속도계 케이던스(걸음 수) 검사를 더하면 정확해집니다.
- 기록을 삭제해도 이미 받은 경험치는 회수하지 않습니다.
- 소셜 기능(파티 플레이, 랭킹, 친구 대결, 길드)은 확장 과제입니다.
