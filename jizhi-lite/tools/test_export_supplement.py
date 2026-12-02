# -*- coding: utf-8 -*-
"""保护归档完整性、重复记录和原文件不被覆盖。"""
from contextlib import closing
from pathlib import Path
import sqlite3
import tempfile
import unittest

import export_supplement as exporter


class SupplementExportTests(unittest.TestCase):
    def setUp(self):
        repo_tmp = Path(__file__).resolve().parents[2] / ".tmp/jizhi-lite"
        repo_tmp.mkdir(parents=True, exist_ok=True)
        self.folder = tempfile.TemporaryDirectory(dir=repo_tmp)
        self.addCleanup(self.folder.cleanup)
        self.source = Path(self.folder.name) / "source.db"
        self.output = Path(self.folder.name) / "supplement.db"
        with closing(sqlite3.connect(self.source)) as c, c:
            for table in ("guwen", "guwen_new"):
                c.execute(f"CREATE TABLE {table} (" + ", ".join(
                    f"{field} TEXT" for field in exporter.WORK_COLUMNS
                ) + ")")
            for table in ("sentence", *exporter.CLASSIC_TABLES):
                c.execute(f"CREATE TABLE {table} (" + ", ".join(
                    f'{field} {"INTEGER" if field in ("small_skip", "small_cut") else "TEXT"}'
                    for field in exporter.QUOTE_COLUMNS
                ) + ")")
            c.execute("INSERT INTO guwen (_id, title, remark, shangxi, remark_cht, shangxi_cht) "
                      "VALUES ('work-1', '题目', '词语解释\n下一行', '赏析正文', NULL, '')")
            c.executemany("INSERT INTO guwen_new (_id, content, translation, shangxi) VALUES (?, ?, ?, ?)", (
                ("same-id", "第一段", "第一段译文", "第一段赏析"),
                ("same-id", "第二段", "第二段译文", "null"),
            ))
            for table in ("sentence", *exporter.CLASSIC_TABLES):
                c.execute(f"INSERT INTO {table} (_id, name, name_cht, layout_json, small_skip, small_cut) "
                          "VALUES (?, ?, ?, ?, ?, ?)",
                          ("same-quote-id", "名句", "名句繁體", '{"m":"v","f":14,"l":["名句"]}', 1, 0))

    def test_preserves_content_duplicates_layouts_and_source(self):
        original_hash = exporter.file_sha256(self.source)
        counts = exporter.export_database(self.source, self.output)
        self.assertEqual(original_hash, exporter.file_sha256(self.source))
        with closing(sqlite3.connect(self.output)) as c:
            self.assertEqual(c.execute(
                "SELECT _id, remark, shangxi, remark_cht, shangxi_cht FROM work_extras"
            ).fetchone(), ("work-1", "词语解释\n下一行", "赏析正文", None, ""))
            self.assertEqual(c.execute(
                "SELECT source_rowid, _id, content, translation, shangxi "
                "FROM guwen_new ORDER BY source_rowid"
            ).fetchall(), [
                (1, "same-id", "第一段", "第一段译文", "第一段赏析"),
                (2, "same-id", "第二段", "第二段译文", "null"),
            ])
            layouts = c.execute(
                "SELECT source_table, _id, layout_json, small_skip, small_cut FROM quote_layouts"
            ).fetchall()
            self.assertEqual({r[0] for r in layouts}, {"sentence", *exporter.CLASSIC_TABLES})
            self.assertEqual(len(layouts), 6)
            for row in layouts:
                self.assertEqual(row[1:], ("same-quote-id", '{"m":"v","f":14,"l":["名句"]}', 1, 0))
            self.assertEqual(c.execute("SELECT name_cht FROM shijing").fetchone(), ("名句繁體",))
            self.assertEqual(c.execute("SELECT value FROM metadata WHERE key='source_sha256'").fetchone(),
                             (original_hash,))
            self.assertEqual(counts["guwen_new"], 2)

    def test_refuses_to_overwrite_archive_or_source(self):
        self.output.write_bytes(b"existing archive")
        for path in (self.output, self.source):
            before = path.read_bytes()
            with self.assertRaises(FileExistsError):
                exporter.export_database(self.source, path)
            self.assertEqual(path.read_bytes(), before)

    def test_missing_source_or_table_leaves_no_archive(self):
        missing = Path(self.folder.name) / "missing.db"
        with self.assertRaises(FileNotFoundError):
            exporter.export_database(missing, self.output)
        self.assertFalse(missing.exists())
        with closing(sqlite3.connect(self.source)) as c, c:
            c.execute("DROP TABLE yj")
        with self.assertRaises(sqlite3.OperationalError):
            exporter.export_database(self.source, self.output)
        self.assertFalse(self.output.exists())


if __name__ == "__main__":
    unittest.main()
