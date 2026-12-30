#!/usr/bin/env python3
"""mock 책의 실제 표지를 받는다: 한국어·영어는 YES24 검색(앱의 표지 검색 `BookSearch` 와 같은 방법), 중국어 간체는 WeRead 공개 검색, 번체는 TAAZE(讀冊).

    python3 tools/site/covers.py <표지 폴더>     # <폴더>/<id>.jpg, 있는 것은 건너뛴다

받은 표지는 저장소에 넣지 않는다(캡처 화면에만 쓴다). mock.py 는 이 폴더에 표지가 있으면 그것을, 없으면 글자 표지를 쓴다.
SITE_LANG 이 en 이면 영어 페이지 책(원서), zh-cn·zh-tw 면 중국어 간체·번체 페이지 책의 표지.
"""
import json
import os
import re
import sys
import urllib.parse
import urllib.request

UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
EXCLUDED = ("[중고도서]", "[Blu-ray]", "[DVD]", "[음반]", "[LP]", "[GIFT]")

# 책 id → YES24 검색어(판을 고르려고 출판사를 붙인다). 숫자만이면 그 상품 번호
QUERY = {
    "b-demian": "데미안 민음사 세계문학전집",
    "b-walden": "월든 은행나무",
    "b-oldman": "노인과 바다 민음사",
    "b-sky": "하늘과 바람과 별과 시 초판본",
    "p-prince": "어린 왕자 열린책들",
    "p-stranger": "이방인 민음사",
    "p-meta": "변신 시골의사 민음사",
    "p-farm": "동물농장 민음사",
    "p-gatsby": "위대한 개츠비 민음사",
    "p-sidd": "싯다르타 민음사",
    "p-pride": "오만과 편견 민음사",
    "p-werther": "젊은 베르테르의 슬픔 민음사",
    "p-luck": "운수 좋은 날 현진건",
    "p-buck": "메밀꽃 필 무렵 이효석",
    "p-1984": "1984 민음사 조지 오웰",
    "p-wheel": "수레바퀴 아래서 민음사",
}


# 영어 페이지: 원서(외서)
QUERY_EN = {
    "e-oldman": "Old Man and the Sea Scribner",
    "e-walden": "Walden Henry David Thoreau",
    "e-sidd": "Siddhartha Hermann Hesse Penguin",
    "e-prince": "The Little Prince Antoine de Saint-Exupery",
    "e-frank": "Frankenstein Penguin Classics",
    "e-meta": "The Metamorphosis Kafka",
    "e-farm": "Animal Farm George Orwell Penguin",
    "e-gatsby": "The Great Gatsby Fitzgerald",
    "e-pride": "224618",  # 검색 첫 결과는 표지가 없어 판을 정해 둔다(Penguin Classics)
    "e-jane": "Jane Eyre Penguin Classics",
    "e-stranger": "The Stranger Albert Camus Vintage",
    "e-women": "Little Women Louisa May Alcott",
    "e-dracula": "Dracula Bram Stoker Penguin",
    "e-moby": "7991701",  # Penguin Clothbound
    "e-1984": "Nineteen Eighty-Four George Orwell Penguin",
    "e-demian": "8630021",  # Penguin Classics(검색 첫 결과는 논문)
}
# 간체 페이지: WeRead (검색어, 책 번호). 표지 주소는 검색 결과에만 있어 찾은 것 가운데 그 번호를 쓴다
QUERY_HANS = {
    "s-demian": ("德米安 黑塞", "3300026591"),
    "s-walden": ("瓦尔登湖 梭罗", "35825623"),
    "s-oldman": ("老人与海 海明威", "29963668"),
    "s-border": ("边城 沈从文", "3300176759"),
    "s-prince": ("小王子", "25169066"),
    "s-stranger": ("局外人 加缪", "3300207564"),
    "s-meta": ("变形记 卡夫卡", "3300049919"),
    "s-farm": ("动物农场 奥威尔", "25561860"),
    "s-gatsby": ("了不起的盖茨比", "3300159886"),
    "s-sidd": ("悉达多 黑塞", "3300026579"),
    "s-pride": ("傲慢与偏见 奥斯丁", "43090157"),
    "s-hulan": ("呼兰河传 萧红", "3300200864"),
    "s-camel": ("骆驼祥子 老舍", "3300187672"),
    "s-call": ("呐喊 鲁迅", "3300204372"),
    "s-1984": ("一九八四 奥威尔", "33819917"),
    "s-wheel": ("在轮下 黑塞", "3300052817"),
}
# 번체 페이지: TAAZE 상품 번호(책등까지 찍힌 입체 그림 말고 되도록 앞면만 있는 판)
QUERY_HANT = {
    "t-demian": "14100077940",
    "t-walden": "11100899035",
    "t-oldman": "11100888982",
    "t-border": "11100250427",
    "t-prince": "11100761878",
    "t-stranger": "11100157991",
    "t-meta": "11100808275",
    "t-farm": "11100201991",
    "t-gatsby": "11100757899",
    "t-sidd": "11100674437",
    "t-pride": "11100005019",
    "t-werther": "11100750126",
    "t-hulan": "11100720256",
    "t-call": "11100148738",
    "t-1984": "11100909567",
    "t-jane": "11100899034",
}
LANG = os.environ.get("SITE_LANG") or "ko"
QUERY = {"ko": QUERY, "en": QUERY_EN, "zh-cn": QUERY_HANS, "zh-tw": QUERY_HANT}[LANG]
DOMAIN = "FOREIGN" if LANG == "en" else "BOOK"  # 외서 / 국내도서


def get(url, referer=None):
    req = urllib.request.Request(url, headers={"User-Agent": UA, **({"Referer": referer} if referer else {})})
    with urllib.request.urlopen(req, timeout=20) as r:
        return r.read()


def first(query):
    html = get(f"https://www.yes24.com/Product/Search?domain={DOMAIN}&query=" + urllib.parse.quote(query)).decode("utf-8", "replace")
    for item in html.split('class="itemUnit"')[1:]:
        t = re.search(r'<span class="gd_res">(.*?)</span>', item, re.S)
        if t and t.group(1).strip() in EXCLUDED:
            continue
        name = re.search(r'<a\b[^>]*\bclass="gd_name"[^>]*href="[^"]*/goods/(\d+)[^"]*"[^>]*>(.*?)</a>', item, re.S) or \
            re.search(r'<a\b[^>]*href="[^"]*/goods/(\d+)[^"]*"[^>]*\bclass="gd_name"[^>]*>(.*?)</a>', item, re.S)
        if name:
            return name.group(1), re.sub(r"<[^>]+>", "", name.group(2)).strip()
    return None


def yes24(q):
    hit = (q, q) if q.isdigit() else first(q)
    return hit and (hit[1], get(f"https://image.yes24.com/goods/{hit[0]}/XL", referer="https://www.yes24.com/"))


def weread(q):
    query, book = q
    found = json.loads(get("https://weread.qq.com/web/search/global?keyword=" + urllib.parse.quote(query)))
    for b in found.get("books", []):
        info = b["bookInfo"]
        if info["bookId"] == book:
            return info["title"], get(info["cover"].replace("/s_", "/t9_"))  # s_ 는 작은 그림, t9_ 는 폭 428
    return None


def taaze(q):
    return q, get(f"https://media.taaze.tw/showLargeImage.html?sc={q}&width=500&height=800")


def main(out):
    os.makedirs(out, exist_ok=True)
    for i, q in QUERY.items():
        path = os.path.join(out, f"{i}.jpg")
        if os.path.exists(path):
            continue
        hit = {"zh-cn": weread, "zh-tw": taaze}.get(LANG, yes24)(q)
        if not hit:
            print(f"{i}: 못 찾음 ({q})")
            continue
        title, data = hit
        with open(path, "wb") as f:
            f.write(data)
        print(f"{i}: {title} ({len(data) // 1024}KB)")


if __name__ == "__main__":
    main(sys.argv[1])
