#!/usr/bin/env python3
"""
game-icons.net SVG 아이콘을 내려받아 Android VectorDrawable XML 로 변환한다.

game-icons 의 SVG 는 512x512 viewBox 에 검은 배경 사각형(path "M0 0h512v512H0z")과
흰색 아이콘 path 로 이루어져 있다. 배경을 버리고 흰색 path 만 남겨, 앱에서 등급 색으로
틴트(Compose Icon(tint=...))할 수 있게 만든다.

사용법:
    python3 tools/svg2vector.py <다운로드 폴더> <출력 drawable 폴더> [--credits CREDITS.md]

아이콘 출처: https://game-icons.net (CC BY 3.0), 원본 저장소 https://github.com/game-icons/icons
"""
import argparse
import os
import sys
import urllib.request
import xml.etree.ElementTree as ET

RAW_BASE = "https://raw.githubusercontent.com/game-icons/icons/master"

# (drawable 이름, game-icons 경로, 앱에서의 용도)
ICONS = [
    ("item_broadsword", "lorc/broadsword", "무기 · 모험가의 장검"),
    ("item_battle_axe", "lorc/battle-axe", "무기 · 전투 도끼"),
    ("item_plain_dagger", "lorc/plain-dagger", "무기 · 질풍의 단검"),
    ("item_wizard_staff", "lorc/wizard-staff", "무기 · 현자의 지팡이"),
    ("item_bow_arrow", "delapouite/bow-arrow", "무기 · 사냥꾼의 활"),
    ("item_spiked_mace", "lorc/spiked-mace", "무기 · 가시 철퇴"),
    ("item_breastplate", "lorc/breastplate", "방어구 · 강철 흉갑"),
    ("item_leather_armor", "delapouite/leather-armor", "방어구 · 가죽 갑옷"),
    ("item_scale_mail", "lorc/scale-mail", "방어구 · 비늘 갑옷"),
    ("item_running_shoe", "delapouite/running-shoe", "신발 · 바람의 러닝화"),
    ("item_boots", "lorc/boots", "신발 · 여행자의 장화"),
    ("item_gloves", "delapouite/gloves", "장갑 · 가죽 장갑"),
    ("item_winter_gloves", "delapouite/winter-gloves", "장갑 · 털장갑"),
    ("item_gauntlet", "delapouite/gauntlet", "장갑 · 강철 건틀릿"),
    ("item_primitive_necklace", "delapouite/primitive-necklace", "목걸이 · 부족의 목걸이"),
    ("item_heart_necklace", "delapouite/heart-necklace", "목걸이 · 하트 목걸이"),
    ("item_gem_pendant", "lorc/gem-pendant", "목걸이 · 보석 펜던트"),
    ("item_gem_necklace", "lorc/gem-necklace", "목걸이 · 왕가의 목걸이"),
    ("item_earrings", "delapouite/earrings", "귀고리 · 은빛 귀고리"),
    ("item_drop_earrings", "delapouite/drop-earrings", "귀고리 · 물방울 귀고리"),
    ("item_pearl_earring", "delapouite/pearl-earring", "귀고리 · 진주 귀고리"),
    ("item_crystal_earrings", "delapouite/crystal-earrings", "귀고리 · 수정 귀고리"),
    ("ic_loot_chest", "delapouite/chest", "아이콘이 없는 아이템의 대체 아이콘"),
]

AUTHORS = {"lorc": "Lorc", "delapouite": "Delapouite"}
BACKGROUND = "M0 0h512v512H0z"
SVG_NS = "{http://www.w3.org/2000/svg}"

VECTOR_TEMPLATE = """<?xml version="1.0" encoding="utf-8"?>
<!-- {source} by {author}, https://game-icons.net, CC BY 3.0. 변환: tools/svg2vector.py -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="{vw}"
    android:viewportHeight="{vh}">
{paths}
</vector>
"""


def download(path: str, dest_dir: str) -> str:
    dest = os.path.join(dest_dir, path.replace("/", "__") + ".svg")
    if not os.path.exists(dest):
        with urllib.request.urlopen(f"{RAW_BASE}/{path}.svg", timeout=30) as r:
            data = r.read()
        with open(dest, "wb") as f:
            f.write(data)
    return dest


def convert(svg_file: str, source: str) -> str:
    root = ET.parse(svg_file).getroot()
    viewbox = root.get("viewBox", "0 0 512 512").split()
    vw, vh = viewbox[2], viewbox[3]
    paths = []
    for el in root.iter(f"{SVG_NS}path"):
        d = (el.get("d") or "").strip()
        if not d or d == BACKGROUND:
            continue
        if el.get("fill", "#000").lower() not in ("#fff", "#ffffff", "white"):
            continue
        if any(c in d for c in '"<>&'):
            raise ValueError(f"unexpected characters in path data: {svg_file}")
        paths.append(f'    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="{d}" />')
    if not paths:
        raise ValueError(f"no icon path found in {svg_file}")
    author = AUTHORS.get(source.split("/")[0], source.split("/")[0])
    return VECTOR_TEMPLATE.format(source=source, author=author, vw=vw, vh=vh, paths="\n".join(paths))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("download_dir")
    ap.add_argument("drawable_dir")
    ap.add_argument("--credits", help="출처 표를 쓸 Markdown 파일")
    args = ap.parse_args()
    os.makedirs(args.download_dir, exist_ok=True)

    failed = []
    rows = []
    for name, source, usage in ICONS:
        try:
            xml = convert(download(source, args.download_dir), source)
        except Exception as e:  # noqa: BLE001 - 실패한 아이콘은 보고하고 계속 진행
            failed.append((name, source, str(e)))
            continue
        with open(os.path.join(args.drawable_dir, f"{name}.xml"), "w", encoding="utf-8") as f:
            f.write(xml)
        author = AUTHORS.get(source.split("/")[0], source)
        page = f"https://game-icons.net/1x1/{source}.html"
        rows.append(f"| `{name}` | {usage} | [{source.split('/')[1]}]({page}) | {author} |")
        print(f"ok   {name:26s} <- {source}")

    for name, source, err in failed:
        print(f"FAIL {name:26s} <- {source}: {err}", file=sys.stderr)

    if args.credits:
        others = other_sections(args.credits)
        with open(args.credits, "w", encoding="utf-8") as f:
            f.write(CREDITS_HEADER)
            f.write("\n".join(rows) + "\n")
            f.write(others)
    return 1 if failed else 0


def other_sections(path: str) -> str:
    """출처 파일에서 game-icons 절이 아닌 다른 절(## ...)은 다시 써도 그대로 남긴다."""
    try:
        with open(path, encoding="utf-8") as f:
            parts = f.read().split("\n## ")
    except FileNotFoundError:
        return ""
    return "".join("\n## " + p for p in parts[1:] if not p.startswith("아이콘 — game-icons.net"))


CREDITS_HEADER = """# 에셋 출처 (Credits)

## 아이콘 — game-icons.net

아이템 아이콘은 [game-icons.net](https://game-icons.net)의 아이콘을 사용합니다.

- 라이선스: [Creative Commons Attribution 3.0 (CC BY 3.0)](https://creativecommons.org/licenses/by/3.0/)
- 원본 저장소: <https://github.com/game-icons/icons>
- 변경 사항: SVG 의 검은 배경 사각형을 제거하고 Android VectorDrawable 로 변환했습니다
  ([`tools/svg2vector.py`](tools/svg2vector.py)). 앱에서는 아이템 등급 색으로 칠해서 표시합니다.

| 리소스 | 앱에서의 용도 | 원본 아이콘 | 작성자 |
| --- | --- | --- | --- |
"""

if __name__ == "__main__":
    sys.exit(main())
