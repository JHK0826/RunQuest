"""
RunQuest 최종 결과 보고서(DOCX) 생성 스크립트.

학과 양식(프로젝트 최종 결과 보고서)의 장·항목 순서를 그대로 따르고, 탭으로 줄 맞춘 칸은 실제 표로 만든다.
노란색으로 칠한 부분은 실기기 테스트 결과 등 아직 정해지지 않아 직접 확인·기입할 곳이다.

실행:  python3 docs/report/build_report.py   (python-docx, Pillow 필요)
결과:  docs/report/RunQuest_최종결과보고서.docx  → 한글에서 열어 HWPX/PDF 로 저장할 수 있다.
"""
import re
from pathlib import Path

from docx import Document
from docx.enum.section import WD_ORIENT
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_COLOR_INDEX
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs" / "report" / "RunQuest_최종결과보고서.docx"
SHOTS = ROOT / "docs" / "screenshots"
IMG_DIR = ROOT / "docs" / "report" / "images"

FONT = "맑은 고딕"
TODO = re.compile(r"\{\{(.*?)\}\}")  # {{...}} = 노란색 표시(직접 확인·기입)


# ───────────────────────── 서식 도우미 ─────────────────────────
def set_font(run, size=None, bold=None, color=None):
    run.font.name = FONT
    rpr = run._element.get_or_add_rPr()
    fonts = rpr.find(qn("w:rFonts"))
    if fonts is None:
        fonts = OxmlElement("w:rFonts")
        rpr.append(fonts)
    for attr in ("w:ascii", "w:hAnsi", "w:eastAsia", "w:cs"):
        fonts.set(qn(attr), FONT)
    if size:
        run.font.size = Pt(size)
    if bold is not None:
        run.font.bold = bold
    if color:
        run.font.color.rgb = RGBColor.from_string(color)


def add_text(paragraph, text, size=10, bold=False):
    """{{...}} 부분은 노란색 형광으로 칠한다."""
    pos = 0
    for m in TODO.finditer(text):
        if m.start() > pos:
            set_font(paragraph.add_run(text[pos:m.start()]), size, bold)
        filler = m.group(1) if m.group(1).strip() else "　　　"  # 빈 칸도 눈에 띄게
        r = paragraph.add_run(filler)
        set_font(r, size, bold)
        r.font.highlight_color = WD_COLOR_INDEX.YELLOW
        pos = m.end()
    if pos < len(text):
        set_font(paragraph.add_run(text[pos:]), size, bold)


def para(doc, text="", size=10, bold=False, align=None, space_after=4, indent=None):
    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(space_after)
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.line_spacing = 1.25
    if indent is not None:
        p.paragraph_format.left_indent = Cm(indent)
    if align:
        p.alignment = align
    add_text(p, text, size, bold)
    return p


def heading(doc, text, level):
    size = {0: 18, 1: 14, 2: 12}[level]
    p = doc.add_paragraph(style=f"Heading {level}" if level else "Title")
    p.paragraph_format.space_before = Pt(14 if level == 1 else 8)
    p.paragraph_format.space_after = Pt(6)
    if level == 0:
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    set_font(p.add_run(text), size, True, "000000")
    return p


def bullet(doc, label, text, mark="■"):
    p = para(doc, "", indent=0.3)
    add_text(p, f"{mark} {label}", 10, True)
    if text:
        add_text(p, f": {text}", 10)
    return p


def shade(cell, fill):
    tcpr = cell._element.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    tcpr.append(shd)


def cell_text(cell, text, size=9, bold=False, center=False):
    cell.text = ""
    lines = text.split("\n")
    for i, line in enumerate(lines):
        p = cell.paragraphs[0] if i == 0 else cell.add_paragraph()
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing = 1.15
        if center:
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        add_text(p, line, size, bold)
    cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER


def set_widths(t, widths):
    """열 너비를 표 전체 너비(tblW)·격자(gridCol)·각 칸(tcW)에 모두 지정한다 (한 곳만 주면 무시하는 프로그램이 있다)."""
    t.autofit = False  # tblLayout = fixed
    tblw = t._tbl.tblPr.find(qn("w:tblW"))
    if tblw is not None:
        tblw.set(qn("w:type"), "dxa")
        tblw.set(qn("w:w"), str(int(sum(Cm(w).twips for w in widths))))
    for gc, w in zip(t._tbl.tblGrid.findall(qn("w:gridCol")), widths):
        gc.set(qn("w:w"), str(int(Cm(w).twips)))
    for row in t.rows:
        for i, w in enumerate(widths):
            row.cells[i].width = Cm(w)


def keep_row_together(row):
    trpr = row._tr.get_or_add_trPr()
    cs = OxmlElement("w:cantSplit")
    cs.set(qn("w:val"), "true")
    trpr.append(cs)


def table(doc, headers, rows, widths, center_cols=(), header_fill="D9D9D9", first_col_fill=None):
    t = doc.add_table(rows=1 + len(rows), cols=len(headers))
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.autofit = False
    for i, h in enumerate(headers):
        c = t.rows[0].cells[i]
        cell_text(c, h, 9, True, True)
        shade(c, header_fill)
    for r, row in enumerate(rows, start=1):
        keep_row_together(t.rows[r])
        for i, v in enumerate(row):
            c = t.rows[r].cells[i]
            cell_text(c, v, 9, bold=(i == 0 and first_col_fill is not None), center=i in center_cols)
            if i == 0 and first_col_fill:
                shade(c, first_col_fill)
    set_widths(t, widths)
    # 머리글 행은 페이지가 넘어가도 반복
    trpr = t.rows[0]._tr.get_or_add_trPr()
    th = OxmlElement("w:tblHeader")
    th.set(qn("w:val"), "true")
    trpr.append(th)
    doc.add_paragraph().paragraph_format.space_after = Pt(2)
    return t


def note(doc, text):
    para(doc, text, size=9, space_after=6)


# ───────────────────────── 화면 캡처 준비 ─────────────────────────
SCREENS = [
    ("17_consent", "시작 동의"),
    ("01_login", "로그인"),
    ("15_character_creation", "캐릭터 만들기(직업·외형)"),
    ("22_tab_bar", "러닝 대기·하단 두 줄 탭"),
    ("04_run_active", "러닝 중"),
    ("05_reward", "보상 창"),
    ("10_run_detail", "기록 상세(구간)"),
    ("09_history", "기록·통계·최고 기록"),
    ("06_character", "캐릭터(마이페이지)"),
    ("11_inventory", "인벤토리"),
    ("19_synthesis", "장비 합성"),
    ("07_quests", "퀘스트·업적"),
    ("21_dungeon", "일일 던전"),
    ("24_dungeon_battle", "던전 전투 연출"),
    ("20_raid", "주간 월드보스"),
    ("08_ranking", "랭킹(5종 × 직업)"),
]

# 실기기 캡처 (갤럭시 S26, 2026-12-03). 위쪽 상태바(시간·와이파이)와 아래쪽 시스템 버튼 줄은 잘라서 저장했다.
DEVICE_SCREENS = [
    ("device/01_run_active.jpg", "러닝 중(지도·GPS 상태)"),
    ("device/02_reward.jpg", "보상 창(레벨 업·새 기록)"),
    ("device/03_run_detail.jpg", "기록 상세(경로·보상)"),
    ("device/04_run_splits.jpg", "기록 상세(1km 구간)"),
    ("device/05_history.jpg", "기록·주간 거리·최고 기록"),
    ("device/06_character.jpg", "캐릭터(마이페이지)"),
    ("device/07_inventory.jpg", "인벤토리"),
    ("device/08_quests.jpg", "일일 퀘스트"),
]
# Firebase 콘솔 캡처 (관리자 작업 화면). 브라우저 주소창·왼쪽 메뉴는 잘랐고, 사용자 목록의 이메일·UID는 가렸다.
CONSOLE_SCREENS = [
    ("console/01_auth_users.png", 14.5, "Authentication 사용자: Google 로그인 가입자 확인, 계정 메뉴의 계정 사용 중지·삭제 (이메일·사용자 UID는 가림)"),
    ("console/02_auth_sign_in.png", 14.5, "Authentication 로그인 방법: Google 제공업체 사용 설정됨"),
    ("console/03_firestore_data.png", 16.0, "Firestore 데이터: 컬렉션 5개와 랭킹 보드(거리 일·주·월, 레벨, 전투력 × 전체·직업별). 비정상 기록은 여기서 지운다"),
    ("console/04_firestore_rules.png", 12.0, "Firestore 보안 규칙: 게시 기록(현재 12월 1일 게시본)과 저장소의 firestore.rules 내용"),
]
DEVICE_NOTE = ("※ 러닝 중 화면 아래쪽 붉은 글씨는 GPS 필터 결과다(정확도가 낮거나 튀는 좌표 3,690개를 버리고, 비정상 속도 구간 69,545m와 "
               "걸음 없는 이동 192m를 거리에서 뺐다). 이 기록의 2km 구간 2'03\"(최고 1km로 저장됨)은 사람이 달릴 수 없는 페이스로, "
               "GPS 신호가 약한 동안 자동 일시정지되어 그 시간은 운동 시간에서 빠졌는데, 신호가 돌아왔을 때 그사이 이동한 거리는 더해져서 생긴 결함이다(4.3의 11번). 고친 v0.6.2에서는 이미 저장된 이 기록의 2'03\" 구간도 "
               "최고 기록에서 빠지고 구간 표에 'GPS 오류'로 표시된다.")


def prepare_image(name):
    """긴 화면은 휴대폰 한 화면 비율(약 9:19.5)로 위쪽만 잘라 쓴다. 확장자가 없으면 docs/screenshots 의 PNG."""
    IMG_DIR.mkdir(parents=True, exist_ok=True)
    src = SHOTS / (name if Path(name).suffix else f"{name}.png")
    out = IMG_DIR / (Path(name).with_suffix("").as_posix().replace("/", "_") + src.suffix)
    im = Image.open(src)
    w, h = im.size
    max_h = int(w * 19.5 / 9)
    if h > max_h:
        im = im.crop((0, 0, w, max_h))
    im.thumbnail((540, 1170))
    im.save(out, optimize=True, **({"quality": 90} if src.suffix == ".jpg" else {}))
    return out


def screenshot_grid(doc, items, per_row=4, width_cm=3.6):
    rows = (len(items) + per_row - 1) // per_row
    t = doc.add_table(rows=rows, cols=per_row)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    set_widths(t, [4.2] * per_row)
    for r in range(rows):
        keep_row_together(t.rows[r])
    for idx, (name, caption) in enumerate(items):
        r, c = divmod(idx, per_row)
        cell = t.rows[r].cells[c]
        pic = cell.paragraphs[0]
        pic.alignment = WD_ALIGN_PARAGRAPH.CENTER
        pic.paragraph_format.space_after = Pt(1)
        pic.add_run().add_picture(str(prepare_image(name)), width=Cm(width_cm))
        cap = cell.add_paragraph()
        cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
        cap.paragraph_format.space_after = Pt(6)
        add_text(cap, caption, 8)
    doc.add_paragraph().paragraph_format.space_after = Pt(2)


def wide_shots(doc, items):
    """가로로 긴 화면(콘솔 캡처)은 한 줄에 한 장씩, 원본 해상도에 옅은 테두리를 둘러 넣는다."""
    from PIL import ImageOps
    IMG_DIR.mkdir(parents=True, exist_ok=True)
    for name, width_cm, caption in items:
        out = IMG_DIR / Path(name).name
        ImageOps.expand(Image.open(SHOTS / name).convert("RGB"), border=2, fill=(200, 200, 200)).save(out, optimize=True)
        pic = doc.add_paragraph()
        pic.alignment = WD_ALIGN_PARAGRAPH.CENTER
        pic.paragraph_format.space_after = Pt(1)
        pic.paragraph_format.keep_with_next = True
        pic.add_run().add_picture(str(out), width=Cm(width_cm))
        cap = doc.add_paragraph()
        cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
        cap.paragraph_format.space_after = Pt(8)
        add_text(cap, caption, 8)


def code_stats():
    """보고서의 참고 지표: Kotlin 파일·줄 수와 커밋 수 (생성할 때마다 저장소에서 다시 센다)."""
    import subprocess

    def count(folder):
        files = list((ROOT / folder).rglob("*.kt"))
        return len(files), sum(len(f.read_text(encoding="utf-8").splitlines()) for f in files)

    mf, ml = count("app/src/main")
    tf, tl = count("app/src/test")
    commits = subprocess.run(["git", "-C", str(ROOT), "rev-list", "--count", "HEAD"],
                             capture_output=True, text=True).stdout.strip() or "?"
    return {"files": mf + tf, "lines": ml + tl, "main": ml, "test": tl, "commits": commits}


# ───────────────────────── 본문 ─────────────────────────
def build():
    doc = Document()
    sec = doc.sections[0]
    sec.orientation = WD_ORIENT.PORTRAIT
    sec.page_width, sec.page_height = Cm(21.0), Cm(29.7)
    for side in ("left_margin", "right_margin"):
        setattr(sec, side, Cm(2.0))
    sec.top_margin, sec.bottom_margin = Cm(2.0), Cm(2.0)
    normal = doc.styles["Normal"]
    normal.font.name = FONT
    normal.font.size = Pt(10)
    normal.element.get_or_add_rPr()
    normal.element.rPr.get_or_add_rFonts().set(qn("w:eastAsia"), FONT)

    heading(doc, "프로젝트 최종 결과 보고서", 0)
    para(doc, "RunQuest — GPS 기반 RPG형 게이미피케이션 러닝 애플리케이션", 11, True, WD_ALIGN_PARAGRAPH.CENTER)
    para(doc, "정보통신학과 4학년 202114300 강지훈 · 네트워크응용프로젝트 · 제출일 2026. 12. 3.", 9,
         align=WD_ALIGN_PARAGRAPH.CENTER, space_after=10)

    # 1. 프로젝트 개요
    heading(doc, "1. 프로젝트 개요", 1)
    table(doc, ["구분", "내용"], [
        ["프로젝트명", "GPS 기반 RPG형 게이미피케이션 러닝 어플리케이션 개발\n(Development of a GPS-Based RPG-Style Gamified Running Application)"],
        ["앱 서비스명", "RunQuest (런퀘스트)"],
        ["개발 목적", "GPS로 측정한 러닝 거리·속도를 경험치로 바꿔 가상 캐릭터를 성장시키는 보상 구조로, "
                   "혼자 달리는 운동의 지루함을 줄이고 꾸준한 러닝 습관 형성을 돕는다."],
        ["개발 기간", "2026년 10월 21일 ~ 2026년 12월 3일 (수행계획서 제출일 ~ 최종 보고서 제출일)"],
        ["개발 플랫폼", "Android (Android 8.0 이상, 대상 버전 Android 15)  ※ iOS 해당 없음"],
        ["개발 방식", "Native (Kotlin, Jetpack Compose)"],
        ["현재 진행 상태", "개발 완료 / 테스트 완료(자동 테스트 235개 통과, 테스트 케이스 73개 중 68개 정상: 실기기 42·가상 26, 미실시 5) / 배포 완료(GitHub Releases v0.6.2 정식 서명 APK)\n"
                     "※ 플레이스토어 정식 출시는 향후 추진 (7장)"],
    ], [3.2, 13.8], first_col_fill="F2F2F2")

    heading(doc, "1.1 개발 추진 배경", 2)
    bullet(doc, "프로젝트 추진 배경",
           "러닝에 대한 관심은 크게 높아졌지만, 혼자 달리는 운동의 특성상 지루함과 동기 부족으로 중도에 포기하는 사람이 많다. "
           "스마트폰에 내장된 GPS로 달린 거리와 속도를 측정하고 롤플레잉 게임의 성장 요소를 결합하면, 달린 만큼 캐릭터가 강해지는 "
           "보상 구조로 운동에 재미를 더하고 지속적인 동기를 줄 수 있다.", "•")
    bullet(doc, "기존 시스템의 문제점",
           "기존 러닝 앱은 거리·페이스 같은 기록 확인 중심이라, 기록을 쌓는 것 외에 꾸준히 달릴 이유를 주는 장치가 약하다. "
           "또한 GPS 오차나 자전거·차량 이동이 기록에 그대로 섞이면 기록과 보상의 신뢰성이 떨어진다.", "•")
    bullet(doc, "모바일 앱 개발 필요성",
           "러닝은 휴대폰을 지닌 채 이동하며 하는 운동이므로 별도 장비 없이 스마트폰의 GPS·걸음 센서로 측정하는 모바일 앱이 가장 적합하다. "
           "화면이 꺼진 상태에서도 기록을 이어 가려면 백그라운드 위치 추적(Foreground Service)을 쓰는 네이티브 앱이 필요하다.", "•")

    heading(doc, "1.2 개발 목표", 2)
    bullet(doc, "사용자 편의성 향상", "화면을 보지 않아도 되도록 화면 꺼짐 상태 기록, 자동 일시정지, 1km·목표 음성 안내 제공")
    bullet(doc, "서비스 접근성 및 활용성 확대", "장비·비용 없이 스마트폰만으로 사용, 로그인 없이 쓰는 로컬 모드, 라이트·다크 테마와 색 대비(WCAG) 준수")
    bullet(doc, "업무 프로세스 디지털화", "운동 기록을 GPS로 자동 측정·저장하고 1km 구간, 주간·월간 통계, 최고 기록으로 자동 정리")
    bullet(doc, "시스템 운영 효율성 개선", "서버를 직접 운영하지 않는 Firebase(BaaS) 구조, GitHub Actions 자동 빌드·테스트·릴리스")
    bullet(doc, "기타", "경험치·레벨·퀘스트·아이템 보상으로 운동 지속 동기 부여, 부정 사용 방지 필터로 공정한 기록·보상")

    # 2. 앱 개발 범위 및 주요 기능
    heading(doc, "2. 앱 개발 범위 및 주요 기능", 1)
    heading(doc, "2.1 개발 범위", 2)
    table(doc, ["구분", "개발 내용", "개발 여부", "비고"], [
        ["기획", "요구사항 분석 및 기능 정의", "완료", "수행계획서, 요구사항 정의서(계획 14개 + 추가 24개)"],
        ["디자인", "UI/UX 화면 설계 및 디자인", "완료", "Material 3, 라이트·다크 테마, 색 대비 자동 검사, 직접 그린 픽셀 아트(캐릭터·아이템·보스 6종·관문)"],
        ["프론트엔드", "모바일 앱 화면 및 기능 개발", "완료", "Kotlin·Jetpack Compose, 화면 26종(하단 두 줄 8탭)"],
        ["백엔드", "서버 및 API 개발", "완료", "자체 서버 대신 Firebase(BaaS): Authentication, Cloud Firestore, 보안 규칙"],
        ["데이터베이스", "데이터 구조 및 DB 구축", "완료", "기기: Room(SQLite) v8, 10개 테이블 / 클라우드: Firestore"],
        ["관리자 시스템", "관리자 페이지 개발", "해당 없음", "개인 운동 앱으로 계획 범위 외. Firebase 콘솔로 운영, 관리자 웹은 향후 과제"],
        ["테스트", "기능 및 통합 테스트", "완료", "자동 테스트 235개(CI, 가상 테스트 32개 포함), Firestore 보안 규칙 테스트 21가지, 테스트 케이스 73개 항목(실기기·가상)"],
        ["배포", "앱스토어 및 플레이스토어 등록", "부분 완료", "GitHub Releases 정식 서명 APK 배포(v0.6.2). 플레이스토어는 향후 추진, iOS 해당 없음"],
    ], [2.6, 4.4, 2.0, 8.0], center_cols=(2,), first_col_fill="F2F2F2")

    heading(doc, "2.2 주요 기능 개발 결과", 2)
    table(doc, ["번호", "기능명", "주요 기능 설명", "개발 결과", "비고"], [
        ["1", "회원가입 및 로그인", "시작 동의(필수 3·선택 1, 만 14세 이상), Google 계정 로그인(Firebase Authentication), 첫 설정(닉네임, 기기·클라우드 데이터 선택, 개인정보 선택)", "완료", "로그인 없이 쓰는 로컬 전용 모드 지원"],
        ["2", "메인 화면", "하단 두 줄 8탭(러닝·캐릭터·인벤토리·전투 / 퀘스트·기록·소셜·설정), 러닝 대기·진행 화면(지도, 실시간 기록)", "완료", ""],
        ["3", "사용자 관리", "닉네임·신체 정보 조회·수정, 개인정보 설정, 로그아웃, 계정 삭제", "완료", ""],
        ["4", "핵심 서비스 기능", "GPS 러닝 기록(백그라운드), 부정 사용 방지 필터, 경험치·레벨·칭호, 캐릭터 만들기(직업 6종·외형)와 직업별 능력치·전투력, 퀘스트·업적, 지도 경로, 일일 던전(입장·관문 돌파 연출)·주간 월드보스(전체 사용자 협동, 순위 보상)", "완료", "수행계획서 1~5단계 + 직업·캐릭터·전투 확장"],
        ["5", "알림 기능", "러닝 중 상태 알림(일시정지·재개 버튼), 강제 종료 복구 알림, 음성 안내(1km·목표·자동 일시정지·아이템)", "부분 완료", "서버 푸시(FCM)는 향후 과제"],
        ["6", "관리자 기능", "사용자 및 서비스 관리", "해당 없음", "Firebase 콘솔에서 사용자·랭킹 데이터 조회·삭제 (3.3 콘솔 캡처)"],
        ["7", "기타 기능", "칼로리·BMI·기초대사량, 골드·아이템(6부위, 강화·판매·수식어·잠금·일괄 판매·정렬·합성·추가 옵션), 러닝 목표, 주간·월간 통계·최고 기록, 친구, 랭킹 5종(월간·주간·일간 거리·전투력·레벨) × 직업별, 캐릭터 여러 개(최대 6), 강제 종료 복구, 라이트·다크 테마", "완료", "계획 외 추가 기능"],
    ], [1.2, 2.8, 7.6, 1.8, 3.6], center_cols=(0, 3))

    # 3. 개발 진행 및 수행 결과
    heading(doc, "3. 개발 진행 및 수행 결과", 1)
    heading(doc, "3.1 단계별 개발 실적", 2)
    table(doc, ["개발 단계", "주요 수행 내용", "계획 기간", "수행 결과"], [
        ["1단계\n기획 및 개발환경 구축", "요구사항 정리, Android Studio·Kotlin·Compose 프로젝트 구성, 위치 권한 처리, 현재 좌표 표시", "~2026.10.21", "완료"],
        ["2단계\n기본 기록 측정", "러닝 시작·일시정지·재개·종료, 거리(하버사인)·시간·페이스 측정", "2026.10", "완료"],
        ["3단계\n백그라운드·DB 구축", "Foreground Service 백그라운드 추적, Room 기록 저장, 기록 목록·상세 화면", "2026.10", "완료"],
        ["4단계\n게임화 및 레벨 디자인", "경험치(거리×페이스 배율)·레벨·칭호, 직업별 능력치·세부 스테이터스·전투력·패시브, 부정 사용 방지 필터, 단위 테스트", "2026.11", "완료"],
        ["5단계\nUI/UX 및 부가기능", "캐릭터 만들기(직업·외형)·캐릭터 화면(직접 그린 픽셀 아트·달리기 애니메이션), 퀘스트·업적, 지도 경로(OpenStreetMap)\n추가: 칼로리, 골드·아이템, 계정·동기화·랭킹, 목표·통계, 테마, 캐릭터 여러 개", "2026.11", "완료"],
        ["6단계\n테스트 및 보고서", "자동 테스트 235개·CI, 실기기·가상 테스트, 버그 수정(Google 로그인, GPS 경로 다듬기, GPS 끊김 뒤 구간 페이스), 정식 서명 릴리스(v0.4.0~v0.6.2), 보고서·발표 자료\n추가: 시작 동의, 장비 수식어·합성·추가 옵션, 일일 던전·주간 월드보스, 랭킹 5종, 하단 두 줄 탭, 보스 픽셀 아트", "2026.12", "완료 (12/3)"],
    ], [3.6, 9.0, 2.0, 2.4], center_cols=(2, 3), first_col_fill="F2F2F2")

    heading(doc, "3.2 개발 환경 및 기술 사양", 2)
    table(doc, ["구분", "적용 기술 및 사양"], [
        ["Android 개발 환경", "Android Studio, compileSdk·targetSdk 35(Android 15), minSdk 26(Android 8.0), AGP 8.7.3, Gradle 8.14.3, JDK 17"],
        ["iOS 개발 환경", "해당 없음 (Android 전용)"],
        ["개발 언어", "Kotlin 2.0.21"],
        ["개발 프레임워크", "Jetpack Compose(BOM 2024.12.01, Material 3), Navigation Compose 2.8.5, MVVM(ViewModel·StateFlow·Coroutines 1.9.0), "
                       "Room 2.6.1(KSP), Fused Location Provider(Play services location 21.3.0), osmdroid 6.1.20(OpenStreetMap)"],
        ["서버 환경", "Firebase(BaaS, 서버리스): Authentication(Google 로그인), Cloud Firestore(리전 asia-northeast3 서울), Firebase BoM 33.7.0"],
        ["데이터베이스", "기기: Room(SQLite) DB v8 · 10개 테이블 / 클라우드: Cloud Firestore(문서형 NoSQL, 랭킹·월드보스 집계 쿼리), 오프라인 캐시"],
        ["API 연동 방식", "Firebase Android SDK(Firestore·Auth), Credential Manager 1.3.0(Google ID 토큰), OpenStreetMap 타일(HTTPS), "
                       "Android 위치·걸음 센서·TextToSpeech API"],
        ["클라우드 및 인프라", "Firebase(Google Cloud), GitHub(저장소·Releases), GitHub Actions(CI: 빌드·테스트 / CD: 릴리스 APK 빌드·서명·배포)"],
        ["보안 및 인증 방식", "Google OAuth 2.0 + Firebase Authentication, Firestore 보안 규칙(본인 데이터만 읽기·쓰기, 값 범위 검사), "
                         "릴리스 APK 정식 서명(RSA 4096), 모의 위치 차단, 개인정보 선택 설정, 자동 백업 범위 제한"],
        ["형상관리 도구", "Git, GitHub(브랜치·Pull Request 13건), Semantic Versioning(v0.2.0 → v0.6.2), CHANGELOG"],
    ], [3.6, 13.4], first_col_fill="F2F2F2")

    heading(doc, "3.3 주요 화면 개발 결과", 2)
    table(doc, ["화면명", "주요 내용", "개발 상태", "첨부 이미지"], [
        ["로그인 화면", "시작 동의, Google 로그인, 첫 설정(닉네임·데이터 선택·개인정보)", "완료", "시작 동의, 로그인"],
        ["메인 화면", "하단 두 줄 8탭, 러닝 대기(목표 선택·현재 위치)·러닝 중(지도·실시간 기록·전리품)", "완료", "러닝 대기, 러닝 중"],
        ["상세 화면", "보상 창(경험치·퀘스트·새 기록), 기록 상세(경로·1km 구간·전리품·필터 결과)", "완료", "보상 창, 기록 상세"],
        ["마이페이지", "캐릭터 만들기·바꾸기·외형, 캐릭터(레벨·칭호·스테이터스·전투력·장비·신체 정보), 설정(테마·러닝·개인정보), 계정·친구", "완료", "캐릭터, 설정"],
        ["기록·퀘스트·인벤토리", "주간·월간 통계·최고 기록, 랭킹 5종 × 직업별, 퀘스트·업적, 장비 장착·강화·판매·잠금·일괄 판매·합성·추가 옵션", "완료", "기록, 랭킹, 퀘스트, 인벤토리, 합성"],
        ["전투 화면", "일일 던전(관문 트랙, 입장 → 전투 시작 → 관문 돌파 연출 → 결과), 주간 월드보스(총 피해·순위·보상), 보스 픽셀 아트 6종", "완료", "일일 던전, 던전 전투 연출, 월드보스"],
        ["관리자 화면", "해당 없음 — Firebase 콘솔(Authentication 사용자·로그인 방법, Firestore 데이터·보안 규칙)로 운영", "해당 없음", "콘솔 캡처 4장"],
    ], [3.2, 8.6, 2.0, 3.2], center_cols=(2,), first_col_fill="F2F2F2")
    note(doc, "※ 실기기 캡처 (갤럭시 S26 · Android 16, 2026-12-03 러닝 기록. 위쪽 상태바와 아래쪽 시스템 버튼 줄은 잘라냈다)")
    screenshot_grid(doc, DEVICE_SCREENS)
    note(doc, DEVICE_NOTE)
    note(doc, "※ 주요 화면 (자동 테스트로 렌더링한 화면으로, 실기기 캡처에 없는 화면도 포함한다. 테스트 환경에서는 지도 타일을 받지 않아 회색으로 보인다)")
    screenshot_grid(doc, SCREENS)
    note(doc, "※ 관리자 화면 대신 쓰는 Firebase 콘솔 (가입자 확인·계정 정지, 랭킹 데이터 조회·삭제, 보안 규칙 게시. 작업 방법은 배포 및 운영 매뉴얼 5·6장)")
    wide_shots(doc, CONSOLE_SCREENS)

    # 4. 앱 테스트 및 품질 검증 결과
    heading(doc, "4. 앱 테스트 및 품질 검증 결과", 1)
    para(doc, "자동 테스트(JUnit·Robolectric) 235개는 GitHub Actions CI가 모든 커밋에서 실행하며, 배포한 v0.6.2에서 모두 통과했다"
              "(배포 직전 한 번 실패한 화면 테스트는 앱이 아니라 테스트 코드의 대기 문제여서 고쳤다). "
              "테스트 케이스 73개 항목(docs/test-plan.md)은 갤럭시 S26(Android 16)에서 38개를 직접 수행해 모두 정상이었고, "
              "4개는 같은 내용을 확인한 다른 실기기 항목의 결과로 판정했다. 실기기로 하기 어려운 26개(아이템이 드롭되지 않은 인벤토리·합성, "
              "차량·자전거·모의 위치, 두 번째 기기 등)는 앱과 같은 코드를 PC에서 실행하는 가상 테스트(가상 GPS 경로, Robolectric Android 8.0~15 화면, "
              "Firestore 에뮬레이터 보안 규칙)로 대신해 모두 정상이었다. 실제 기기·환경이 꼭 필요한 5개는 미실시로 남겼다. "
              "실기기 캡처용 러닝(12/3)에서는 GPS 신호가 끊긴 뒤 구간 페이스가 실제보다 빠르게 계산되는 결함 1건을 새로 발견해 "
              "모의 실험으로 원인을 확인하고 고쳤다(4.3의 11번, v0.6.2에 반영).", 10)
    heading(doc, "4.1 테스트 수행 현황", 2)
    table(doc, ["테스트 구분", "테스트 내용", "테스트 결과", "비고"], [
        ["기능 테스트", "개별 기능 정상 작동 여부\n자동: 위치 필터·추적(GPS 끊김 포함)·경험치·퀘스트·아이템·합성·추가 옵션·던전·월드보스·랭킹·동의·칼로리·목표·통계·좌표 다듬기 등 132개(가상 9개 포함)\n테스트 케이스: 시작 동의·로그인~던전·월드보스·랭킹 F-01~F-32",
         "자동 132/132 정상\n실기기 26/26 정상\n가상 6/6 정상", "가상 6: 목표·1km 구간(가상 GPS), 인벤토리·합성·추가 옵션(아이템이 드롭되지 않아 앱 화면으로 가상 실행)"],
        ["통합 테스트", "앱과 서버 간 데이터 연동\n자동: 저장 트랜잭션·합성·던전 입장·월드보스 보상·DB 마이그레이션(v1→v8)·Firestore 변환 34개\n테스트 케이스: Firestore 업로드·랭킹·월드보스·복원·오프라인 I-01~I-10",
         "자동 34/34 정상\n실기기 4/4 정상\n가상 4/4 정상", "실기기 4는 I-07(지도) 판정 포함. 미실시 2: 오프라인 업로드(I-04), 랭킹 항목 삭제(I-06)"],
        ["UI 테스트", "화면 구성 및 사용자 동선\n자동: 화면 렌더링 30개(라이트·다크, 던전 전투 연출 포함)·색 대비·지도 그리기·픽셀 아트 13개\n테스트 케이스: 두 줄 탭 이동·다크 모드·지도·알림 U-01~U-07",
         "자동 43/43 정상\n실기기 7/7 정상", ""],
        ["호환성 테스트", "기기 및 OS별 호환성\n자동(가상): Android 8.0·11·14·15(API 26·30·34·35)에서 화면·러닝 서비스·권한 12개\n테스트 케이스: C-01~C-05",
         "자동 12/12 정상\n실기기 3/3 정상\n가상 2/2 정상", "주 기기 갤럭시 S26 · Android 16 결과로 C-01·C-04·C-05 판정, 두 번째 기기·최소 버전(C-02·C-03)은 가상"],
        ["성능 테스트", "앱 실행 및 응답 속도\n자동(가상): GPS 거리 오차율·2시간 러닝·기록 120개 3개\n테스트 케이스: P-01~P-05",
         "자동 3/3 정상\n실기기 1/1 정상\n가상 3/3 정상", "실행 2초 이내(P-02), 가상 GPS 거리 오차율 평균 2.0%(P-01). 미실시 1: 배터리(P-03)"],
        ["보안 테스트", "인증 및 데이터 보호\n자동: 모의 위치·차량·자전거 차단, 권한 4개 + Firestore 보안 규칙 21가지(에뮬레이터)\n테스트 케이스: S-01~S-07",
         "자동 4/4 정상\n규칙 21/21 정상\n실기기 1/1 정상\n가상 6/6 정상", "계정 분리(S-04) 실기기 정상, 보안 규칙(S-05·S-06)은 다른 사용자 데이터 거부·본인 허용 확인"],
        ["안정성 테스트", "비정상 종료 및 오류 발생 여부\n자동: 강제 종료 복구·저장 실패 4개 + GPS 약한 곳·끊긴 곳·무작위 입력 3개\n테스트 케이스: R-01~R-07",
         "자동 7/7 정상\n가상 5/5 정상", "무작위 입력 약 200번 비정상 종료 없음(R-06). 미실시 2: 화면 꺼짐 30분(R-01), 전화·다른 앱(R-03)"],
    ], [2.3, 7.0, 3.5, 4.2], first_col_fill="F2F2F2")
    note(doc, "※ 실기기: 갤럭시 S26에서 직접 확인(다른 실기기 항목 결과로 판정한 4개 포함), 가상: 앱과 같은 코드를 PC에서 실행해 확인. 자세한 내용은 docs/test-report.md")

    heading(doc, "4.2 테스트 결과 통계", 2)
    table(doc, ["항목", "건수"], [
        ["전체 테스트 항목", "303 (자동 테스트 235 + 테스트 케이스 68: 실기기 42·가상 26, 미실시 5개 제외)"],
        ["정상 통과 항목", "303 (자동 235 + 테스트 케이스 68)"],
        ["오류 발생 항목", "0"],
        ["조치 완료 항목", "2 (실기기 러닝에서 발견한 경로 지그재그·GPS 끊김 뒤 구간 페이스 오류, 4.3의 10·11번)"],
        ["미조치 항목", "0"],
        ["테스트 통과율", "100% (자동 235/235, 테스트 케이스 68/68)"],
    ], [5.0, 12.0], first_col_fill="F2F2F2")
    note(doc, "※ 테스트 통과율 = 통과 항목 ÷ 전체 테스트 항목 × 100. 가상으로 판정한 항목의 근거인 가상 테스트 32개는 자동 테스트 235개에도 들어 있고, "
              "Firestore 보안 규칙 테스트 21가지는 판정 근거로만 쓰고 합계에 넣지 않았다.")

    heading(doc, "4.3 주요 오류 및 조치 결과", 2)
    table(doc, ["번호", "오류 내용", "발생 원인", "조치 내용", "처리 상태"], [
        ["1", "러닝 종료 후 기록 저장에 실패하면 러닝 기록·전리품이 사라짐", "종료 시 임시 저장본(체크포인트)을 기록 저장보다 먼저 삭제",
         "체크포인트를 저장 트랜잭션 안에서 삭제, 실패 시 일시정지 상태로 되돌려 재시도 (v0.3.0)", "완료"],
        ["2", "기기 자동 백업 실패", "지도 타일 캐시(최대 600MB)가 백업 대상 폴더에 있어 백업 한도(25MB) 초과",
         "캐시를 캐시 폴더로 옮기고 100MB로 제한, 백업 범위를 DB·설정으로 지정", "완료"],
        ["3", "러닝 탭에 다시 들어오면 마지막 획득 배너가 또 표시됨", "화면 상태가 빈 값에서 시작해 드롭 수 증가로 인식",
         "화면 초기 상태를 현재 러닝 상태로 설정", "완료"],
        ["4", "일부 기기에서 이모지가 빈 네모로 표시", "구형 Android 글꼴에 없는 이모지(심장 등) 사용", "모든 버전에서 표시되는 이모지로 교체", "완료"],
        ["5", "라이트 모드에서 골드 글자가 잘 안 보임(대비 약 1.9:1)", "다크 모드 기준 색을 라이트에도 그대로 사용",
         "라이트·다크 색 토큰 분리(5:1), WCAG 대비 자동 테스트 추가", "완료"],
        ["6", "긴 러닝에서 지도·저장 부담 증가", "매초 전체 경로를 다시 그리고 저장할 때 경로 전체를 복사", "새 좌표만 덧붙여 그리기, 새 좌표만 저장", "완료"],
        ["7", "서명 키 생성 스크립트가 Windows에서 비밀번호 파일 없이 중단", "keytool 출력 형식 차이로 지문 검색 실패 시 스크립트 종료",
         "비밀번호를 먼저 저장하고, 지문을 못 읽으면 안내 후 계속", "완료"],
        ["8", "CI에서 Robolectric 테스트 36개가 동시에 실패", "테스트용 Android 시스템 파일 다운로드 중 네트워크 오류(브랜치 캐시 없음)",
         "CI에 해당 파일 캐시 추가", "완료"],
        ["9", "휴대폰에 Google 계정이 있어도 \"이 기기에 Google 계정이 없습니다\"가 뜨며 로그인되지 않음", "기기에 로그인된 계정만 찾는 방식(GetGoogleIdOption)이 계정을 찾지 못하면 바로 실패",
         "\"Google로 로그인\" 창(GetSignInWithGoogleOption)을 바로 띄워 계정 선택·추가, 실패 시 서명 지문(SHA-1) 등록 안내 (v0.5.1)", "완료"],
        ["10", "실기기 러닝에서 경로가 지그재그로 우둘투둘하게 그려지고, 거리도 길게 잡힐 수 있음", "GPS 좌표가 ±3~4m씩 흔들리는데, 3m 넘게 움직인 좌표를 그대로 경로·거리에 이음(걸을 때 1초 이동 1.3m보다 흔들림이 큼)",
         "통과한 좌표를 칼만 필터(위치·속도 등속 모델)로 다듬고 문턱 5m로. 모의 실험에서 경로 꺾임 1/3~1/4, 거리 오차 걷기 +7~41%→+2~7%, 달리기 +1~9%→0~1%", "완료"],
        ["11", "실기기 러닝(GPS 약함 ±735m)에서 2km 구간이 2'03\"(사람이 달릴 수 없는 페이스)으로 계산되어 최고 1km 기록으로 저장됨",
         "신호가 약해 좌표를 버리는 동안 움직임이 없다고 보고 10초 뒤 자동 일시정지해 그 시간은 운동 시간에서 빠지는데, 신호가 돌아오면 그사이 이동한 거리는 그대로 더함. "
         "모의 실험(6'35\" 페이스로 달리며 2분씩 3번 끊김)에서 구간이 4'35\"로 계산되어 재현",
         "정확한 좌표가 5초 넘게 없으면 자동 일시정지하지 않고 시간을 계속 셈. 신호가 돌아왔을 때 제자리면 거슬러 올라가 일시정지, "
         "움직였으면 끊긴 동안 평균 속도로 계속 움직였는지 판단해 시간을 정함. 최고 기록·구간 표는 2'34\"/km보다 빠른 구간을 빼고 'GPS 오류'로 표시. "
         "같은 모의 실험에서 구간 6'35\"로 정상, 자동 테스트 8개 추가(그중 추적 시나리오 7개는 수정 전 코드에서 실패 확인)", "완료"],
    ], [1.3, 4.3, 4.3, 5.1, 2.0], center_cols=(0, 4))

    # 5. 프로젝트 성과 및 결과 분석
    heading(doc, "5. 프로젝트 성과 및 결과 분석", 1)
    heading(doc, "5.1 정량적 성과", 2)
    table(doc, ["성과 지표", "목표", "실제 결과", "달성률"], [
        ["개발 기능 구현률", "100%", "수행계획서 기능 요구사항 14개 모두 구현, 추가 기능 24개 구현", "100%"],
        ["테스트 통과율", "100%", "자동 235/235, 테스트 케이스 68/68(실기기 42·가상 26, 미실시 5 제외)", "100%"],
        ["주요 화면 개발 완료율", "100%", "화면 26종 완료 (관리자 화면은 해당 없음)", "100%"],
        ["개발 일정 준수율", "100%", "6단계 모두 계획 기간 내 완료(6단계 12/3 완료)", "100%"],
        ["주요 오류 조치율", "100%", "주요 오류 11건 모두 조치 (실기기에서 발견한 10·11번은 고쳐서 v0.6.2에 반영)", "100%"],
    ], [3.6, 1.6, 9.4, 2.4], center_cols=(1, 3), first_col_fill="F2F2F2")
    st = code_stats()
    para(doc, f"참고 지표: Kotlin 소스 {st['files']}개 파일 {st['lines']:,}줄(앱 {st['main']:,} + 테스트 {st['test']:,}), "
              f"커밋 {st['commits']}개, Pull Request 13건, 릴리스 9회(v0.2.0, v0.3.0, v0.3.1, v0.4.0, v0.5.0, v0.5.1, v0.6.0, v0.6.1, v0.6.2).", 9)

    heading(doc, "5.2 정성적 성과", 2)
    bullet(doc, "사용자 편의성 및 접근성 개선", "화면 꺼짐 기록·자동 일시정지·음성 안내로 달리는 동안 휴대폰을 보지 않아도 되고, 라이트·다크 테마와 색 대비 기준을 지켜 가독성을 확보했다.", "•")
    bullet(doc, "업무 처리 효율성 향상", "모든 커밋에서 자동 빌드·테스트(CI)가 돌고, 버튼 한 번으로 서명된 릴리스 APK와 릴리스 노트가 만들어져 개발·배포 시간이 줄었다.", "•")
    bullet(doc, "서비스 이용 환경 개선", "오프라인에서 기록해도 연결되면 자동 업로드되고, 기기를 바꾸거나 다시 설치해도 로그인으로 기록이 복원되며, 앱이 강제 종료되어도 러닝을 이어 갈 수 있다.", "•")
    bullet(doc, "데이터 관리 및 업무 자동화 효과", "거리·페이스·칼로리·1km 구간을 자동으로 계산하고, 주간·월간 통계와 최고 기록을 자동 정리하며, 비정상 속도·모의 위치·걸음 없는 이동을 자동으로 걸러낸다.", "•")
    bullet(doc, "향후 서비스 확장 가능성", "친구·랭킹 5종과 모든 사용자가 함께 싸우는 주간 월드보스, 클라우드 구조를 갖춰, 수행계획서의 기대효과인 파티 플레이·친구 대결·길드 같은 소셜 기능과 플레이스토어 출시로 확장할 기반을 마련했다.", "•")

    heading(doc, "5.3 프로젝트 목표 달성 평가", 2)
    table(doc, ["평가 항목", "평가 결과", "비고"], [
        ["요구사항 반영", "우수", "수행계획서 기능 14개 전부 구현, 추가 기능 24개"],
        ["기능 구현 수준", "우수", "백그라운드 추적·부정 사용 방지·강제 종료 복구·클라우드 동기화까지 구현"],
        ["디자인 완성도", "양호", "Material 3 일관 적용·라이트/다크 지원, 직접 만든 픽셀 아트(직업 6종·복장 3단계·외형 조합 캐릭터와 달리기 애니메이션, 착용 레벨별 재질 아이템 아이콘, 같은 그림체의 보스 6종), 던전 관문 돌파 연출"],
        ["시스템 안정성", "우수", "자동 테스트 235개 100% 통과, 테스트 케이스 68개(실기기 42·가상 26) 모두 정상, 강제 종료 복구·무작위 입력 확인"],
        ["일정 및 예산 준수", "우수", "단계별 일정 준수, 무료 도구·Firebase 무료 요금제로 비용 0원"],
    ], [3.6, 2.4, 11.0], center_cols=(1,), first_col_fill="F2F2F2")

    # 6. 문제점 및 개선사항
    heading(doc, "6. 문제점 및 개선사항", 1)
    table(doc, ["구분", "문제점", "원인", "개선 및 조치 계획"], [
        ["기능 개발", "서버 푸시 알림·관리자 웹 없음", "계획 범위 외, 개발 일정", "FCM 푸시·퀘스트 리마인더, 관리자 웹(부정 기록 관리) 추가"],
        ["디자인", "아이템 아이콘이 임시로 직접 그린 그림이고, 같은 부위·착용 레벨 구간이면 다른 아이템도 같은 그림", "그래픽 리소스 부족", "상업적 이용이 가능한 유료 아이콘 팩으로 교체(플레이스토어 출시 전)"],
        ["시스템 연동", "두 기기에서 동시에 오프라인으로 쓰면 경험치·골드가 한쪽 값으로 덮일 수 있음", "문서 단위로 나중에 쓴 값이 이기는 동기화", "경험치·골드를 변동 기록(이벤트)으로 저장해 합산"],
        ["성능 및 안정성", "GPS 신호가 끊긴 동안의 이동은 신호가 돌아온 뒤 직선 거리로만 더하고 시간은 평균 속도로 어림함(4.3의 11번을 고친 뒤 남은 한계), 앱이 종료된 동안의 거리는 기록되지 않음, 칼로리는 평균 속도 기준",
         "신호가 끊긴 동안은 위치를 알 수 없음, Android 12+ 백그라운드 위치 제한, 계산 단순화",
         "걸음 센서로 끊긴 동안의 이동 거리·시간 보완, 구간별 칼로리 계산, 종료 원인 안내 강화"],
        ["보안", "랭킹·월드보스 값을 앱이 직접 기록(규칙은 범위만 검사)", "서버 검증에 필요한 Cloud Functions가 유료", "서버 검증 도입, 관리자 모니터링"],
        ["운영 및 유지보수", "화면 문구가 코드에 직접 들어 있음, 플레이스토어 미등록", "개발 속도 우선", "문자열 리소스 분리(다국어), 플레이스토어 비공개 테스트 후 출시"],
    ], [2.6, 4.8, 4.2, 5.4], first_col_fill="F2F2F2")

    # 7. 향후 운영 및 고도화 계획
    heading(doc, "7. 향후 운영 및 고도화 계획", 1)
    table(doc, ["추진 과제", "주요 내용", "추진 일정", "우선순위"], [
        ["기능 개선", "사용자 의견 반영, FCM 푸시 알림·퀘스트 리마인더", "2027년 1분기", "상"],
        ["성능 개선", "장시간 러닝 배터리 최적화, 구간별 칼로리 계산", "2027년 1분기", "중"],
        ["보안 강화", "Cloud Functions 랭킹 값 서버 검증, 관리자 웹(부정 기록 관리)", "2027년 2분기", "상"],
        ["서비스 확장", "플레이스토어 정식 출시(비공개 테스트 12명·14일 후 출시 신청), 파티·친구 대결·길드", "2027년 1~2분기", "상"],
        ["유지보수", "오류 수정, 라이브러리 업데이트, 정기 업데이트(SemVer·CHANGELOG)", "상시", "중"],
    ], [2.6, 9.0, 3.2, 2.2], center_cols=(2, 3), first_col_fill="F2F2F2")

    # 9. 종합 평가 및 최종 결론 (양식의 장 번호를 그대로 따름)
    heading(doc, "9. 종합 평가 및 최종 결론", 1)
    heading(doc, "9.1 프로젝트 종합 평가", 2)
    para(doc, "본 프로젝트는 모바일 앱 개발을 통해 다음과 같은 결과를 달성하였습니다.", 10)
    bullet(doc, "개발 목표 달성 여부", "GPS 러닝 기록을 경험치·레벨·퀘스트로 연결하는 게이미피케이션 러닝 앱을 완성했고, 수행계획서의 1~5단계 기능을 모두 구현했다.", "•")
    bullet(doc, "주요 기능 구현 결과", "백그라운드 위치 추적, 부정 사용 방지 필터, 경험치·레벨·퀘스트·업적, 지도 경로에 더해 직업·캐릭터 만들기, 칼로리, 아이템(합성·추가 옵션), 일일 던전·주간 월드보스, 계정·동기화·랭킹, 목표·통계, 시작 동의를 추가 구현했다.", "•")
    bullet(doc, "시스템 안정성 및 품질 수준", "자동 테스트 235개가 CI에서 모두 통과하고, 강제 종료·저장 실패에도 기록이 보존되며, 테스트 케이스 73개 중 판정한 68개(실기기 42, 가상 26)가 모두 정상(통과율 100%)임을 확인했다.", "•")
    bullet(doc, "프로젝트 수행 성과", "GPS 위치 처리, 백그라운드 서비스, 로컬·클라우드 데이터베이스, 게임 로직, CI/CD와 정식 서명 배포까지 모바일 앱 개발 전 과정을 경험했다.", "•")

    heading(doc, "9.2 최종 결론", 2)
    para(doc, "RunQuest는 달린 거리와 속도를 경험치로 바꿔 캐릭터를 키우는 보상 구조로, 혼자 하는 러닝의 지루함을 줄이고 꾸준한 운동 동기를 주는 것을 "
              "목표로 개발되었다. 수행계획서의 기능을 모두 구현하고 계획에 없던 칼로리·아이템·클라우드 동기화·랭킹·목표·통계, 달린 기록으로 싸우는 일일 던전과 주간 월드보스까지 더해 "
              "개발을 완료했으며, 자동 테스트와 실기기·가상 테스트로 품질을 검증하고 정식 서명된 APK(v0.6.2)를 배포했다. "
              "향후에는 플레이스토어 정식 출시, 푸시 알림, 랭킹 서버 검증과 관리자 웹, 파티·길드 같은 소셜 기능을 단계적으로 추진하고, "
              "실제 사용 데이터로 게이미피케이션이 운동 지속에 미치는 효과를 확인할 계획이다.", 10)

    # 10. 첨부 및 산출물 목록
    heading(doc, "10. 첨부 및 산출물 목록", 1)
    table(doc, ["번호", "산출물명", "제출 여부", "비고"], [
        ["1", "프로젝트 기획서", "■", "프로젝트 수행 계획서"],
        ["2", "요구사항 정의서", "■", "docs/requirements.md"],
        ["3", "UI/UX 설계서", "■", "docs/ui-ux-design.md (화면 흐름도·화면 정의)"],
        ["4", "화면 디자인 자료", "■", "docs/screenshots (32장, 라이트·다크), docs/images (픽셀 아트·도표)"],
        ["5", "데이터베이스 설계서", "■", "docs/database-design.md (ERD·테이블 정의)"],
        ["6", "API 명세서", "■", "docs/api-spec.md (Firestore 데이터·보안 규칙)"],
        ["7", "테스트 결과 보고서", "■", "docs/test-report.md, docs/test-plan.md (실기기·가상 테스트 결과), tools/rules-test (보안 규칙 테스트)"],
        ["8", "앱 실행 화면 캡처", "■", "docs/screenshots/device (실기기 캡처 8장), docs/screenshots/console (Firebase 콘솔 4장)"],
        ["9", "소스코드 및 개발 산출물", "■", "GitHub 저장소(JHK0826/RunQuest), Release APK v0.6.2"],
        ["10", "배포 및 운영 매뉴얼", "■", "docs/operations-manual.md"],
    ], [1.2, 5.0, 2.2, 8.6], center_cols=(0, 2))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    doc.save(OUT)
    print(OUT)


if __name__ == "__main__":
    build()
