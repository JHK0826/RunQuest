#!/usr/bin/env python3
"""
RunQuest 앱 아이콘: 달리는 사람 픽토그램 (직접 그림).

한 가지 도형에서 아래를 모두 만든다.
  - app/src/main/res/drawable/ic_launcher_foreground.xml  (적응형 아이콘 앞면, 108dp, 안전 영역 66dp 안)
  - app/src/main/res/drawable/ic_stat_run.xml             (러닝 알림 작은 아이콘, 24dp, 흰색 한 가지 색)
  - docs/images/app_icon.png                              (문서용 미리보기: 원형·둥근 사각·사각 마스크)

도형: 둥근 머리 + 몸통(채운 사다리꼴) + 팔다리, 모두 같은 두께의 둥근 선으로 이은 하나의 실루엣.
- 몸통의 네 꼭짓점(뒤 어깨·앞 어깨·앞 엉덩이·뒤 엉덩이)이 곧 팔다리가 시작하는 점이다. 몸통 테두리와 팔다리가
  같은 두께·같은 둥근 이음매를 쓰므로, 팔다리가 몸통에서 끊기거나 혹처럼 튀어나오지 않고 어깨·엉덩이에서 그대로 이어진다.
- 자세는 관절 길이·각도로 계산한다(순방향 계산). 몸통은 앞으로 32° 숙여 달리는 느낌을 주고, 어깨선은 수평이라
  뒤팔의 위팔이 어깨선을 따라 뒤로 뻗었다가 팔꿈치에서 아래로 꺾여 잘 보인다.

배경색은 res/values/colors.xml 의 ic_launcher_background (#3D2A7A).

사용법:
    python3 tools/app_icon.py

필요: Pillow
"""
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
PREVIEW = ROOT / "docs" / "images" / "app_icon.png"

BACKGROUND = "#3D2A7A"
RUNNER = "#F2B33D"  # 금색 (앱의 보상 색)


def _step(p, deg, length):
    """p 에서 deg 방향(오른쪽 0°, 아래 +90°)으로 length 만큼 간 점"""
    r = math.radians(deg)
    return (p[0] + math.cos(r) * length, p[1] + math.sin(r) * length)


def _add(p, dx, dy):
    return (p[0] + dx, p[1] + dy)


# ── 자세 (단위는 임의, 아래 _fit 이 안전 영역에 맞춰 늘린다) ──
_W = 7.0                                   # 선 두께 (팔다리, 몸통 테두리)
_HIP = (0.0, 0.0)
_LEAN = -58                                # 몸통 축 방향: 앞으로 32° 숙임
_SHOULDER = _step(_HIP, _LEAN, 3.1 * _W)   # 어깨선 가운데
_BACK = 180                                # 어깨선·엉덩이선에서 '뒤쪽' 방향 (어깨선·엉덩이선은 수평)
_TORSO = [
    _step(_SHOULDER, _BACK, 0.7 * _W),         # 뒤 어깨 → 뒤팔
    _step(_SHOULDER, _BACK + 180, 0.7 * _W),   # 앞 어깨 → 앞팔
    _step(_HIP, _BACK + 180, 0.3 * _W),        # 앞 엉덩이 → 앞다리
    _step(_HIP, _BACK, 0.3 * _W),              # 뒤 엉덩이 → 뒷다리
]


def _chain(root, *segs):
    pts = [root]
    for deg, length in segs:
        pts.append(_step(pts[-1], deg, length))
    return pts


_UPPER_ARM = 15.5                          # 두 팔이 같은 길이를 쓴다
_FOREARM = 12.5

_RAW_LINES = [
    _chain(_TORSO[0], (180, _UPPER_ARM), (118, _FOREARM)),   # 뒤팔: 위팔은 어깨선을 따라 뒤로, 아래팔은 팔꿈치에서 뒤아래로 꺾임
    _chain(_TORSO[1], (62, _UPPER_ARM), (-26, _FOREARM)),    # 앞팔: 위팔은 앞아래로, 아래팔은 앞위로
    _chain(_TORSO[2], (23, 13.5), (92, 21.0)),        # 앞다리: 무릎을 앞으로 들고, 정강이는 수직
    _chain(_TORSO[3], (125, 15.5), (203, 17.0)),      # 뒷다리: 허벅지는 뒤아래로, 정강이는 뒤로 차올림
]

# 머리: 몸통 축 연장선에서 조금 앞으로, 몸통 테두리와 _HEAD_GAP 만큼 띄운다
_HEAD_R = 7.0
_HEAD_GAP = 2.5


def _head_center():
    u = _step((0, 0), _LEAN, 1)
    fwd = _step((0, 0), _BACK + 180, 1)
    c = (_SHOULDER[0] + fwd[0] * 2.5, _SHOULDER[1] + fwd[1] * 2.5)
    for _ in range(400):
        gap = min(math.dist(c, p) for p in _TORSO) - _W / 2 - _HEAD_R
        if abs(gap - _HEAD_GAP) < 1e-3:
            break
        c = (c[0] + u[0] * (_HEAD_GAP - gap) * 0.5, c[1] + u[1] * (_HEAD_GAP - gap) * 0.5)
    return c


_HEAD_C = _head_center()


def _fit(radius=32.5, center=(54.0, 54.0)):
    """도형 전체(선 두께 포함)를 감싸는 가장 작은 원을 찾아, 그 원이 중심 반지름 radius 원(적응형 아이콘 안전 영역 33 안)에
    딱 맞도록 배율·위치를 정한다. 가로·세로 범위의 가운데가 아니라 감싸는 원의 중심에 맞춰야 뻗은 팔다리 때문에 작아지지 않는다."""
    discs = [(p, _W / 2) for line in _RAW_LINES for p in line] + [(p, _W / 2) for p in _TORSO] + [(_HEAD_C, _HEAD_R)]

    def reach(c):
        return max(math.dist(p, c) + r for p, r in discs)

    xs = [p[0] for p, _ in discs]
    ys = [p[1] for p, _ in discs]
    mid = ((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2)
    step = max(max(xs) - min(xs), max(ys) - min(ys)) / 4
    while step > 1e-4:  # 감싸는 원의 중심: 좌표 하강법
        better = min(((mid[0] + dx * step, mid[1] + dy * step) for dx in (-1, 0, 1) for dy in (-1, 0, 1)), key=reach)
        if better == mid:
            step /= 2
        mid = better
    k = radius / reach(mid)

    def f(p):
        return (center[0] + (p[0] - mid[0]) * k, center[1] + (p[1] - mid[1]) * k)
    return k, f


_K, _F = _fit()
W = _W * _K
TORSO = [_F(p) for p in _TORSO]
HEAD = (*_F(_HEAD_C), _HEAD_R * _K)  # 중심 x, y, 반지름
LINES = [[_F(p) for p in line] for line in _RAW_LINES]


def circle_path(cx, cy, r):
    return f"M{cx - r:.2f},{cy:.2f} a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0 a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0"


def line_path(pts, f):
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in (f(p) for p in pts))


def vector_xml(size_dp, f, k, color):
    """f: 108 기준 좌표 → 출력 좌표, k: 길이 배율"""
    hx, hy = f(HEAD[:2])
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- tools/app_icon.py 로 만든 파일. 직접 고치지 말고 스크립트를 고쳐 다시 만든다. -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        f'    android:width="{size_dp}dp"',
        f'    android:height="{size_dp}dp"',
        f'    android:viewportWidth="{size_dp}"',
        f'    android:viewportHeight="{size_dp}">',
        "    <!-- 머리 -->",
        "    <path",
        f'        android:fillColor="{color}"',
        f'        android:pathData="{circle_path(hx, hy, HEAD[2] * k)}" />',
        "    <!-- 몸통: 채운 사다리꼴 + 팔다리와 같은 두께의 둥근 테두리 (꼭짓점 = 팔다리 시작점) -->",
        "    <path",
        f'        android:fillColor="{color}"',
        f'        android:strokeColor="{color}"',
        f'        android:strokeWidth="{W * k:.2f}"',
        '        android:strokeLineJoin="round"',
        f'        android:pathData="{line_path(TORSO, f)} Z" />',
        "    <!-- 팔·다리 -->",
    ]
    for pts in LINES:
        out += [
            "    <path",
            '        android:fillColor="#00000000"',
            f'        android:strokeColor="{color}"',
            f'        android:strokeWidth="{W * k:.2f}"',
            '        android:strokeLineCap="round"',
            '        android:strokeLineJoin="round"',
            f'        android:pathData="{line_path(pts, f)}" />',
        ]
    out.append("</vector>")
    return "\n".join(out) + "\n"


def write_vectors():
    launcher = vector_xml(108, lambda p: p, 1.0, RUNNER)
    (RES / "drawable" / "ic_launcher_foreground.xml").write_text(launcher, encoding="utf-8")

    # 알림 아이콘: 사람 전체를 24×24 한가운데 20×20 안에 맞춘다
    discs = [(p, W / 2) for pts in LINES for p in pts] + [(p, W / 2) for p in TORSO] + [(HEAD[:2], HEAD[2])]
    x0 = min(p[0] - r for p, r in discs)
    x1 = max(p[0] + r for p, r in discs)
    y0 = min(p[1] - r for p, r in discs)
    y1 = max(p[1] + r for p, r in discs)
    k = 20 / max(x1 - x0, y1 - y0)
    ox, oy = 12 - (x0 + x1) / 2 * k, 12 - (y0 + y1) / 2 * k
    stat = vector_xml(24, lambda p: (ox + p[0] * k, oy + p[1] * k), k, "#FFFFFFFF")
    (RES / "drawable" / "ic_stat_run.xml").write_text(stat, encoding="utf-8")


# ── 미리보기 (PIL, 크게 그린 뒤 줄임: 선 = 정확한 사각형 + 양 끝 원) ──
def render(size=108, scale=8):
    im = Image.new("RGBA", (size * scale, size * scale), BACKGROUND)
    d = ImageDraw.Draw(im)

    def disc(c, r):
        d.ellipse([(c[0] - r) * scale, (c[1] - r) * scale, (c[0] + r) * scale, (c[1] + r) * scale], fill=RUNNER)

    def seg(a, b):
        length = math.dist(a, b) or 1.0
        nx, ny = -(b[1] - a[1]) / length * W / 2, (b[0] - a[0]) / length * W / 2
        quad = [(a[0] + nx, a[1] + ny), (b[0] + nx, b[1] + ny), (b[0] - nx, b[1] - ny), (a[0] - nx, a[1] - ny)]
        d.polygon([(x * scale, y * scale) for x, y in quad], fill=RUNNER)

    d.polygon([(x * scale, y * scale) for x, y in TORSO], fill=RUNNER)
    for path in [TORSO + [TORSO[0]]] + LINES:
        for a, b in zip(path, path[1:]):
            seg(a, b)
        for p in path:
            disc(p, W / 2)
    disc(HEAD[:2], HEAD[2])
    return im


def preview():
    cell = 216
    base = render().resize((cell, cell), Image.LANCZOS)
    sheet = Image.new("RGBA", (cell * 3 + 40, cell + 40), (251, 248, 255, 255))
    for i, kind in enumerate(("circle", "squircle", "square")):
        mask = Image.new("L", base.size, 0)
        md = ImageDraw.Draw(mask)
        if kind == "circle":
            md.ellipse([0, 0, cell - 1, cell - 1], fill=255)
        elif kind == "squircle":
            md.rounded_rectangle([0, 0, cell - 1, cell - 1], radius=int(cell * 0.30), fill=255)
        else:
            md.rectangle([0, 0, cell, cell], fill=255)
        tile = Image.new("RGBA", base.size, (0, 0, 0, 0))
        tile.paste(base, (0, 0), mask)
        sheet.alpha_composite(tile, (20 + i * cell, 20))
    PREVIEW.parent.mkdir(parents=True, exist_ok=True)
    sheet.convert("RGB").save(PREVIEW, optimize=True)


def main():
    write_vectors()
    preview()
    print("ic_launcher_foreground.xml, ic_stat_run.xml, docs/images/app_icon.png")


if __name__ == "__main__":
    main()
