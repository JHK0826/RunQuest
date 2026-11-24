#!/usr/bin/env python3
"""
CHANGELOG.md 에서 한 버전의 절을 뽑아 출력한다 (GitHub Release 본문용).

사용법:
    python3 tools/changelog_section.py 0.2.0 CHANGELOG.md
"""
import re
import sys


def section(version: str, text: str) -> str:
    lines = text.splitlines()
    start = None
    header = re.compile(r"^## \[(?P<v>[^\]]+)\]")
    for i, line in enumerate(lines):
        m = header.match(line)
        if m and m.group("v") == version:
            start = i + 1
            continue
        if start is not None and (header.match(line) or re.match(r"^\[[^\]]+\]: ", line)):
            return "\n".join(lines[start:i]).strip() + "\n"
    if start is None:
        raise SystemExit(f"CHANGELOG 에 [{version}] 절이 없습니다")
    return "\n".join(lines[start:]).strip() + "\n"


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: changelog_section.py <version> <CHANGELOG.md>")
    with open(sys.argv[2], encoding="utf-8") as f:
        sys.stdout.write(section(sys.argv[1], f.read()))
