# -*- coding: utf-8 -*-
import sqlite3, json, collections, sys
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import argparse
from pathlib import Path

parser = argparse.ArgumentParser(description="分析几枝原始数据库；不会修改数据库。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
args = parser.parse_args()

c = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
cnt = collections.Counter()
for r in c.execute("select name, name_cht, from_source, from_source_cht from sentence"):
    for s in r:
        if s: cnt.update(s)
for r in c.execute("select title, content, translation, title_cht, content_cht, translation_cht from guwen"):
    for s in r:
        if s: cnt.update(s)
for r in c.execute("select name, simpleIntro, name_cht, simpleIntro_cht from writer"):
    for s in r:
        if s: cnt.update(s)
tot = sum(cnt.values())
acc = 0
thresholds = [0.95, 0.99, 0.995, 0.999, 1.0]
marks = {}
for i,(ch,n) in enumerate(cnt.most_common(), 1):
    acc += n
    for t in thresholds:
        if t not in marks and acc/tot >= t:
            marks[t] = i
print("unique chars:", len(cnt), "total glyph occurrences:", format(tot, ","))
for t in thresholds:
    print("  cover %.3f%% -> keep %6s chars" % (t*100, format(marks.get(t,len(cnt)), ",")))
