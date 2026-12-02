# 几枝独立补充库

[jizhi-supplement.db](jizhi-supplement.db) 保存当前应用精简数据之外的诗文注释、赏析、经典补充阅读、分类摘句和原版排版信息。它是标准 SQLite 3 文件，可独立查询，不需要原始数据库或第三方 Python 包。

本库放在应用 `assets/` 之外，作为长期保留的内容来源；应用构建和运行目前不读取它。以后可按功能选择内容导出到内置 `library.db`，或为补充库增加独立读取入口。

## 内容与表

| 表 / 视图 | 记录数 | 保存内容 |
| --- | ---: | --- |
| `work_extras` | 14,918 | 原 `guwen` 的 ID、篇名、朝代、作者、注释 `remark`、赏析 `shangxi`，以及这些字段的繁体版本 |
| `guwen_new` | 660 | 原表全部 15 个字段：经典摘句的阅读记录、译文、赏析及繁体版本 |
| `shijing` | 1,942 | 《诗经》分类摘句全部字段 |
| `lunyu` | 201 | 《论语》分类摘句全部字段 |
| `daode` | 314 | 《道德经》分类摘句全部字段 |
| `sunzi` | 57 | 《孙子兵法》分类摘句全部字段 |
| `yj` | 87 | 《易经》分类摘句全部字段 |
| `sentence_layout` | 8,761 | 现有普通名句的 `_id`、`layout_json`、`small_skip`、`small_cut` |
| `quote_layouts`（视图） | 11,362 | 统一查询普通名句和五个分类摘句库的排版，包含来源表名 |
| `metadata` | 4 | schema 版本、原库文件名、原库 SHA-256、各数据表记录数 |

`work_extras` 中 1,911 条记录有非空注释，14,918 条均有非空赏析。`quote_layouts` 中 11,276 条具有有效排版 JSON，其余记录也原样保留。

五个分类摘句表的字段为 `_id`、`name`、`from_source`、`name_cht`、`from_source_cht`、`layout_json`、`small_skip`、`small_cut`。排版 JSON 原文不做改写，其中 `m`、`f`、`l` 字段均保留；具体渲染含义需要接入时结合原版实现确认，不能仅凭字段名直接套用。

本库只保存上述范围，不是原库的完整备份。主篇目的正文、译文和作者简介继续保存在现有 assets 中；原库其他繁体字段、完整字体和辅助 `temp` 表不包含在本库中。

## 关联和原样保留规则

- 所有数据表额外增加 `source_rowid`，保留源表 `rowid`，作为本表主键；原 `_id` 保留为非唯一索引。
- 当前 `assets/library.db` 的 `works.id` 对应 `work_extras._id`；`quotes.id` 对应 `sentence_layout._id`。跨库关联时使用 ID，不使用数组下标、`position` 或篇名。
- `guwen_new` 原表有 660 行、659 个不同 ID；重复 ID 的两行都保留。不能直接按 `_id` 覆盖写入或只取第一行，需在功能接入时明确如何展示和去重。
- 经典补充阅读与分类摘句高度重叠，不能将两者行数相加作为新增篇目数量。《诗经》摘句文字已包含在现有篇目正文中，但分类记录和排版仍独立保留。
- 原始换行、繁简字形、空字符串、SQL `NULL`、字符串 `"null"` 和排版标记都原样保留，不自动修复原库内容。
- `quote_layouts` 中同时使用 `source_table` 与 `_id` 定位来源；同一 ID 可能出现在不同表中。

schema 版本同时存于 `PRAGMA user_version` 和 `metadata.schema_version`，当前为 `1`。

## 查询与后续接入

以下 SQL 中 `:work_id`、`:quote_id` 分别绑定内置库 `works`、`quotes` 记录的 `id`：

```sql
-- 取现有篇目的注释和赏析。
SELECT remark, shangxi, remark_cht, shangxi_cht
FROM work_extras
WHERE _id = :work_id;

-- 取现有普通名句的原版排版。
SELECT layout_json, small_skip, small_cut
FROM sentence_layout
WHERE _id = :quote_id;

-- 浏览论语的补充阅读，按源表顺序保留重复记录。
SELECT source_rowid, _id, title, content, translation, shangxi
FROM guwen_new
WHERE title LIKE '论语%'
ORDER BY source_rowid;

-- 查看诗经分类摘句及排版。
SELECT _id, name, from_source, layout_json, small_skip, small_cut
FROM shijing
ORDER BY source_rowid;
```

在应用目录用 Python 标准库检查库完整性并读取一条赏析：

```python
from contextlib import closing
import sqlite3

with closing(sqlite3.connect("file:data/jizhi-supplement.db?mode=ro", uri=True)) as db:
    assert db.execute("PRAGMA integrity_check").fetchall() == [("ok",)]
    print(db.execute("SELECT title, shangxi FROM work_extras LIMIT 1").fetchone())
```

后续增加注释和赏析时，先按篇目 ID 合并导出字段，再扩展应用的 `Work` 模型及详情展示。经典阅读与分类摘句需要各自的浏览或抽句入口；排版数据需要对应的渲染实现。仅复制补充库到 assets 不会使这些功能自动出现。

## 重新提取

原库来源为迁移前的 `jizhiV4.db`。原库文件名及 SHA-256 存在补充库的 `metadata` 中；日常读取本库不依赖原路径。

在应用目录执行，使用 Python 3 标准库即可：

```powershell
python tools/export_supplement.py --database D:/nixiang/.tmp/jizhi/jizhiV4.db --output ../.tmp/jizhi-lite/supplement-check.db
python tools/test_export_supplement.py
```

省略 `--output` 时默认输出到 `data/jizhi-supplement.db`。脚本只读原库，拒绝覆盖已有输出；重新提取时应指定新路径。提取会逐行逐字段比较所选内容、执行 SQLite 完整性检查，并核对原文件 SHA-256；缺表、缺字段或校验失败会明确报错。

生成脚本见 [export_supplement.py](../tools/export_supplement.py)，归档完整性测试见 [test_export_supplement.py](../tools/test_export_supplement.py)。
