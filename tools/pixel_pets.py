"""
RunQuest 펫·알·거점 픽셀 아트. 캐릭터·보스와 같은 그림체(진한 보라 외곽선, 3단 명암, 큰 머리)로
이 프로젝트에서 직접 그린 그림이다(외부 에셋 없음).

- 펫 6종 (24x24, 정면): 서 있는 그림과 깡충 뛰는 그림(1px 위, 그림자 작게) 2장씩
- 알 5종 (16x16): 등급 색 무늬, 전설은 금빛 반짝임
- 거점 7종 (16x16): 종류 색 원판 위 흰 기호 (지도 표시·목록 아이콘)

pixel_sprites.py 가 불러 res/drawable-nodpi/pixel_pet_{종}.png, pixel_pet_{종}_hop.png, pixel_egg_{등급}.png,
pixel_stop_{종류}.png 와 docs/images/pixel_pets.png 로 저장한다.
"""
from math import sqrt

from pixel_bosses import Canvas, SHADOW, box, ell, line, poly, ramp
from pixel_sprites import OUTL, Sprite, T, rgb

P = 24                 # 펫 크기
PM = (P - 1) / 2       # 펫 좌우 대칭 축 (11.5)
I = 16                 # 알·거점 크기
IM = (I - 1) / 2       # 7.5

WHITE = rgb(255, 255, 255)
EYE = OUTL
BLUSH = rgb(246, 150, 150)
GOLD = ramp((242, 188, 58), (186, 132, 28), (255, 232, 140))
STONE = ramp((150, 146, 140), (106, 102, 98), (192, 188, 182))


def pmirror(mask, mid=PM):
    return set(mask) | {(round(2 * mid - x), y) for x, y in mask}


def eyes(c, x, y, mid=PM):
    """2x2 눈 (왼쪽 위 흰 반짝임), 좌우 대칭"""
    c.flat(pmirror(box(x, y, x + 1, y + 1), mid), EYE)
    c.flat({(x, y), (round(2 * mid - x - 1), y)}, WHITE)


def finish(c, shadow_rx=6.0):
    """외곽선을 긋고, 서 있는 그림과 깡충 뛴 그림(1px 위, 그림자 작게)을 만든다."""
    c.s.outline()
    stand = c.s.shift(0, 0)
    hop = c.s.shift(0, -1)
    stand.under(ell(PM, 22, shadow_rx, 0.6), SHADOW)
    hop.under(ell(PM, 22, shadow_rx - 1.5, 0.6), SHADOW)
    return stand, hop


# ── 펫 6종 ──
def rock_bear():
    FUR = ramp((150, 100, 62), (110, 70, 42), (186, 134, 90))
    MUZZLE = ramp((226, 196, 156), (190, 156, 116), (244, 222, 190))
    c = Canvas(P)
    c.part(ell(18.2, 9.6, 4.4, 4) | ell(16.5, 7.6, 2.6, 2.2), STONE)  # 등에 진 바위 (어깨 뒤로 보인다)
    c.flat({(20, 7), (20, 8), (21, 9)}, STONE[1])                # 바위 금
    c.flat({(16, 6), (17, 6)}, STONE[2])
    c.part(ell(5.5, 17, 2, 2.6), FUR)                            # 팔
    c.part(ell(17.5, 17, 2, 2.6), FUR)
    c.part(ell(PM, 17.2, 5.8, 3.9), FUR)                         # 몸통
    c.part(ell(PM, 17.8, 3.2, 2.4), MUZZLE, shade=1, line=False)  # 배
    c.part(ell(8.3, 20.3, 2.1, 1.4), FUR, shade=1)               # 발
    c.part(ell(14.7, 20.3, 2.1, 1.4), FUR, shade=1)
    c.part(pmirror(ell(6, 4.6, 2.2, 2.2)), FUR, shade=1)         # 귀
    c.flat(pmirror({(6, 4), (6, 5)}), FUR[1])
    c.part(ell(PM, 9.2, 7, 5.4), FUR)                            # 머리
    c.part(ell(PM, 11.2, 2.9, 2), MUZZLE, shade=1, line=False)   # 주둥이
    c.flat({(11, 10), (12, 10)}, EYE)                            # 코
    c.flat({(11, 12), (12, 12)}, FUR[1])                         # 입
    eyes(c, 7, 8)
    c.flat(pmirror({(6, 11)}), BLUSH)
    return finish(c, 6.5)


def moss_turtle():
    SKIN = ramp((150, 200, 118), (104, 154, 82), (192, 228, 160))
    SHELL = ramp((168, 116, 64), (122, 80, 42), (204, 156, 100))
    MOSS = ramp((92, 164, 72), (62, 120, 50), (142, 204, 104))
    RIM = ramp((236, 210, 132), (198, 168, 94), (250, 232, 170))
    c = Canvas(P)
    c.part(ell(4.6, 18.4, 2.5, 2.1), SKIN, shade=1)              # 앞다리
    c.part(ell(18.4, 18.4, 2.5, 2.1), SKIN, shade=1)
    c.part(ell(PM, 11.4, 9.4, 6.4), SHELL)                       # 등딱지
    c.flat(pmirror({(4, 10), (5, 9), (6, 9), (7, 10), (4, 13), (5, 14), (6, 14), (7, 13)}), SHELL[1])  # 등딱지 무늬
    c.part(box(3, 16, 20, 17), RIM, shade=1, hi=False)           # 배딱지 가장자리
    c.part(ell(6.4, 6.6, 3, 1.9) | ell(PM, 5.4, 3.8, 2.3) | ell(16.6, 6.6, 3, 1.9), MOSS, shade=1)  # 이끼
    c.flat({(11, 3), (12, 2), (12, 3)}, MOSS[2])                  # 새싹
    c.flat({(10, 2), (13, 2)}, MOSS[0])
    c.part(ell(PM, 15.4, 5.2, 4.4), SKIN)                        # 머리 (등딱지 앞으로 내밀었다)
    c.part(ell(PM, 18.2, 2.6, 1.4), RIM, shade=0, hi=False, line=False)  # 턱
    eyes(c, 8, 14)
    c.flat({(11, 17), (12, 17)}, SKIN[1])                         # 입
    c.flat(pmirror({(7, 16)}), BLUSH)
    c.part(ell(7.6, 20.6, 2, 1.2), SKIN, shade=1)                # 뒷다리(발끝)
    c.part(ell(15.4, 20.6, 2, 1.2), SKIN, shade=1)
    return finish(c, 7.5)


def wind_fox():
    FUR = ramp((232, 132, 58), (186, 92, 36), (250, 178, 106))
    CREAM = ramp((250, 244, 232), (214, 200, 184), (255, 255, 255))
    SOCK = ramp((84, 52, 44), (60, 36, 32), (116, 76, 64))
    c = Canvas(P)
    c.part(poly([(15, 17), (19, 18), (22, 14), (21, 8), (19, 11), (17, 14)]), FUR)  # 꼬리
    c.part(poly([(21, 8), (22, 12), (20, 12)]), CREAM, shade=0)                     # 꼬리 끝
    c.part(pmirror(poly([(4, 8), (5, 2), (10, 5)])), FUR, shade=1)                  # 귀
    c.flat(pmirror(poly([(5.5, 6), (5.8, 4), (8, 5.6)])), SOCK[0])
    c.part(ell(PM, 17.6, 4.8, 3.4), FUR)                         # 몸통
    c.part(ell(PM, 16.8, 2.4, 2.2), CREAM, shade=1, line=False)  # 가슴 털
    c.part(box(8, 19, 10, 21), SOCK, shade=1)                    # 다리(검은 양말)
    c.part(box(13, 19, 15, 21), SOCK, shade=1)
    c.part(ell(PM, 9.6, 7, 5) | pmirror(poly([(5, 10), (3, 13), (7, 13)])), FUR)    # 머리 (볼 털)
    c.part(ell(PM, 12.3, 4, 2.2), CREAM, shade=1, line=False)    # 주둥이
    c.flat({(11, 11), (12, 11)}, EYE)                            # 코
    eyes(c, 7, 9)
    return finish(c, 6.5)


def ember_sparrow():
    FEATHER = ramp((176, 98, 64), (128, 64, 42), (214, 138, 96))
    BELLY = ramp((248, 214, 160), (222, 176, 118), (255, 236, 196))
    WING = ramp((132, 72, 48), (98, 50, 34), (168, 104, 72))
    FLAME = ramp((255, 150, 44), (228, 80, 34), (255, 228, 112))
    c = Canvas(P)
    flame = {(12, 2), (11, 3), (12, 3), (10, 4), (11, 4), (12, 4), (13, 4), (10, 5), (11, 5), (12, 5), (13, 5),
             (9, 6), (10, 6), (11, 6), (12, 6), (13, 6), (14, 6), (9, 7), (10, 7), (11, 7), (12, 7), (13, 7), (14, 7)}
    c.part(flame, FLAME, shade=1, hi=False)                      # 머리 불씨 (끝이 오른쪽으로 휜 불꽃)
    c.flat({(12, 4), (11, 5), (12, 5), (11, 6), (12, 6)}, FLAME[2])
    c.part(ell(PM, 13.2, 7.4, 6.8), FEATHER)                     # 둥근 몸
    c.part(ell(PM, 15.4, 4.8, 4.4), BELLY, shade=1, line=False)  # 얼굴·배
    c.part(ell(4.6, 14.6, 2, 3.4), WING)                         # 날개
    c.part(ell(18.4, 14.6, 2, 3.4), WING)
    c.flat(pmirror({(4, 13), (4, 15)}), WING[2])
    eyes(c, 8, 10)
    c.flat({(11, 12), (12, 12)}, GOLD[0])                        # 부리
    c.flat({(11, 13), (12, 13)}, GOLD[1])
    c.flat(pmirror({(7, 13)}), BLUSH)
    c.flat(pmirror({(9, 20), (9, 21), (8, 21), (10, 21)}), GOLD[1])  # 발
    c.flat({(16, 3)}, FLAME[0])                                  # 날리는 불티
    return finish(c, 6)


def star_owl():
    NAVY = ramp((74, 78, 148), (52, 52, 108), (112, 118, 190))
    FACE = ramp((214, 208, 238), (172, 164, 210), (236, 232, 250))
    STAR = rgb(255, 226, 90)
    c = Canvas(P)
    c.part(pmirror(poly([(4, 8), (4, 2), (9, 6)])), NAVY, shade=1)   # 귀깃
    c.part(ell(PM, 13.2, 8, 7.6), NAVY)                          # 몸
    c.part(ell(4.2, 15, 2.2, 4), NAVY)                           # 날개
    c.part(ell(18.8, 15, 2.2, 4), NAVY)
    c.part(ell(PM, 17.6, 4.2, 3.2), FACE, shade=1, line=False)   # 배
    c.flat(pmirror({(9, 16), (10, 17), (9, 19), (10, 20)}), FACE[1])  # 배 깃 무늬
    c.part(ell(8.4, 10.8, 3.6, 3.3) | ell(14.6, 10.8, 3.6, 3.3), FACE, shade=0, hi=False, line=False)  # 얼굴 판
    c.flat(pmirror(ell(8.3, 10.6, 2.3, 2.3)), GOLD[0])           # 큰 눈
    c.flat(pmirror(box(8, 10, 9, 11)), EYE)
    c.flat({(8, 10), (14, 10)}, WHITE)
    c.flat({(11, 13), (12, 13)}, GOLD[1])                        # 부리
    c.flat({(11, 5), (12, 5), (10, 6), (11, 6), (12, 6), (13, 6), (11, 7), (12, 7)}, STAR)  # 이마 별
    c.flat(pmirror({(9, 21), (10, 21)}), GOLD[1])                # 발톱
    for cx, cy in ((2, 4), (21, 19)):                            # 반짝이는 별
        c.flat({(cx, cy - 1), (cx - 1, cy), (cx + 1, cy), (cx, cy + 1)}, STAR)
        c.flat({(cx, cy)}, WHITE)
    return finish(c, 6.5)


def cloud_rabbit():
    FUR = ramp((250, 250, 255), (206, 214, 236), (255, 255, 255))
    CLOUD = ramp((228, 238, 255), (178, 198, 236), (255, 255, 255))
    PINK = rgb(246, 168, 186)
    c = Canvas(P)
    c.part(ell(8.2, 5.6, 1.9, 4.4), FUR, shade=1)                # 귀
    c.part(ell(14.8, 5.6, 1.9, 4.4), FUR, shade=1)
    c.flat(pmirror(box(8, 4, 8, 7)), PINK)
    c.part(ell(PM, 11.8, 6.4, 4.8), FUR)                         # 머리
    eyes(c, 8, 11)
    c.flat({(11, 13), (12, 13)}, PINK)                           # 코
    c.flat(pmirror({(6, 13)}), BLUSH)
    c.part(ell(6.6, 18.6, 3.4, 2.8) | ell(PM, 17.6, 4.6, 3.4) | ell(16.4, 18.6, 3.4, 2.8), CLOUD)  # 구름
    c.flat(pmirror(box(9, 16, 10, 16)), FUR[0])                  # 앞발
    c.flat({(4, 17), (5, 16)}, CLOUD[2])
    return finish(c, 7)


PETS = {
    "rock_bear": rock_bear,
    "moss_turtle": moss_turtle,
    "wind_fox": wind_fox,
    "ember_sparrow": ember_sparrow,
    "star_owl": star_owl,
    "cloud_rabbit": cloud_rabbit,
}


# ── 알 5종 (16x16) ──
def egg_mask():
    """아래가 넓고 위가 좁은 알 모양"""
    cx, cy, rx, ry = IM, 8.6, 5.2, 6.6
    out = set()
    for y in range(I):
        t = (y - cy) / ry
        if abs(t) > 1:
            continue
        hw = rx * sqrt(1 - t * t) * (1 + 0.14 * t)
        for x in range(I):
            if abs(x - cx) <= hw:
                out.add((x, y))
    return out


def egg(shell, mark, pattern, sparkle=None):
    c = Canvas(I)
    m = egg_mask()
    c.part(m, shell)
    if pattern == "spots":
        c.flat({(5, 6), (6, 6), (5, 7), (10, 9), (9, 10), (10, 10), (6, 12), (7, 12)}, mark)
    elif pattern == "band":
        c.flat({(x, y) for x, y in m if y in (9, 10)}, mark)
        c.flat({(6, 5), (9, 6), (5, 13), (10, 13)}, mark)
    elif pattern == "zigzag":
        zig = {(x, 8 + abs(x % 4 - 2) + k) for x in range(I) for k in (0, 1)}
        c.flat({p for p in zig if p in m}, mark)
        c.flat({(7, 4), (8, 4), (6, 13), (9, 13)}, mark)
    elif pattern == "flame":
        c.flat({(x, y) for x, y in m if y >= 12}, mark)
        c.flat({(4, 11), (6, 10), (7, 11), (9, 10), (11, 11), (5, 11), (8, 11), (10, 11)}, mark)
    c.flat({(5, 4), (5, 5), (4, 6)}, WHITE)                      # 빛 반사
    s = c.s
    s.outline()
    if sparkle:
        for cx, cy in ((2, 3), (13, 2), (14, 11)):
            s.pts([(cx, cy - 1), (cx - 1, cy), (cx + 1, cy), (cx, cy + 1)], sparkle)
            s.put(cx, cy, WHITE)
    return s


CREAM = ramp((248, 240, 222), (214, 200, 176), (255, 252, 244))
EGGS = {
    "common": lambda: egg(CREAM, rgb(150, 150, 162), "spots"),
    "uncommon": lambda: egg(CREAM, rgb(84, 164, 80), "spots"),
    "rare": lambda: egg(ramp((216, 232, 252), (170, 192, 226), (244, 250, 255)), rgb(56, 118, 210), "band"),
    "epic": lambda: egg(ramp((232, 216, 246), (192, 168, 218), (248, 240, 255)), rgb(148, 58, 190), "zigzag"),
    "legendary": lambda: egg(ramp((252, 214, 102), (214, 160, 50), (255, 240, 170)), rgb(226, 98, 40), "flame", sparkle=rgb(255, 214, 80)),
}


# ── 거점 7종 (16x16): 종류 색 원판 + 흰 기호 ──
GLYPH = rgb(252, 248, 238)
GLYPH_SHADE = rgb(208, 204, 222)
WATER = rgb(176, 232, 255)
STOP_GLYPHS = {
    # 12칸(x 2~13) × 아래로 (y 3부터). '#': 흰 기호, '*': 기호 그늘, '+': 원판 그늘색, '~': 물, r·y·b·g: 물감
    "park": [
        "....###.....",
        "..#######...",
        ".##########.",
        ".#########*.",
        "..#######**.",
        "...##*#**...",
        ".....##.....",
        ".....##.....",
        "...######...",
    ],
    "monument": [
        ".....#*.....",
        ".....#*.....",
        "....##**....",
        "....##**....",
        "....##**....",
        "....##**....",
        "....##**....",
        "...######...",
        "..########..",
    ],
    "artwork": [
        "....#####...",
        "...#######..",
        "..#r##y####.",
        "..########..",
        "..#b####....",
        "..##g###....",
        "...######.#.",
        "....######..",
        "............",
    ],
    "library": [
        ".##......##.",
        "####....####",
        "#####++#####",
        "#**##++##**#",
        "#####++#####",
        "#**##++##**#",
        "#####++#####",
        "..###++###..",
        "............",
    ],
    "viewpoint": [
        "..........#.",
        "........###*",
        "......####*.",
        "....####*...",
        "..####*.....",
        "..##.##.....",
        ".....##.....",
        "....#..#....",
        "...#....#...",
    ],
    "museum": [
        ".....##.....",
        "...######...",
        ".##########.",
        "............",
        "..#..##..#..",
        "..#..##..#..",
        "..#..##..#..",
        ".##########.",
        "############",
    ],
    "fountain": [
        ".....##.....",
        "...##~~##...",
        "..#..~~..#..",
        ".#...~~...#.",
        ".#...~~...#.",
        "#...####...#",
        "############",
        ".##*#####**.",
        "..########..",
    ],
}
STOP_COLORS = {
    "park": ramp((84, 156, 74), (58, 116, 52), (126, 196, 108)),
    "monument": ramp((124, 118, 146), (90, 84, 110), (166, 160, 188)),
    "artwork": ramp((200, 84, 142), (150, 56, 104), (236, 132, 182)),
    "library": ramp((68, 112, 198), (46, 78, 150), (112, 156, 232)),
    "viewpoint": ramp((40, 148, 150), (26, 106, 110), (86, 192, 192)),
    "museum": ramp((186, 130, 62), (138, 92, 40), (222, 172, 104)),
    "fountain": ramp((56, 146, 212), (36, 104, 166), (110, 190, 240)),
}
DOTS = {"r": rgb(232, 72, 72), "y": rgb(250, 204, 64), "b": rgb(70, 130, 230), "g": rgb(84, 180, 90),
        "*": GLYPH_SHADE, "~": WATER}


def stop_icon(kind):
    c = Canvas(I)
    disc = c.part(ell(IM, IM, 6.7, 6.7), STOP_COLORS[kind])
    base, sh, hl = STOP_COLORS[kind]
    glyph = {}
    for dy, row in enumerate(STOP_GLYPHS[kind]):
        for dx, ch in enumerate(row):
            x, y = 2 + dx, 3 + dy
            if (x, y) not in disc or ch == ".":
                continue
            if ch == "+":
                c.s.put(x, y, sh)
            else:
                glyph[(x, y)] = GLYPH if ch == "#" else DOTS[ch]
    # 기호 그림자 (오른쪽 아래 1px, 원판 그늘색)
    for x, y in glyph:
        q = (x + 1, y + 1)
        if q in disc and q not in glyph and c.s.px[q[1]][q[0]] in (base, hl):
            c.s.put(*q, sh)
    for (x, y), color in glyph.items():
        c.s.put(x, y, color)
    c.s.outline()
    return c.s


STOPS = {kind: (lambda k=kind: stop_icon(k)) for kind in STOP_GLYPHS}


# ── 문서 미리보기 ──
def pet_sheet(scale=5, gap=12, bg=(251, 248, 255, 255)):
    from PIL import Image
    pets = [f() for f in PETS.values()]
    eggs = [f() for f in EGGS.values()]
    stops = [f() for f in STOPS.values()]
    row1 = len(pets) * 2 * (P * scale + gap) + gap
    row2 = (len(eggs) + len(stops)) * (I * scale + gap) + gap * 4
    sheet = Image.new("RGBA", (max(row1, row2), P * scale + I * scale + 3 * gap), bg)
    x = gap
    for stand, hop in pets:
        for frame in (stand, hop):
            sheet.alpha_composite(frame.image(scale), (x, gap))
            x += P * scale + gap
    x = gap
    y = P * scale + 2 * gap
    for s in eggs:
        sheet.alpha_composite(s.image(scale), (x, y))
        x += I * scale + gap
    x += gap * 3
    for s in stops:
        sheet.alpha_composite(s.image(scale), (x, y))
        x += I * scale + gap
    return sheet


if __name__ == "__main__":
    import sys
    from pathlib import Path
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("pixel_pets_preview.png")
    pet_sheet(scale=8).convert("RGB").save(out)
    print(out)
