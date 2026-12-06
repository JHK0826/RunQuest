#!/usr/bin/env python3
"""
RunQuest 픽셀 아트 생성기: 상자·코인(16x16),
아이템 아이콘(16x16, 모양 11종 × 착용 레벨 구간별 재질 5단계 = 55장, 임시),
던전·월드보스 보스 6종(48x48, pixel_bosses.py),
펫 6종(24x24, 서 있기·깡충 2장)·알 5종·거점 7종(16x16, pixel_pets.py).
캐릭터는 직업·외형 조합이 많아 이미지 파일 대신 앱 코드(ui/art/CharacterArt.kt)가 그린다.

외부 에셋 없이 모든 픽셀을 이 코드로 찍는다(프로젝트 자체 제작, 출처 표기 불필요).
결과 PNG 는 앱 리소스(drawable-nodpi, 기기 밀도에 따라 늘리지 않음)와 문서용 미리보기로 저장한다.
앱은 최근접 보간(FilterQuality.None)·정수 배율로 크게 그려 픽셀이 흐려지지 않게 한다.

사용법:
    python3 tools/pixel_sprites.py                 # 앱 리소스 + docs/images/pixel_items.png, pixel_bosses.png, pixel_pets.png

필요: Pillow
"""
import argparse
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
DOC_ITEMS = ROOT / "docs" / "images" / "pixel_items.png"
DOC_BOSSES = ROOT / "docs" / "images" / "pixel_bosses.png"
DOC_PETS = ROOT / "docs" / "images" / "pixel_pets.png"


# ── 팔레트 ──
T = (0, 0, 0, 0)
OUTL = (38, 26, 44, 255)
GOLD, GOLD_SH, GOLD_HI = (242, 188, 58, 255), (186, 132, 28, 255), (255, 232, 140, 255)
WOOD, WOOD_SH, WOOD_HI = (156, 98, 52, 255), (110, 66, 34, 255), (196, 134, 80, 255)


class Sprite:
    def __init__(self, w=32, h=32):
        self.w, self.h = w, h
        self.px = [[T] * w for _ in range(h)]

    def put(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(x, y, c)

    def pts(self, pts, c):
        for x, y in pts:
            self.put(x, y, c)

    def clear(self, pts):
        self.pts(pts, T)

    def shift(self, dx, dy):
        s = Sprite(self.w, self.h)
        for y in range(self.h):
            for x in range(self.w):
                if self.px[y][x][3]:
                    s.put(x + dx, y + dy, self.px[y][x])
        return s

    def paste(self, other):
        for y in range(self.h):
            for x in range(self.w):
                if other.px[y][x][3]:
                    self.px[y][x] = other.px[y][x]

    def _touching(self, x, y, test):
        return any(0 <= x + dx < self.w and 0 <= y + dy < self.h and test(self.px[y + dy][x + dx])
                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))

    def outline(self, color=OUTL):
        """실루엣 바깥 1px 테두리 (픽셀 아트의 또렷한 외곽선)."""
        add = [(x, y) for y in range(self.h) for x in range(self.w)
               if not self.px[y][x][3] and self._touching(x, y, lambda c: c[3] and c != color)]
        self.pts(add, color)

    def aura(self, color):
        """외곽선 바깥에 반투명 빛 테두리."""
        add = [(x, y) for y in range(self.h) for x in range(self.w)
               if not self.px[y][x][3] and self._touching(x, y, lambda c: c == OUTL)]
        self.pts(add, color)

    def under(self, pts, c):
        """빈 칸에만 칠한다 (그림자처럼 캐릭터 뒤에 깔리는 것)."""
        self.pts([(x, y) for x, y in pts if 0 <= x < self.w and 0 <= y < self.h and not self.px[y][x][3]], c)

    def image(self, scale=1):
        im = Image.new("RGBA", (self.w, self.h))
        im.putdata([c for row in self.px for c in row])
        return im.resize((self.w * scale, self.h * scale), Image.NEAREST) if scale != 1 else im


# ── 아이콘 16x16 ──
def chest_icon():
    s = Sprite(16, 16)
    s.rect(2, 5, 13, 8, WOOD)       # 뚜껑
    s.rect(3, 4, 12, 4, WOOD)
    s.rect(2, 9, 13, 13, WOOD_SH)   # 몸통
    s.rect(2, 9, 13, 9, WOOD)
    s.pts([(3, 5), (4, 5), (5, 5)], WOOD_HI)
    for x in (4, 11):               # 금속 띠
        s.rect(x, 4, x, 13, GOLD_SH)
    s.rect(2, 8, 13, 8, GOLD)
    s.rect(7, 8, 8, 10, GOLD_HI)    # 자물쇠
    s.put(7, 10, OUTL)
    s.outline()
    return s


def coin_icon():
    s = Sprite(16, 16)
    s.rect(4, 2, 11, 13, GOLD)
    s.rect(3, 4, 12, 11, GOLD)
    s.rect(2, 5, 13, 10, GOLD)
    s.clear([(4, 2), (11, 2), (4, 13), (11, 13)])
    s.rect(11, 4, 12, 11, GOLD_SH)
    s.rect(5, 3, 6, 4, GOLD_HI)
    s.rect(4, 5, 4, 6, GOLD_HI)
    # 가운데 G
    s.rect(6, 5, 9, 5, GOLD_SH); s.rect(6, 5, 6, 10, GOLD_SH); s.rect(6, 10, 9, 10, GOLD_SH)
    s.rect(9, 8, 9, 10, GOLD_SH); s.rect(8, 8, 9, 8, GOLD_SH)
    s.outline()
    return s


# ── 아이템 아이콘 16x16: 모양(무기는 종류별, 나머지는 부위별) × 착용 레벨 구간별 재질 ──
# 모양 글자  .: 빈칸  M/S/H: 본체(기본·그늘·밝은 면)  G/g: 손잡이·자루·밑창  A/a: 장식(가드·어깨·받침)
#           T: 띠(재질마다 밧줄·바느질·사슬·리벳·금으로 그림)  J/j: 보석  W: 활시위  K: 검은 선
ITEM_SHAPES = {
    "sword": [
        "................",
        ".............H..",
        "...........HMS..",
        "..........HMS...",
        ".........HMS....",
        "........HMS.....",
        ".......HMS......",
        "...A..HMS.......",
        "....AHMS........",
        ".....A..........",
        "....GgA.........",
        "...TT..a........",
        "..Gg............",
        ".AA.............",
        ".aa.............",
        "................",
    ],
    "axe": [
        "................",
        "...H....AA......",
        "..HM....Gg......",
        "..HMM...Gg......",
        "..HMMMSAGgA.....",
        "..HMMMSAGgAA....",
        "..HMMMSAGgA.....",
        "..HMM...Gg......",
        "..HM....Gg......",
        "...H....TT......",
        "........Gg......",
        "........Gg......",
        "........TT......",
        "........Gg......",
        "........AA......",
        "................",
    ],
    "dagger": [
        "................",
        "................",
        "................",
        "............H...",
        "..........HMS...",
        ".........HMS....",
        "........HMS.....",
        "......AHMS......",
        ".......A........",
        "......G.a.......",
        ".....TT.........",
        "....Gg..........",
        "...AA...........",
        "...a............",
        "................",
        "................",
    ],
    "staff": [
        "................",
        "..........AAA...",
        ".........AJjJA..",
        ".........AJJJA..",
        "..........AJA...",
        ".........GA.....",
        "........Gg......",
        ".......Gg.......",
        "......TT........",
        ".....Gg.........",
        "....Gg..........",
        "...TT...........",
        "..Gg............",
        ".Gg.............",
        "................",
        "................",
    ],
    "bow": [
        "................",
        "...........MW...",
        "..........MSW...",
        ".........MS.W...",
        "........MS..W...",
        ".......MS...W...",
        ".......MS...W...",
        "......GGg...W...",
        "......GGg...W...",
        ".......MS...W...",
        ".......MS...W...",
        "........MS..W...",
        ".........MS.W...",
        "..........MSW...",
        "...........MW...",
        "................",
    ],
    "mace": [
        "................",
        "...........A....",
        "..........HMS...",
        ".........HMMMS..",
        "........AHMMMSA.",
        ".........HMMSS..",
        ".........GSSS...",
        "........Gg.A....",
        ".......Gg.......",
        "......Gg........",
        ".....TT.........",
        "....Gg..........",
        "...Gg...........",
        "..Gg............",
        ".AA.............",
        "................",
    ],
    "armor": [
        "................",
        "................",
        "....HMM..MMS....",
        "..AAHMMMMMMSAA..",
        "..AAHMMMMMMSAA..",
        "..AaHMMMMMMSaA..",
        "...aHMMMMMMSa...",
        "....HMMMMMMS....",
        "....HMMMMMMS....",
        "....HMMMMMMS....",
        "....TTTTTTTT....",
        "....HMMMMMMS....",
        "....HMMMMMMS....",
        "....SSSSSSSS....",
        "................",
        "................",
    ],
    "shoes": [
        "................",
        "................",
        "....TTTTT.......",
        "....HMMMS.......",
        "....HMMMS.......",
        "....HMMMS.......",
        "....HMMMS.......",
        "....HMMMS.......",
        "....HMMMMS......",
        "....HMMMMMS.....",
        "....HMMMMMMMS...",
        "....HMMMMMMMMS..",
        "....GGGGGGGGGG..",
        "................",
        "................",
        "................",
    ],
    "gloves": [
        "................",
        "................",
        "......HMMS......",
        ".....HMSMSMS....",
        ".....HMSMSMS....",
        "..HS.HMSMSMS....",
        "..HMSHMMMMMS....",
        "...HMMMMMMMS....",
        "....HMMMMMMS....",
        "....HMMMMMMS....",
        "....TTTTTTTT....",
        "...HMMMMMMMMS...",
        "...SSSSSSSSSS...",
        "................",
        "................",
        "................",
    ],
    "necklace": [
        "................",
        "..M.........M...",
        "..S.........S...",
        "...M.......M....",
        "...S.......S....",
        "....M.....M.....",
        ".....S...S......",
        "......MMM.......",
        ".....HMJMS......",
        ".....MJjJS......",
        ".....HMJMS......",
        "......SMS.......",
        ".......S........",
        "................",
        "................",
        "................",
    ],
    "earring": [
        "................",
        "................",
        "....H.......H...",
        "...M.M.....M.M..",
        "....S.......S...",
        "....M.......M...",
        "...MMM.....MMM..",
        "...JjJ.....JjJ..",
        "...JJJ.....JJJ..",
        "....J.......J...",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
}
WEAPON_SHAPES = ["sword", "axe", "dagger", "staff", "bow", "mace"]
ARMOR_SHAPES = ["armor", "shoes", "gloves"]
JEWEL_SHAPES = ["necklace", "earring"]
# 착용 레벨 구간(앱의 ItemTiers: 10 단위 Lv.1·10·20·30·40)별 재질
TIER_LEVELS = [1, 10, 20, 30, 40]
WEAPON_MATERIALS = ["wood", "copper", "ironsand", "iron", "steel"]  # 나무 구리 사철 철 강철
ARMOR_MATERIALS = ["wood", "leather", "chain", "iron", "plate"]  # 나무 가죽 사슬 철 판금 (방어구·신발·장갑)
JEWEL_MATERIALS = ["wood", "copper", "iron", "silver", "gold"]   # 나무 구리 철 은 금


def rgb(r, g, b):
    return (r, g, b, 255)


def alt(c1, c2):
    """한 칸씩 번갈아 칠하는 띠 (밧줄·바느질·사슬)"""
    return lambda x, y: c1 if (x + y) % 2 == 0 else c2


WEAPON_TIERS = [
    dict(  # 나무: 목검·나무 자루
        M=rgb(198, 148, 92), S=rgb(150, 102, 58), H=rgb(230, 190, 134),
        G=rgb(128, 84, 48), g=rgb(94, 60, 34), A=rgb(112, 74, 42), a=rgb(84, 54, 30),
        J=rgb(118, 168, 82), j=rgb(190, 226, 150), W=rgb(232, 222, 192),
        trim=alt(rgb(150, 104, 60), rgb(112, 74, 42))),
    dict(  # 구리: 구리 날 + 가죽 감은 손잡이 (장신구의 구리와 같은 색)
        M=rgb(206, 116, 64), S=rgb(150, 76, 40), H=rgb(246, 172, 120),
        G=rgb(122, 66, 40), g=rgb(88, 46, 28), A=rgb(150, 76, 40), a=rgb(108, 54, 28),
        J=rgb(232, 168, 56), j=rgb(255, 228, 150), W=rgb(236, 226, 200),
        trim=alt(rgb(232, 200, 150), rgb(122, 66, 40))),
    dict(  # 사철: 검은 모래쇠 날(반짝이는 알갱이) + 노끈 감은 손잡이
        M=rgb(92, 92, 102), S=rgb(60, 60, 70), H=rgb(158, 160, 172),
        G=rgb(176, 144, 100), g=rgb(132, 104, 68), A=rgb(78, 78, 90), a=rgb(54, 54, 64),
        J=rgb(70, 130, 220), j=rgb(170, 210, 255), W=rgb(232, 232, 236),
        pattern=lambda x, y: "H" if (x * 3 + y * 5) % 7 == 0 else None,
        trim=alt(rgb(204, 174, 124), rgb(132, 104, 68))),
    dict(  # 철: 매끈한 회색 철 + 가죽 손잡이 + 리벳
        M=rgb(140, 148, 164), S=rgb(96, 102, 118), H=rgb(204, 210, 224),
        G=rgb(88, 60, 46), g=rgb(62, 42, 32), A=rgb(108, 114, 130), a=rgb(76, 80, 94),
        J=rgb(156, 84, 208), j=rgb(216, 178, 252), W=rgb(222, 222, 226),
        trim=alt(rgb(210, 216, 228), rgb(108, 114, 130))),
    dict(  # 강철: 빛나는 강철 + 금 장식 + 파란 손잡이
        M=rgb(214, 222, 238), S=rgb(148, 160, 188), H=rgb(255, 255, 255),
        G=rgb(64, 96, 178), g=rgb(42, 64, 126), A=rgb(242, 188, 58), a=rgb(186, 132, 28),
        J=rgb(226, 46, 66), j=rgb(255, 162, 172), W=rgb(255, 248, 226),
        trim=alt(rgb(255, 232, 140), rgb(242, 188, 58))),
]

ARMOR_TIERS = [
    dict(  # 나무: 널빤지 + 밧줄
        M=rgb(190, 138, 84), S=rgb(140, 94, 52), H=rgb(222, 178, 122),
        G=rgb(120, 78, 44), g=rgb(90, 58, 32), A=rgb(150, 104, 60), a=rgb(112, 74, 42),
        pattern=lambda x, y: "S" if x % 3 == 0 else None,
        trim=alt(rgb(222, 194, 136), rgb(168, 132, 82))),
    dict(  # 가죽: 바느질 + 청동 장식
        M=rgb(158, 92, 56), S=rgb(112, 62, 38), H=rgb(198, 132, 88),
        G=rgb(96, 54, 34), g=rgb(70, 40, 26), A=rgb(220, 164, 80), a=rgb(160, 110, 50),
        trim=alt(rgb(240, 212, 160), rgb(112, 62, 38))),
    dict(  # 사슬: 고리 무늬 + 가죽 테두리
        M=rgb(170, 176, 192), S=rgb(110, 116, 132), H=rgb(218, 224, 236),
        G=rgb(110, 66, 40), g=rgb(80, 48, 30), A=rgb(130, 80, 48), a=rgb(96, 58, 34),
        pattern=lambda x, y: "S" if (x + y) % 2 == 0 else None,
        trim=lambda x, y: rgb(130, 80, 48)),
    dict(  # 철: 철판 이음새 + 리벳
        M=rgb(120, 126, 142), S=rgb(82, 86, 102), H=rgb(176, 182, 198),
        G=rgb(80, 56, 44), g=rgb(58, 40, 32), A=rgb(96, 100, 116), a=rgb(66, 70, 84),
        pattern=lambda x, y: "S" if y % 4 == 0 else None,
        trim=lambda x, y: rgb(210, 216, 228) if x % 3 == 1 else rgb(96, 100, 116)),
    dict(  # 판금: 매끈한 강철 + 금 테두리
        M=rgb(210, 218, 234), S=rgb(146, 158, 184), H=rgb(252, 253, 255),
        G=rgb(112, 122, 148), g=rgb(80, 88, 110), A=rgb(242, 188, 58), a=rgb(186, 132, 28),
        trim=alt(rgb(255, 232, 140), rgb(242, 188, 58))),
]

JEWEL_TIERS = [
    dict(M=rgb(178, 122, 72), S=rgb(128, 82, 44), H=rgb(216, 166, 110), J=rgb(140, 92, 50), j=rgb(200, 150, 96)),    # 나무 구슬
    dict(M=rgb(206, 116, 64), S=rgb(150, 76, 40), H=rgb(246, 172, 120), J=rgb(72, 168, 146), j=rgb(162, 230, 210)),  # 구리 + 청록 돌
    dict(M=rgb(128, 134, 150), S=rgb(88, 92, 108), H=rgb(190, 196, 210), J=rgb(198, 208, 226), j=rgb(255, 255, 255)),  # 철 + 월장석
    dict(M=rgb(206, 214, 228), S=rgb(144, 152, 172), H=rgb(252, 253, 255), J=rgb(60, 110, 220), j=rgb(164, 204, 255)),  # 은 + 사파이어
    dict(M=rgb(242, 188, 58), S=rgb(186, 132, 28), H=rgb(255, 232, 140), J=rgb(222, 40, 60), j=rgb(255, 152, 162)),    # 금 + 루비
]


def item_tiers(shape):
    if shape in WEAPON_SHAPES:
        return WEAPON_TIERS, WEAPON_MATERIALS
    if shape in ARMOR_SHAPES:
        return ARMOR_TIERS, ARMOR_MATERIALS
    return JEWEL_TIERS, JEWEL_MATERIALS


def item_icon(shape, tier):
    """tier 0~4 = 착용 레벨 구간 (Lv.1·10·20·30·40)"""
    pal = item_tiers(shape)[0][tier]
    pattern = pal.get("pattern")
    s = Sprite(16, 16)
    for y, row in enumerate(ITEM_SHAPES[shape]):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if ch == "K":
                c = OUTL
            elif ch == "T":
                c = pal["trim"](x, y)
            else:
                role = pattern(x, y) if (ch == "M" and pattern) else None
                c = pal[role or ch]
            s.put(x, y, c)
    s.outline()
    return s


def item_icon_files():
    """(파일 이름, 모양, 등급) 목록"""
    out = []
    for shape in ITEM_SHAPES:
        materials = item_tiers(shape)[1]
        for tier, material in enumerate(materials):
            out.append((f"pixel_item_{shape}_{material}", shape, tier))
    return out


def label_font(px):
    from PIL import ImageFont
    try:
        return ImageFont.load_default(size=px)
    except TypeError:  # Pillow 10.1 이전
        return ImageFont.load_default()


def item_sheet(scale=6, gap=10, bg=(251, 248, 255, 255), frame=(122, 112, 146)):
    """줄 = 착용 레벨 구간(재질), 칸 = 모양. 왼쪽에 착용 레벨을 적는다."""
    from PIL import ImageDraw
    cell = 16 * scale + 2 * gap
    label_w = 16 * scale
    shapes = list(ITEM_SHAPES)
    sheet = Image.new("RGBA", (label_w + gap + len(shapes) * (cell + gap), gap + 5 * (cell + gap)), bg)
    d = ImageDraw.Draw(sheet)
    font = label_font(int(5 * scale))
    fill = tuple(int(bg[i] * 0.9 + frame[i] * 0.1) for i in range(3)) + (255,)
    for t, level in enumerate(TIER_LEVELS):
        y0 = gap + t * (cell + gap)
        d.text((gap, y0 + cell // 2), f"Lv.{level}", fill=(60, 50, 80), font=font, anchor="lm")
        for c, shape in enumerate(shapes):
            x0 = label_w + gap + c * (cell + gap)
            d.rounded_rectangle((x0, y0, x0 + cell - 1, y0 + cell - 1), radius=cell // 5, fill=fill, outline=frame + (255,), width=max(2, scale // 2))
            sheet.alpha_composite(item_icon(shape, t).image(scale), (x0 + gap, y0 + gap))
    return sheet


# ── 출력 ──
def save(im, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, optimize=True)
    return path


def write_resources():
    files = []
    files.append(save(chest_icon().image(), RES_DIR / "pixel_chest.png"))
    files.append(save(coin_icon().image(), RES_DIR / "pixel_coin.png"))
    items = item_icon_files()
    keep = {f"{name}.png" for name, _, _ in items}
    for old in RES_DIR.glob("pixel_item_*.png"):  # 이름이 바뀐 옛 아이콘은 지운다
        if old.name not in keep:
            old.unlink()
    for name, shape, tier in items:
        files.append(save(item_icon(shape, tier).image(), RES_DIR / f"{name}.png"))
    from pixel_bosses import BOSSES
    for boss_id, draw in BOSSES.items():
        files.append(save(draw().image(), RES_DIR / f"pixel_boss_{boss_id}.png"))
    from pixel_pets import EGGS, PETS, STOPS
    for pet_id, draw in PETS.items():
        stand, hop = draw()
        files.append(save(stand.image(), RES_DIR / f"pixel_pet_{pet_id}.png"))
        files.append(save(hop.image(), RES_DIR / f"pixel_pet_{pet_id}_hop.png"))
    for rarity, draw in EGGS.items():
        files.append(save(draw().image(), RES_DIR / f"pixel_egg_{rarity}.png"))
    for kind, draw in STOPS.items():
        files.append(save(draw().image(), RES_DIR / f"pixel_stop_{kind}.png"))
    return files


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[1])
    ap.parse_args()
    for p in write_resources():
        print(p.relative_to(ROOT))
    print(save(item_sheet(scale=5).convert("RGB"), DOC_ITEMS).relative_to(ROOT))
    from pixel_bosses import boss_sheet
    print(save(boss_sheet(scale=5).convert("RGB"), DOC_BOSSES).relative_to(ROOT))
    from pixel_pets import pet_sheet
    print(save(pet_sheet(scale=5).convert("RGB"), DOC_PETS).relative_to(ROOT))


if __name__ == "__main__":
    main()
