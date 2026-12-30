#!/usr/bin/env python3
"""홈페이지 위젯 구역의 홈(`직접` 모양): 틀(home_frames)·꾸미기(home_widget_styles)와 넣을 사진·글꼴을 출력 폴더에 쓴다.

    python3 tools/site/custom_homes.py <preset> <출력 폴더>

preset 은 꾸민 홈 넷: library·record·photo·now(shoot-homes.sh). 자리는 dp(폭 572, 하단 줄 위까지 높이는 페블 720, 바형 824×1648 은 1088).
load.sh(CUSTOM_HOME)가 이 값들을 home.xml 에 넣는다.
"""
from __future__ import annotations

import base64
import glob
import hashlib
import os
import shutil
import sys
from typing import Dict, List, Tuple

from PIL import Image


def _b64(t: str) -> str:
    return base64.urlsafe_b64encode(t.encode("utf-8")).decode("ascii").rstrip("=")


def _frames(spec: List[Tuple[str, int, int, int, int]]) -> str:
    return ";".join(f"{k}:{x},{y},{w},{h}" for k, x, y, w, h in spec)


def _styles(spec: Dict[str, Dict[str, object]]) -> str:
    out = []
    for k, st in spec.items():
        parts: List[str] = []
        if "radius" in st: parts.append(f"r{st['radius']}")
        if "pad" in st: parts.append(f"p{st['pad']}")
        if "mark" in st: parts.append(f"k{st['mark']}")
        if st.get("image"): parts.append("i")
        for k2, tok in (("clockScale", "zc"), ("clockFont", "zf"), ("fill", "g"), ("shelfText", "zt")):
            if k2 in st: parts.append(f"{tok}{st[k2]}")
        if "align" in st: parts.append(f"za{st['align']}")
        if "stat" in st: parts.append(f"e{st['stat']}")
        if st.get("caseYear"): parts.append("zy")
        if "caseShelves" in st: parts.append(f"zn{st['caseShelves']}")
        if "weekStart" in st: parts.append(f"d{st['weekStart']}")
        if "title" in st: parts.append("t1" if st["title"] else "t0")
        if "line" in st: parts.append("l1" if st["line"] else "l0")
        if "textScale" in st: parts.append(f"zq{st['textScale']}")
        if "text" in st: parts.append("q" + _b64(st["text"]))
        if "note" in st: parts.append("u" + _b64(st["note"]))
        if "textFont" in st: parts.append(f"zg{st['textFont']}")
        if "noteFont" in st: parts.append(f"zh{st['noteFont']}")
        out.append(f"{k}:{','.join(parts)}")
    return ";".join(out)


ART = os.path.join(os.path.dirname(os.path.abspath(__file__)), "widget-art")  # 위젯에 넣는 그림
LANG = os.environ.get("SITE_LANG") or "ko"

# 글꼴(파일, 순번): 숫자는 고운 명조, 문구는 언어마다(영어는 필기체, 중국어는 해서)
MYUNGJO = ("/System/Library/Fonts/Supplemental/AppleMyungjo.ttf", 0)
SNELL = ("/System/Library/Fonts/Supplemental/SnellRoundhand.ttc", 1)
KAITI = "/System/Library/AssetsV2/com_apple_MobileAsset_Font*/*/AssetData/Kaiti.ttc"  # 서체 관리자에서 받는 맥 글꼴

# 문구: 글꼴, 액자(한 권에 집중하는 홈) 글·출처, 사진(한 문장이 있는 홈) 글·출처
FONT, LEAF, PHOTO = {
    "ko": (MYUNGJO, ("책은 가장 조용한 친구이다.", "— 찰스 W. 엘리엇"), ("책은 가장 조용한\n친구이다.", "찰스 W. 엘리엇")),
    "en": (SNELL, ("Books are the quietest and\nmost constant of friends.", "Charles W. Eliot"), ("Books are the quietest\nand most constant\nof friends.", "Charles W. Eliot")),
    "zh-cn": ((KAITI, 0), ("书是最安静、最长久的朋友。", "— 查尔斯·W. 艾略特"), ("书是最安静、\n最长久的朋友。", "查尔斯·W. 艾略特")),
    "zh-tw": ((KAITI, 2), ("書是最安靜、最長久的朋友。", "— 查爾斯·W. 艾略特"), ("書是最安靜、\n最長久的朋友。", "查爾斯·W. 艾略特")),
}[LANG]


def _font(font: Tuple[str, int]) -> Tuple[str, str]:
    """글꼴 파일과 앱의 글꼴 id(`<파일 SHA-1 앞 16자>.<확장자>#<순번>`)"""
    found = glob.glob(font[0])
    if not found: sys.exit(f"글꼴이 없습니다: {font[0]}")
    with open(found[0], "rb") as f:
        return found[0], hashlib.sha1(f.read()).hexdigest()[:16] + os.path.splitext(found[0])[1] + f"#{font[1]}"


FONTS = {_font(MYUNGJO), _font(FONT)}  # main 이 함께 내보낸다
SERIF, QUOTE_FONT = _font(MYUNGJO)[1], _font(FONT)[1]
DATE_FONT = QUOTE_FONT if LANG.startswith("zh") else SERIF  # 명조에는 간체·번체 글자가 모자란다


def _quote(quote: Tuple[str, str], scale: int) -> Dict[str, object]:
    return {"text": quote[0], "note": quote[1], "textFont": QUOTE_FONT, "noteFont": QUOTE_FONT, "textScale": scale}


# ---- 홈페이지 `꾸민 홈` 넷: 홈마다 주인공 하나, 나머지는 조용하게 ----

def _wall(out: str, w: int, h: int, bar: int) -> None:
    """화면 w × h 에 맞춘 배경 사진: 책 더미가 아래 bar px 바로 위에 놓이게, 그 아래는 흰색으로"""
    # Metal desk lamp and books pile, CC0: https://www.flickr.com/photos/135396164@N05/42381074432
    im = Image.open(os.path.join(ART, "wall.jpg")).convert("L")
    foot = h - bar
    k = max(w / im.width, foot / im.height)
    im = im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS)
    o = Image.new("L", (w, h), 255)
    o.paste(im.crop((0, im.height - foot, w, im.height)), (0, 0))
    o.convert("RGB").save(os.path.join(out, "wallpaper.jpg"), quality=95)


def _leaf(out: str) -> None:
    """문구 위젯의 배경 사진: 수채 잎사귀 액자(codex 가 그린 widget-art/frame.png, 2.55 : 1)"""
    Image.open(os.path.join(ART, "frame.png")).convert("RGB").save(os.path.join(out, "widget_bg_quote.jpg"), quality=95)


def home_record(out):
    """기록: 읽는 책 아래 숫자 셋(연속 읽기만 검은 칸) · 독서 달력 · 최근 7일 · 일력"""
    card = {"radius": 16, "fill": "F2F2F2", "pad": 10}
    dark = {"radius": 16, "fill": "000000", "pad": 10}
    return _frames([("status", 20, 0, 532, 40), ("main", 20, 40, 532, 200),
                    ("num", 20, 250, 171, 130), ("num2", 201, 250, 170, 130), ("num3", 381, 250, 171, 130),
                    ("grass", 20, 390, 532, 190), ("streak", 20, 590, 400, 110), ("day", 430, 590, 122, 110)]), _styles({
        "main": card, "num": {**dark, "stat": 1}, "num2": {**card, "stat": 5}, "num3": {**card, "stat": 2 if LANG == "en" else 4},
        "grass": {**card, "line": False}, "streak": {**card, "line": False, "mark": 2}, "day": {**dark, "pad": 0, "clockScale": 80},
        "status": {"align": 2},
    })


def home_now(out):
    """지금 읽는 책: 잎사귀 액자 문구 아래 읽는 책과 자주 쓰는 앱"""
    _leaf(out)
    return _frames([("quote", 20, 20, 532, 209), ("main", 20, 250, 532, 230), ("fav", 20, 500, 532, 205)]), _styles({
        "quote": {**_quote(LEAF, 150), "image": True}, "main": {"pad": 0}, "fav": {"pad": 0, "title": False, "line": False},
    })


# 바형 화면(824×1648, 572×1144dp, 하단 줄 위까지 1088dp)

def home_library(out):
    """서재: 시계 · 책장 · 읽고 있는 책 넷 · 달력(책장과 책 탑은 한 홈에 같이 넣지 않는다)"""
    return _frames([("clock", 20, 30, 532, 100), ("date", 20, 130, 532, 40), ("bookcase", 20, 200, 532, 250), ("also", 20, 480, 532, 250), ("cal", 20, 770, 532, 300)]), _styles({
        "clock": {"clockScale": 200, "clockFont": SERIF}, "date": {"clockFont": DATE_FONT},
        "bookcase": {"pad": 10, "caseYear": True, "caseShelves": 1, "title": False},
        "also": {"pad": 0, "title": False, "line": False, "shelfText": 1},
        "cal": {"pad": 10, "weekStart": 7 if LANG in ("en", "zh-tw") else 1},
    })


def home_photo(out):
    """사진: 사진은 위 7할, 그 아래 흰 바탕에 읽는 책"""
    _wall(out, 824, 1648, 482)
    return _frames([("clock", 20, 40, 532, 120), ("date", 20, 160, 532, 40), ("quote", 382, 360, 180, 170), ("main", 20, 835, 532, 240)]), _styles({
        "clock": {"clockScale": 200, "clockFont": SERIF}, "main": {"pad": 0}, "date": {"clockFont": DATE_FONT},
        "quote": {**_quote(PHOTO, 90), "align": 0},
    })


PRESETS = {"library": home_library, "record": home_record, "photo": home_photo, "now": home_now}


def main(preset: str, out: str) -> None:
    os.makedirs(out, exist_ok=True)
    frames, styles = PRESETS[preset](out)
    for path, font in FONTS:
        shutil.copyfile(path, os.path.join(out, "font_" + font.split("#")[0]))
    with open(os.path.join(out, "frames.txt"), "w") as f:
        f.write(frames)
    with open(os.path.join(out, "styles.txt"), "w") as f:
        f.write(styles)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
