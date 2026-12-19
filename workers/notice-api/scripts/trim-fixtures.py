#!/usr/bin/env python3
"""저장한 HTML fixture에서 파서가 읽지 않는 script, style, 주석, svg와 반복 공백을 지웁니다.

바이트 단위로 다루므로 CP949 페이지도 그대로 둡니다. 본문 구조는 바꾸지 않습니다.
사용: python3 scripts/trim-fixtures.py src/test/resources/fixtures/<boardId>/page1.html ...
"""
import re
import sys

NOISE = re.compile(rb"(?is)<script\b.*?</script>|<style\b.*?</style>|<!--.*?-->|<svg\b.*?</svg>")


def trim(data: bytes) -> bytes:
    data = NOISE.sub(b"", data)
    data = re.sub(rb"[ \t]+", b" ", data)
    return re.sub(rb"\n\s*\n+", b"\n", data)


for path in sys.argv[1:]:
    with open(path, "rb") as f:
        before = f.read()
    after = trim(before)
    with open(path, "wb") as f:
        f.write(after)
    print(f"{path}: {len(before) // 1024}KB -> {len(after) // 1024}KB")
