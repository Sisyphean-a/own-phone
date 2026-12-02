# -*- coding: utf-8 -*-
import sqlite3, json, sys, collections
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import argparse
from pathlib import Path

parser = argparse.ArgumentParser(description="分析几枝原始数据库；不会修改数据库。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
args = parser.parse_args()

c = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
rows = list(c.execute("select title, content from guwen where title='海榴'"))
for t, ct in rows:
    print("TITLE:", t)
    print("CONTENT:", json.dumps(ct, ensure_ascii=False))
    for ch in ct:
        if ord(ch) in (0x25A0, 0x25A1) or 0x2E80 <= ord(ch) <= 0x9FFF and ord(ch) > 0x20000:
            print("  special char U+%04X %r" % (ord(ch), ch))
# 全库统计 U+25A0/U+25A1/私用区
cnt = collections.Counter()
for (ct,) in c.execute("select content from guwen"):
    if not ct: continue
    for ch in ct:
        o = ord(ch)
        if o in (0x25A0, 0x25A1) or 0xE000 <= o <= 0xF8FF or o > 0xFFFF:
            cnt[o] += 1
print("special char counts in guwen:", {("U+%04X" % k): v for k, v in cnt.most_common(20)})
