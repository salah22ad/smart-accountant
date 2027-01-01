"""Exercise the Room trial balance query on both sides of midnight in each owner zone."""
from pathlib import Path
import datetime
import re
import sqlite3
from zoneinfo import ZoneInfo

source = next(Path('app/src').rglob('JournalDao.java')).read_text()
annotation = source.split('List<TrialBalanceRow> getTrialBalanceSync')[0].rsplit('@Query(', 1)[1]
query = ''.join(re.findall('"([^"]+)"', annotation))
for zone in ['America/New_York', 'Europe/London', 'Asia/Kathmandu', 'Pacific/Kiritimati']:
    boundary = int(datetime.datetime(2027, 1, 1, tzinfo=ZoneInfo(zone)).timestamp() * 1000)
    db = sqlite3.connect(':memory:')
    db.row_factory = sqlite3.Row
    db.executescript("""
    CREATE TABLE accounts(id,code,name,type,nature,current_balance,is_leaf,is_deleted);
    CREATE TABLE journal_entries(id,status,entry_date,is_deleted);
    CREATE TABLE journal_entry_lines(account_id,journal_entry_id,debit,credit,is_deleted);
    INSERT INTO accounts VALUES ('a','1101','Cash','ASSET','DEBIT',99999,1,0);
    """)
    for i, (status, offset, debit, credit, deleted, void) in enumerate([
        ('POSTED', -1, 100, 0, 0, 0),
        ('POSTED', 0, 400, 0, 0, 0),
        ('REVERSED', -10, 50, 0, 0, 0),
        ('POSTED', -9, 0, 50, 0, 0),
        ('DRAFT', -8, 500, 0, 0, 0),
        ('POSTED', -7, 200, 0, 1, 0),
        ('POSTED', -6, 800, 0, 0, 1)
    ]):
        db.execute('INSERT INTO journal_entries VALUES(?,?,?,?)', (i, status, boundary+offset, deleted))
        db.execute("INSERT INTO journal_entry_lines VALUES('a',?,?,?,?)", (i, debit, credit, void))
    for cutoff, expected in [(boundary-1,100), (boundary,500)]:
        row = db.execute(query, dict(fromDate=0, toDate=cutoff)).fetchone()
        assert row['total_debit'] - row['total_credit'] == expected
    print(zone,'cutoff, reversal, draft and deletion checks passed')
