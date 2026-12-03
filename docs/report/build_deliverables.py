"""
산출물 문서(Markdown)를 제출용 DOCX 로 변환한다.

실행:  python3 docs/report/build_deliverables.py   (pandoc, python-docx 필요)
결과:  docs/report/산출물/*.docx  → 한글에서 열어 HWPX/PDF 로 저장할 수 있다.

- GitHub 에서 보기 좋게 쓴 <img src=".." width=".."> 는 pandoc 이 DOCX 로 옮기지 못하므로 그림 문법으로 바꿔 넣는다.
- 표에 테두리·머리글 음영을 넣고, 글꼴을 맑은 고딕으로 맞춘다.
- 표가 쪽 끝에서 머리글이나 한두 행만 남고 넘어가지 않게 한다(table_layout.py).
"""
import re
import subprocess
import tempfile
from pathlib import Path

from docx import Document
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Pt

from table_layout import tidy_tables

ROOT = Path(__file__).resolve().parents[2]
DOCS = ROOT / "docs"
OUT_DIR = DOCS / "report" / "산출물"
FONT = "맑은 고딕"

DELIVERABLES = [
    ("requirements.md", "02_요구사항_정의서.docx"),
    ("ui-ux-design.md", "03_UI-UX_설계서.docx"),
    ("database-design.md", "05_데이터베이스_설계서.docx"),
    ("api-spec.md", "06_API_명세서.docx"),
    ("test-report.md", "07_테스트_결과_보고서.docx"),
    ("test-plan.md", "07-1_실기기_테스트_케이스.docx"),
    ("operations-manual.md", "10_배포_및_운영_매뉴얼.docx"),
]

IMG = re.compile(r'<img src="([^"]+)" width="(\d+)">')


def preprocess(text: str) -> str:
    # <img src="a.png" width="220"> → ![](a.png){width=4.6cm}
    text = IMG.sub(lambda m: f"![]({m.group(1)}){{width={int(m.group(2)) / 48:.1f}cm}}", text)
    # 도표(images/)는 본문 폭에 맞춘다
    text = re.sub(r"!\[([^\]]*)\]\((images/[^)]+)\)", r"![\1](\2){width=16cm}", text)
    # 문서 안 상대 링크(.md)는 DOCX 에서 의미가 없으므로 글자만 남긴다
    text = re.sub(r"\[([^\]]+)\]\((?!https?://)[^)]+\.md(#[^)]*)?\)", r"\1", text)
    return text


def set_run_font(run):
    rpr = run._element.get_or_add_rPr()
    fonts = rpr.find(qn("w:rFonts"))
    if fonts is None:
        fonts = OxmlElement("w:rFonts")
        rpr.append(fonts)
    for attr in ("w:ascii", "w:hAnsi", "w:eastAsia", "w:cs"):
        fonts.set(qn(attr), FONT)


BODY_WIDTH_CM = 17.0


def text_width_cm(text: str) -> float:
    """9pt 기준 대략적인 글자 폭(넉넉하게): 한글·한자 0.35cm, 영문·숫자 0.2cm."""
    return sum(0.35 if ord(ch) >= 0x2E80 else 0.2 for ch in text)


def fit_columns(table):
    """열마다 가장 긴 낱말이 한 줄에 들어갈 최소 폭을 주고, 남는 폭은 글자 수에 비례해 나눈다 (본문 폭 17cm)."""
    from docx.shared import Cm
    cols = len(table.columns)
    mins, weights = [], []
    for c in range(cols):
        texts = [row.cells[c].text for row in table.rows]
        longest_word = max((text_width_cm(w) for t in texts for w in t.split()), default=0.5)
        mins.append(min(longest_word + 0.6, 4.8))
        lengths = [len(t) for t in texts]
        weights.append(max(sum(lengths) / len(lengths) * 0.6 + max(lengths) * 0.4, 1))
    if sum(mins) > BODY_WIDTH_CM:
        mins = [m * BODY_WIDTH_CM / sum(mins) for m in mins]
    extra = BODY_WIDTH_CM - sum(mins)
    widths = [m + extra * w / sum(weights) for m, w in zip(mins, weights)]
    tblpr = table._tbl.tblPr
    tblw = tblpr.find(qn("w:tblW"))
    if tblw is None:
        tblw = OxmlElement("w:tblW")
        tblpr.append(tblw)
    tblw.set(qn("w:type"), "dxa")
    tblw.set(qn("w:w"), str(int(Cm(BODY_WIDTH_CM).twips)))
    layout = tblpr.find(qn("w:tblLayout"))
    if layout is None:
        layout = OxmlElement("w:tblLayout")
        tblpr.append(layout)
    layout.set(qn("w:type"), "fixed")
    for gc, w in zip(table._tbl.tblGrid.findall(qn("w:gridCol")), widths):
        gc.set(qn("w:w"), str(int(Cm(w).twips)))
    for row in table.rows:
        for c, w in enumerate(widths):
            row.cells[c].width = Cm(w)


def style_table(table):
    fit_columns(table)
    tblpr = table._tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for side in ("top", "left", "bottom", "right", "insideH", "insideV"):
        b = OxmlElement(f"w:{side}")
        b.set(qn("w:val"), "single")
        b.set(qn("w:sz"), "4")
        b.set(qn("w:space"), "0")
        b.set(qn("w:color"), "808080")
        borders.append(b)
    tblpr.append(borders)
    for cell in table.rows[0].cells:
        tcpr = cell._element.get_or_add_tcPr()
        shd = OxmlElement("w:shd")
        shd.set(qn("w:val"), "clear")
        shd.set(qn("w:color"), "auto")
        shd.set(qn("w:fill"), "D9D9D9")
        tcpr.append(shd)
    for row in table.rows:
        for cell in row.cells:
            for p in cell.paragraphs:
                p.paragraph_format.space_after = Pt(0)
                for r in p.runs:
                    r.font.size = Pt(9)


def postprocess(path: Path):
    doc = Document(path)
    for style in doc.styles:
        try:
            el = style.element
            rpr = el.get_or_add_rPr()
            fonts = rpr.find(qn("w:rFonts"))
            if fonts is None:
                fonts = OxmlElement("w:rFonts")
                rpr.append(fonts)
            for attr in ("w:ascii", "w:hAnsi", "w:eastAsia", "w:cs"):
                fonts.set(qn(attr), FONT)
            for attr in ("w:asciiTheme", "w:hAnsiTheme", "w:eastAsiaTheme", "w:cstheme"):
                fonts.attrib.pop(qn(attr), None)
        except (AttributeError, ValueError):
            continue
    for p in doc.paragraphs:
        for r in p.runs:
            set_run_font(r)
    for t in doc.tables:
        style_table(t)
        for row in t.rows:
            for cell in row.cells:
                for p in cell.paragraphs:
                    for r in p.runs:
                        set_run_font(r)
    tidy_tables(doc)  # 표가 쪽 끝에서 머리글만 남고 넘어가지 않게 (열 너비를 정한 뒤에)
    sec = doc.sections[0]
    from docx.shared import Cm
    sec.page_width, sec.page_height = Cm(21.0), Cm(29.7)
    sec.left_margin = sec.right_margin = Cm(2.0)
    sec.top_margin = sec.bottom_margin = Cm(2.0)
    doc.save(path)


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for src, out in DELIVERABLES:
        text = preprocess((DOCS / src).read_text(encoding="utf-8"))
        with tempfile.NamedTemporaryFile("w", suffix=".md", delete=False, encoding="utf-8") as tmp:
            tmp.write(text)
        target = OUT_DIR / out
        subprocess.run(
            ["pandoc", tmp.name, "-f", "gfm+attributes", "-t", "docx", "-o", str(target),
             f"--resource-path={DOCS}"],
            check=True,
        )
        Path(tmp.name).unlink()
        postprocess(target)
        print(target.relative_to(ROOT))


if __name__ == "__main__":
    main()
