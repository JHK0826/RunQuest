"""
표가 쪽 끝에서 머리글이나 한두 행만 남고 다음 쪽으로 넘어가지 않게 한다.

Word·한글·LibreOffice가 함께 아는 '다음 문단과 함께'(keepNext)와 '행 나누지 않음'(cantSplit)만 쓴다.
쪽을 어디서 나눌지는 문서를 여는 프로그램이 글꼴에 따라 정하므로, 쪽 나누기를 직접 넣지 않고 이 속성으로 맡긴다.
- 짧은 표(어림 높이 KEEP_WHOLE_CM 이하): 통째로 함께 둔다. 남은 공간에 안 들어가면 표 전체가 다음 쪽으로 간다.
- 긴 표: 머리글과 첫 행들을 MIN_HEAD_CM 이상 함께 두고, 마지막 TAIL_ROWS 행도 함께 둔다. 머리글은 쪽마다 반복한다.
- 표 바로 앞의 제목·짧은 설명 줄은 표와 함께 넘어간다.
- 그림만 담은 표(화면 캡처 격자)는 건드리지 않는다.
"""
import math

from docx.oxml import OxmlElement
from docx.oxml.ns import qn

LINE_CM = 0.5          # 9pt 맑은 고딕 한 줄 (줄 간격 1.15 안팎, 넉넉하게)
PAD_CM = 0.15          # 칸 위아래 여백·테두리
KEEP_WHOLE_CM = 13.0   # 본문 높이(25.7cm)의 절반쯤까지는 통째로 넘긴다
MIN_HEAD_CM = 5.0      # 긴 표가 첫 쪽에 남길 최소 높이 (머리글 포함)
TAIL_ROWS = 3          # 긴 표의 마지막 몇 행은 함께 (다음 쪽에 한두 행만 넘어가지 않게)
SHORT_LINE = 120       # 표 앞에서 함께 넘길 '짧은 설명 줄'의 최대 글자 수


def _text_width_cm(text: str) -> float:
    """9pt 기준 대략적인 글자 폭: 한글·한자 0.35cm, 영문·숫자 0.2cm."""
    return sum(0.35 if ord(ch) >= 0x2E80 else 0.2 for ch in text)


def _paragraph_text(p) -> str:
    return "".join(t.text or "" for t in p.iter(qn("w:t")))


def _grid_cm(tbl):
    return [int(gc.get(qn("w:w"), "0")) / 567.0 for gc in tbl.tblGrid.findall(qn("w:gridCol"))]


def _row_height_cm(tr, grid) -> float:
    col, lines = 0, 1
    for tc in tr.tc_lst:
        span = tc.grid_span
        width = max(sum(grid[col:col + span]) - 0.4, 0.5)
        col += span
        n = sum(max(1, math.ceil(_text_width_cm(_paragraph_text(p)) / width)) for p in tc.iter(qn("w:p")))
        lines = max(lines, n)
    return lines * LINE_CM + PAD_CM


def _set_row_flag(tr, tag):
    trpr = tr.get_or_add_trPr()
    if trpr.find(qn(tag)) is None:
        el = OxmlElement(tag)
        el.set(qn("w:val"), "true")
        trpr.append(el)


def _keep_with_next(p_el):
    p_el.get_or_add_pPr().keepNext_val = True


def _keep_row_with_next(tr):
    for p in tr.iter(qn("w:p")):
        _keep_with_next(p)


def _is_heading(p_el) -> bool:
    ppr = p_el.pPr
    style = ppr.find(qn("w:pStyle")) if ppr is not None else None
    name = style.get(qn("w:val"), "") if style is not None else ""
    return name.lower().startswith(("heading", "title")) or name.startswith("제목")


def _keep_lead_in(tbl):
    """표 바로 앞의 빈 줄·제목·짧은 설명 줄을 표와 함께 넘긴다 (긴 본문 문단은 그대로)."""
    prev = tbl.getprevious()
    while prev is not None and prev.tag == qn("w:p"):
        text = _paragraph_text(prev).strip()
        has_picture = next(prev.iter(qn("w:drawing")), None) is not None
        if has_picture:
            break
        if not text:  # 빈 줄은 건너뛰며 함께 묶는다
            _keep_with_next(prev)
            prev = prev.getprevious()
            continue
        if _is_heading(prev) or len(text) <= SHORT_LINE:
            _keep_with_next(prev)
            if _is_heading(prev):
                break
            prev = prev.getprevious()
            # 짧은 줄 앞이 제목이면 제목도 함께 (제목 스타일에 이미 있어도 무해)
            if prev is not None and prev.tag == qn("w:p") and _is_heading(prev):
                _keep_with_next(prev)
            break
        break


def tidy_table(table):
    tbl = table._tbl
    if next(tbl.iter(qn("w:drawing")), None) is not None:
        return  # 화면 캡처 격자
    rows = tbl.tr_lst
    if len(rows) < 2:
        return
    grid = _grid_cm(tbl)
    heights = [_row_height_cm(tr, grid) for tr in rows]
    for tr in rows:
        _set_row_flag(tr, "w:cantSplit")
    _set_row_flag(rows[0], "w:tblHeader")
    last = len(rows) - 1
    if sum(heights) <= KEEP_WHOLE_CM:
        keep = set(range(last))
    else:
        keep, acc = set(), 0.0
        for i, h in enumerate(heights[:last]):
            keep.add(i)
            acc += h
            if i >= 3 and acc >= MIN_HEAD_CM:  # 머리글 + 데이터 3행 이상, 높이 MIN_HEAD_CM 이상
                break
        keep |= set(range(max(last - TAIL_ROWS + 1, 0), last))
    for i in keep:
        _keep_row_with_next(rows[i])
    _keep_lead_in(tbl)


def tidy_tables(doc):
    for table in doc.tables:
        tidy_table(table)
