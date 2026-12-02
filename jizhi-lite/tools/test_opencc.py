# -*- coding: utf-8 -*-
import sqlite3, sys, collections
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import argparse
from pathlib import Path

parser = argparse.ArgumentParser(description="分析几枝原始数据库；不会修改数据库。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
args = parser.parse_args()

import opencc
cc = opencc.OpenCC("t2s")   # 繁体 -> 简体，带词组

c = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
c.row_factory = sqlite3.Row
def nz(v): return v if v and v != "null" else ""

print("=== 简介抽样（转换前后） ===")
n = 0
changed = 0
for r in c.execute("select name, simpleIntro from writer"):
    s = nz(r["simpleIntro"]); t = cc.convert(s) if s else ""
    if s and s != t:
        changed += 1
        if n < 3:
            print("姓名:", r["name"])
            print("  原:", s[:110])
            print("  新:", t[:110])
            n += 1
print("简介发生变化的作者数:", changed, "/ 3985")

print()
print("=== 正文抽样（检查是否误伤简体/异体） ===")
shown = 0
diff_cnt = 0
for r in c.execute("select title, content from guwen limit 4000"):
    s = nz(r["content"]); t = cc.convert(s) if s else ""
    if s != t:
        diff_cnt += 1
        if shown < 3:
            for i,(a,b) in enumerate(zip(s,t)):
                if a != b:
                    print(" ", r["title"], "|", s[max(0,i-8):i+9], "->", t[max(0,i-8):i+9])
                    break
            shown += 1
print("前4000篇中正文有差异:", diff_cnt)
