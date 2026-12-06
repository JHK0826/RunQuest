"""
RunQuest 보스 픽셀 아트 (48x48, 정면 2등신). 캐릭터(ui/art/CharacterArt.kt)와 같은 그림체:
진한 보라 외곽선, 부위마다 기본·그늘(오른쪽 아래)·밝은 면(왼쪽 위) 3단 명암, 큰 머리.
일일 던전 1~6관문 보스이자 주간 월드보스(6종 순환)로 쓴다. 외부 에셋 없이 모든 픽셀을 코드로 찍는다.

pixel_sprites.py 가 불러 res/drawable-nodpi/pixel_boss_{id}.png 와 docs/images/pixel_bosses.png 로 저장한다.
"""
from pixel_sprites import OUTL, Sprite, T, rgb

N = 48
MID = (N - 1) / 2  # 좌우 대칭 축 (23.5)
SHADOW = (38, 26, 44, 70)


def ramp(b, s, h):
    return rgb(*b), rgb(*s), rgb(*h)


# ── 색 (캐릭터 팔레트와 맞춤) ──
LEATHER = ramp((150, 96, 54), (106, 64, 36), (186, 128, 78))
DARK_LEATHER = ramp((104, 64, 38), (76, 46, 28), (140, 92, 56))
GOLD = ramp((242, 188, 58), (186, 132, 28), (255, 232, 140))
WOOD = ramp((156, 98, 52), (110, 66, 34), (196, 134, 80))
IRON = ramp((124, 130, 146), (84, 88, 104), (188, 194, 208))
STEEL = ramp((176, 186, 204), (116, 126, 150), (228, 234, 244))
BONE = ramp((236, 228, 206), (186, 174, 148), (255, 252, 240))
FUR = ramp((214, 190, 150), (170, 144, 106), (236, 220, 190))
RED = ramp((190, 50, 50), (134, 30, 36), (232, 96, 90))
STONE = ramp((150, 146, 140), (106, 102, 98), (192, 188, 182))

WHITE = rgb(255, 255, 255)
GLOW_YELLOW = rgb(255, 226, 90)
GLOW_RED = rgb(255, 72, 72)
GLOW_ICE = rgb(150, 236, 255)


# ── 모양 (픽셀 좌표 집합) ──
def ell(cx, cy, rx, ry):
    return {(x, y) for y in range(int(cy - ry) - 1, int(cy + ry) + 2) for x in range(int(cx - rx) - 1, int(cx + rx) + 2)
            if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1.0}


def box(x0, y0, x1, y1):
    return {(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)}


def poly(pts):
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    out = set()
    for y in range(int(min(ys)), int(max(ys)) + 1):
        for x in range(int(min(xs)), int(max(xs)) + 1):
            inside = False
            j = len(pts) - 1
            for i in range(len(pts)):
                (xi, yi), (xj, yj) = pts[i], pts[j]
                if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
                    inside = not inside
                j = i
            if inside:
                out.add((x, y))
    return out | {(round(x), round(y)) for x, y in pts}


def line(p0, p1, w=1):
    (x0, y0), (x1, y1) = p0, p1
    steps = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
    out = set()
    for i in range(steps + 1):
        t = i / steps
        x, y = round(x0 + (x1 - x0) * t), round(y0 + (y1 - y0) * t)
        out |= box(x - (w - 1) // 2, y - (w - 1) // 2, x + w // 2, y + w // 2)
    return out


def mirror(mask):
    return set(mask) | {(round(2 * MID - x), y) for x, y in mask}


def flip(mask):
    return {(round(2 * MID - x), y) for x, y in mask}


class Canvas:
    """부위를 뒤에서 앞으로 칠한다. 앞 부위는 뒤 부위와 닿는 가장자리에 외곽선을 그어 구분한다."""

    def __init__(self, n=N):
        self.n = n
        self.s = Sprite(n, n)

    def filled(self, x, y):
        return 0 <= x < self.n and 0 <= y < self.n and self.s.px[y][x][3] > 0

    def part(self, mask, r, shade=2, hi=True, line=True):
        mask = {(x, y) for x, y in mask if 0 <= x < self.n and 0 <= y < self.n}
        if not mask:
            return mask
        base, sh, hl = r
        xs, ys = [p[0] for p in mask], [p[1] for p in mask]
        cx, cy = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
        edge = set()
        if line:
            for x, y in mask:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    q = (x + dx, y + dy)
                    if q not in mask and self.filled(*q) and self.s.px[q[1]][q[0]] != OUTL:
                        edge.add((x, y))
                        break
        for x, y in mask:
            c = base
            if shade and any((x + k, y + k) not in mask for k in range(1, shade + 1)):
                c = sh
            elif hi and (x - 1, y - 1) not in mask and (x <= cx or y <= cy) and (x + 1, y + 1) in mask:
                c = hl
            self.s.put(x, y, c)
        for x, y in edge:
            self.s.put(x, y, OUTL)
        return mask

    def flat(self, mask, c):
        for x, y in mask:
            self.s.put(x, y, c)

    def done(self, ground=45, shadow_rx=13, shadow_ry=2.2):
        self.s.outline()
        self.s.under(ell((self.n - 1) / 2, ground, shadow_rx, shadow_ry), SHADOW)
        return self.s


# ── 1관문: 고블린 족장 ──
def goblin_chief():
    GREEN = ramp((122, 176, 74), (84, 128, 50), (166, 210, 110))
    DARK_GREEN = rgb(60, 92, 38)
    c = Canvas()
    c.part(box(17, 38, 21, 43), GREEN)                      # 다리
    c.part(box(26, 38, 30, 43), GREEN)
    c.part(box(15, 42, 21, 44), DARK_LEATHER, shade=1)      # 발
    c.part(box(26, 42, 32, 44), DARK_LEATHER, shade=1)
    c.part(ell(MID, 33, 10, 7.5), LEATHER)                  # 몸통(가죽 조끼)
    c.part(box(14, 37, 33, 38), DARK_LEATHER, shade=1, hi=False)  # 허리띠
    c.flat(box(22, 37, 25, 38), GOLD[0])
    c.part(ell(12.5, 33, 3, 4), GREEN)                      # 팔
    c.part(ell(34.5, 33, 3, 4), GREEN)
    # 몽둥이 (오른손)
    c.part(line((35, 35), (39, 22), 2), WOOD, shade=1)
    c.part(ell(40.5, 17, 4.5, 6.5), WOOD)
    c.flat({(38, 14), (42, 16), (39, 19), (43, 20), (40, 12)}, IRON[2])
    c.part(ell(35, 35, 2.5, 2.5), GREEN, shade=1)           # 주먹
    # 귀 (머리 뒤)
    c.part(mirror(poly([(14, 15), (1, 9), (4, 15), (13, 22)])), GREEN)
    c.flat(mirror(poly([(11, 15), (5, 12), (7, 15), (11, 18)])), rgb(208, 132, 120))  # 귀 안쪽
    c.part(ell(MID, 18, 11, 9), GREEN)                      # 머리
    # 왕관
    c.part(box(15, 7, 32, 10), GOLD, shade=1)
    for x0 in (15, 22, 29):
        c.part(poly([(x0, 7), (x0 + 1.5, 2 if x0 == 22 else 3), (x0 + 3, 7)]), GOLD, shade=0)
    c.flat(box(23, 8, 24, 9), RED[0])
    c.flat({(17, 8), (30, 8)}, rgb(70, 130, 220))
    # 얼굴
    c.flat(mirror(line((15, 13), (20, 15), 1) | line((15, 14), (20, 16), 1)), DARK_GREEN)  # 성난 눈썹
    c.flat(mirror(box(16, 17, 20, 19)), GLOW_YELLOW)
    c.flat(mirror(box(19, 17, 20, 19)), OUTL)               # 눈동자 (안쪽)
    c.flat(mirror({(16, 17)}), WHITE)
    c.flat(mirror({(23, 20), (23, 21)}), GREEN[1])          # 코
    c.flat(mirror(box(18, 23, 23, 23) | {(17, 22), (16, 21)}), OUTL)  # 씩 웃는 입
    c.flat(mirror(box(19, 24, 23, 24)), rgb(150, 50, 60))    # 입 안
    c.flat(mirror({(19, 22), (19, 21), (20, 22)}), WHITE)   # 송곳니
    # 뼈 목걸이
    c.flat({(17, 27), (19, 28), (21, 29), (26, 29), (28, 28), (30, 27)}, BONE[0])
    c.flat(box(23, 29, 24, 30), BONE[2])
    return c.done()


# ── 2관문: 서리 늑대 ──
def frost_wolf():
    FURB = ramp((156, 178, 208), (106, 126, 162), (212, 226, 244))
    BELLY = ramp((236, 242, 250), (196, 208, 226), (255, 255, 255))
    MARK = ramp((88, 104, 144), (62, 74, 110), (120, 138, 180))
    c = Canvas()
    # 꼬리 (오른쪽으로 말려 올라감)
    c.part(poly([(32, 41), (40, 40), (45, 33), (44, 26), (41, 30), (38, 36), (31, 37)]), FURB)
    c.flat(poly([(44, 26), (45, 30), (43, 31)]), BELLY[0])
    # 앉은 몸통
    c.part(ell(MID, 34, 11, 9.5), FURB)
    c.part(poly([(MID, 27), (17, 31), (19, 36), (17, 40), (MID, 43), (30, 40), (28, 36), (30, 31)]), BELLY, shade=1)  # 가슴 털
    # 앞다리
    for x0 in (16, 27):
        c.part(box(x0, 36, x0 + 4, 43), FURB)
        c.part(box(x0 - 1, 42, x0 + 5, 44), BELLY, shade=1)
        c.flat({(x0, 44), (x0 + 2, 44), (x0 + 4, 44)}, OUTL)  # 발가락
    # 귀
    c.part(mirror(poly([(13, 13), (11, 1), (21, 9)])), MARK)
    c.flat(mirror(poly([(14, 11), (13, 5), (18, 9)])), rgb(150, 190, 230))
    # 머리 (볼 털이 옆으로 삐죽)
    c.part(ell(MID, 16, 11.5, 9.5) | mirror(poly([(13, 17), (9, 22), (15, 21), (14, 25), (18, 23)])), FURB)
    c.part(mirror(poly([(MID, 7), (17, 9), (20, 13), (MID, 15)])), MARK, shade=0, line=False)  # 이마 V 무늬
    c.part(mirror(poly([(13, 18), (17, 17), (20, 20), (15, 24)])), BELLY, shade=0, line=False)  # 뺨 털
    c.part(ell(MID, 22, 6, 4.8), BELLY, shade=1)            # 주둥이
    c.part(ell(MID, 20.5, 2.6, 1.6), ramp((50, 40, 60), (38, 26, 44), (110, 100, 130)), shade=0)  # 코
    c.flat({(22, 20)}, rgb(150, 140, 170))
    c.flat(mirror(box(15, 14, 19, 16)), GLOW_ICE)           # 눈
    c.flat(mirror({(18, 14), (19, 14), (18, 15), (19, 15), (18, 16)}), OUTL)
    c.flat(mirror({(15, 14)}), WHITE)
    c.flat(mirror(line((14, 12), (20, 13))), OUTL)          # 눈썹
    c.flat(mirror({(23, 22), (23, 23), (21, 24), (22, 24)}), OUTL)  # 입
    c.flat(mirror({(21, 25), (20, 24)}), WHITE)             # 송곳니
    # 얼음 결정
    for cx, cy in ((5, 30), (41, 9), (7, 9)):
        c.flat({(cx, cy - 2), (cx, cy - 1), (cx, cy), (cx, cy + 1), (cx, cy + 2), (cx - 2, cy), (cx - 1, cy), (cx + 1, cy), (cx + 2, cy)}, GLOW_ICE)
        c.flat({(cx, cy)}, WHITE)
    return c.done()


# ── 3관문: 해골 기사 ──
def skeleton_knight():
    RUST = ramp((122, 112, 112), (84, 76, 80), (168, 160, 160))
    CAPE = ramp((92, 40, 64), (62, 26, 44), (128, 62, 90))
    c = Canvas()
    c.part(poly([(13, 28), (34, 28), (38, 44), (9, 44)]), CAPE)   # 망토
    c.part(box(18, 38, 21, 43), BONE)                        # 뼈 다리
    c.part(box(26, 38, 29, 43), BONE)
    c.part(box(16, 42, 21, 44), RUST, shade=1)               # 쇠 장화
    c.part(box(26, 42, 31, 44), RUST, shade=1)
    c.part(poly([(15, 27), (32, 27), (30, 39), (17, 39)]), RUST)  # 흉갑
    c.flat(mirror(box(20, 30, 22, 30) | box(19, 33, 22, 33)), RUST[1])  # 갈비 홈
    c.flat(box(23, 28, 24, 38), RUST[2])
    c.part(box(16, 38, 31, 39), DARK_LEATHER, shade=1, hi=False)
    c.part(mirror(ell(14, 28, 4.5, 3.5)), IRON)              # 어깨
    # 검 (오른쪽, 땅에 꽂음)
    c.part(box(37, 12, 39, 38), STEEL, shade=1)
    c.flat(box(38, 12, 38, 37), STEEL[2])
    c.part(box(34, 30, 42, 31), GOLD, shade=1)               # 가드
    c.part(box(37, 32, 39, 37), DARK_LEATHER, shade=1)
    c.part(ell(35.5, 35, 2.5, 2.5), BONE, shade=1)           # 손
    # 방패 (왼쪽)
    c.part(poly([(4, 26), (15, 26), (15, 36), (9.5, 42), (4, 36)]), RUST)
    c.part(poly([(6, 28), (13, 28), (13, 35), (9.5, 39), (6, 35)]), CAPE, shade=1)
    c.flat(box(9, 29, 10, 37) | box(7, 31, 12, 32), BONE[0])  # 십자
    # 해골 머리 + 투구
    c.part(ell(MID, 17, 9.5, 9.5), BONE)
    c.part(box(19, 24, 28, 27), BONE, shade=1)               # 턱
    c.part(ell(MID, 12, 11, 7) - box(0, 13, N, N), IRON)     # 투구 윗부분
    c.part(box(12, 12, 35, 13), IRON, shade=1)
    c.part(mirror(poly([(13, 10), (8, 2), (11, 1), (16, 8)])), BONE)  # 뿔
    c.part(poly([(22, 5), (21, 0), (27, 1), (26, 5)]), RED, shade=1)  # 깃털 장식
    c.flat(mirror(box(17, 16, 21, 19)), OUTL)                # 눈구멍
    c.flat(mirror({(19, 17), (20, 17), (19, 18)}), GLOW_RED)
    c.flat({(23, 21), (24, 21), (23, 22), (24, 22)}, OUTL)   # 코
    c.flat(box(19, 24, 28, 24), OUTL)                        # 이빨
    c.flat({(20, 25), (22, 25), (24, 25), (26, 25), (28, 25)} | {(19, 25)}, OUTL)
    return c.done()


# ── 4관문: 독거미 여왕 ──
def spider_queen():
    BODY = ramp((96, 60, 128), (60, 36, 84), (146, 104, 178))
    LEG = ramp((70, 44, 96), (48, 28, 66), (112, 78, 140))
    MARK = rgb(226, 46, 66)
    c = Canvas()
    # 다리 8개 (관절에서 꺾여 땅으로)
    legs = [((17, 24), (6, 13), (2, 24)), ((17, 27), (5, 23), (2, 36)),
            ((18, 30), (7, 33), (5, 44)), ((19, 32), (12, 38), (11, 45))]
    for a, j, b in legs:
        c.part(mirror(line(a, j, 2) | line(j, b, 2)), LEG, shade=1)
        c.flat(mirror({j}), LEG[2])
    c.part(ell(MID, 34, 12, 9.5), BODY)                      # 배
    c.flat(poly([(MID, 30), (20, 33), (MID, 36), (27, 33)]) | poly([(MID, 36), (21, 40), (26, 40)]), MARK)  # 모래시계 무늬
    c.part(ell(MID, 21, 8.5, 8), BODY)                       # 머리가슴
    # 왕관
    c.part(box(18, 11, 29, 13), GOLD, shade=1)
    for x0 in (18, 22, 26):
        c.part(poly([(x0, 11), (x0 + 1.5, 7), (x0 + 3, 11)]), GOLD, shade=0)
    c.flat(box(23, 12, 24, 12), MARK)
    # 눈 8개
    c.flat(mirror(box(19, 17, 21, 19)), MARK)
    c.flat(mirror({(19, 17)}), WHITE)
    c.flat(mirror({(17, 16), (21, 15), (17, 20)}), MARK)
    c.flat({(23, 16), (24, 16)}, MARK)
    # 독니
    c.part(mirror(poly([(19, 25), (22, 25), (22, 30), (19, 27)])), ramp((230, 210, 240), (170, 140, 190), (255, 255, 255)), shade=1, line=False)
    c.flat({(21, 30), (26, 30)}, rgb(150, 230, 90))          # 독 방울
    c.flat({(21, 31), (26, 32)}, rgb(110, 190, 60))
    return c.done(shadow_rx=17)


# ── 5관문: 오우거 군주 ──
def ogre_lord():
    SKIN = ramp((206, 102, 82), (156, 68, 58), (236, 146, 120))
    HORN = BONE
    c = Canvas()
    c.part(box(15, 38, 21, 43), SKIN)                        # 다리
    c.part(box(26, 38, 32, 43), SKIN)
    c.part(box(13, 42, 21, 44), DARK_LEATHER, shade=1)
    c.part(box(26, 42, 34, 44), DARK_LEATHER, shade=1)
    c.part(ell(MID, 32, 14, 9), SKIN)                        # 큰 몸통
    c.part(poly([(14, 36), (33, 36), (31, 42), (16, 42)]), LEATHER, shade=1)  # 허리 천
    c.part(box(13, 35, 34, 36), DARK_LEATHER, shade=1, hi=False)
    c.flat(box(21, 35, 26, 36), GOLD[0])
    c.part(mirror(ell(14, 26, 7, 4)), FUR)                   # 털 망토
    c.flat({(10, 25), (13, 27), (16, 25), (31, 25), (34, 27), (37, 25)}, FUR[1])
    # 왼팔 (아래로, 주먹)
    c.part(ell(8, 33, 3.5, 6), SKIN)
    c.part(ell(8, 39, 3.5, 3), SKIN, shade=1)
    # 오른팔 (바위를 들어 올림)
    c.part(line((38, 28), (41, 17), 6), SKIN)
    c.part(ell(41, 9, 6.5, 6), STONE)
    c.flat({(39, 7), (43, 10), (40, 11), (42, 6), (44, 8)}, STONE[1])
    c.flat({(37, 6), (38, 5)}, STONE[2])
    c.part(ell(41, 15, 3, 2.5), SKIN, shade=1)              # 손
    # 머리
    c.part(mirror(poly([(16, 10), (11, 1), (13, 0), (19, 8)])), HORN)  # 뿔
    c.part(ell(MID, 15, 9.5, 8.5), SKIN)
    c.part(ell(MID, 21, 8.5, 4), SKIN, shade=1)              # 큰 턱
    c.part(box(17, 6, 30, 8), GOLD, shade=1)                 # 왕관
    for x0 in (17, 22, 27):
        c.part(poly([(x0, 6), (x0 + 1.5, 2), (x0 + 3, 6)]), GOLD, shade=0)
    c.flat(mirror(line((17, 11), (22, 13)) | line((17, 12), (22, 14))), OUTL)  # 일자 눈썹
    c.flat(mirror(box(18, 14, 21, 15)), WHITE)
    c.flat(mirror({(21, 14), (21, 15)}), OUTL)
    c.flat({(23, 17), (24, 17), (22, 18), (25, 18)}, SKIN[1])  # 코
    c.flat(box(18, 21, 29, 21), OUTL)                        # 입
    c.flat(mirror({(19, 20), (19, 19), (20, 20)}), WHITE)    # 아래 엄니
    return c.done(shadow_rx=16)


# ── 6관문: 화염 드래곤 ──
def fire_dragon():
    SCALE = ramp((204, 52, 44), (144, 30, 34), (240, 104, 78))
    WING = ramp((156, 36, 44), (110, 22, 34), (196, 70, 70))
    BELLY = ramp((246, 186, 84), (210, 140, 50), (255, 222, 140))
    HORN = ramp((60, 46, 56), (38, 26, 44), (110, 92, 104))
    FIRE = rgb(255, 170, 40)
    c = Canvas()
    # 날개
    wing = poly([(18, 24), (5, 4), (1, 10), (0, 26), (4, 22), (6, 30), (10, 26), (13, 32), (18, 30)])
    c.part(mirror(wing), WING)
    c.flat(mirror(line((17, 25), (5, 5)) | line((10, 15), (4, 23)) | line((12, 20), (9, 27))), OUTL)  # 날개 뼈
    # 꼬리 (오른쪽, 끝에 불꽃)
    c.part(poly([(30, 40), (38, 42), (44, 38), (45, 31), (42, 34), (37, 37), (31, 36)]), SCALE)
    c.flat(poly([(44, 31), (47, 26), (45, 24), (46, 29), (43, 27), (43, 32)]), FIRE)
    # 다리
    for x0 in (14, 28):
        c.part(box(x0, 37, x0 + 5, 43), SCALE)
        c.part(box(x0 - 1, 42, x0 + 6, 44), SCALE, shade=1)
        c.flat({(x0 - 1, 44), (x0 + 2, 44), (x0 + 5, 44)}, BONE[0])  # 발톱
    c.part(ell(MID, 33, 10.5, 9), SCALE)                     # 몸통
    c.part(ell(MID, 34, 5.5, 7.5), BELLY, shade=1)           # 배 비늘
    for y in (30, 33, 36, 39):
        c.flat(box(19, y, 28, y) & ell(MID, 34, 5.5, 7.5), BELLY[1])
    # 뿔
    c.part(mirror(poly([(16, 9), (9, 0), (12, 1), (19, 7)])), HORN, shade=1)
    # 머리
    c.part(ell(MID, 13, 9, 7.5), SCALE)
    c.part(ell(MID, 19, 7, 4.5), SCALE)                      # 주둥이
    c.flat(mirror({(20, 18), (21, 18)}), OUTL)               # 콧구멍
    c.flat(mirror(box(15, 11, 19, 13)), GLOW_YELLOW)         # 눈
    c.flat(mirror({(18, 11), (18, 12), (18, 13)}), OUTL)     # 세로 동공
    c.flat(mirror(line((14, 9), (20, 11))), OUTL)            # 눈썹
    c.flat(box(19, 22, 28, 22), OUTL)                        # 입
    c.flat(mirror({(20, 23), (22, 23)}), WHITE)              # 이빨
    c.part(mirror(poly([(16, 6), (14, 4), (18, 5)])), SCALE, shade=0)  # 귀 지느러미
    # 콧김 불꽃
    c.flat(mirror({(20, 21), (19, 20)}), FIRE)
    return c.done(shadow_rx=15)


BOSSES = {
    "goblin_chief": goblin_chief,
    "frost_wolf": frost_wolf,
    "skeleton_knight": skeleton_knight,
    "spider_queen": spider_queen,
    "ogre_lord": ogre_lord,
    "fire_dragon": fire_dragon,
}


def boss_sheet(scale=6, gap=12, bg=(251, 248, 255, 255)):
    from PIL import Image
    w = len(BOSSES) * (N * scale + gap) + gap
    sheet = Image.new("RGBA", (w, N * scale + 2 * gap), bg)
    for i, f in enumerate(BOSSES.values()):
        sheet.alpha_composite(f().image(scale), (gap + i * (N * scale + gap), gap))
    return sheet
