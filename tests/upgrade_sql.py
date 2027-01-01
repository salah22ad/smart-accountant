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
expected=columns(create(23))
for v in range(7,23):
    db=create(v)
    if v>=19:
        for statement in re.findall(r'db.execSQL\("(INSERT OR IGNORE INTO fixed_asset_categories [^"]+)"\)',source):
            db.execute(statement)
    db.execute("INSERT INTO document_sequences (id,doc_type,fiscal_year,last_number,created_at,updated_at,is_synced,is_deleted) VALUES ('fixture','SALES',2026,999,1,1,0,0)")
    # Preserve every pre-existing field, including unsent edits and fractional costs.
    before={}
    for table in ('users','partners','vouchers','products','stores','stock_balances','stock_movements','invoice_headers','invoice_details','accounts','journal_entries','journal_entry_lines'):
        fields=[r[1] for r in db.execute(f'PRAGMA table_info({table})')]
        values={name:('fixture' if kind=='TEXT' else 1) for _,name,kind,required,_,pk in db.execute(f'PRAGMA table_info({table})') if required or pk}
        for k,value in dict(id='fixture',invoice_id='fixture',product_id='fixture',store_id='fixture',
                account_id='fixture',journal_entry_id='fixture',partner_id='fixture',current_balance=845.25,
                cost_price=23.4567,quantity=12.5,net_amount=678.91,status='POSTED',type='PURCHASE',
                expiry_date=1900000000000,is_synced=0,is_deleted=0,wholesale=1).items():
            if k in fields: values[k]=value
        db.execute(f"INSERT INTO {table} ({','.join(values)}) VALUES ({','.join('?' for _ in values)})",tuple(values.values()))
        query=f"SELECT {','.join(fields)} FROM {table}"
        before[query]=db.execute(query).fetchall()
    for n in range(v,23):
        block=source.replace("=\n            new ","= new ").replace("new androidx.room.migration.Migration","new Migration").split(f'MIGRATION_{n}_{n+1} = new Migration')[1].split('};')[0]
        for raw in re.findall(r'db.execSQL\((.*?)\);',block,re.S):
            db.execute(''.join(re.findall(r'"([^"]*)"',raw)))
    for query,rows in before.items():
        assert db.execute(query).fetchall()==rows,(v,query)
    assert db.execute("SELECT member_company,member_request,member_error,member_bells FROM users").fetchone()==(None,None,None,None)
    assert db.execute('SELECT wholesale FROM partners').fetchone()==(int(v>=16),)
    assert db.execute('SELECT lot_code,lot_expiry FROM invoice_details').fetchone()==(None,None)
    assert db.execute("SELECT lot_code,lot_expiry FROM stock_movements").fetchone()==(None,None)
    assert db.execute('SELECT debt_split FROM vouchers').fetchone()==(None,)
    assert db.execute("SELECT expiry_warning_days FROM products").fetchone()==(None,)
    assert db.execute("SELECT keeper,contact_phone,notes FROM stores").fetchone()==(None,None,None)
    assert db.execute("SELECT COUNT(*) FROM fixed_asset_categories").fetchone()==(4,)
    actual=columns(db)
    assert actual==expected,[k for k in set(actual)|set(expected) if actual.get(k)!=expected.get(k)]
    assert db.execute("SELECT last_number FROM document_sequences WHERE id='fixture'").fetchone()==(999,)
    print(f'PASS {v} -> 23 columns, indexes and sequence retention')
