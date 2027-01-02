"""Run against the actual Room schema and DAO SQL with python3 tests/ledger_reports.py."""
import json, re, sqlite3
from pathlib import Path

def _root():
    try: here=Path(__file__).resolve()
    except NameError: here=Path.cwd().resolve()
    for d in [here]+list(here.parents):
        if (d/'app'/'schemas').is_dir(): return d
    raise SystemExit('repo root not found')
root = _root() / 'app'
src = root / 'src/main/java/com/hpp/accountantpro'
db = sqlite3.connect(':memory:')
for entity in json.loads(next((root/'schemas').glob('*/23.json')).read_text())['database']['entities']:
    db.execute(entity['createSql'].replace('${TABLE_NAME}',entity['tableName']))

def insert(table, **data):
    for _,name,kind,required,_,_ in db.execute('PRAGMA table_info('+table+')'):
        if required:
            data.setdefault(name, '' if kind=='TEXT' else 0)
    db.execute('INSERT INTO '+table+' ('+','.join(data)+') VALUES ('+','.join('?'*len(data))+')',tuple(data.values()))

def _eval(expr, consts):
    out=[]; i=0; n=len(expr)
    while i<n:
        c=expr[i]
        if c=='"':
            i+=1; buf=[]
            while i<n and expr[i]!='"':
                if expr[i]=='\\':
                    e=expr[i+1]
                    buf.append({'n':'\n','t':'\t','r':'\r'}.get(e,e)); i+=2
                else:
                    buf.append(expr[i]); i+=1
            i+=1; out.append(''.join(buf))
        elif c.isalpha() or c=='_':
            j=i
            while j<n and (expr[j].isalnum() or expr[j]=='_'): j+=1
            name=expr[i:j]; i=j
            if name=='value': continue
            if name not in consts:
                raise SystemExit('unknown SQL constant: '+name)
            out.append(consts[name])
        else: i+=1
    return ''.join(out)

class _Consts:
    def __init__(self, text):
        self.raw={}; self.cache={}; self.stack=[]
        for m in re.finditer(r'\bString\s+(\w+)\s*=', text):
            i=m.end(); n=len(text); buf=[]
            while i<n:
                c=text[i]
                if c=='"':
                    buf.append(c); i+=1
                    while i<n and text[i]!='"':
                        if text[i]=='\\': buf.append(text[i:i+2]); i+=2
                        else: buf.append(text[i]); i+=1
                    buf.append('"'); i+=1; continue
                if c==';': break
                buf.append(c); i+=1
            self.raw[m.group(1)]=''.join(buf)
    def __contains__(self, k): return k in self.raw
    def __getitem__(self, k):
        if k in self.cache: return self.cache[k]
        if k in self.stack: raise SystemExit('cyclic SQL constant: '+k)
        self.stack.append(k)
        v=_eval(self.raw[k], self)
        self.stack.pop(); self.cache[k]=v
        return v

def _arg(text, start):
    i=start; n=len(text); depth=0; buf=[]
    while i<n:
        c=text[i]
        if c=='"':
            buf.append(c); i+=1
            while i<n and text[i]!='"':
                if text[i]=='\\': buf.append(text[i:i+2]); i+=2
                else: buf.append(text[i]); i+=1
            buf.append('"'); i+=1; continue
        if c=='(': depth+=1
        if c==')':
            if depth==0: return ''.join(buf)
            depth-=1
        buf.append(c); i+=1
    raise SystemExit('unterminated @Query')

def sql(dao, method):
    path=src/('data/dao/'+dao+'Dao.java')
    text=path.read_text().replace('\r\n','\n')
    m=re.search(r'\s'+re.escape(method)+r'\s*\(', text)
    if not m: raise SystemExit('method not found: '+dao+'.'+method)
    q=text.rfind('@Query(', 0, m.start())
    if q<0: raise SystemExit('@Query not found for '+method)
    return _eval(_arg(text, q+len('@Query(')), _Consts(text))

insert('cash_shifts',id='s',user_id='a',status='OPEN',opened_at=1)
for uid,key,amount in [('a','s',3600),('a','old',999),('b','other',200)]:
    insert('invoice_headers',id=key,invoice_number=key,shift_id=key,user_id=uid,status='POSTED',type='SALES',net_amount=amount,date=10)
def chart(flag):
    return db.execute(sql('Dashboard','ownDocuments'),dict(uid='a',invoice='SALES',refund='SALES_RETURN',start=0,end=20,openOnly=flag)).fetchall()
assert chart(True)==[(0,10,3600,0)]
for state in ['PENDING_HANDOVER','CLOSED']:
    db.execute("UPDATE cash_shifts SET status=?",(state,))
    assert chart(True)==[] and len(chart(False))==2
insert('cash_shifts',id='next',user_id='a',status='OPEN',opened_at=15)
assert chart(True)==[]
print('PASS chart, pending, closed, second shift and historical range')

for group,leaf,nature in [('1103','customer','DEBIT'),('2101','supplier','CREDIT'),('2103','employee','CREDIT'),('1101','cash','DEBIT')]:
    insert('accounts',id=group,code=group,nature=nature,current_balance=999)
    insert('accounts',id=leaf,code=group+'001',parent_id=group,nature=nature,is_leaf=1)
def post(key,dr,cr,value,state='POSTED',owner='a',ref=None,kind='SALES'):
    insert('journal_entries',id=key,entry_number=key,entry_date=10,status=state,user_id=owner,reference_id=ref,reference_type=kind,total_debit=value,total_credit=value)
    for acc,d,c in [(dr,value,0),(cr,0,value)]:
        insert('journal_entry_lines',id=key+acc,journal_entry_id=key,account_id=acc,debit=d,credit=c)
post('sale','customer','cash',3600,ref='s')
post('pay','cash','customer',400,ref='v',kind='RECEIPT')
post('purchase','cash','supplier',2150.25,owner='b')
post('salary','cash','employee',550)
post('error','employee','cash',20,'REVERSED')
post('undo','cash','employee',20,kind='REVERSAL',ref='error')
# Read-only checks on the same schema and SQL as the on-device review.
assert not db.execute(sql('Reports','suspectEntries')).fetchall()
assert sorted(x[0] for x in db.execute(sql('Reports','missingInvoiceEntries')))==['old','other']
assert db.execute(sql('Reports','pendingUploads')).fetchone()[0]==19
assert sum(row[0] for row in db.execute(sql('Reports','pendingTypes')))==19
db.execute('SAVEPOINT broken')
db.execute("UPDATE journal_entry_lines SET debit=debit+1 WHERE id='salecustomer'")
assert db.execute(sql('Reports','suspectEntries')).fetchall()==[('sale','sale',3601,3600)]
db.execute("UPDATE cash_shifts SET status='PENDING_HANDOVER',shift_number='SH-1' WHERE id='s'")
assert db.execute(sql('Reports','pendingHandovers')).fetchall()==[('SH-1',)]
insert('partners',id='client-test',account_id='customer',name='client',current_balance=30)
assert db.execute(sql('Reports','inconsistentPartners')).fetchall()==[('client','customer',30,0)]
assert ('1103001','customer',0,3201) in db.execute(sql('Reports','inconsistentAccounts')).fetchall()
db.execute('ROLLBACK TO broken')
db.execute('RELEASE broken')
print('PASS local ledger review, partial uploads and pending handovers')
db.row_factory=sqlite3.Row
balances={r['id']:r['current_balance'] for r in db.execute(sql('Account','observeLedgerTree'))}
for parent,leaf,total in [('1103','customer',3200),('2101','supplier',2150.25),('2103','employee',550),('1101','cash',-499.75)]:
    assert balances[parent]==balances[leaf]==total,balances
trial=list(db.execute(sql('Journal','getTrialBalanceSync'),dict(fromDate=0,toDate=20)))
assert sum(r['total_debit'] for r in trial)==sum(r['total_credit'] for r in trial)==6740.25
for table,acc,method in [('partners','supplier','syncPartner'),('employees','employee','syncEmployee')]:
    insert(table,id=acc,account_id=acc)
    db.execute('UPDATE accounts SET current_balance=? WHERE id=?',(balances[acc],acc))
    db.execute(sql('Account',method),dict(id=acc))
    assert db.execute('SELECT current_balance FROM '+table).fetchone()[0]==balances[acc]
print('PASS customer, supplier, employee, groups, collection, reversal and trial balance')
insert('vouchers',id='v',voucher_number='v',user_id='a',shift_id='s')
post('cost','cash','supplier',250,ref='s',kind='COGS')
post('elsewhere','cash','supplier',900,owner='b',ref='s')
post('float','cash','supplier',5000,ref='s',kind='SHIFT_FLOAT')
def entries(uid,shift,manager=False):
    return {r['id'] for r in db.execute(sql('Journal','observeShiftEntries'),dict(uid=uid,shift=shift,manager=manager))}
assert entries('a','s')=={'sale','pay','float'}
assert entries('b','s')==entries('a',None)==set()
assert 'cost' in entries('admin','s',True)
print('PASS shift journal scope, receipts, float, no other staff or cost disclosure')
for i in range(60):
    insert('invoice_headers',id='history'+str(i),invoice_number=str(i),status='POSTED',date=i)
assert len(db.execute(sql('Dashboard','getRecentInvoicesSync'),dict(limit=-1)).fetchall())>=60
db.execute(sql('Dashboard','getRecentVouchersSync'),dict(limit=-1))
print('PASS complete movement history beyond 50 documents')

ops=dict(re.findall(r'private static final String (\w+) = "([^"]*)";',(src/'ui/reports/executive/OperationsReport.java').read_text()))
def rows(key,*args):
    return db.execute(ops[key],args).fetchall()
assert sum(r[4] for r in rows('INVOICES','a',0,20,'SALES','SALES_RETURN'))==4599
assert not rows('INVOICES','a',11,20,'SALES','SALES_RETURN')
insert('stock_movements',id='m',user_id='a',movement_date=10,quantity_in=2)
assert len(rows('STOCK','a',None,None,0,20))==1 and not rows('STOCK','b',None,None,0,20)
assert len(rows('USERS',0,20))>=4
db.execute("UPDATE cash_shifts SET closed_at=11 WHERE id='s'")
for key,args,n in [('CLOSED',(0,20),1),('OVERLAP',(20,0),2)]:
    assert len(db.execute(ops['SHIFTS']+ops[key],args).fetchall())==n
assert not db.execute(ops['SHIFTS']+ops['CLOSED']+' AND s.user_id=?',(0,20,'b')).fetchall()
insert('vouchers',id='cancel',type='PAYMENT',date=10,user_id='a',amount=41)
assert any(r[4]==41 for r in rows('CASH','a',0,0,20))
insert('journal_entries',id='void',reference_id='cancel',reference_type='PAYMENT',status='REVERSED')
assert not any(r[4]==41 for r in rows('CASH','a',0,0,20))
print('PASS operational report SQL, periods, staff isolation and reversed payments')

insert('products',id='pack',name='packed',is_active=1,unit_name='piece',min_stock_alert_unit_id='box',min_stock_alert=60)
insert('product_units',id='box',product_id='pack',conversion_factor=12,unit_name='box')
insert('products',id='base',name='single',is_active=1,unit_name='piece',min_stock_alert=5)
for product,store,qty in [('pack','one',12),('pack','two',24),('base','one',3)]:
    insert('stock_balances',product_id=product,store_id=store,quantity=qty)
def low():
    return {r[0]:tuple(r[1:]) for r in db.execute(sql('Reports','getLowStockItems'))}
assert low()=={'packed':('box',3,5),'single':('piece',3,5)},low()
db.execute("UPDATE stock_balances SET quantity=30 WHERE product_id='pack' AND store_id='two'")
assert low()['packed']==('box',3.5,5)
db.execute("UPDATE product_units SET conversion_factor=0")
assert low()['packed']==('piece',42,60)
db.execute("UPDATE stock_balances SET quantity=50 WHERE product_id='pack'")
assert 'packed' not in low()
print('PASS stock alert units, fractional packs, multi-store sums, invalid factor and replenishment')
db.execute("UPDATE stock_movements SET store_id='first' WHERE id='m'")
assert rows('STOCK','a','first','first',0,20) and not rows('STOCK','a','other','other',0,20)
insert('vouchers',id='internal',type='RECEIPT',date=10,user_id='a',amount=132,invoice_id='sale')
assert any(r[4]==132 for r in rows('CASH','a',0,0,20))
assert not any(r[4]==132 for r in rows('CASH','a',1,0,20))
print('PASS assigned warehouse and independent collections')
insert('invoice_headers',id='seed',invoice_number='SAL-26-WDB-10001',is_deleted=1)
insert('invoice_headers',id='other-seed',invoice_number='SAL-26-ABC-20001')
insert('invoice_headers',id='draft',invoice_number='SAL-26-WDB-20005-old')
insert('vouchers',id='seed',voucher_number='RV-26-WDB-1234',type='RECEIPT')
for stem,expected in [('SAL-26-WDB-',10001),('RV-26-WDB-',1234),('SAL-27-WDB-',0)]:
    assert db.execute(sql('Sequence','officialFloor'),dict(stem=stem)).fetchone()[0]==expected
assert db.execute(sql('Voucher','countPostedVouchersSync')).fetchone()[0]==db.execute("SELECT COUNT(*) FROM vouchers WHERE is_deleted=0 AND IFNULL(invoice_id,'')=''").fetchone()[0]
print('PASS numbering floors, employee/year isolation, linked voucher exclusion')
insert('journal_entries',id='origin',reference_id='receipt',reference_type='RECEIPT',status='POSTED')
assert 'receipt' not in {r[0] for r in db.execute(sql('Journal','getReversedVoucherIdsSync'))}
insert('journal_entries',id='undo-receipt',reference_id='origin',reference_type='REVERSAL',status='POSTED')
db.execute(sql('Journal','deriveReversals'))
assert db.execute(sql('Journal','deriveReversals')).rowcount==0
assert 'receipt' in {r[0] for r in db.execute(sql('Journal','getReversedVoucherIdsSync'))}
assert 'cancel' not in {r[0] for r in db.execute(sql('Journal','getReversedVoucherIdsSync'))}
db.execute(sql('Journal','cashReplayLines'))
db.execute(sql('Journal','cashReferences'))
print('PASS append-only reversal projection, orphan exclusion and replay queries')
def owned(method,uid,live):
    return db.execute(sql('Dashboard',method),dict(uid=uid,openOnly=live,limit=10)).fetchall()
assert not owned('getOwnRecentInvoicesSync','a',1)
assert len(owned('getOwnRecentInvoicesSync','a',0))==2
assert not owned('getOwnRecentVouchersSync','a',1)
insert('products',id='item',name='A')
db.execute("UPDATE stock_movements SET shift_id='next', product_id='item' WHERE id='m'")
def personalStock(store):
    return db.execute(sql('Dashboard','recentStock'),dict(uid='a',store=store,openOnly=1,limit=10)).fetchall()
assert len(personalStock('first'))==1 and not personalStock('other')
db.execute("UPDATE cash_shifts SET status='CLOSED' WHERE id='next'")
assert not personalStock('first')
assert db.execute(sql('User','hasStaff'),dict(owner='boss')).fetchone()[0]==0
insert('users',id='cash',role_code='CASHIER')
assert db.execute(sql('User','hasStaff'),dict(owner='boss')).fetchone()[0]==1
print('PASS staff-only menu, personal cashier and stock activity and shift reset')

# A shortage without its staff shift must remain readable only to management.
insert('accounts',id='loss',code='520601',nature='DEBIT',is_leaf=1)
def current():
    return {r['id']:r['current_balance'] for r in db.execute(sql('Account','observeLedgerTree'))}
before=current()
post('short','employee','cash',600,ref='offline',kind='SHIFT_SHORTAGE')
assert current()['employee']==before['employee']-600
assert entries('boss','offline',True)=={'short'} and not entries('b','offline')
assert any(r[0]=='offline' for r in rows('UNLINKED',0,20,1))
assert [r['id'] for r in db.execute(sql('Shift','shortages')) if r['id']=='short']==['short']
post('review','loss','employee',600,ref='offline',kind='SHIFT_REALLOC_SHIFT_SHORTAGE')
assert current()['employee']==before['employee'] and current()['loss']==600
assert not any(r['id']=='short' for r in db.execute(sql('Shift','shortages')))
insert('cash_shifts',id='offline',user_id='a',status='CLOSED',opened_at=3,closed_at=12)
assert not any(r[0]=='offline' for r in rows('UNLINKED',0,20,1))
trial=list(db.execute(sql('Journal','getTrialBalanceSync'),dict(fromDate=0,toDate=20)))
assert abs(sum(r['total_debit']-r['total_credit'] for r in trial))<0.005
print('PASS missing shift, employee shortage, balanced reallocation and single review')
post('settle','cash','customer',current()['customer'])
ledger={r['id']:r for r in db.execute(sql('Account','observeLedgerTree'))}
assert ledger['customer']['current_balance']==0
assert ledger['customer']['debitSum']==ledger['1103']['creditSum']>0
print('PASS settled customer retains debit and credit turnover')

# One independent company, three consecutive roles. Use real Room queries over fixture entries.
db=sqlite3.connect(':memory:')
db.row_factory=sqlite3.Row
for entity in json.loads(next((root/'schemas').glob('*/23.json')).read_text())['database']['entities']:
    db.execute(entity['createSql'].replace('${TABLE_NAME}',entity['tableName']))
for key,code,section in [('safe','110101','ASSET'),('bank','110201','ASSET'),('drawer','110102','ASSET'),
                         ('goods','110401','ASSET'),('debtor','1103001','ASSET'),('staff','2103001','LIABILITY'),
                         ('capital','310101','EQUITY'),('sales','410101','REVENUE'),('refund','410301','REVENUE'),
                         ('cost','510101','EXPENSE'),('rent','520201','EXPENSE'),('loss','520601','EXPENSE')]:
    nature='DEBIT' if section in ('EXPENSE','ASSET') or key=='refund' else 'CREDIT'
    insert('accounts',id=key,name=key,code=code,type=section,nature=nature,is_active=1,is_leaf=1)
for key in ('safe','bank','drawer'):
    insert('boxes',id=key,account_id=key,name=key)
q=(src/'data/dao/BoxDao.java').read_text().split('String ELIGIBLE =',1)[1].split(';',1)[0]
eligible=''.join(re.findall(r'"([^"]*)"',q))
def can_open(key):
    return bool(db.execute('SELECT EXISTS ('+eligible+' AND b.id=?)',(key,)).fetchone()[0])
assert can_open('safe') and can_open('bank')
db.execute("UPDATE boxes SET balance=-6226 WHERE id='safe'")
assert not can_open('safe')
db.execute("UPDATE boxes SET balance=0 WHERE id='safe'")
db.execute("UPDATE accounts SET current_balance=25 WHERE id='bank'")
assert not can_open('bank')
db.execute("UPDATE accounts SET current_balance=0 WHERE id='bank'")
def statement(assets,liabilities,profit):
    totals=dict.fromkeys(['ASSET','LIABILITY','EQUITY','REVENUE','EXPENSE'],0)
    for row in db.execute(sql('Journal','getTrialBalanceSync'),dict(fromDate=0,toDate=20)):
        section=row['account_type']
        totals[section]+=(row['total_debit']-row['total_credit'])*(1 if section in ('ASSET','EXPENSE') else -1)
    assert totals['REVENUE']-totals['EXPENSE']==profit
    assert totals['ASSET']==assets and totals['LIABILITY']==liabilities
    assert assets==liabilities+totals['EQUITY']+profit
post('capital1','safe','capital',100000,kind='OPENING',ref='safe')
post('capital2','bank','capital',20000,kind='OPENING',ref='bank')
assert not can_open('safe') and not can_open('bank')
db.execute('SAVEPOINT spend')
post('empty','safe','bank',20000,kind='TRANSFER')
assert current()['bank']==0 and not can_open('bank')
db.execute('ROLLBACK TO spend')
post('buy','goods','safe',40000,kind='PURCHASE')
post('credit','debtor','sales',7000)
post('creditcost','cost','goods',4000,kind='COGS')
statement(123000,0,3000)
assert current()['safe']==60000
print('PASS owner setup, opening locks, credit sale, profit 3000')
db.execute('SAVEPOINT year204')
post('yc204a','sales','capital',7000,kind='YEAR_CLOSING')
post('yc204b','capital','cost',4000,kind='YEAR_CLOSING')
statement(123000,0,0)
performance={row['account_id']:row['total_credit']-row['total_debit']
             for row in db.execute(sql('Journal','getPerformanceSync'),dict(fromDate=0,toDate=20))}
assert performance['sales']==7000 and performance['cost']==-4000
db.execute('ROLLBACK TO year204')
print('PASS annual closing clears temporary balances while preserving performance')
post('float','drawer','safe',5000,kind='SHIFT_FLOAT',ref='sh')
post('cashsale','drawer','sales',14000)
post('cashcost','cost','goods',8000,kind='COGS')
post('return','refund','drawer',1400,kind='SALES_RETURN')
post('restore','goods','cost',800,kind='COGS_RETURN')
assert current()['drawer']==17600 and not can_open('drawer')
post('diff','staff','drawer',600,kind='SHIFT_SHORTAGE',ref='sh')
post('close','safe','drawer',17000,kind='SHIFT_HANDOVER',ref='sh')
insert('cash_shifts',id='sh',user_id='a',status='CLOSED',opened_at=1,closed_at=19,opening_balance=5000,
       actual_closing_balance=17000,expected_closing_balance=17600,variance=-600)
for kind,amount in [('SALES',14000),('SALES_RETURN',1400)]:
    insert('invoice_headers',id=kind,invoice_number=kind,shift_id='sh',user_id='a',status='POSTED',type=kind,net_amount=amount,date=9)
assert sum(r[4] if r[0]=='SALES' else -r[4] for r in rows('INVOICES','a',0,20,'SALES','SALES_RETURN'))==12600
assert db.execute(ops['SHIFTS']+ops['CLOSED'],(0,20)).fetchone()[6:10]==(5000,17600,17000,-600)
assert current()['safe']==72000 and current()['drawer']==0 and current()['goods']==28800
statement(127800,-600,8400)
print('PASS cashier direct closing, net sales 12600, variance -600, cumulative profit 8400')
post('collect','safe','debtor',7000,kind='RECEIPT')
post('payrent','rent','safe',2800,kind='PAYMENT')
post('allocate','loss','staff',600,kind='SHIFT_REALLOC_SHIFT_SHORTAGE',ref='sh')
assert current()['safe']==76200 and current()['staff']==current()['debtor']==0
statement(125000,0,5000)
dashboard=(src/'data/dao/DashboardDao.java').read_text()
def constant(name):
    return ''.join(re.findall(r'"([^"]*)"',dashboard.split('String '+name+' = ',1)[1].split(';',1)[0]))
income=constant('INCOME')+constant('LEDGER')
revenue,expenses=db.execute(income,dict(start=0,end=20)).fetchone()
assert revenue-expenses==5000,(revenue,expenses)
assert tuple(db.execute(income,dict(start=21,end=30)).fetchone())==(0,0)
change=constant('PROFIT_CHANGE')+constant('LEDGER')+" GROUP BY a.id ORDER BY ABS(recent-prior) DESC,a.code"
rows=db.execute(change,dict(start=0,split=10,end=20)).fetchall()
for field,first,last in [('prior',0,9),('recent',10,20)]:
    rev,cost=db.execute(income,dict(start=first,end=last)).fetchone()
    assert sum(r[field] for r in rows)==rev-cost
assert sum(r['recent']+r['prior'] for r in rows)==5000
centers=db.execute(constant('CENTER_SELECT'),dict(start=0,end=20)).fetchall()
assert sum(r['revenue']-r['expense'] for r in centers)==500000
assert any(r['sourceId']=='payrent' and r['expense']==280000 for r in centers)
db.execute("SAVEPOINT test_center_reversal")
post('revrent103','safe','rent',2800,kind='REVERSAL',ref='payrent')
reversed103=db.execute(constant('CENTER_SELECT'),dict(start=0,end=20)).fetchall()
assert sum(r['expense'] for r in reversed103 if r['sourceId']=='payrent')==0
assert len([r for r in reversed103 if r['sourceId']=='payrent'])==2
db.execute("ROLLBACK TO test_center_reversal")
db.execute("RELEASE test_center_reversal")
print('PASS cost centers include unallocated expenses, inherit reversed allocations and reconcile with ledger')
print('PASS signed profit changes match both ledger periods')
print('PASS dashboard ledger net after returns, rent and shortage')
print('PASS accountant collection, rent, shortage transfer, profit 5000 and balanced statement 125000')

# No time limit. A zero net from historical movement is not an unused account.
insert('accounts',id='unused',code='110209',type='ASSET',nature='DEBIT',is_leaf=1,is_active=1)
insert('boxes',id='aged',name='old',account_id='unused',created_at=1)
assert can_open('aged')
db.execute('SAVEPOINT before_activity')
insert('vouchers',id='prior',voucher_number='prior',box_id='aged',amount=100)
assert not can_open('aged')
db.execute('ROLLBACK TO before_activity')
insert('invoice_headers',id='draft',invoice_number='draft',box_id='aged',status='DRAFT',paid_amount=50)
assert can_open('aged')
db.execute("UPDATE invoice_headers SET status='POSTED' WHERE id='draft'")
assert not can_open('aged')
db.execute('ROLLBACK TO before_activity')
insert('cash_shifts',id='prior',box_id='aged',status='CLOSED',opening_balance=100)
assert not can_open('aged')
db.execute('ROLLBACK TO before_activity')
post('deposit','unused','safe',100,kind='TRANSFER')
post('withdraw','safe','unused',100,kind='TRANSFER')
assert current()['unused']==0 and not can_open('aged')
print('PASS age-independent eligibility, prior vouchers, paid invoices, shifts and zero-net transfers')

# The legacy logout gate must notice even a single row in any business table.
reset=(src/'utils/LocalSessionReset.java').read_text()
catalog=re.search(r'sql.query\("(SELECT name FROM sqlite_master[^"]+)"',reset).group(1)
db=sqlite3.connect(':memory:')
entities=json.loads(next((root/'schemas').glob('*/23.json')).read_text())['database']['entities']
for entity in entities:
    db.execute(entity['createSql'].replace('${TABLE_NAME}',entity['tableName']))
for meta in ['android_metadata','room_master_table']:
    db.execute('CREATE TABLE '+meta+' (id INTEGER)')
    db.execute('INSERT INTO '+meta+' VALUES(1)')
tables={r[0] for r in db.execute(catalog)}
assert tables=={e['tableName'] for e in entities}
def occupied():
    return any(db.execute('SELECT 1 FROM "'+name+'" LIMIT 1').fetchone() for name in tables)
assert not occupied()
for name in sorted(tables):
    db.execute('SAVEPOINT single')
    insert(name)
    assert occupied(),name
    db.execute('ROLLBACK TO single')
    db.execute('RELEASE single')
assert not occupied()
print('PASS login gate covers',len(tables),'Room tables, ignores metadata and accepts empty schema')

# Phase 75: execute the actual return and aging queries in an isolated ledger.
db = sqlite3.connect(':memory:')
for entity in entities:
    db.execute(entity['createSql'].replace('${TABLE_NAME}',entity['tableName']))
insert('accounts',id='ar',nature='DEBIT')
insert('partners',id='client',account_id='ar',current_balance=75)
insert('products',id='p',name='item')
insert('invoice_headers',id='sale',invoice_number='S1',status='POSTED',type='SALES',date=10,due_date=30)
insert('invoice_headers',id='linked',invoice_number='R1',status='POSTED',type='SALES_RETURN',date=20,reference_invoice_id='sale')
insert('invoice_headers',id='free',invoice_number='R2',status='POSTED',type='SALES_RETURN',date=21)
for key,qty,deleted in [('linked',2,0),('free',3,0),('deleted',5,1)]:
    insert('invoice_details',id=key,invoice_id='linked' if deleted else key,product_id='p',quantity=qty,is_deleted=deleted)
assert db.execute(sql('Invoice','getReturnedQuantitySync'),dict(invoiceId='sale',productId='p',unitId=None)).fetchone()==(2,)
assert len(db.execute(sql('Invoice','getInvoiceDetailsSync'),dict(invoiceId='linked')).fetchall())==1
for i,(key,kind,amount) in enumerate([('sale','SALES',100),('linked','SALES_RETURN',-10),('free','SALES_RETURN',-15),('rv','REVERSAL',-50)]):
    insert('journal_entries',id=key,reference_id=key,reference_type=kind,entry_date=10+i,status='POSTED')
    insert('journal_entry_lines',id=key,journal_entry_id=key,account_id='ar',debit=max(0,amount),credit=max(0,-amount))
# Synced originals may still be POSTED after the reversing journal arrives.
insert('journal_entries',id='receipt102',reference_id='v102',reference_type='RECEIPT',entry_date=14,status='POSTED')
insert('journal_entry_lines',id='credit102',journal_entry_id='receipt102',account_id='ar',credit=50)
insert('journal_entries',id='reversal102',reference_id='receipt102',reference_type='REVERSAL',entry_date=15,status='POSTED')
insert('journal_entry_lines',id='debit102',journal_entry_id='reversal102',account_id='ar',debit=50)
movements=db.execute(sql('Partner','debtMovements')).fetchall()
assert db.execute(sql("Partner","customerMovements"),dict(partner=movements[0][0])).fetchall()==movements
assert not db.execute(sql("Partner","customerMovements"),dict(partner="absent")).fetchall()
assert len(movements)==3 and movements[0][5]==30 and sum(m[-1] for m in movements)==75
assert movements[1][2]=='sale' and movements[2][2] is None
print('PASS linked vs free returns, deleted details, due date, reversal exclusion and net receivable')
assert not db.execute(sql('Reports','hasLocalInvoiceDrafts')).fetchone()[0]
db.execute("UPDATE invoice_headers SET status='DRAFT' WHERE id='free'")
assert db.execute(sql('Reports','hasLocalInvoiceDrafts')).fetchone()[0]
assert not db.execute(sql('Reports','repeatedDocuments')).fetchall()
insert('journal_entries',id='dup',entry_number='DUP',reference_id='sale',reference_type='SALES',status='POSTED')
assert len(db.execute(sql('Reports','repeatedDocuments')).fetchall())==1
insert('currencies',id='base',is_base_currency=1)
insert('accounts',id='box',current_balance=50)
insert('boxes',id='b',name='till',balance=25,account_id='box',currency_id='base')
assert db.execute(sql('Reports','inconsistentBaseBoxes')).fetchone()[0]=='till'
db.execute("UPDATE boxes SET balance=50")
assert not db.execute(sql('Reports','inconsistentBaseBoxes')).fetchall()
assert db.execute(sql('Reports','stockTotals')).fetchone()[2]==0
db.execute('SAVEPOINT stock140')
insert('accounts',id='inv140',code='11040140')
def gaps140():
    return [row for row in db.execute(sql('Reports','stockGaps')) if row[1].startswith('test140')]
for n,kind,link in [('free','SALES_RETURN',None),('linked','SALES_RETURN','s'),('sale','SALES',None)]:
    key='test140'+n
    insert('invoice_headers',id=key,invoice_number=n,status='POSTED',type=kind,reference_invoice_id=link)
    for i in range(2):
        insert('stock_movements',id=key+str(i),reference_id=key,quantity_in=int(n!='sale'),quantity_out=int(n=='sale'),unit_cost=25)
assert len(gaps140())==3
assert sum(row[4] for row in gaps140())==1
assert sum(row[5] for row in gaps140())==50
for i in range(2):
    post('r140'+str(i),'inv140','cash',25,ref='test140free',kind='COGS_RETURN')
post('s140','cash','inv140',50,ref='test140sale',kind='COGS')
assert gaps140()==[('linked','test140linked',50,0,0,50)]
db.execute("UPDATE invoice_headers SET status='REVERSED' WHERE id='test140linked'")
assert not gaps140()
db.execute("UPDATE journal_entries SET is_deleted=1 WHERE id='s140'")
assert gaps140()[0][-1]==-50
assert db.execute(sql('Reports','stockTotals')).fetchone()[2]==-50
db.execute('ROLLBACK TO stock140')
db.execute('RELEASE stock140')
print('PASS posted stock gaps, split lines, free and linked returns, deleted and reversed records')
print('PASS local draft guard, repeated entries, till and stock review')
for key in ['north','south','hidden']:
    insert('stores',id=key,name=key,is_deleted=int(key=='hidden'))
for key in ['soap','zero','service','deleted']:
    insert('products',id=key,name=key,default_store_id='north',category_name=' A ',type='SERVICE' if key=='service' else 'GOODS',is_deleted=int(key=='deleted'))
for key,n in [('north',5),('south',-1.5),('hidden',13)]:
    insert('stock_balances',product_id='soap',store_id=key,quantity=n)
query=sql('Reports','countLines')
assert [(x[0],x[2],x[3],x[-1]) for x in db.execute(query,dict(scope=None))]==[('north','A','soap',5),('north','A','zero',0),('south','A','soap',-1.5)]
assert len(db.execute(query,dict(scope='south')).fetchall())==1
print('PASS stock count by warehouse, category, zero, negative, excluded service and archived rows')
insert('invoice_headers',id='quote82',type='SALES',status='DRAFT',discount_amount=5000,tax_amount=15000)
insert('products',id='pack82',cost_price=2500,type='GOODS')
insert('product_units',id='u82',product_id='pack82',conversion_factor=10)
for key,pid,n,total in [('pack','pack82',3,90000),('svc','service',1,10000),('void','pack82',5,80000)]:
    insert('invoice_details',id='line82'+key,invoice_id='quote82',product_id=pid,unit_id='u82',quantity=n,total=total,is_deleted=int(key=='void'))
estimate=lambda:db.execute(sql('Invoice','draftEstimate'),dict(invoiceId='quote82')).fetchone()
assert estimate()==(100000,5000,75000)
db.execute("UPDATE invoice_details SET conversion_factor=12 WHERE id='line82pack'")
assert estimate()==(100000,5000,90000)
db.execute("UPDATE invoice_headers SET status='POSTED' WHERE id='quote82'")
assert estimate() is None
print('PASS draft gross profit, tax exclusion, service, removed rows, stored factor and posting')
insert('stock_movements',id='in83',product_id='soap',movement_date=40,quantity_in=5)
db.execute("UPDATE products SET cost_price=10 WHERE id='soap'")
idle=lambda t:db.execute(sql('Reports','idleStock'),dict(now=500,cutoff=t)).fetchall()
assert not idle(39)
assert idle(40)[0][3:]==(3.5,35,40,0)
for k,status,date in [('old','POSTED',100),('recent','DRAFT',400)]:
    insert('invoice_headers',id='h83'+k,type='SALES',date=date,status=status)
    insert('invoice_details',id='d83'+k,invoice_id='h83'+k,quantity=1,product_id='soap')
assert not idle(99)
assert idle(100)[0][3:]==(3.5,35,100,1)
db.execute("UPDATE invoice_headers SET status='POSTED' WHERE id='h83recent'")
assert not idle(100)
print('PASS idle stock age, receipt fallback, active stores, draft exclusion and cost')
for key,kind,actor,ref,net,tax,date in [
    ('prior','SALES','A',None,110,10,999),
    ('sale','SALES','A',None,220,20,1000),
    ('return','SALES_RETURN','B','prior',55,5,1001),
    ('free','SALES_RETURN','B',None,33,3,1001),
    ('next','SALES','B',None,550,50,2000)]:
    insert('invoice_headers',id='84'+key,type=kind,user_id=actor,reference_invoice_id='84'+ref if ref else None,
           net_amount=net,tax_amount=tax,date=date,status='POSTED')
bases=db.execute(sql('Reports','commissionBases'),dict(start=1000,end=2000)).fetchall()
assert [(r[0],r[2],r[3]) for r in bases]==[('A',200,50),(None,0,30)]
def seller_profit():
    return db.execute(sql('Reports','commissionBases'),dict(start=1000,end=2000)).fetchone()[4]
assert seller_profit() is None
post('c115','customer','cash',120,ref='84sale',kind='COGS')
assert seller_profit() is None
post('r115','cash','customer',30,ref='84return',kind='COGS_RETURN')
assert seller_profit()==60
post('dup115','customer','cash',120,ref='84sale',kind='COGS')
assert seller_profit() is None
db.execute("UPDATE journal_entries SET status='REVERSED' WHERE id='dup115'")
assert seller_profit()==60
db.execute("SAVEPOINT commission145")
insert('vouchers',id='cash145',type='RECEIPT',amount=110,invoice_id='84sale',date=1050)
insert('vouchers',id='cashPrior',type='RECEIPT',amount=110,invoice_id='84prior',date=999)
args145=dict(start=1000,end=2000,seller='A')
def cash145():
    return db.execute(sql('Reports','collectedBase'),args145).fetchone()[0]
assert cash145()==50  # 100 collected net of tax minus a 50 return against an earlier collection
insert('vouchers',id='later145',type='RECEIPT',amount=110,invoice_id='84sale',date=1100)
assert cash145()==150
post('rev145','cash','customer',110,state='REVERSED',ref='later145',kind='RECEIPT')
assert cash145()==50
insert('invoice_details',id='p145',invoice_id='84sale',product_id='first145',total=150)
insert('invoice_details',id='p146',invoice_id='84sale',product_id='other145',total=50)
insert('invoice_details',id='p147',invoice_id='84return',product_id='first145',total=50)
assert db.execute(sql('Reports','productBase'),dict(**args145,product='first145')).fetchone()[0]==100
assert db.execute(sql('Reports','productBase'),dict(**args145,product='other145')).fetchone()[0]==50
db.execute("UPDATE invoice_headers SET partner_id='client147' WHERE id IN ('84sale','84prior')")
db.execute("UPDATE invoice_headers SET due_date=1040 WHERE id='84sale'")
assert db.execute(sql('Partner','firstCustomerSale'),dict(partner='client147',now=1999)).fetchone()[0]==999
assert db.execute(sql('Partner','paymentHistory'),dict(partner='client147',start=1000,end=1999)).fetchall()==[('84sale',1000,1050,1040,110)]
db.execute("UPDATE invoice_headers SET installment_count=3 WHERE id='84sale'")
assert db.execute(sql('Partner','paymentHistory'),dict(partner='client147',start=1000,end=1999)).fetchone()[3]==0
print('PASS credit history isolates partner, excludes reversal and does not treat instalments as late')
receipts147=db.execute(sql('Dashboard','collectionTimes'),dict(start=1000,end=1999)).fetchall()
assert [(r[0],r[5]) for r in receipts147]==[('84sale',110)]
contribution147={row[0]:row for row in db.execute(sql('Dashboard','customerContributions'),dict(start=1000,end=1999))}
assert contribution147['84sale'][4:]==(200,80)
assert contribution147['84return'][2]=='client147'
assert contribution147['84return'][4:]==(-50,-20)
assert contribution147['84free'][5] is None
print('PASS contribution per customer with linked returns and weighted receipt sources')
db.execute("UPDATE invoice_details SET quantity=3,conversion_factor=2 WHERE id='p145'")
insert('invoice_details',id='prior149',invoice_id='84prior',product_id='first145',total=100,quantity=4,conversion_factor=1)
volumes=db.execute(sql('Dashboard','priceVolume'),dict(start=999,split=1000,end=1999)).fetchall()
assert (4,6,100,150) in volumes
print('PASS period quantities normalised by unit and returns excluded')
db.execute('ROLLBACK TO commission145')
db.execute('RELEASE commission145')
print('PASS collections, returns, reversed receipts and product commissions')
print('PASS posted gross profit, missing, duplicate and reversed cost entries')
print('PASS seller attribution, cross-month and free returns, tax and month boundaries')
for i in range(16):
    key='range89'+str(i)
    insert('products',id=key,name=key)
    insert('users',id=key,full_name=key)
    insert('invoice_headers',id=key,status='POSTED',type='SALES',date=88888,user_id=key,net_amount=i+1)
    insert('invoice_details',id=key,product_id=key,invoice_id=key,quantity=i+1,conversion_factor=1)
for name,expected in [('topProducts',10),('topStaff',10),('productRanking',16),('staffRanking',16)]:
    result=db.execute(sql('Dashboard',name),dict(start=88888,end=88888)).fetchall()
    assert len(result)==expected and result[0][1]==16
print('PASS dashboard previews limited to ten and full ranking reports beyond ten')

# Only synchronized, outstanding employee debit sources within the payroll cutoff.
for key,kind in [('adv91','PAYMENT'),('lost91','SHIFT_SHORTAGE'),('unsync91','PAYMENT')]:
    insert('journal_entries',id=key,entry_date=10,entry_number=key,status='POSTED',reference_type=kind,
           reference_id=key+'ref',is_synced=int(key!='unsync91'),total_debit=250,total_credit=250)
    insert('journal_entry_lines',id='line'+key,journal_entry_id=key,account_id='e91',debit=250,credit=0)
def sources91(account='e91',until=10):
    return [(r[0],r[4],r[5]) for r in db.execute(sql('Journal','payrollSources'),dict(account=account,until=until))]
assert sources91()==[('adv91','advance',25000),('lost91','shortage',25000)]
assert not sources91('another') and not sources91(until=9)
for kind,ref in [('SHIFT_REALLOC_SHIFT_SHORTAGE','lost91ref'),('REVERSAL','adv91')]:
    insert('journal_entries',id=kind+'91',entry_number=kind+'91',reference_type=kind,reference_id=ref,status='POSTED')
assert not sources91()
print('PASS payroll source account, cutoff, sync, reversal and reassignment')

insert('products',id='water94',name='water94')
for store,n in [('north',65),('south',-5),('hidden',900)]:
    insert('stock_balances',product_id='water94',store_id=store,quantity=n)
for i,(kind,status,qty,factor,date) in enumerate([
    ('SALES','POSTED',61,10,94001),('SALES_RETURN','POSTED',10,1,94002),
    ('SALES','DRAFT',999,1,94002),('SALES','POSTED',999,1,94000),('SALES','POSTED',999,1,94003)]):
    key='inv94'+str(i)
    insert('invoice_headers',id=key,status=status,type=kind,date=date)
    insert('invoice_details',id=key,invoice_id=key,product_id='water94',quantity=qty,conversion_factor=factor)
def needs94(lead):
    return list(db.execute(sql('Reports','purchaseNeeds'),dict(start=94000,end=94002,lead=lead)))
assert not needs94(2)
assert len(needs94(3))==1 and needs94(5)[0][3:]==(60,600,'water94',0)
insert('invoice_headers',id='order153',type='PURCHASE',status='DRAFT',invoice_number='TMP-PUR-R-test')
insert('invoice_details',id='line153',invoice_id='order153',product_id='water94',quantity=2,conversion_factor=12)
assert needs94(5)[0][3:]==(60,600,'water94',24)
for state in ('POSTED','CANCELED'):
    db.execute("UPDATE invoice_headers SET status=? WHERE id='order153'",(state,))
    assert needs94(5)[0][-1]==0
db.execute("UPDATE invoice_headers SET status='DRAFT',is_deleted=1 WHERE id='order153'")
assert needs94(5)[0][-1]==0
print('PASS reorder base units, stock, returns, exact lead threshold, drafts and time boundaries')

cash95=sql('Dashboard','forecastCash')
assert cash95==sql('Dashboard','getCurrentCashBalance')
before95=db.execute(cash95).fetchone()[0]
insert('currencies',id='fx95',is_base_currency=0,exchange_rate=3.5)
insert('boxes',id='cash95',account_id='a95',currency_id='fx95',balance=100)
insert('boxes',id='archived95',account_id='x95',currency_id='fx95',balance=100,is_deleted=1)
assert db.execute(cash95).fetchone()[0]==before95+350
print('PASS forecast opening cash matches dashboard and excludes deleted boxes')

for idx,(kind,status) in enumerate([('SALES','POSTED'),('SALES_RETURN','POSTED'),('SALES','DRAFT'),('PURCHASE','POSTED')]):
    key='metrics97'+str(idx)
    insert('invoice_headers',id=key,invoice_number=key,date=97000,type=kind,status=status,net_amount=115,tax_amount=15)
docs97=list(db.execute(sql('Dashboard','salesDocuments'),dict(start=97000,end=97000)))
assert [(x[1],x[3]) for x in docs97]==[('SALES',100),('SALES_RETURN',100)]
print('PASS indicators exclude tax, drafts and purchases')

insert('invoice_headers',id='plan101',type='SALES',status='DRAFT',partner_id='customer',payment_type='CREDIT',date=100)
plan101=sql('Invoice','planInstallments')
def setPlan101(n):
    return db.execute(plan101,dict(id='plan101',count=n)).rowcount
assert not setPlan101(10)
db.execute("UPDATE invoice_headers SET due_date=200 WHERE id='plan101'")
assert not setPlan101(1) and not setPlan101(121)
assert setPlan101(10) and setPlan101(0) and setPlan101(10)
db.execute("UPDATE invoice_headers SET status='POSTED' WHERE id='plan101'")
assert not setPlan101(0)
print('PASS installment plan validity, removal and posted immutability')

def catalog(term):
    return db.execute(sql('Reports','searchCatalog'),dict(term=term)).fetchall()
insert('partners',id='116p',name='عميل تجريبي',phone='009671234556')
insert('products',id='116d',name='تجربة',barcode='116XYZ',is_deleted=1)
insert('products',id='116a',name='تجربة',barcode='116XYZ')
insert('invoice_headers',id='116draft',invoice_number='X-116',status='DRAFT',type='SALES')
assert [r[0] for r in catalog('009671234556')]==['partner']
assert [r[1] for r in catalog('116xyz')]==['116a']
assert not catalog('x-116') and not catalog('%_')
insert('invoice_headers',id='posted116',invoice_number='X-117',status='POSTED',type='SALES',net_amount=3600)
assert any(r[0]=='invoice' for r in catalog('3600'))
for n in range(120):
    insert('products',id='many'+str(n),name='catalog116')
assert len(catalog('catalog116'))==101
print('PASS global search phone, barcode, amount, draft/deletion exclusion and cap')

for store in ('118A','118B'):
    insert('stores',id=store,name=store)
for ix,(status,store,day) in enumerate([('POSTED','118A','2028-04-01'),('POSTED','118B','2028-01-02'),('DRAFT','118A','2027-02-01'),('POSTED','118A',None)]):
    key='receipt118'+str(ix)
    insert('invoice_headers',id=key,type='PURCHASE',status=status,invoice_number=key)
    insert('invoice_details',id=key,invoice_id=key,product_id='116a',store_id=store,quantity=4,lot_code=key if day else None,lot_expiry=day)
def receipts(store):
    return [r[2] for r in db.execute(sql('Reports','receiptLots'),dict(storeId=store))]
assert receipts(None)==['receipt1181','receipt1180']
assert receipts('118A')==['receipt1180']
print('PASS lot order, store isolation, draft and legacy exclusion')
assert db.execute(sql('Reports','unknownLots'),dict(storeId='118A')).fetchone()==(1,)
assert db.execute(sql('Reports','unknownLots'),dict(storeId='118B')).fetchone()==(0,)
insert('accounts',id='bank121',code='11020121',is_active=1,is_leaf=1)
post('dep121','bank121','cash',50)
post('out121','cash','bank121',15)
post('draft121','bank121','cash',20,state='DRAFT')
def bank121(start):
    return db.execute(sql('Reports','bankLines'),dict(account='bank121',start=start,end=11)).fetchall()
assert bank121(10)==[('dep121',10,50),('out121',10,-15)]
assert not bank121(11)
print('PASS bank account, signed movements, draft and time filter')

def used123(code):
    return db.execute(sql('Product','importConflict'),dict(barcode=code)).fetchone()[0]
insert('products',id='p123',name='import',barcode='abc123',is_deleted=1)
insert('product_units',id='u123',product_id='p123',barcode='pack123')
assert used123('ABC123') and used123('PACK123') and not used123('001234abc')
print('PASS import conflicts include archived products and package barcodes')

insert('accounts',id='cur124',code='1101124',name='cash')
insert('accounts',id='liab124',code='2101124',name='debt')
post('balance124','cur124','liab124',123.45)
post('draft124','cur124','liab124',990,'DRAFT')
def liquidity124(end):
    return {r[0]:r[3] for r in db.execute(sql('Dashboard','liquidity'),dict(end=end))}
assert 'cur124' not in liquidity124(9)
assert liquidity124(10)['cur124']==liquidity124(10)['liab124']==123.45
assert all(row[4]==row[0] and row[4] for row in docs97)
print('PASS current balances at cutoff, drafts excluded and source IDs retained')

# OPENING is posted after the linked partner exists. Reapplying sync must not add twice.
for kind,nature in [('CUSTOMER','DEBIT'),('BOTH','DEBIT'),('SUPPLIER','CREDIT')]:
    for debit in [123.45,-123.45,0]:
        key='opening126'+kind+str(debit)
        insert('accounts',id=key,code=key,nature=nature,current_balance=0)
        insert('partners',id=key,type=kind,account_id=key,current_balance=0)
        expected=debit if nature=='DEBIT' else -debit
        if debit:
            post(key,key if debit>0 else 'capital','capital' if debit>0 else key,abs(debit),ref=key,kind='OPENING')
            db.execute(sql('Account','updateAccountBalance'),dict(accountId=key,amount=expected))
        for _ in range(2):
            db.execute(sql('Account','syncPartner'),dict(id=key))
        assert db.execute('SELECT current_balance FROM partners WHERE id=?',(key,)).fetchone()==(expected,)
        assert db.execute('SELECT COUNT(*), COALESCE(SUM(debit-credit),0) FROM journal_entry_lines WHERE journal_entry_id=?',(key,)).fetchone()==(2 if debit else 0,0)
print('PASS opening debit/credit and zero for customers, suppliers and both, linked balance sync')

def has_opening129(account):
    return db.execute(sql('Journal','hasPostedOpening'),dict(account=account)).fetchone()[0]

assert not has_opening129('new129')
post('legacy129','new129','cap129',27,ref='new129',kind='OPENING')
assert has_opening129('new129')
db.execute("UPDATE journal_entries SET status='REVERSED' WHERE id='legacy129'")
assert not has_opening129('new129')
post('legacyLine129','cap129','new129',12,ref='other129',kind='OPENING')
assert has_opening129('new129')
db.execute("UPDATE journal_entries SET is_deleted=1 WHERE id='legacyLine129'")
assert not has_opening129('new129')
post('sales129','new129','cap129',35,ref='new129')
assert not has_opening129('new129')
print('PASS existing partner opening guard by reference or line, reversed, deleted and ordinary activity')

db.execute("UPDATE products SET expiry_date=1767225600000, default_store_id='118A' WHERE id='116a'")
def product_dates(store):
    return {(r[1],r[2]) for r in db.execute(sql('Reports','productExpiries'),dict(scope=store)) if r[0]=='116a'}
assert product_dates('118A')=={('118A','2026-01-01'),('118A','2028-04-01')}
assert product_dates('118B')=={('118B','2028-01-02')}
print('PASS original expiry and posted receipts stay independent per store')

insert('users',id='member136',member_company='A',member_request='new',employee_code='XYZ',
       email='member136@example.test',password_hash='sample',is_active=1)
pending=lambda company: db.execute(sql('User','pendingMembers'),dict(company=company)).fetchall()
assert len(pending('A'))==1 and not pending('B')
offline=lambda: db.execute(sql('User','loginByIdentifierSync'),dict(identifier='member136@example.test',passwordHash='sample')).fetchone()
assert not offline()
confirm=lambda token: db.execute(sql('User','confirmMember'),dict(id='member136',request=token,code='ABC')).rowcount
assert confirm('stale')==0 and len(pending('A'))==1
db.execute(sql('User','rejectMember'),dict(error='email',id='member136',request='new'))
assert not pending('A') and not offline() and db.execute(sql('User','hasPendingMembers')).fetchone()==(1,)
db.execute("UPDATE users SET member_request='corrected',member_error=NULL WHERE id='member136'")
assert confirm('new')==0 and confirm('corrected')==1 and confirm('corrected')==0
assert not pending('A') and offline() and db.execute("SELECT employee_code,is_synced FROM users WHERE id='member136'").fetchone()==('ABC',1)
print('PASS queued members, tenant isolation, conflicts, offline guard and stale/repeated acknowledgments')

# Editing contact details is not a payment or invoice.
db.row_factory=sqlite3.Row
insert('partners',id='debt170',name='Test',type='CUSTOMER',current_balance=57000,updated_at=999)
def reminder_date():
    return next(row['lastActivityDate'] for row in db.execute(sql('Partner','getPartnersWithDebtSync')) if row['id']=='debt170')
assert reminder_date()==0
insert('invoice_headers',id='sale170',invoice_number='sale170',partner_id='debt170',status='POSTED',type='SALES',date=123)
assert reminder_date()==123
print('PASS reminder activity excludes contact edits')

# FEFO isolates stores, ignores tombstones, reserves later sales and excludes future receipts.
for i,(code,month,qty,store,stamp,deleted) in enumerate([
    ('X',5,9,'one',1,0), ('B',6,4,'one',1,0), ('A',9,7,'one',1,0), ('B',6,-1,'one',3,0),
    ('B',6,5,'other',1,0), ('B',6,10,'one',3,0), ('C',2,4,'one',1,1)]):
    insert('stock_movements',id='fefo'+str(i),product_id='lot-test',store_id=store,
           quantity_in=max(qty,0),quantity_out=max(-qty,0),movement_date=stamp,
           lot_code=code,lot_expiry='2027-0%d-01'%month,is_deleted=deleted)
db.row_factory=None
assert db.execute(sql('StockMovement','availableLots'),dict(product='lot-test',store='one',at=2,day='2027-06-01')).fetchall()==[
    ('B','2027-06-01',3),('A','2027-09-01',7)]
print('PASS FEFO order, isolation and time bounds')
assert db.execute(sql("StockMovement","expiredStock"),dict(product="lot-test",store="one",day="2027-06-01")).fetchone()==(9,)

# Run the Room alert query against on-hand quantities, not historical receipts.
alert_sql=sql("Dashboard","expiryCountSync")
badge_sql=sql("Dashboard","expiryAlerts")
def alerts(scope,day):
    end=db.execute("SELECT strftime('%s',?)*1000",(day,)).fetchone()[0]
    args=dict(scope=scope,thresholdMillis=end,defaultDays=30)
    count=db.execute(alert_sql,args).fetchone()[0]
    assert len({r[0] for r in db.execute(badge_sql,args)})==count
    return count
for store in ('alertA','alertB'):
    insert('stores',id=store,name=store)
insert('products',id='alertItem',name='sample',is_active=1,expiry_date=1609459200000)
insert('stock_balances',product_id='alertItem',store_id='alertA',quantity=5)
for n,day,q in [('A','2027-01-31',2),('B','2027-03-01',3)]:
    insert('stock_movements',id='alert'+n,product_id='alertItem',store_id='alertA',lot_code=n,lot_expiry=day,quantity_in=q)
assert alerts('alertA','2027-01-30')==0
assert alerts('alertA','2027-01-31')==1
assert alerts('alertB','2027-01-31')==0
insert('stock_movements',id='disposeA',product_id='alertItem',store_id='alertA',lot_code='A',lot_expiry='2027-01-31',quantity_out=2)
db.execute("UPDATE stock_balances SET quantity=3 WHERE product_id='alertItem'")
assert alerts('alertA','2027-01-31')==0 and alerts('alertA','2027-03-01')==1
db.execute("UPDATE stock_balances SET quantity=4 WHERE product_id='alertItem'")
assert alerts('alertA','2027-01-31')==1 # untracked opening unit is expired
db.execute("UPDATE stock_balances SET quantity=0 WHERE product_id='alertItem'")
assert alerts('alertA','2027-03-01')==0
print('PASS expiry window, lot depletion, fallback, scope and empty stock')

def remaining(store):
    return db.execute(sql('Reports','remainingLots'),dict(storeId=store)).fetchall()
assert remaining('alertA')==[]
db.execute("UPDATE stock_balances SET quantity=3 WHERE product_id='alertItem'")
assert [(r[2],r[6]) for r in remaining('alertA')]==[('B',3)]
assert remaining('alertB')==[]
print('PASS remaining batches exclude disposed stock and isolate warehouses')

def tracked(store):
    return db.execute(sql('StockMovement','trackedBalance'),dict(product='lot-test',store=store)).fetchone()[0]
def batch(store,code,expiry):
    return db.execute(sql('StockMovement','batchBalance'),dict(product='lot-test',store=store,code=code,expiry=expiry)).fetchone()[0]
assert tracked('one')==29 and tracked('other')==5
assert batch('one','B','2027-06-01')==13 and batch('other','B','2027-06-01')==5
assert batch('one','B','2027-09-01')==0 and batch('one','C','2027-02-01')==0
insert('stock_movements',id='return185',product_id='lot-test',store_id='one',lot_code='B',lot_expiry='2027-06-01',quantity_out=13)
assert batch('one','B','2027-06-01')==0 and tracked('one')==16
print('PASS purchase return stock by batch, date and store after depletion')

# Drawer operations split usable and expired balances without mixing warehouses.
def operation(dispose,day='2027-03-02'):
    rows=db.execute(sql('StockMovement','operationRows'),dict(today=day,dispose=dispose))
    return {r[4]:r[7] for r in rows if r[0]=='alertItem'}
assert operation(1)=={'alertA':3} and operation(0)=={}
assert operation(0,'2027-03-01')=={'alertA':3} and operation(1,'2027-03-01')=={}
insert('stock_balances',product_id='alertItem',store_id='alertB',quantity=4)
assert operation(1,'2027-03-01')=={'alertB':4}
db.execute("UPDATE stock_balances SET quantity=5 WHERE product_id='alertItem' AND store_id='alertA'")
assert operation(1,'2027-03-01')=={'alertA':2,'alertB':4}
assert operation(0,'2027-03-01')=={'alertA':3}
print('PASS warehouse operation screens: expired, valid, legacy and isolated balances')

def annual():
    return db.execute(sql('Reports','annualGaps'),dict(start=8100000000000,end=8100000000002)).fetchone()[0]
for i in range(3):
    insert('journal_entries',id='year188'+str(i),entry_date=8100000000000+i,status='POSTED')
assert annual()==2
insert('journal_entry_lines',id='yrD',journal_entry_id='year1880',debit=700)
insert('journal_entry_lines',id='yrC',journal_entry_id='year1880',credit=700)
assert annual()==1
db.execute("UPDATE journal_entry_lines SET credit=699.99 WHERE id='yrC'")
assert annual()==2
print('PASS annual boundaries, empty entry and one-cent imbalance')

# With Jan 31 as the default 30-day threshold, two items have different cutoffs.
insert('stores',id='window189',name='Window')
for pid,days in [('short189',7),('long189',45)]:
    insert('products',id=pid,name=pid,is_active=1,expiry_warning_days=days)
    insert('stock_balances',product_id=pid,store_id='window189',quantity=2)
    insert('stock_movements',id=pid,product_id=pid,store_id='window189',lot_code=pid,
           lot_expiry='2027-02-15',quantity_in=2)
assert alerts('window189','2027-01-30')==0
assert alerts('window189','2027-01-31')==1
assert alerts('window189','2027-03-09')==1
assert alerts('window189','2027-03-10')==2
db.execute("UPDATE products SET expiry_warning_days=NULL WHERE id='long189'")
assert alerts('window189','2027-01-31')==0
assert alerts('window189','2027-02-15')==1
print('PASS per-item alert windows 7, 45 and inherited 30 days')

for kind in ('SALES','PURCHASE'):
    for state in ('DRAFT','POSTED'):
        key='period189'+kind+state
        insert('invoice_headers',id=key,invoice_number=key,type=kind,status=state,date=100,due_date=150,net_amount=42)
        db.execute(sql('Invoice','updateDateSync'),dict(ms=200,id=key))
        row=db.execute("SELECT date,due_date,net_amount FROM invoice_headers WHERE id=?",(key,)).fetchone()
        assert row==((200,None,42) if state=='DRAFT' else (100,150,42))
print('PASS only sales and purchase drafts can change date, posted dates and amounts preserved')

# Source links use document IDs and exact batch identity, never the visible invoice number.
db.execute('SAVEPOINT trace203')
for key,store,status in [('src203','A','POSTED'),('other203','B','POSTED'),('draft203','A','DRAFT')]:
    insert('invoice_headers',id=key,type='PURCHASE',status=status,invoice_number='number-'+key)
    insert('stock_movements',id=key,product_id='p203',store_id=store,lot_code='L',lot_expiry='2028-06-01',
           movement_type='PURCHASE',reference_type='PURCHASE',reference_id=key,quantity_in=2,movement_date=1)
args=dict(product='p203',store='A',code='L',expiry='2028-06-01')
trace=sql('Reports','batchMovements')
assert [r[0] for r in db.execute(trace,args) if r[0]]==['src203']
assert not db.execute(trace,dict(args,expiry='2028-06-02')).fetchall()
insert('invoice_headers',id='ret203',type='PURCHASE_RETURN',status='POSTED',reference_invoice_id='src203')
insert('stock_movements',id='ret203',product_id='p203',store_id='A',lot_code='L',lot_expiry='2028-06-01',
       movement_type='PURCHASE_RETURN',reference_type='PURCHASE_RETURN',reference_id='ret203',quantity_out=1,movement_date=2)
assert [r[0] for r in db.execute(trace,args) if r[0]]==['ret203','src203']
prior=sql('StockMovement','returnedLots')
assert len(db.execute(prior,dict(product='p203',source='src203',kind='PURCHASE_RETURN')).fetchall())==1
assert not db.execute(prior,dict(product='p203',source='other203',kind='PURCHASE_RETURN')).fetchall()
db.execute('ROLLBACK TO trace203')
db.execute('RELEASE trace203')
print('PASS batch source drill-down, linked prior returns, warehouse and expiry isolation')
