# -*- coding: utf-8 -*-
import sqlite3, re, sys, collections
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import argparse
from pathlib import Path

parser = argparse.ArgumentParser(description="分析几枝原始数据库；不会修改数据库。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
args = parser.parse_args()

c = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
c.row_factory = sqlite3.Row

def nz(v): return v if v and v != "null" else ""

# ---------- 1. 作者简介里的繁体字规模 ----------
rows = list(c.execute("select name, simpleIntro from writer"))
tot_chars = 0
trad_rows = 0
samples = []
for r in rows:
    s = nz(r["simpleIntro"])
    tot_chars += len(s)
    if s:
        # 用 content vs content_cht 无法判断，先看交集中的可疑字
        pass

# 用 guwen 的 content(简)/content_cht(繁) 建立繁->简对照
pair = {}
for r in c.execute("select content, content_cht from guwen"):
    a, b = nz(r["content"]), nz(r["content_cht"])
    if not a or not b: continue
    # 只在一一对应长度时建映射
    for x, y in zip(b, a):
        if x != y:
            pair.setdefault(x, collections.Counter())[y] += 1

trad2simp = {}
for t, cnt in pair.items():
    best, n = cnt.most_common(1)[0]
    total = sum(cnt.values())
    if n / total >= 0.6 and total >= 2:
        trad2simp[t] = best
print("繁->简 映射规模（从 content/content_cht 对齐推导）:", len(trad2simp))

# 统计简介中命中该映射的字
hit = collections.Counter()
for r in rows:
    for ch in nz(r["simpleIntro"]):
        if ch in trad2simp: hit[ch] += 1
print("简介中可映射的繁体字总数:", sum(hit.values()), " 种类:", len(hit))
print("高频:", "".join(k for k,_ in hit.most_common(30)))
print("样例:", {k: v for k, v in hit.most_common(8)})

# ---------- 2. ■□ 是否能在繁体列找回 ----------
miss_total = 0
recoverable = 0
samples_rec = []
for r in c.execute("select title, content, content_cht from guwen"):
    a, b = nz(r["content"]), nz(r["content_cht"])
    if "\u25a0" not in a and "\u25a1" not in a: continue
    miss_total += a.count("\u25a0") + a.count("\u25a1")
    for i, ch in enumerate(a):
        if ch in ("\u25a0", "\u25a1"):
            if len(a) == len(b) and i < len(b):
                cand = b[i]
                if cand not in ("\u25a0", "\u25a1"):
                    recoverable += 1
                    if len(samples_rec) < 6:
                        samples_rec.append((r["title"], a[max(0,i-6):i+7], cand))
print("缺字方框总数:", miss_total, " 可从繁体列同位置找回:", recoverable)
for t, ctx, ch in samples_rec: print("   例:", t, "|", ctx, "-> 候选:", ch)

# ---------- 3. 繁体列本身是否也有方框 ----------
box_cht = 0
for (b,) in c.execute("select content_cht from guwen"):
    s = nz(b); box_cht += s.count("\u25a0") + s.count("\u25a1")
print("繁体列中方框总数:", box_cht)
