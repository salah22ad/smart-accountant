"""Run against the actual Room schema and DAO SQL with python3 tests/ledger_reports.py."""
import json, re, sqlite3
from pathlib import Path

root = Path(__file__).resolve().parents[1] / 'app'
src = root / 'src/main/java/com/hpp/accountantpro'
db = sqlite3.connect(':memory:')
for entity in json.loads(next((root/'schemas').glob('*/11.json')).read_text())['database']['entities']:
    db.execute(entity['createSql'].replace('${TABLE_NAME}',entity['tableName']))

def insert(table, **data):
    for _,name,kind,required,_,_ in db.execute('PRAGMA table_info('+table+')'):
        if required:
            data.setdefault(name, '' if kind=='TEXT' else 0)
    db.execute('INSERT INTO '+table+' ('+','.join(data)+') VALUES ('+','.join('?'*len(data))+')',tuple(data.values()))

def sql(dao,method):
    source = (src / ('data/dao/'+dao+'Dao.java')).read_text().split(' '+method+'(')[0].rsplit('@Query(',1)[1].split('")\n')[0]+'"'
    return ''.join(re.findall(r'"([^"]*)"',source))

insert('cash_shifts',id='s',user_id='a',status='OPEN',opened_at=1)
for uid,key,amount in [('a','s',3600),('a','old',999),('b','other',200)]:
    insert('invoice_headers',id=key,invoice_number=key,shift_id=key,user_id=uid,status='POSTED',type='SALES',net_amount=amount,date=10)
def chart(flag):
    return db.execute(sql('Dashboard','ownDocuments'),dict(uid='a',invoice='SALES',refund='SALES_RETURN',start=0,end=20,openOnly=flag)).fetchall()
assert chart(True)==[(10,3600,0)]
for state in ['PENDING_HANDOVER','CLOSED']:
    db.execute("UPDATE cash_shifts SET status=?",(state,))
    assert chart(True)==[] and len(chart(False))==2
insert('cash_shifts',id='next',user_id='a',status='OPEN',opened_at=15)
assert chart(True)==[]
print('PASS chart, pending, closed, second shift and historical range')
