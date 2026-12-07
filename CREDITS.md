# 에셋 출처 (Credits)

## 픽셀 아트 — 프로젝트 자체 제작

앱의 그림(캐릭터, 상자·코인, 아이템 아이콘, 보스, 펫·알·거점)은 모두 이 프로젝트에서 직접 만든 픽셀 아트입니다. 외부 에셋 없이
픽셀 하나하나를 코드로 찍어 만들며, 프로젝트와 같은 조건으로 씁니다.

- **캐릭터(32×32):** 직업 6종 × 복장 3단계 × 피부·얼굴·머리 모양·머리 색·복장 색 조합이 많아 이미지 파일 대신
  앱 코드 [`ui/art/CharacterArt.kt`](app/src/main/java/com/runquest/app/ui/art/CharacterArt.kt)가 실행 중에 그립니다(달리기 4프레임, 전설 단계 오라 포함).
- **상자·코인·아이템 아이콘(16×16):** [`tools/pixel_sprites.py`](tools/pixel_sprites.py)가 PNG로 만들어 `res/drawable-nodpi`에 둡니다.
- **펫(24×24)·알·거점(16×16):** [`tools/pixel_pets.py`](tools/pixel_pets.py)가 그리고 `tools/pixel_sprites.py`가 함께 저장합니다. 펫 6종은 서 있기·깡충 2장(러닝 지도에서 캐릭터 옆을 따라 달림), 알은 등급 5색, 거점은 종류 7가지입니다. 이름과 생김새는 모두 이 프로젝트에서 새로 지었습니다.

![직업별 캐릭터: 줄은 기사·전사·궁수·마법사·도적·사제, 칸은 복장 1·2·3단계, 전설 오라, 달리기 4프레임, 복장 색 3종](docs/images/character_classes.png)

![아이템 아이콘(임시): 줄은 착용 레벨 구간(Lv.1·10·20·30·40), 칸은 모양](docs/images/pixel_items.png)

![펫 6종(서 있기·깡충), 알 5색, 거점 7종](docs/images/pixel_pets.png)

| 리소스 (`res/drawable-nodpi`) | 앱에서의 용도 |
| --- | --- |
| `pixel_chest` | 드롭 배너·러닝 통계의 상자, 도감에 없는 아이템의 대체 아이콘(16×16) |
| `pixel_coin` | 골드(16×16, 앱 전체) |
| `pixel_pet_{종}`, `pixel_pet_{종}_hop` | 펫 6종(24×24): `rock_bear`(바위곰) `moss_turtle`(이끼거북) `wind_fox`(바람여우) `ember_sparrow`(불씨참새) `star_owl`(별부엉이) `cloud_rabbit`(구름토끼). 펫 화면·상세·합성, 결과 창의 부화, 러닝 지도의 동행 펫 |
| `pixel_egg_{등급}` | 펫 알 5색(16×16): `common` `uncommon` `rare` `epic` `legendary`. 알 목록, 거점 배너·결과 창 |
| `pixel_stop_{종류}` | 거점 7종(16×16): `park` `monument` `artwork` `library` `viewpoint` `museum` `fountain`. 러닝 지도·거점 배너·결과 창 |
| `pixel_item_{모양}_{재질}` | 아이템 아이콘 55종(16×16, 임시). 모양 11가지: 무기 6종(`sword` `axe` `dagger` `staff` `bow` `mace`)과 `armor` `shoes` `gloves` `necklace` `earring`. 재질은 착용 레벨 구간(Lv.1·10·20·30·40)을 따른다: 무기 `wood` `copper` `ironsand` `iron` `steel`, 방어구·신발·장갑 `wood` `leather` `chain` `iron` `plate`, 목걸이·귀고리 `wood` `copper` `iron` `silver` `gold` |

- **앱 아이콘·러닝 알림 아이콘:** 달리는 사람 픽토그램(둥근 머리 + 넓은 몸통 + 팔다리, 몸통 꼭짓점에서 팔다리가 이어지는 한 덩어리)을 [`tools/app_icon.py`](tools/app_icon.py)가 벡터 드로어블(`res/drawable/ic_launcher_foreground.xml`, `ic_stat_run.xml`)로 만듭니다. 보라색 배경(`ic_launcher_background`) 위의 금색 사람이며, 관절 길이·각도로 자세를 정하고 몸통 테두리와 팔다리를 같은 두께의 둥근 선으로 이어 이음매가 없고, 적응형 아이콘의 안전 영역 안에 그리고 테마 아이콘(단색)에도 같은 도형을 씁니다.

![앱 아이콘: 원형·둥근 사각·사각 마스크 미리보기](docs/images/app_icon.png)

다시 만들기: `python3 tools/pixel_sprites.py` (Pillow 필요). 캐릭터 미리보기 이미지는 `CharacterArtTest`가 `app/build/character_art_*.png`로 저장합니다.

## 지도

지도 타일과 데이터: © OpenStreetMap contributors (ODbL). 앱의 지도 오른쪽 아래에 표시하며, 누르면 저작권 페이지로 이동합니다.

주변 거점(장소 이름·좌표)도 OpenStreetMap 데이터(© OpenStreetMap contributors, [ODbL](https://opendatacommons.org/licenses/odbl/))입니다. [Geofabrik](https://download.geofabrik.de/)의 한국 추출본에서 [`tools/build_stops.py`](tools/build_stops.py)로 거점만 뽑아 앱에 넣었습니다(`app/src/main/assets/stops_kr.bin`). 이 거점 데이터는 원본과 같은 ODbL 을 따르며, 만드는 스크립트와 함께 이 저장소에 공개합니다. 거점이 보이는 러닝 지도와 거점 안내에 저작권 표시가 있습니다.

> v0.3.1 이하 버전의 아이템·골드 아이콘은 [game-icons.net](https://game-icons.net)(Lorc, Delapouite)의 아이콘을
> [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)으로 사용했습니다(이후 직접 그린 픽셀 아트로 교체).
