"""Compare catalogue and library queries in disposable copies of Room's schema."""

import json
import sqlite3
import statistics
import sys
import time
from pathlib import Path


def load_entities():
    if "--stdin-schema" in sys.argv:
        return json.load(sys.stdin)["database"]["entities"]
    root = Path(__file__).resolve().parents[3]
    schema = root / "modules/core/database/schemas/app.yomu.core.database.YomuDatabase/25.json"
    return json.loads(schema.read_text(encoding="utf-8"))["database"]["entities"]


def database(table):
    entity = next(e for e in ENTITIES if e["tableName"] == table)
    db = sqlite3.connect(":memory:")
    db.execute("PRAGMA foreign_keys = OFF")  # Only the child table is populated.
    for obj in [entity, *entity["indices"]]:
        db.execute(obj["createSql"].replace("${TABLE_NAME}", table))
    return db


def measure(db, sql):
    plan = [row[-1] for row in db.execute("EXPLAIN QUERY PLAN " + sql)]
    times = []
    for i in range(34):
        start = time.perf_counter_ns()
        cursor = db.execute(sql)
        rows = cursor.fetchall()
        db.commit()
        elapsed = time.perf_counter_ns() - start
        if i >= 3:
            times.append(elapsed / 1e6)
    count = len(rows) if cursor.description else cursor.rowcount
    print(f"{count:5d} rows  {statistics.median(times):9.4f} ms  {plan}")


def chapter_queries():
    for size in (100, 1000, 5000):
        db = database("chapters")
        with db:
            db.executemany(
                "INSERT INTO chapters(itemId,url,name,number,uploadDate,read,bookmarked,"
                "lastPageRead,downloaded,isNew,sourceOrder,fetchedAt) "
                "VALUES(1,?,?,?,0,0,0,0,0,0,?,0)",
                ((f"/{n}", f"Chapter {n}", n, size - n) for n in range(size)),
            )
        print(size, "chapters, none new")
        queries = (
            "SELECT * FROM chapters WHERE itemId=1 ORDER BY sourceOrder",
            "SELECT EXISTS(SELECT 1 FROM chapters WHERE itemId=1)",
            "UPDATE chapters SET isNew=0 WHERE itemId=1",
            "UPDATE chapters SET isNew=0 WHERE itemId=1 AND isNew=1",
        )
        guarded = queries[3].replace("isNew=1", "isNew<>0")
        for sql in (*queries, guarded):
            print(sql)
            measure(db, sql)
        if size == 100:
            print("100 old chapters here, 10000 new chapters elsewhere")
            with db:
                db.executemany(
                    "INSERT INTO chapters(itemId,url,name,number,uploadDate,read,bookmarked,"
                    "lastPageRead,downloaded,isNew,sourceOrder,fetchedAt) "
                    "VALUES(?,?,'Other',0,0,0,0,0,0,1,0,0)",
                    ((2 + n // 100, f"/{n}") for n in range(10000)),
                )
            for sql in (*queries[2:], guarded):
                print(sql)
                measure(db, sql)
            db.execute("UPDATE chapters SET isNew=1 WHERE id IN (1, 2)")
            assert db.execute(guarded).rowcount == 2
            assert db.execute("SELECT SUM(isNew) FROM chapters WHERE itemId<>1").fetchone() == (10000,)
        db.close()


def insert_books(db, size):
    with db:
        db.executemany(
            "INSERT INTO books(title,sortTitle,authorsText,format,uri,isLinked,fileSize,"
            "status,isManga,addedAt,progress,favorite,rating) "
            "VALUES(?,?,'Author','TXT',?,0,1000,'NEW',0,?,0,0,?)",
            ((f"Book {n}", f"Book {n * 7919 % size:05}", f"/{n}", n, n % 6) for n in range(size)),
        )


INDEXES = {
    "title": ("sortTitle COLLATE NOCASE ASC", "sortTitle COLLATE NOCASE DESC"),
    "rating": ("rating DESC, id DESC", "rating ASC, id ASC"),
}


def write_cost():
    for size in (1000, 10000):
        times = {name: [] for name in ("base", *INDEXES)}
        for run in range(7):
            for name in (list(times) if run % 2 else reversed(times)):
                db = database("books")
                if name != "base":
                    db.execute(f"CREATE INDEX candidate ON books({INDEXES[name][0]})")
                start = time.perf_counter_ns()
                insert_books(db, size)
                inserted = time.perf_counter_ns()
                with db:
                    db.execute("UPDATE books SET rating=(rating+1)%6, sortTitle=sortTitle||'x' WHERE id%5=0")
                updated = time.perf_counter_ns()
                if run >= 2:
                    times[name].append(((inserted-start)/1e6, (updated-inserted)/1e6))
                db.close()
        for name, samples in times.items():
            print(size, name, "median insert/update ms", *(round(statistics.median(x), 3) for x in zip(*samples)))


def library_queries():
    for size in (1000, 10000):
        for name, orders in INDEXES.items():
            db = database("books")
            insert_books(db, size)
            db.execute("UPDATE books SET sortTitle=CASE WHEN id%2=0 THEN 'Same' ELSE 'same' END WHERE id%7=0")
            db.commit()
            pages = db.execute("PRAGMA page_count").fetchone()[0]
            print(size, name)
            before = {}
            for indexed in (False, True):
                if indexed:
                    db.execute(f"CREATE INDEX candidate ON books({orders[0]})")
                    after = db.execute("PRAGMA page_count").fetchone()[0]
                    print(name, "extra bytes", (after-pages)*db.execute("PRAGMA page_size").fetchone()[0])
                for order in orders:
                    for where in ("1=1", "rating>=2 AND title LIKE '%ook%'"):
                        for offset in (0, size // 2):
                            sql = f"SELECT books.* FROM books WHERE {where} ORDER BY {order} LIMIT 60 OFFSET {offset}"
                            print(sql)
                            result = db.execute(sql).fetchall()
                            # Equal NOCASE keys have no specified id order. Report unstable pagination.
                            if indexed and result != before[sql]:
                                assert name == "title"
                                print("TIE ORDER CHANGED")
                            before[sql] = result
                            measure(db, sql)
            db.close()


if __name__ == "__main__":
    ENTITIES = load_entities()
    print("SQLite", sqlite3.sqlite_version)
    chapter_queries()
    library_queries()
    write_cost()
