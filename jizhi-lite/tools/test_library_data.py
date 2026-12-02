"""验证内置库的下标、字段保真和生成失败时的原资产保护。"""
import sqlite3
import tempfile
import unittest
from contextlib import closing
from pathlib import Path

from library_data import write_library


class LibraryDataTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory(dir=Path(__file__).resolve().parents[2] / ".tmp")
        self.addCleanup(self.temporary.cleanup)
        self.path = Path(self.temporary.name) / "library.db"
        self.works = [dict(id="甲", title="春", dynasty="唐", writer="李白",
                           content="正文\n第二行", translation="译文"),
                      dict(id="乙", title="夜", dynasty="", writer="", content="夜色", translation="")]
        self.writers = [dict(id="人", name="李白", intro=" 简介 ")]
        self.quotes = [dict(id="句", text="春来", source="李白《春》", workId="甲"),
                       dict(id="无", text="无关联", source="佚名", workId="")]

    def test_preserves_all_fields_order_and_quote_links(self):
        write_library(self.path, self.works, self.writers, self.quotes)
        with closing(sqlite3.connect(self.path)) as db:
            for table, records in (("works", self.works), ("writers", self.writers), ("quotes", self.quotes)):
                rows = db.execute(f"SELECT * FROM {table} ORDER BY position").fetchall()
                self.assertEqual(rows, [(i, *record.values()) for i, record in enumerate(records)])
            self.assertEqual(db.execute("PRAGMA integrity_check").fetchone()[0], "ok")
            self.assertEqual(db.execute("SELECT position FROM works WHERE id = ?", ("甲",)).fetchone()[0], 0)

    def test_failed_generation_keeps_previous_database(self):
        write_library(self.path, self.works, self.writers, self.quotes)
        original = self.path.read_bytes()
        with self.assertRaises(KeyError):
            write_library(self.path, [dict(id="损坏")], self.writers, self.quotes)
        self.assertEqual(original, self.path.read_bytes())
        self.assertFalse(self.path.with_suffix(".db.tmp").exists())


if __name__ == "__main__":
    unittest.main()
