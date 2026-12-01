#!/usr/bin/env python3
"""
RunQuest 앱 아이콘: 달리는 사람 픽토그램 (직접 그림).

한 가지 도형(머리 + 몸통·팔·다리 선, 관절 길이·각도로 정한 자세)에서 아래를 모두 만든다.
  - app/src/main/res/drawable/ic_launcher_foreground.xml  (적응형 아이콘 앞면, 108dp, 안전 영역 66dp 안)
  - app/src/main/res/drawable/ic_stat_run.xml             (러닝 알림 작은 아이콘, 24dp, 흰색 한 가지 색)
  - docs/images/app_icon.png                              (문서용 미리보기: 원형·둥근 사각 마스크)

배경색은 res/values/colors.xml 의 ic_launcher_background (#3D2A7A).

사용법:
    python3 tools/app_icon.py

필요: Pillow
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
PREVIEW = ROOT / "docs" / "images" / "app_icon.png"

BACKGROUND = "#3D2A7A"
RUNNER = "#F2B33D"   # 금색 (앱의 보상 색)
SPEED = "#B69CFF"    # 연보라 (속도선, 지금은 쓰지 않음)

# ── 도형: 관절 길이·각도로 자세를 정해(순방향 계산) 팔다리 길이가 고르게 한다 ──
# 각도는 화면 기준(오른쪽 0°, 아래 +90°), 길이 단위는 임의(아래에서 안전 영역에 맞춰 늘린다)
import math


def _step(p, deg, length):
    r = math.radians(deg)
    return (p[0] + math.cos(r) * length, p[1] + math.sin(r) * length)


_HIP = (0.0, 0.0)
_SHOULDER = _step(_HIP, -68, 19.5)          # 몸통: 앞으로 22° 숙임, 팔도 여기서 나온다
_ARM_ROOT = _SHOULDER
_HEAD_C = _step(_HIP, -68, 31.5)            # 머리: 몸통 연장선 위, 목 자리만큼 띄움
_HEAD_R = 6.4
_F_ELBOW = _step(_ARM_ROOT, 28, 11)         # 앞팔: 위팔은 앞아래로
_F_HAND = _step(_F_ELBOW, -62, 10)          #       아래팔은 앞위로 (직각)
_B_ELBOW = _step(_ARM_ROOT, 148, 10.5)      # 뒤팔: 위팔은 뒤아래로
_B_HAND = _step(_B_ELBOW, 188, 9.5)         #       아래팔은 뒤로 뻗음
_F_KNEE = _step(_HIP, 15, 14.5)             # 앞다리: 무릎을 앞으로 들고
_F_FOOT = _step(_F_KNEE, 100, 14)           #         정강이는 거의 수직
_B_KNEE = _step(_HIP, 122, 14.5)            # 뒤다리: 허벅지는 뒤아래로
_B_FOOT = _step(_B_KNEE, 195, 13.5)         #         정강이는 뒤로 차올림
_STROKE = 6.6

_RAW_LINES = [
    [_HIP, _SHOULDER],
    [_ARM_ROOT, _F_ELBOW, _F_HAND],
    [_ARM_ROOT, _B_ELBOW, _B_HAND],
    [_HIP, _F_KNEE, _F_FOOT],
    [_HIP, _B_KNEE, _B_FOOT],
]


def _fit(radius=32.5, center=(54.0, 54.0)):
    """도형 전체(선 두께 포함)가 중심 반지름 radius 원 안에 들도록 배율·위치를 정한다 (적응형 아이콘 안전 영역 33)."""
    pts = [p for line in _RAW_LINES for p in line]
    xs = [p[0] for p in pts] + [_HEAD_C[0] - _HEAD_R, _HEAD_C[0] + _HEAD_R]
    ys = [p[1] for p in pts] + [_HEAD_C[1] - _HEAD_R]
    mid = ((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2)
    best = 0.0
    for k in [i / 1000 for i in range(500, 3000)]:
        def far(p, extra):
            return math.hypot((p[0] - mid[0]) * k, (p[1] - mid[1]) * k) + extra * k
        worst = max([far(p, _STROKE / 2) for p in pts] + [far(_HEAD_C, _HEAD_R)])
        if worst <= radius:
            best = k
    def f(p):
        return (center[0] + (p[0] - mid[0]) * best, center[1] + (p[1] - mid[1]) * best)
    return best, f


_K, _F = _fit()
STROKE = _STROKE * _K
HEAD = (*_F(_HEAD_C), _HEAD_R * _K)  # 중심 x, y, 반지름
LINES = [[_F(p) for p in line] for line in _RAW_LINES]
SPEED_LINES = []
SPEED_STROKE = 3.4


def circle_path(cx, cy, r):
    return f"M{cx - r:.2f},{cy:.2f} a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0 a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0"


def line_path(pts, f=lambda p: p):
    q = [f(p) for p in pts]
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in q)


def vector_xml(size_dp, viewport, f, stroke, color_runner, speed=None, speed_stroke=0.0):
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        f'    android:width="{size_dp}dp"',
        f'    android:height="{size_dp}dp"',
        f'    android:viewportWidth="{viewport}"',
        f'    android:viewportHeight="{viewport}">',
    ]
    if speed:
        out.append("    <!-- 속도선 -->")
        for pts in SPEED_LINES:
            out += [
                "    <path",
                '        android:fillColor="#00000000"',
                f'        android:strokeColor="{speed}"',
                f'        android:strokeWidth="{speed_stroke:.2f}"',
                '        android:strokeLineCap="round"',
                '        android:strokeLineJoin="round"',
                f'        android:pathData="{line_path(pts, f)}" />',
            ]
    out.append("    <!-- 달리는 사람: 머리 -->")
    cx, cy = f(HEAD[:2])
    out += [
        "    <path",
        f'        android:fillColor="{color_runner}"',
        f'        android:pathData="{circle_path(cx, cy, HEAD[2] * (f((1, 0))[0] - f((0, 0))[0]))}" />',
        "    <!-- 몸통·팔·다리 -->",
    ]
    for pts in LINES:
        out += [
            "    <path",
            '        android:fillColor="#00000000"',
            f'        android:strokeColor="{color_runner}"',
            f'        android:strokeWidth="{stroke:.2f}"',
            '        android:strokeLineCap="round"',
            '        android:strokeLineJoin="round"',
            f'        android:pathData="{line_path(pts, f)}" />',
        ]
    out.append("</vector>")
    return "\n".join(out) + "\n"


def write_vectors():
    launcher = vector_xml(108, 108, lambda p: p, STROKE, RUNNER, SPEED if SPEED_LINES else None, SPEED_STROKE)
    (RES / "drawable" / "ic_launcher_foreground.xml").write_text(launcher, encoding="utf-8")

    # 알림 아이콘: 사람(속도선 제외)을 24×24 한가운데 20×20 안에 맞춘다 (원래 높이 약 60)
    span = max(max(p[1] for l in LINES for p in l), HEAD[1]) - (HEAD[1] - HEAD[2])
    scale = 19 / (span + STROKE)
    xs = [p[0] for pts in LINES for p in pts] + [HEAD[0]]
    ys = [p[1] for pts in LINES for p in pts] + [HEAD[1] - HEAD[2]]
    ox = 12 - (min(xs) + max(xs)) / 2 * scale
    oy = 12 - (min(ys) + max(ys)) / 2 * scale

    def f2(p):
        return (ox + p[0] * scale, oy + p[1] * scale)

    stat = vector_xml(24, 24, f2, STROKE * scale * 1.15, "#FFFFFFFF")
    (RES / "drawable" / "ic_stat_run.xml").write_text(stat, encoding="utf-8")


# ── 미리보기 (PIL, 4배 확대 후 줄임) ──
def render(size=108, scale=8, speed=True):
    s = size * scale
    im = Image.new("RGBA", (s, s), BACKGROUND)
    d = ImageDraw.Draw(im)

    def stroke_line(pts, w, color):
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            d.line([(x0 * scale, y0 * scale), (x1 * scale, y1 * scale)], fill=color, width=int(w * scale))
        for x, y in pts:
            r = w * scale / 2
            d.ellipse([x * scale - r, y * scale - r, x * scale + r, y * scale + r], fill=color)

    if speed:
        for pts in SPEED_LINES:
            stroke_line(pts, SPEED_STROKE, SPEED)
    for pts in LINES:
        stroke_line(pts, STROKE, RUNNER)
    cx, cy, r = HEAD
    d.ellipse([(cx - r) * scale, (cy - r) * scale, (cx + r) * scale, (cy + r) * scale], fill=RUNNER)
    return im


def preview():
    base = render()
    cell = 216
    sheet = Image.new("RGBA", (cell * 3 + 40, cell + 40), (251, 248, 255, 255))
    base = base.resize((cell, cell), Image.LANCZOS)

    def masked(kind):
        mask = Image.new("L", base.size, 0)
        md = ImageDraw.Draw(mask)
        if kind == "circle":
            md.ellipse([0, 0, cell - 1, cell - 1], fill=255)
        elif kind == "squircle":
            md.rounded_rectangle([0, 0, cell - 1, cell - 1], radius=int(cell * 0.30), fill=255)
        else:
            md.rectangle([0, 0, cell, cell], fill=255)
        out = Image.new("RGBA", base.size, (0, 0, 0, 0))
        out.paste(base, (0, 0), mask)
        return out

    for i, kind in enumerate(("circle", "squircle", "square")):
        sheet.alpha_composite(masked(kind), (20 + i * cell, 20))
    PREVIEW.parent.mkdir(parents=True, exist_ok=True)
    sheet.convert("RGB").save(PREVIEW, optimize=True)


def main():
    write_vectors()
    preview()
    print("ic_launcher_foreground.xml, ic_stat_run.xml, docs/images/app_icon.png")


if __name__ == "__main__":
    main()
