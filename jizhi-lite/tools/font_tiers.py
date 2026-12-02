# -*- coding: utf-8 -*-
import sqlite3, os, sys, collections
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import argparse
from pathlib import Path

parser = argparse.ArgumentParser(description="比较不同字体子集的大小；不会修改内置字体。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
parser.add_argument("--font", type=Path, required=True, help="原始 zhao.otf 字体路径")
parser.add_argument("--output", type=Path,
                    default=Path(__file__).resolve().parents[2] / ".tmp/jizhi-lite/font-tiers",
                    help="字体样本输出目录")
args = parser.parse_args()
if not args.database.is_file():
    parser.error("数据库不存在：" + str(args.database))
if not args.font.is_file():
    parser.error("字体不存在：" + str(args.font))

from fontTools.ttLib import TTFont
from fontTools.subset import main as subset_main

SRC = str(args.font)
OUTDIR = args.output
os.makedirs(OUTDIR, exist_ok=True)

c = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
cnt = collections.Counter()
for r in c.execute("select name, name_cht, from_source, from_source_cht from sentence"):
    for s in r:
        if s: cnt.update(s)
for r in c.execute("select title, content, translation, title_cht, content_cht, translation_cht from guwen"):
    for s in r:
        if s: cnt.update(s)

f = TTFont(SRC, fontNumber=0)
cmap = set(f.getBestCmap().keys())
ordered = [ch for ch,_ in cnt.most_common()]

for tier, n in (("95pct", 2659), ("99pct", 4884), ("100pct", 10699)):
    chars = "".join(ordered[:n]) + "".join(chr(i) for i in range(0x20,0x7f))
    chars = "".join(sorted(set(ch for ch in chars if ord(ch) in cmap)))
    out = os.path.join(OUTDIR, "ming_%s.otf" % tier)
    sys.argv = ["fonttools", SRC, "--text=" + chars, "--output-file=" + out,
                "--layout-features=*", "--glyph-names", "--symbol-cmap", "--legacy-cmap",
                "--notdef-glyph", "--notdef-outline", "--recommended-glyphs",
                "--drop-tables=SVG,COLR,CPAL,sbix,CBDT,CBLC,EBDT,EBLC,DSIG"]
    subset_main()
    print("%-7s glyphs=%-6d file=%6.2f MB" % (tier, len(chars), os.path.getsize(out)/1048576))
