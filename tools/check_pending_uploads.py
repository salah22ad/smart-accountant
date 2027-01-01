from pathlib import Path
import re,sqlite3,xml.etree.ElementTree as ET
s=next(Path('app/src').rglob('ReportsDao.java')).read_text()
query=''.join(re.findall('"([^"]+)"',s.split('String PENDING_BY_TYPE =')[1].split(';')[0]))
docs=''.join(re.findall('"([^"]+)"',s.split('List<String> waitingDocuments')[0].split('@Query(')[-1]))
con=sqlite3.connect(':memory:')
for i,t in enumerate(re.findall('FROM (\\w+) WHERE',query)):
 con.execute(f'CREATE TABLE {t}(is_synced,status,member_request,is_deleted,invoice_number,voucher_number,entry_number,shift_number)')
 con.execute(f"INSERT INTO {t} VALUES (0,'POSTED','requested',0,'INV','V','J','S')")
 con.execute(f"INSERT INTO {t} VALUES (1,'POSTED',NULL,0,'ignore','ignore','ignore','ignore')")
con.execute("INSERT INTO invoice_headers(is_synced,status) VALUES (0,'DRAFT')")
con.execute("INSERT INTO users(member_request,is_deleted) VALUES ('pending',1)")
assert list(con.execute(query))==[(i,0 if i<4 else 1 if i==4 else 2,1) for i in range(13)]
assert list(con.execute(docs))==[('INV',),('V',),('J',),('S',)]
assert con.execute('SELECT SUM(amount) FROM ('+query+')').fetchone()==(13,)
for p in Path('app/src/main/res').glob('values*/sync114.xml'):
 assert len(ET.parse(p).findall(".//string-array[@name='pending_types194']/item"))==13
print('OK')
