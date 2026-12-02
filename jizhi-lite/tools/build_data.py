# -*- coding: utf-8 -*-
"""从几枝原始库导出简体诗词数据 + 子集化明朝体字体。
名句与篇目的关联在构建期算好，运行时直接取 workId。"""
import sqlite3, json, zlib, os, sys, re, collections
import argparse
from pathlib import Path
sys.stdout.reconfigure(encoding="utf-8", errors="replace")

parser = argparse.ArgumentParser(description="从几枝原始库生成内置诗文数据与子集字体。")
parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径")
parser.add_argument("--font", type=Path, required=True, help="原始 zhao.otf 字体路径")
parser.add_argument("--output", type=Path, default=Path(__file__).resolve().parents[1] / "app/src/main/assets",
                    help="输出目录，默认写入本应用 assets")
args = parser.parse_args()
if not args.database.is_file():
    parser.error("数据库不存在：" + str(args.database))
if not args.font.is_file():
    parser.error("字体不存在：" + str(args.font))
SRC_DB = args.database
ASSETS = args.output
SRC_FONT = str(args.font)
OUT_FONT = os.path.join(ASSETS, "fonts", "ming.otf")
COVER    = 0.99
DROP     = "SVG,COLR,CPAL,sbix,CBDT,CBLC,EBDT,EBLC,DSIG"

os.makedirs(os.path.join(ASSETS, "fonts"), exist_ok=True)
c = sqlite3.connect(SRC_DB.resolve().as_uri() + "?mode=ro", uri=True); c.row_factory = sqlite3.Row
def nz(v): return v if v and v != "null" else ""

works = []
for r in c.execute("select * from guwen"):
    d = dict(r)
    body = nz(d["content"]).strip()
    if not body: continue
    works.append({
        "id": d["_id"],
        "title": nz(d["title"]), "dynasty": nz(d["dynasty"]), "writer": nz(d["writer"]),
        "content": body, "translation": nz(d["translation"]).strip(),
    })

writers = []
for r in c.execute("select * from writer"):
    d = dict(r)
    if not nz(d["name"]): continue
    writers.append({"id": d["_id"], "name": nz(d["name"]), "intro": nz(d["simpleIntro"])})

# ---------- 名句 -> 篇目 关联 ----------
def norm(t):
    t = re.sub(r"[·・].*$", "", t)
    t = re.sub(r"[（(].*?[)）]", "", t)
    return t.strip()

by_title, by_norm = {}, {}
for w in works:
    by_title.setdefault(w["title"], []).append(w["id"])
    by_norm.setdefault(norm(w["title"]), []).append(w["id"])
# 正文索引：首字 -> [(id, content)]
first_idx = collections.defaultdict(list)
for w in works:
    first_idx[w["content"][:1]].append((w["id"], w["content"]))

def split_src(src):
    au = src.split("《")[0].strip()
    m = re.search(r"《(.+?)》", src)
    return au, (m.group(1) if m else "")

quotes, linked = [], 0
for r in c.execute("select * from sentence"):
    d = dict(r)
    text, src = nz(d["name"]), nz(d["from_source"])
    if not text: continue
    au, ti = split_src(src)
    wid = ""
    if ti in by_title:
        cand = by_title[ti]
        wid = next((x for x in cand if any(w["id"] == x and w["writer"] == au for w in works if w["id"] == x)), cand[0])
        wid = cand[0]
    elif norm(ti) in by_norm:
        wid = by_norm[norm(ti)][0]
    else:
        frag = text[:6]
        if frag:
            for cid, ct in first_idx.get(frag[:1], []):
                if frag in ct:
                    wid = cid; break
    if wid: linked += 1
    quotes.append({"id": d["_id"], "text": text, "source": src, "workId": wid})

def dump(name, obj):
    raw = json.dumps(obj, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    comp = zlib.compress(raw, 9)
    with open(os.path.join(ASSETS, name + ".json.z"), "wb") as f:
        f.write(comp)
    print("%-9s items=%-6d z=%12s" % (name, len(obj), format(len(comp), ",")))

dump("works", works); dump("quotes", quotes); dump("writers", writers)
print("名句已关联篇目: %d / %d (%.1f%%)" % (linked, len(quotes), linked / max(1, len(quotes)) * 100))

# ---------- 字体 ----------
freq = collections.Counter()
for w in works:
    for k in ("title","dynasty","writer","content","translation"): freq.update(w[k])
for q in quotes: freq.update(q["text"]); freq.update(q["source"])
for w in writers: freq.update(w["name"]); freq.update(w["intro"])
freq["□"] = 1

from fontTools.ttLib import TTFont
from fontTools.subset import main as subset_main
cmap = set(TTFont(SRC_FONT, fontNumber=0).getBestCmap().keys())
total = sum(freq.values()); acc = 0; keep = []
for ch, n in freq.most_common():
    keep.append(ch); acc += n
    if acc / total >= COVER: break
ui = "几枝诗词名录作者朝代译文简体换一句返回搜索共首篇正在加载没有找到缺字"
text = "".join(sorted(set("".join(keep) + ui + "".join(chr(i) for i in range(0x20, 0x7f)))))
text = "".join(ch for ch in text if ord(ch) in cmap)
sys.argv = ["fonttools", SRC_FONT, "--text=" + text, "--output-file=" + OUT_FONT,
            "--layout-features=*", "--glyph-names", "--symbol-cmap", "--legacy-cmap",
            "--notdef-glyph", "--notdef-outline", "--recommended-glyphs",
            "--name-IDs=*", "--name-legacy", "--name-languages=*", "--drop-tables=" + DROP]
subset_main()
print("font: glyphs=%d size=%.2f MB" % (len(text), os.path.getsize(OUT_FONT)/1048576))
