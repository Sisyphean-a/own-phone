# -*- coding: utf-8 -*-
"""只读提取几枝补充数据，保留原始值、重复 ID 和源表行号。"""
import argparse
from contextlib import closing
import hashlib
from itertools import zip_longest
import json
from pathlib import Path
import sqlite3


SCHEMA_VERSION = 1
WORK_COLUMNS = (
    "_id", "title", "dynasty", "writer", "content", "remark", "shangxi", "translation",
    "title_cht", "dynasty_cht", "writer_cht", "content_cht", "remark_cht", "shangxi_cht",
    "translation_cht",
)
QUOTE_COLUMNS = (
    "_id", "name", "from_source", "name_cht", "from_source_cht", "layout_json",
    "small_skip", "small_cut",
)
EXTRA_COLUMNS = tuple(c for c in WORK_COLUMNS if c not in (
    "content", "translation", "content_cht", "translation_cht",
))
LAYOUT_COLUMNS = ("_id", "layout_json", "small_skip", "small_cut")
CLASSIC_TABLES = ("shijing", "lunyu", "daode", "sunzi", "yj")
TABLES = (
    ("work_extras", "guwen", EXTRA_COLUMNS),
    ("guwen_new", "guwen_new", WORK_COLUMNS),
    ("sentence_layout", "sentence", LAYOUT_COLUMNS),
    *((name, name, QUOTE_COLUMNS) for name in CLASSIC_TABLES),
)


def file_sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def export_database(database, output):
    database, output = Path(database).resolve(), Path(output).resolve()
    if not database.is_file():
        raise FileNotFoundError(f"原始数据库不存在：{database}")
    if output.exists():
        raise FileExistsError(f"拒绝覆盖已有文件，请指定新的输出路径：{output}")

    source_hash = file_sha256(database)
    counts = {}
    with closing(sqlite3.connect(database.as_uri() + "?mode=ro", uri=True)) as source:
        source.execute("BEGIN")
        # Rule：源表缺少字段时在创建输出前失败，不能静默跳过内容。
        for _, table, columns in TABLES:
            source.execute(f'SELECT rowid, {", ".join(columns)} FROM {table} LIMIT 0')

        output.parent.mkdir(parents=True, exist_ok=True)
        # Guarantee：独占创建，不覆盖原库或其他已有归档。
        with output.open("xb"):
            pass
        try:
            with closing(sqlite3.connect(output)) as target:
                with target:
                    target.execute(f"PRAGMA user_version = {SCHEMA_VERSION}")
                    target.execute("CREATE TABLE metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                    for name, table, columns in TABLES:
                        fields = ", ".join(columns)
                        definitions = ", ".join(
                            f'{column} {"INTEGER" if column in ("small_skip", "small_cut") else "TEXT"}'
                            for column in columns
                        )
                        target.execute(
                            f"CREATE TABLE {name} (source_rowid INTEGER PRIMARY KEY, {definitions})"
                        )
                        placeholders = ", ".join("?" for _ in range(len(columns) + 1))
                        target.executemany(
                            f"INSERT INTO {name} VALUES ({placeholders})",
                            source.execute(f"SELECT rowid, {fields} FROM {table} ORDER BY rowid"),
                        )
                        # Rule：_id 仅用于关联；源库 guwen_new 存在重复 ID，不能设为唯一键。
                        target.execute(f"CREATE INDEX {name}_id ON {name} (_id)")
                        original = source.execute(f"SELECT rowid, {fields} FROM {table} ORDER BY rowid")
                        copied = target.execute(
                            f"SELECT source_rowid, {fields} FROM {name} ORDER BY source_rowid"
                        )
                        for before, after in zip_longest(original, copied):
                            if before != after:
                                raise ValueError(f"逐字段校验失败：{table} -> {name}")
                        counts[name] = target.execute(f"SELECT count(*) FROM {name}").fetchone()[0]

                    layout_sources = (("sentence", "sentence_layout"), *((t, t) for t in CLASSIC_TABLES))
                    target.execute("CREATE VIEW quote_layouts AS " + " UNION ALL ".join(
                        f"SELECT '{original}' AS source_table, source_rowid, _id, "
                        f"layout_json, small_skip, small_cut FROM {name}"
                        for original, name in layout_sources
                    ))
                    target.executemany("INSERT INTO metadata VALUES (?, ?)", (
                        ("schema_version", str(SCHEMA_VERSION)),
                        ("source_name", database.name),
                        ("source_sha256", source_hash),
                        ("table_counts", json.dumps(counts, sort_keys=True)),
                    ))
                if target.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                    raise ValueError("补充库 SQLite 完整性检查失败")
            if file_sha256(database) != source_hash:
                raise ValueError("原始数据库在提取期间发生变化，补充库未保留")
        except BaseException:
            # Failure：只清理本次独占创建的文件，保留真实异常。
            output.unlink()
            raise
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--database", type=Path, required=True, help="原始 jizhiV4.db 路径，只读")
    parser.add_argument(
        "--output", type=Path,
        default=Path(__file__).resolve().parents[1] / "data/jizhi-supplement.db",
        help="新补充库路径，默认 data/jizhi-supplement.db；拒绝覆盖已有文件",
    )
    args = parser.parse_args()
    counts = export_database(args.database, args.output)
    print(json.dumps({"output": str(args.output.resolve()), "tables": counts}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
