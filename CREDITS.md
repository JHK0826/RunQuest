# 에셋 출처 (Credits)

## 아이콘 — game-icons.net

아이템 아이콘은 [game-icons.net](https://game-icons.net)의 아이콘을 사용합니다.

- 라이선스: [Creative Commons Attribution 3.0 (CC BY 3.0)](https://creativecommons.org/licenses/by/3.0/)
- 원본 저장소: <https://github.com/game-icons/icons>
- 변경 사항: SVG 의 검은 배경 사각형을 제거하고 Android VectorDrawable 로 변환했습니다
  ([`tools/svg2vector.py`](tools/svg2vector.py)). 앱에서는 아이템 등급 색으로 칠해서 표시합니다.

| 리소스 | 앱에서의 용도 | 원본 아이콘 | 작성자 |
| --- | --- | --- | --- |
| `item_broadsword` | 무기 · 모험가의 장검 | [broadsword](https://game-icons.net/1x1/lorc/broadsword.html) | Lorc |
| `item_battle_axe` | 무기 · 전투 도끼 | [battle-axe](https://game-icons.net/1x1/lorc/battle-axe.html) | Lorc |
| `item_plain_dagger` | 무기 · 질풍의 단검 | [plain-dagger](https://game-icons.net/1x1/lorc/plain-dagger.html) | Lorc |
| `item_wizard_staff` | 무기 · 현자의 지팡이 | [wizard-staff](https://game-icons.net/1x1/lorc/wizard-staff.html) | Lorc |
| `item_bow_arrow` | 무기 · 사냥꾼의 활 | [bow-arrow](https://game-icons.net/1x1/delapouite/bow-arrow.html) | Delapouite |
| `item_spiked_mace` | 무기 · 가시 철퇴 | [spiked-mace](https://game-icons.net/1x1/lorc/spiked-mace.html) | Lorc |
| `item_breastplate` | 방어구 · 강철 흉갑 | [breastplate](https://game-icons.net/1x1/lorc/breastplate.html) | Lorc |
| `item_leather_armor` | 방어구 · 가죽 갑옷 | [leather-armor](https://game-icons.net/1x1/delapouite/leather-armor.html) | Delapouite |
| `item_scale_mail` | 방어구 · 비늘 갑옷 | [scale-mail](https://game-icons.net/1x1/lorc/scale-mail.html) | Lorc |
| `item_running_shoe` | 신발 · 바람의 러닝화 | [running-shoe](https://game-icons.net/1x1/delapouite/running-shoe.html) | Delapouite |
| `item_boots` | 신발 · 여행자의 장화 | [boots](https://game-icons.net/1x1/lorc/boots.html) | Lorc |
| `item_gloves` | 장갑 · 가죽 장갑 | [gloves](https://game-icons.net/1x1/delapouite/gloves.html) | Delapouite |
| `item_winter_gloves` | 장갑 · 털장갑 | [winter-gloves](https://game-icons.net/1x1/delapouite/winter-gloves.html) | Delapouite |
| `item_gauntlet` | 장갑 · 강철 건틀릿 | [gauntlet](https://game-icons.net/1x1/delapouite/gauntlet.html) | Delapouite |
| `item_primitive_necklace` | 목걸이 · 부족의 목걸이 | [primitive-necklace](https://game-icons.net/1x1/delapouite/primitive-necklace.html) | Delapouite |
| `item_heart_necklace` | 목걸이 · 하트 목걸이 | [heart-necklace](https://game-icons.net/1x1/delapouite/heart-necklace.html) | Delapouite |
| `item_gem_pendant` | 목걸이 · 보석 펜던트 | [gem-pendant](https://game-icons.net/1x1/lorc/gem-pendant.html) | Lorc |
| `item_gem_necklace` | 목걸이 · 왕가의 목걸이 | [gem-necklace](https://game-icons.net/1x1/lorc/gem-necklace.html) | Lorc |
| `item_earrings` | 귀고리 · 은빛 귀고리 | [earrings](https://game-icons.net/1x1/delapouite/earrings.html) | Delapouite |
| `item_drop_earrings` | 귀고리 · 물방울 귀고리 | [drop-earrings](https://game-icons.net/1x1/delapouite/drop-earrings.html) | Delapouite |
| `item_pearl_earring` | 귀고리 · 진주 귀고리 | [pearl-earring](https://game-icons.net/1x1/delapouite/pearl-earring.html) | Delapouite |
| `item_crystal_earrings` | 귀고리 · 수정 귀고리 | [crystal-earrings](https://game-icons.net/1x1/delapouite/crystal-earrings.html) | Delapouite |
| `ic_loot_chest` | 아이콘이 없는 아이템의 대체 아이콘 | [chest](https://game-icons.net/1x1/delapouite/chest.html) | Delapouite |

## 픽셀 아트 — 프로젝트 자체 제작

캐릭터와 상자·코인 아이콘은 이 프로젝트에서 직접 그린 픽셀 아트입니다. 외부 에셋 없이
[`tools/pixel_sprites.py`](tools/pixel_sprites.py)가 픽셀 하나하나를 코드로 찍어 만들며, 프로젝트와 같은 조건으로 씁니다.

![픽셀 아트: 칭호 6단계, 달리기 4프레임, 상자, 코인](docs/images/pixel_art.png)

| 리소스 (`res/drawable-nodpi`) | 앱에서의 용도 |
| --- | --- |
| `pixel_tier0` ~ `pixel_tier5` | 칭호 6단계 캐릭터(32×32): 견습 러너 · 초보 모험가 · 숙련 전사 · 베테랑 기사 · 영웅 · 전설의 질주자 |
| `pixel_run_t0_f0` ~ `pixel_run_t5_f3` | 러닝 화면의 달리기 애니메이션(단계마다 4프레임) |
| `pixel_chest` | 드롭 배너·러닝 통계의 상자(16×16) |
| `pixel_coin` | 골드(16×16, 앱 전체) |

다시 만들기: `python3 tools/pixel_sprites.py` (Pillow 필요)
