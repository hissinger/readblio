#!/usr/bin/env python3
"""shoot.sh 가 찍은 화면을 홈페이지 그림(site/img/<이름>.webp)으로 만든다.

    python3 tools/site/images.py <캡처 폴더> site/img [앞말]     # 다른 언어 페이지는 앞말 en-·zh-cn-·zh-tw- (site/img/en-pebble-home.webp …)

폭은 2배 화면에 맞춰 줄이고 흑백 WebP 로.
"""
import os
import sys

from PIL import Image

WIDTH = {"pebble": 760, "bar": 560}

src, out = sys.argv[1], sys.argv[2]
prefix = sys.argv[3] if len(sys.argv) > 3 else ""
for dev in ("pebble", "bar"):
    for screen in ("home", "reading", "year", "review"):
        if not os.path.exists(f"{src}/{dev}-{screen}.png"):  # 별점·감상(review)은 페블만
            continue
        im = Image.open(f"{src}/{dev}-{screen}.png").convert("L")
        w = WIDTH[dev]
        im = im.resize((w, round(im.height * w / im.width)), Image.LANCZOS)
        im.save(f"{out}/{prefix}{dev}-{screen}.webp", quality=88, method=6)
        print(dev, screen, im.size)
