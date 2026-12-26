"""Execute production migration SQL over the exported Room schemas without Android."""
from pathlib import Path
import json,re,sqlite3
app=Path(__file__).resolve().parents[1]/'app'
source=(app/'src/main/java/com/hpp/accountantpro/data/AppDatabase.java').read_text()
def create(version):
    db=sqlite3.connect(':memory:')
    for e in json.loads(next((app/'schemas').glob(f'*/{version}.json')).read_text())['database']['entities']:
        for stmt in [e]+e.get('indices',[]):
            db.execute(stmt['createSql'].replace('${TABLE_NAME}',e['tableName']))
    return db
def columns(db):
    tables=[row[0] for row in db.execute("SELECT name FROM sqlite_master WHERE type='table'")]
    result={}
    for table in tables:
        result[table]={tuple(row[1:4]+row[5:]) for row in db.execute(f'pragma table_info({table})')}
        for idx in db.execute(f'pragma index_list({table})'):
            result[table,idx[1]]=(idx[2],tuple(row[2] for row in db.execute(f'pragma index_info({idx[1]})')))
    return result
expected=columns(create(12))
for v in range(7,12):
    db=create(v)
    db.execute("INSERT INTO document_sequences (id,doc_type,fiscal_year,last_number,created_at,updated_at,is_synced,is_deleted) VALUES ('fixture','SALES',2026,999,1,1,0,0)")
    for n in range(v,12):
        block=source.split(f'MIGRATION_{n}_{n+1} = new Migration')[1].split('};')[0]
        for raw in re.findall(r'db.execSQL\((.*?)\);',block,re.S):
            db.execute(''.join(re.findall(r'"([^"]*)"',raw)))
    actual=columns(db)
    assert actual==expected,[k for k in set(actual)|set(expected) if actual.get(k)!=expected.get(k)]
    assert db.execute("SELECT last_number FROM document_sequences WHERE id='fixture'").fetchone()==(999,)
    print(f'PASS {v} -> 12 columns, indexes and sequence retention')
