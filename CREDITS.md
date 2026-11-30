# 에셋 출처 (Credits)

## 픽셀 아트 — 프로젝트 자체 제작

앱의 그림(캐릭터, 상자·코인, 아이템 아이콘)은 모두 이 프로젝트에서 직접 그린 픽셀 아트입니다. 외부 에셋 없이
[`tools/pixel_sprites.py`](tools/pixel_sprites.py)가 픽셀 하나하나를 코드로 찍어 만들며, 프로젝트와 같은 조건으로 씁니다.

![픽셀 아트: 칭호 6단계, 달리기 4프레임, 상자, 코인](docs/images/pixel_art.png)

![아이템 아이콘(임시): 줄은 착용 레벨 구간(Lv.1·10·20·30·40), 칸은 모양](docs/images/pixel_items.png)

| 리소스 (`res/drawable-nodpi`) | 앱에서의 용도 |
| --- | --- |
| `pixel_tier0` ~ `pixel_tier5` | 칭호 6단계 캐릭터(32×32): 견습 러너 · 초보 모험가 · 숙련 전사 · 베테랑 기사 · 영웅 · 전설의 질주자 |
| `pixel_run_t0_f0` ~ `pixel_run_t5_f3` | 러닝 화면의 달리기 애니메이션(단계마다 4프레임) |
| `pixel_chest` | 드롭 배너·러닝 통계의 상자, 도감에 없는 아이템의 대체 아이콘(16×16) |
| `pixel_coin` | 골드(16×16, 앱 전체) |
| `pixel_item_{모양}_{재질}` | 아이템 아이콘 55종(16×16, 임시). 모양 11가지: 무기 6종(`sword` `axe` `dagger` `staff` `bow` `mace`)과 `armor` `shoes` `gloves` `necklace` `earring`. 재질은 착용 레벨 구간(Lv.1·10·20·30·40)을 따른다: 무기 `wood` `copper` `ironsand` `iron` `steel`, 방어구·신발·장갑 `wood` `leather` `chain` `iron` `plate`, 목걸이·귀고리 `wood` `copper` `iron` `silver` `gold` |

다시 만들기: `python3 tools/pixel_sprites.py` (Pillow 필요)

## 지도

지도 타일과 데이터: © OpenStreetMap contributors (ODbL). 앱의 지도 오른쪽 아래에 표시하며, 누르면 저작권 페이지로 이동합니다.

> v0.3.1 이하 버전의 아이템·골드 아이콘은 [game-icons.net](https://game-icons.net)(Lorc, Delapouite)의 아이콘을
> [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)으로 사용했습니다(이후 직접 그린 픽셀 아트로 교체).
