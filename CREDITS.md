# 에셋 출처 (Credits)

## 픽셀 아트 — 프로젝트 자체 제작

앱의 그림(캐릭터, 상자·코인, 아이템 아이콘)은 모두 이 프로젝트에서 직접 만든 픽셀 아트입니다. 외부 에셋 없이
픽셀 하나하나를 코드로 찍어 만들며, 프로젝트와 같은 조건으로 씁니다.

- **캐릭터(32×32):** 직업 6종 × 복장 3단계 × 피부·얼굴·머리 모양·머리 색·복장 색 조합이 많아 이미지 파일 대신
  앱 코드 [`ui/art/CharacterArt.kt`](app/src/main/java/com/runquest/app/ui/art/CharacterArt.kt)가 실행 중에 그립니다(달리기 4프레임, 전설 단계 오라 포함).
- **상자·코인·아이템 아이콘(16×16):** [`tools/pixel_sprites.py`](tools/pixel_sprites.py)가 PNG로 만들어 `res/drawable-nodpi`에 둡니다.

![직업별 캐릭터: 줄은 기사·전사·궁수·마법사·도적·사제, 칸은 복장 1·2·3단계, 전설 오라, 달리기 4프레임, 복장 색 3종](docs/images/character_classes.png)

![아이템 아이콘(임시): 줄은 착용 레벨 구간(Lv.1·10·20·30·40), 칸은 모양](docs/images/pixel_items.png)

| 리소스 (`res/drawable-nodpi`) | 앱에서의 용도 |
| --- | --- |
| `pixel_chest` | 드롭 배너·러닝 통계의 상자, 도감에 없는 아이템의 대체 아이콘(16×16) |
| `pixel_coin` | 골드(16×16, 앱 전체) |
| `pixel_item_{모양}_{재질}` | 아이템 아이콘 55종(16×16, 임시). 모양 11가지: 무기 6종(`sword` `axe` `dagger` `staff` `bow` `mace`)과 `armor` `shoes` `gloves` `necklace` `earring`. 재질은 착용 레벨 구간(Lv.1·10·20·30·40)을 따른다: 무기 `wood` `copper` `ironsand` `iron` `steel`, 방어구·신발·장갑 `wood` `leather` `chain` `iron` `plate`, 목걸이·귀고리 `wood` `copper` `iron` `silver` `gold` |

- **앱 아이콘·러닝 알림 아이콘:** 달리는 사람 픽토그램(둥근 머리 + 넓은 몸통 + 팔다리, 몸통 꼭짓점에서 팔다리가 이어지는 한 덩어리)을 [`tools/app_icon.py`](tools/app_icon.py)가 벡터 드로어블(`res/drawable/ic_launcher_foreground.xml`, `ic_stat_run.xml`)로 만듭니다. 보라색 배경(`ic_launcher_background`) 위의 금색 사람이며, 관절 길이·각도로 자세를 정하고 몸통 테두리와 팔다리를 같은 두께의 둥근 선으로 이어 이음매가 없고, 적응형 아이콘의 안전 영역 안에 그리고 테마 아이콘(단색)에도 같은 도형을 씁니다.

![앱 아이콘: 원형·둥근 사각·사각 마스크 미리보기](docs/images/app_icon.png)

다시 만들기: `python3 tools/pixel_sprites.py` (Pillow 필요). 캐릭터 미리보기 이미지는 `CharacterArtTest`가 `app/build/character_art_*.png`로 저장합니다.

## 지도

지도 타일과 데이터: © OpenStreetMap contributors (ODbL). 앱의 지도 오른쪽 아래에 표시하며, 누르면 저작권 페이지로 이동합니다.

> v0.3.1 이하 버전의 아이템·골드 아이콘은 [game-icons.net](https://game-icons.net)(Lorc, Delapouite)의 아이콘을
> [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)으로 사용했습니다(이후 직접 그린 픽셀 아트로 교체).
