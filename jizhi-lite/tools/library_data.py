"""将已导出的诗文写为只读内置库；行序保留现有列表下标和名句状态。"""
import sqlite3
from contextlib import closing
from pathlib import Path


def write_library(path, works, writers, quotes):
    path = Path(path)
    temporary = path.with_suffix(".db.tmp")
    temporary.unlink(missing_ok=True)
    try:
        with closing(sqlite3.connect(temporary)) as db, db:
            db.executescript("""
                CREATE TABLE works (
                    position INTEGER PRIMARY KEY, id TEXT NOT NULL,
                    title TEXT NOT NULL, dynasty TEXT NOT NULL, writer TEXT NOT NULL,
                    content TEXT NOT NULL, translation TEXT NOT NULL
                );
                CREATE INDEX work_id ON works(id);
                CREATE TABLE writers (
                    position INTEGER PRIMARY KEY, id TEXT NOT NULL,
                    name TEXT NOT NULL, intro TEXT NOT NULL
                );
                CREATE TABLE quotes (
                    position INTEGER PRIMARY KEY, id TEXT NOT NULL,
                    text TEXT NOT NULL, source TEXT NOT NULL, workId TEXT NOT NULL
                );
                PRAGMA user_version = 1;
            """)
            for table, records, fields in (
                ("works", works, ("id", "title", "dynasty", "writer", "content", "translation")),
                ("writers", writers, ("id", "name", "intro")),
                ("quotes", quotes, ("id", "text", "source", "workId")),
            ):
                placeholders = ",".join("?" for _ in range(len(fields) + 1))
                db.executemany(
                    f"INSERT INTO {table} VALUES ({placeholders})",
                    ((i, *(record[field] for field in fields)) for i, record in enumerate(records)),
                )
        temporary.replace(path)
    finally:
        temporary.unlink(missing_ok=True)
