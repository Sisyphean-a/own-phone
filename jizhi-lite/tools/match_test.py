# -*- coding: utf-8 -*-
import sqlite3, sys, re
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import argparse
from pathlib import Path

parser = argparse.ArgumentParser(description="分析几枝原始数据库；不会修改数据库。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
args = parser.parse_args()

c = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
c.row_factory = sqlite3.Row
def nz(v): return v if v and v != "null" else ""

# 建篇目索引: (author, title) -> 篇目
works = []
for r in c.execute("select title, writer, dynasty from guwen"):
    works.append((nz(r["writer"]), nz(r["title"])))
by_title = {}
for w, t in works:
    by_title.setdefault(t, []).append(w)

quotes = []
for r in c.execute("select name, from_source from sentence"):
    quotes.append((nz(r["name"]), nz(r["from_source"])))

def split(src):
    a = src.split("《")[0].strip()
    m = re.search(r"《(.+?)》", src)
    return a, (m.group(1) if m else "")

exact = 0; title_only = 0; missing = 0
samples = []
for text, src in quotes:
    au, ti = split(src)
    if not ti:
        missing += 1; continue
    if ti in by_title:
        if au in by_title[ti]:
            exact += 1
        else:
            title_only += 1
            if len(samples) < 5: samples.append((text, au, ti, by_title[ti][:2]))
    else:
        missing += 1
        if len(samples) < 10: samples.append(("MISS", au, ti, ""))

print("名句总数:", len(quotes))
print("  作者+篇名全匹配:", exact)
print("  仅篇名匹配(作者不符):", title_only)
print("  篇名找不到:", missing)
print("匹配率: %.1f%%" % ((exact + title_only) / len(quotes) * 100))
print()
for s in samples[:8]:
    print("  ", s)
