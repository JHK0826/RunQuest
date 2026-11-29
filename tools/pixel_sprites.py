#!/usr/bin/env python3
"""
RunQuest 픽셀 아트 생성기: 칭호 6단계 캐릭터(32x32), 달리기 4프레임, 상자·코인 아이콘(16x16).

외부 에셋 없이 모든 픽셀을 이 코드로 찍는다(프로젝트 자체 제작, 출처 표기 불필요).
결과 PNG 는 앱 리소스(drawable-nodpi, 기기 밀도에 따라 늘리지 않음)와 문서용 미리보기로 저장한다.
앱은 최근접 보간(FilterQuality.None)·정수 배율로 크게 그려 픽셀이 흐려지지 않게 한다.

사용법:
    python3 tools/pixel_sprites.py                 # 앱 리소스 + docs/images/pixel_art.png
    python3 tools/pixel_sprites.py --gif 폴더      # 달리기 애니메이션 GIF 도 저장 (확인용)

필요: Pillow
"""
import argparse
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES_DIR = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
DOC_IMAGE = ROOT / "docs" / "images" / "pixel_art.png"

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
    if args.gif:
        write_gifs(args.gif)
        print(f"GIF → {args.gif}")


if __name__ == "__main__":
    main()
