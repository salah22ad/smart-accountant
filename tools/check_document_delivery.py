"""Run the actual Room upgrade and delivery queries against existing records."""
import json
import re
import sqlite3
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "app"
java = root / "src/main/java/com/hpp/accountantpro/data"
schemas = root / "schemas/com.hpp.accountantpro.data.AppDatabase"
migration = (java / "AppDatabase.java").read_text().split("MIGRATION_23_24 =")[1].split("};")[0]


def create(version):
    db = sqlite3.connect(":memory:")
    for entity in json.loads((schemas / f"{version}.json").read_text())["database"]["entities"]:
        db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    return db


old, new = create(23), create(24)
for table, dao in [("invoice_headers", "Invoice"), ("vouchers", "Voucher")]:
    fields = old.execute(f"pragma table_info({table})").fetchall()
    values = ["doc" if col[1] == "id" else 0 for col in fields]
    old.execute(f"insert into {table} values ({','.join('?' for _ in fields)})", values)
    values = list(old.execute(f"select * from {table}").fetchone())
    for suffix in re.findall(r'ADD COLUMN ([^"]+)', migration):
        old.execute(f"alter table {table} add column {suffix}")
    def columns(db):
        return sorted(col[1:] for col in db.execute(f"pragma table_info({table})"))
    assert columns(old) == columns(new)
    assert list(old.execute(f"select * from {table}").fetchone()) == values + [None, 0]
    sql = (java / f"dao/{dao}Dao.java").read_text().split('SET cloud_revision=')[1].split('"')[0]
    for conflict, stamp, synced in [(1, 0, 0), (0, -1, 0), (0, 0, 1)]:
        old.execute(f"UPDATE {table} SET cloud_revision=" + sql,
                    dict(id="doc", stamp=stamp, revision="version", conflict=conflict))
        assert old.execute(f"select cloud_conflict,is_synced from {table}").fetchone() == (conflict, synced)
    print("PASS", table, "23 -> 24, conflict, concurrent edit, acknowledgement")
