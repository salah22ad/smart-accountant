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

# A stale sheet must never clear a different or already uploaded allocation.
dao = (java / "dao/VoucherDao.java").read_text()
reset = "UPDATE vouchers SET debt_split=NULL" + dao.split("UPDATE vouchers SET debt_split=NULL")[1].split('"')[0]
old.execute("UPDATE vouchers SET amount=70, debt_split='inv=7000', cloud_revision=NULL, cloud_conflict=1, is_synced=0, updated_at=9")
args = dict(id="doc", stamp=9, split="inv=7000", now=10)
for change in [dict(stamp=8), dict(split="other=7000"), dict(id="other")]:
    assert old.execute(reset, args | change).rowcount == 0
old.execute("UPDATE vouchers SET cloud_revision='known'")
assert old.execute(reset, args).rowcount == 0
old.execute("UPDATE vouchers SET cloud_revision=NULL")
assert old.execute(reset, args).rowcount == 1
assert old.execute(reset, args).rowcount == 0
assert old.execute("SELECT amount,debt_split,is_synced,cloud_conflict FROM vouchers").fetchone() == (70,None,0,0)
print("PASS manual allocation recovery, stale selection, repeated tap and amount preservation")
