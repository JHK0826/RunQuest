#!/usr/bin/env python3
"""
RunQuest 픽셀 아트 생성기: 칭호 6단계 캐릭터(32x32), 달리기 4프레임, 상자·코인(16x16),
아이템 아이콘(16x16, 모양 11종 × 착용 레벨 구간별 재질 5단계 = 55장, 임시).

외부 에셋 없이 모든 픽셀을 이 코드로 찍는다(프로젝트 자체 제작, 출처 표기 불필요).
결과 PNG 는 앱 리소스(drawable-nodpi, 기기 밀도에 따라 늘리지 않음)와 문서용 미리보기로 저장한다.
앱은 최근접 보간(FilterQuality.None)·정수 배율로 크게 그려 픽셀이 흐려지지 않게 한다.

사용법:
    python3 tools/pixel_sprites.py                 # 앱 리소스 + docs/images/pixel_art.png, pixel_items.png
    python3 tools/pixel_sprites.py --gif 폴더      # 달리기 애니메이션 GIF 도 저장 (확인용)

필요: Pillow
"""
import argparse
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
DOC_IMAGE = ROOT / "docs" / "images" / "pixel_art.png"
DOC_ITEMS = ROOT / "docs" / "images" / "pixel_items.png"

TIERS = ["견습 러너", "초보 모험가", "숙련 전사", "베테랑 기사", "영웅", "전설의 질주자"]
RUN_FRAMES = 4

# ── 팔레트 ──
T = (0, 0, 0, 0)
OUTL = (38, 26, 44, 255)
SHADOW = (38, 26, 44, 70)
SKIN, SKIN_SH, BLUSH = (247, 204, 165, 255), (224, 164, 124, 255), (240, 150, 140, 255)
EYE = (38, 26, 44, 255)
WHITE = (255, 255, 255, 255)
HAIR, HAIR_HI, HAIR_SH = (122, 74, 40, 255), (165, 108, 62, 255), (88, 52, 30, 255)
TUNIC, TUNIC_SH, TUNIC_HI = (84, 150, 76, 255), (56, 108, 54, 255), (122, 186, 104, 255)
PANTS, PANTS_SH = (205, 176, 126, 255), (165, 136, 94, 255)
SHOE, SHOE_HI = (104, 64, 38, 255), (140, 92, 56, 255)
RED, RED_SH, RED_HI = (206, 52, 52, 255), (148, 30, 38, 255), (238, 96, 90, 255)
LEATH, LEATH_SH, LEATH_HI = (150, 96, 54, 255), (106, 64, 36, 255), (186, 128, 78, 255)
BLUE, BLUE_SH = (64, 96, 178, 255), (42, 64, 126, 255)
STEEL, STEEL_SH, STEEL_HI = (176, 186, 204, 255), (116, 126, 150, 255), (228, 234, 244, 255)
GOLD, GOLD_SH, GOLD_HI = (242, 188, 58, 255), (186, 132, 28, 255), (255, 232, 140, 255)
PURP, PURP_SH = (124, 62, 176, 255), (82, 40, 124, 255)
FLAME1, FLAME2 = (255, 156, 40, 255), (255, 222, 90, 255)
BONE, BONE_SH = (238, 226, 196, 255), (210, 196, 160, 255)
WOOD, WOOD_SH, WOOD_HI = (156, 98, 52, 255), (110, 66, 34, 255), (196, 134, 80, 255)
AURA, SPARKLE = (255, 226, 110, 120), (255, 236, 150, 200)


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


# ── 캐릭터 부품 (정면, 2등신) ──
def legs(s, pants=PANTS, pants_sh=PANTS_SH, shoe=SHOE, shoe_hi=SHOE_HI, lift=None, boots=False):
    """lift: 'L' 또는 'R' 이면 그 다리를 들어 올린다 (달리기)."""
    for side, x0 in (("L", 12), ("R", 17)):
        up = 2 if lift == side else 0
        s.rect(x0, 24, x0 + 2, 27 - up, pants)
        s.rect(x0 + 2, 24, x0 + 2, 27 - up, pants_sh)
        top = 26 if boots else 28
        s.rect(x0 - (1 if side == "L" else 0), top - up, x0 + 2 + (1 if side == "R" else 0), 29 - up, shoe)
        s.put(x0 if side == "L" else x0 + 1, top - up, shoe_hi)


def torso(s, c=TUNIC, sh=TUNIC_SH, hi=TUNIC_HI):
    s.rect(11, 17, 20, 23, c)
    s.rect(19, 17, 20, 23, sh)
    s.rect(12, 17, 12, 21, hi)


def belt(s, c=LEATH_SH, buckle=GOLD):
    s.rect(11, 22, 20, 22, c)
    s.pts([(15, 22), (16, 22)], buckle)


def arms(s, c=TUNIC, sh=TUNIC_SH, swing=0, hand=SKIN):
    """swing: +1 이면 왼팔이 앞(위로), -1 이면 오른팔이 앞."""
    for side, x0 in (("L", 9), ("R", 21)):
        up = 1 if (swing == 1 and side == "L") or (swing == -1 and side == "R") else 0
        s.rect(x0, 17 - up, x0 + 1, 21 - up, c)
        s.put(x0 + (0 if side == "L" else 1), 21 - up, sh)
        s.rect(x0, 22 - up, x0 + 1, 22 - up, hand)


def head(s, hair=HAIR, hair_hi=HAIR_HI, hair_sh=HAIR_SH, show_hair=True):
    s.rect(10, 6, 21, 16, SKIN)
    s.clear([(10, 6), (21, 6), (10, 16), (21, 16)])
    s.rect(20, 9, 21, 15, SKIN_SH)  # 오른쪽 그늘
    if show_hair:
        s.rect(10, 4, 21, 8, hair)
        s.clear([(10, 4), (11, 4), (20, 4), (21, 4)])
        s.rect(12, 3, 19, 3, hair)
        s.pts([(10, 9), (10, 10), (11, 9), (21, 9), (21, 10), (20, 9), (14, 9), (17, 9)], hair)
        s.pts([(13, 4), (14, 4), (15, 4), (12, 5), (13, 5)], hair_hi)
        s.pts([(19, 7), (20, 7), (21, 8), (20, 8)], hair_sh)
    # 눈·볼·입
    for x in (13, 18):
        s.pts([(x, 11), (x, 12)], EYE)
    s.pts([(12, 13), (19, 13)], BLUSH)
    s.pts([(15, 14), (16, 14)], SKIN_SH)


def cape(s, c, sh, x0=8, x1=23, y1=26, flame=False):
    s.rect(x0, 17, x1, y1, c)
    s.rect(x1 - 1, 17, x1, y1, sh)
    if flame:
        for i, x in enumerate(range(x0, x1 + 1)):
            s.put(x, y1 + 1, FLAME1 if i % 2 == 0 else T)
            if i % 4 == 0:
                s.put(x, y1 + 2, FLAME2)


def sword(s, x=24, top=9, blade=STEEL, blade_hi=STEEL_HI, guard=GOLD):
    s.rect(x, top, x, 20, blade)
    s.rect(x - 1, top + 1, x - 1, 20, blade_hi)
    s.put(x - 1, top, T)
    s.rect(x - 2, 21, x + 1, 21, guard)
    s.rect(x - 1, 22, x, 23, LEATH_SH)
    s.rect(x - 1, 24, x, 24, guard)


def shield(s):
    s.rect(4, 17, 9, 24, BLUE)
    s.rect(5, 25, 8, 25, BLUE)
    s.rect(6, 26, 7, 26, BLUE)
    for y in range(17, 25):  # 금 테두리
        s.put(4, y, GOLD)
        s.put(9, y, GOLD_SH)
    s.rect(4, 17, 9, 17, GOLD)
    s.pts([(5, 25), (8, 25), (6, 26), (7, 26)], GOLD_SH)
    s.rect(6, 19, 7, 24, GOLD_HI)  # 십자 문장
    s.rect(5, 20, 8, 21, GOLD_HI)


def helmet(s, c=STEEL, sh=STEEL_SH, hi=STEEL_HI, horns=False, plume=False, band=None):
    s.rect(9, 3, 22, 9, c)
    s.clear([(9, 3), (10, 3), (21, 3), (22, 3), (9, 4), (22, 4)])
    s.rect(11, 2, 20, 2, c)
    s.rect(9, 10, 10, 14, c)
    s.rect(21, 10, 22, 14, c)
    s.rect(21, 3, 22, 14, sh)
    s.pts([(12, 3), (13, 3), (11, 4), (12, 4), (11, 5)], hi)
    s.rect(11, 9, 20, 9, sh)  # 이마 띠
    if band:
        s.rect(11, 8, 20, 8, band)
    if plume:
        s.rect(14, 0, 17, 1, RED)
        s.pts([(18, 0), (13, 1)], RED_HI)
    if horns:
        s.pts([(8, 4), (8, 3), (7, 3), (7, 2), (6, 2), (6, 1), (5, 1), (5, 0)], BONE)
        s.pts([(23, 4), (23, 3), (24, 3), (24, 2), (25, 2), (25, 1), (26, 1), (26, 0)], BONE)
        s.pts([(7, 2), (24, 2)], BONE_SH)


def chest_plate(s, c=STEEL, sh=STEEL_SH, hi=STEEL_HI, trim=None):
    s.rect(11, 17, 20, 23, c)
    s.rect(19, 17, 20, 23, sh)
    s.rect(12, 18, 13, 21, hi)
    s.rect(15, 18, 16, 21, sh)  # 가운데 홈
    if trim:
        s.rect(11, 17, 20, 17, trim)
        s.rect(11, 23, 20, 23, trim)
    s.rect(8, 16, 10, 18, c)  # 어깨 갑옷
    s.rect(21, 16, 23, 18, sh)
    s.pts([(8, 16), (9, 16)], hi)


def character(tier, frame=None):
    """tier 0~5. frame 0~3 이면 달리기 프레임 (왼발 → 착지 → 오른발 → 착지, 착지 때 몸이 1px 위로)."""
    lift = swing = None
    bob = 0
    if frame is not None:
        lift = ("L", None, "R", None)[frame]
        swing = (-1, 0, 1, 0)[frame]
        bob = -1 if frame in (1, 3) else 0

    body = Sprite()
    back = Sprite()  # 다리보다 뒤에 그릴 망토
    if tier == 0:  # 견습 러너: 초록 튜닉, 빨간 머리띠
        torso(body); belt(body); arms(body, swing=swing or 0)
        head(body)
        body.rect(10, 8, 21, 8, RED)
        body.put(22, 9, RED); body.put(23, 10, RED_SH)
    elif tier == 1:  # 초보 모험가: 가죽 조끼, 파란 망토
        cape(back, BLUE, BLUE_SH, y1=26)
        torso(body)
        body.rect(12, 17, 14, 21, LEATH); body.rect(17, 17, 19, 21, LEATH_SH)
        belt(body); arms(body, swing=swing or 0)
        head(body)
        body.rect(10, 8, 21, 8, RED)
    elif tier == 2:  # 숙련 전사: 가죽 갑옷, 장검
        torso(body, LEATH, LEATH_SH, LEATH_HI)
        body.pts([(12, 18), (13, 19), (14, 20), (15, 21)], LEATH_SH)  # 가죽 끈
        belt(body, LEATH_SH)
        arms(body, LEATH, LEATH_SH, swing=swing or 0)
        body.rect(8, 16, 10, 17, LEATH_SH); body.rect(21, 16, 23, 17, LEATH_SH)  # 어깨
        head(body, hair=HAIR_SH)
        sword(body)
    elif tier == 3:  # 베테랑 기사: 강철 갑옷·투구, 검과 방패
        arms(body, STEEL, STEEL_SH, swing=swing or 0, hand=STEEL_SH)
        chest_plate(body)
        belt(body, LEATH_SH)
        head(body, show_hair=False)
        helmet(body)
        sword(body)
        shield(body)
    elif tier == 4:  # 영웅: 금 장식 갑옷, 깃털 투구, 빨간 망토
        cape(back, RED, RED_SH, x0=6, x1=25, y1=28)
        arms(body, STEEL, STEEL_SH, swing=swing or 0, hand=STEEL_SH)
        chest_plate(body, trim=GOLD)
        belt(body, GOLD_SH, GOLD_HI)
        head(body, show_hair=False)
        helmet(body, plume=True, band=GOLD)
        sword(body, top=5, blade_hi=WHITE)
    else:  # 전설의 질주자: 황금 갑옷, 뿔 투구, 불꽃 망토, 빛
        cape(back, PURP, PURP_SH, x0=6, x1=25, y1=27, flame=True)
        arms(body, GOLD, GOLD_SH, swing=swing or 0, hand=GOLD_SH)
        chest_plate(body, GOLD, GOLD_SH, GOLD_HI, trim=RED)
        belt(body, RED_SH, GOLD_HI)
        head(body, show_hair=False)
        helmet(body, GOLD, GOLD_SH, GOLD_HI, horns=True, band=RED)
        sword(body, top=4, blade=GOLD_HI, blade_hi=WHITE, guard=RED)

    leg_layer = Sprite()
    if tier in (3, 4):
        legs(leg_layer, STEEL, STEEL_SH, STEEL_SH, STEEL, lift=lift, boots=True)
    elif tier == 5:
        legs(leg_layer, GOLD, GOLD_SH, GOLD_SH, GOLD_HI, lift=lift, boots=True)
    elif tier in (1, 2):
        legs(leg_layer, PANTS, PANTS_SH, SHOE, SHOE_HI, lift=lift, boots=True)
    else:
        legs(leg_layer, lift=lift)

    s = Sprite()
    s.paste(back.shift(0, bob))
    s.paste(leg_layer)
    s.paste(body.shift(0, bob))
    s.outline()
    if tier == 5:
        s.aura(AURA)
        for x, y in ((3, 6), (28, 4), (2, 22), (29, 19)):  # 반짝임
            s.pts([(x, y), (x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)], SPARKLE)
    # 발밑 그림자 (몸이 위아래로 움직여도 제자리)
    s.under([(x, 30) for x in range(9, 23)] + [(x, 31) for x in range(11, 21)], SHADOW)
    return s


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
    for t in range(len(TIERS)):
        files.append(save(character(t).image(), RES_DIR / f"pixel_tier{t}.png"))
        for f in range(RUN_FRAMES):
            files.append(save(character(t, f).image(), RES_DIR / f"pixel_run_t{t}_f{f}.png"))
    files.append(save(chest_icon().image(), RES_DIR / "pixel_chest.png"))
    files.append(save(coin_icon().image(), RES_DIR / "pixel_coin.png"))
    items = item_icon_files()
    keep = {f"{name}.png" for name, _, _ in items}
    for old in RES_DIR.glob("pixel_item_*.png"):  # 이름이 바뀐 옛 아이콘은 지운다
        if old.name not in keep:
            old.unlink()
    for name, shape, tier in items:
        files.append(save(item_icon(shape, tier).image(), RES_DIR / f"{name}.png"))
    return files


def write_doc_image(scale=6, gap=24, bg=(251, 248, 255, 255)):
    """문서용 미리보기: 윗줄 칭호 6단계, 아랫줄 달리기 4프레임(숙련 전사)·상자·코인."""
    cell = 32 * scale
    width = len(TIERS) * cell + (len(TIERS) + 1) * gap
    sheet = Image.new("RGBA", (width, 2 * cell + 3 * gap), bg)
    for t in range(len(TIERS)):
        sheet.alpha_composite(character(t).image(scale), (gap + t * (cell + gap), gap))
    y = 2 * gap + cell
    for f in range(RUN_FRAMES):
        sheet.alpha_composite(character(2, f).image(scale), (gap + f * (cell + gap), y))
    x = gap + RUN_FRAMES * (cell + gap) + gap
    for icon in (chest_icon(), coin_icon()):
        sheet.alpha_composite(icon.image(scale), (x, y + cell - 16 * scale - gap))
        x += 16 * scale + gap
    return save(sheet.convert("RGB"), DOC_IMAGE)


def write_gifs(folder: Path, scale=8, bg=(250, 247, 240, 255)):
    folder.mkdir(parents=True, exist_ok=True)
    for t in range(len(TIERS)):
        frames = []
        for f in range(RUN_FRAMES):
            im = Image.new("RGBA", (32 * scale, 32 * scale), bg)
            im.alpha_composite(character(t, f).image(scale))
            frames.append(im.convert("P", palette=Image.ADAPTIVE))
        frames[0].save(folder / f"run_tier{t}.gif", save_all=True, append_images=frames[1:], duration=176, loop=0)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[1])
    ap.add_argument("--gif", type=Path, help="달리기 애니메이션 GIF 를 저장할 폴더 (확인용, 저장소 밖 권장)")
    args = ap.parse_args()
    for p in write_resources():
        print(p.relative_to(ROOT))
    print(write_doc_image().relative_to(ROOT))
    print(save(item_sheet(scale=5).convert("RGB"), DOC_ITEMS).relative_to(ROOT))
    if args.gif:
        write_gifs(args.gif)
        print(f"GIF → {args.gif}")


if __name__ == "__main__":
    main()
