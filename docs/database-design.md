# RunQuest 데이터베이스 설계서

| 항목 | 내용 |
| --- | --- |
| 문서 버전 | 1.0 (앱 v0.3.1, DB 스키마 v6 기준, 2026-11-29) |
| 기기 DB | Room 2.6.1(SQLite), 파일 `runquest.db`, 스키마 내보내기 `app/schemas/` |
| 클라우드 DB | Cloud Firestore (구조와 권한은 [API 명세서](api-spec.md)) |
| 구현 | `app/src/main/java/com/runquest/app/data/db/` (`Entities.kt`, `Daos.kt`, `AppDatabase.kt`) |

## 1. 설계 개요
- **기기 DB가 원본이다.** 앱은 로그인하지 않아도 모든 기능을 기기 DB만으로 쓴다. 로그인하면 같은 내용을 Firestore에 복사(동기화)한다.
- **기기 간 동기화 키:** 러닝·아이템은 기기마다 다른 자동 증가 `id` 대신 `uuid`(DB v4)를 Firestore 문서 ID로 쓴다.
- **계산값은 저장하지 않는다:** 레벨·칭호·능력치·BMI·기초대사량은 누적 경험치·기록·신체 정보에서 매번 계산한다.
- **진행 중 러닝 체크포인트:** 강제 종료에 대비해 진행 중 상태를 `active_run`·`active_run_points`에 저장하고, 기록을 저장하는 트랜잭션 안에서 함께 비운다.

## 2. ERD (기기 DB)
![ERD](images/erd-room.png)

> 원본: [diagrams/erd-room.mmd](diagrams/erd-room.mmd). 실선은 외래키(삭제 시 CASCADE), 점선은 외래키 없이 값으로만 연결한 관계다.
> `items.sourceRunId`는 기록을 지워도 아이템이 남도록 외래키를 걸지 않았다.

## 3. 테이블 정의
타입은 SQLite 저장 타입이다. `INTEGER`(Kotlin Long·Int·Boolean), `REAL`(Double), `TEXT`(String). 시각은 모두 epoch 밀리초.

### 3.1 runs — 러닝 1회
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | INTEGER | PK, 자동 증가 | 기기 안 ID |
| uuid | TEXT | NOT NULL, UNIQUE | 기기 간 고유 ID, Firestore 문서 ID (v4) |
| startedAt / endedAt | INTEGER | NOT NULL | 시작·종료 시각 |
| distanceMeters | REAL | NOT NULL | 유효 거리(필터 통과분) |
| activeMillis | INTEGER | NOT NULL | 일시정지를 뺀 운동 시간 |
| xpEarned | INTEGER | NOT NULL | 이 러닝으로 얻은 경험치 |
| paceMultiplier | REAL | NOT NULL | 적용된 페이스 배율 |
| rejectedPoints | INTEGER | NOT NULL | 필터로 버린 좌표 수 |
| flaggedDistanceMeters | REAL | NOT NULL | 비정상 속도·걸음 없는 이동으로 제외한 거리 |
| caloriesKcal | REAL | NULL | 소모 칼로리 (신체 정보 입력 전 기록은 NULL, v2) |
| goldEarned / itemsFound | INTEGER | NOT NULL, 기본 0 | 획득 골드·아이템 수 (v3) |
| steps | INTEGER | NULL | 걸음 수 (걸음 센서 없음·v5 이전은 NULL) |

### 3.2 run_points — 경로 좌표
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | INTEGER | PK, 자동 증가 | |
| runId | INTEGER | FK → runs.id (CASCADE), INDEX | 러닝 |
| segment | INTEGER | NOT NULL | 경로 구간 번호 (일시정지·비정상 구간마다 증가) |
| seq | INTEGER | NOT NULL | 구간 안 순서 |
| latitude / longitude | REAL | NOT NULL | 좌표 |

### 3.3 run_splits — 1km 구간 (v5)
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| runId | INTEGER | PK(복합), FK → runs.id (CASCADE) | 러닝 |
| idx | INTEGER | PK(복합) | 구간 번호(0부터) |
| distanceMeters | REAL | NOT NULL | 구간 거리 (마지막 구간은 1km 미만 가능) |
| durationMillis | INTEGER | NOT NULL | 구간 시간 (경계 시각 보간) |

### 3.4 character — 캐릭터 (항상 1행)
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | INTEGER | PK, 항상 1 | |
| name | TEXT | NOT NULL | 캐릭터 이름(최대 12자) |
| totalXp | INTEGER | NOT NULL | 누적 경험치 (레벨·칭호 계산 기준) |
| createdAt | INTEGER | NOT NULL | 생성 시각 |
| heightCm / weightKg | REAL | NULL | 키·몸무게 (v2) |
| birthYear | INTEGER | NULL | 출생 연도 (v2) |
| sex | TEXT | NULL | `MALE` / `FEMALE` (v2) |
| gold | INTEGER | NOT NULL, 기본 0 | 보유 골드 (v3) |

### 3.5 quest_completions — 퀘스트 보상 기록
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| questId | TEXT | PK(복합) | 퀘스트 ID |
| periodKey | TEXT | PK(복합) | 기간 키 (일일 `D2026-11-23`, 주간은 월요일 기준 주) |
| completedAt | INTEGER | NOT NULL | 완료 시각 |
| rewardXp | INTEGER | NOT NULL | 지급한 보상 경험치 |

(questId, periodKey)가 기본키라 같은 기간에 보상을 두 번 줄 수 없다.

### 3.6 achievements — 업적
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | TEXT | PK | 업적 ID (18종) |
| unlockedAt | INTEGER | NOT NULL | 달성 시각 |

### 3.7 items — 보유 아이템 (v3)
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | INTEGER | PK, 자동 증가 | |
| uuid | TEXT | NOT NULL, UNIQUE | Firestore 문서 ID (v4) |
| templateId | TEXT | NOT NULL | 아이템 도감 ID (22종) |
| rarity | TEXT | NOT NULL | `COMMON`~`LEGENDARY` |
| level | INTEGER | NOT NULL | 드롭 레벨 |
| strength / endurance / agility / willpower | INTEGER | NOT NULL | 능력치 |
| enhanceLevel | INTEGER | NOT NULL | 강화 단계(0~10) |
| equipped | INTEGER | NOT NULL, INDEX | 장착 여부(0/1) |
| acquiredAt | INTEGER | NOT NULL | 획득 시각 |
| sourceRunId | INTEGER | NULL | 얻은 러닝 id (외래키 없음) |
| sourceRunUuid | TEXT | NULL | 얻은 러닝 uuid (내려받을 때 sourceRunId 재연결, v4) |

### 3.8 active_run — 진행 중 러닝 상태 (항상 1행, v5)
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | INTEGER | PK, 항상 1 | |
| startedAtWallClock | INTEGER | NOT NULL | 시작 시각 |
| activeMillis / distanceMeters | INTEGER / REAL | NOT NULL | 저장 시점의 운동 시간·거리 |
| rejectedPoints, flaggedDistanceMeters, noStepFlaggedMeters | INTEGER, REAL, REAL | NOT NULL | 필터 수치 |
| playerLevel | INTEGER | NOT NULL | 드롭 계산용 레벨 |
| steps | INTEGER | NULL | 걸음 수 |
| splits / loot | TEXT | NOT NULL | 구간·전리품 직렬화 문자열 (`CheckpointCodec`) |
| updatedAt | INTEGER | NOT NULL | 마지막 저장 시각 |
| goal | TEXT | NULL | 러닝 목표 (`D:5000.0`, `T:1800000`, v6) |

### 3.9 active_run_points — 진행 중 경로 좌표 (v5)
| 컬럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| seq | INTEGER | PK, 자동 증가 | 저장 순서 |
| segment | INTEGER | NOT NULL | 경로 구간 번호 |
| latitude / longitude | REAL | NOT NULL | 좌표 |

좌표는 들어올 때마다 새 것만 뒤에 추가하고, 상태는 5초마다(일시정지·드롭·구간은 즉시) 덮어쓴다.

## 4. 마이그레이션 이력
| 버전 | 방식 | 변경 내용 |
| --- | --- | --- |
| v1 | — | runs, run_points, character, quest_completions, achievements |
| v1 → v2 | 자동(AutoMigration) | runs.caloriesKcal, character 신체 정보 4개 컬럼 (모두 NULL 허용) |
| v2 → v3 | 자동 | items 테이블, character.gold, runs.goldEarned·itemsFound (기본값 0) |
| v3 → v4 | 수동(`MIGRATION_3_4`) | runs.uuid, items.uuid·sourceRunUuid. 기존 행에 랜덤 uuid를 채우고 고유 인덱스 생성 |
| v4 → v5 | 자동 | run_splits, runs.steps, active_run, active_run_points |
| v5 → v6 | 자동 | active_run.goal |

`MigrationTest`(Robolectric)가 v1 DB에 데이터를 넣고 v6까지 올려 보존 여부를 확인하고, v5에서 러닝 중이던 체크포인트가 v6에서도 복원되는지 확인한다.

## 5. 기기 DB ↔ Firestore 대응
| 기기 테이블 | Firestore 위치 | 문서 ID | 비고 |
| --- | --- | --- | --- |
| runs + run_points + run_splits | `users/{uid}/runs/{runUuid}` | runs.uuid | 경로는 Encoded Polyline 문자열 배열(`route`), 경로 업로드를 끄면 빼고 올림 |
| items | `users/{uid}/items/{itemUuid}` | items.uuid | |
| character | `users/{uid}` 문서의 `character` 필드 | uid | 신체 정보 업로드를 끄면 신체 정보 4개를 빼고 올림 |
| quest_completions | `users/{uid}/quests/{questId_periodKey}` | questId_periodKey | |
| achievements | `users/{uid}/achievements/{id}` | id | |
| active_run, active_run_points | (올리지 않음) | — | 기기 전용 |

## 6. 백업과 보존
- 기기 백업(Android 자동 백업)에는 `runquest.db`와 앱 설정만 포함하고, 로그인 정보·지도 캐시는 제외한다 (`res/xml/data_extraction_rules.xml`).
- 로그아웃하면 기기 데이터를 지우고, 계정 삭제 시 Firestore의 개인 데이터를 모두 지운다.
- 기록을 삭제해도 그 러닝에서 얻은 아이템과 이미 받은 경험치는 유지된다.
