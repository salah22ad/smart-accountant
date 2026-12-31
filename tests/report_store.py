"""Run the local projection SQL against isolated company/user scopes."""
import re
import sqlite3
from pathlib import Path

src = (Path(__file__).resolve().parents[1] /
       'app/src/main/java/com/hpp/accountantpro/ui/reports/ReportStore.java').read_text()
queries = re.findall(r'(?:execSQL|rawQuery)\("([^"]+)"', src)
create, read, write, names, purge, clear_pages = queries
db = sqlite3.connect(':memory:')
db.execute(create)
scopes = ['["A","owner"]', '["B","owner"]', '["A","accountant"]']
for scope in scopes:
    for key in ['asset:', 'asset:222', 'cc:inv_101']:
        db.execute(write, (scope, key, scope, 1))
    assert db.execute(names, (scope,)).fetchall() == [(scope,)]
owner = scopes[0]
db.execute(write, (owner, 'cc:inv_101', '{}', 2))
assert db.execute(read, (owner, 'cc:inv_101')).fetchone() == ('{}', 2)
assert db.execute(read, (owner, 'cc:missing')).fetchone() is None
db.execute(clear_pages, (owner,))
assert db.execute(read, (owner, 'asset:222')).fetchone() is None
assert db.execute(names, (owner,)).fetchall() == [('{}',)]
db.execute(purge, (owner,))
assert not db.execute(names, (owner,)).fetchall()
for scope in scopes[1:]:
    for key in ['asset:', 'asset:222', 'cc:inv_101']:
        assert db.execute(read, (scope, key)).fetchone() == (scope, 1)
print('PASS report scope isolation, empty allocations, refresh and revocation')
