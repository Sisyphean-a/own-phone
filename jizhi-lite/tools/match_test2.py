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

works = []
for r in c.execute("select _id, title, writer, content from guwen"):
    works.append((r["_id"], nz(r["title"]), nz(r["writer"]), nz(r["content"])))

quotes = [(nz(r["name"]), nz(r["from_source"])) for r in c.execute("select name, from_source from sentence")]

def split(src):
    a = src.split("《")[0].strip()
    m = re.search(r"《(.+?)》", src)
    return a, (m.group(1) if m else "")

# 策略 A: 篇名精确
title_idx = {}
for _id, t, w, ct in works: title_idx.setdefault(t, []).append(_id)
# 策略 B: 篇名去掉「·其N」等后缀再匹配
def norm(t):
    t = re.sub(r"[·・].*$", "", t)
    t = re.sub(r"[（(].*?[)）]", "", t)
    return t.strip()
norm_idx = {}
for _id, t, w, ct in works: norm_idx.setdefault(norm(t), []).append(_id)
# 策略 C: 正文包含名句
cont_hit = 0; a_hit = 0; b_hit = 0; any_hit = 0
samples = []
for text, src in quotes:
    au, ti = split(src)
    hitA = ti in title_idx
    hitB = norm(ti) in norm_idx
    # C: 取名句前 6 字在正文里找
    frag = text[:6]
    hitC = False
    if frag:
        for _id, t, w, ct in works:
            if frag in ct:
                hitC = True; break
    a_hit += hitA; b_hit += hitB; cont_hit += hitC
    if hitA or hitB or hitC: any_hit += 1
    elif len(samples) < 6: samples.append((text[:14], au, ti))

n = len(quotes)
print("总名句:", n)
print("  A 篇名精确:      %d (%.1f%%)" % (a_hit, a_hit/n*100))
print("  B 篇名归一化:    %d (%.1f%%)" % (b_hit, b_hit/n*100))
print("  C 正文含名句片段: %d (%.1f%%)" % (cont_hit, cont_hit/n*100))
print("  任一命中:        %d (%.1f%%)" % (any_hit, any_hit/n*100))
print()
for s in samples: print("  仍无:", s)
