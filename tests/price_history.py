"""Exercise the production Room query using SQLite without an Android device."""
from pathlib import Path
import re
import sqlite3

source = next((Path(__file__).resolve().parents[1] / 'app/src/main/java').rglob('InvoiceDao.java')).read_text()
query = source.split('Double lastSalePrice(')[0].rsplit('@Query(', 1)[1]
sql = ''.join(re.findall(r'"([^"]+)"', query))
db = sqlite3.connect(':memory:')
db.executescript("""
CREATE TABLE invoice_headers(id, date, created_at, partner_id, type, status, is_deleted, currency_id);
CREATE TABLE invoice_details(id, invoice_id, created_at, product_id, unit_id, conversion_factor, price, quantity, is_deleted);
""")
for i, customer in enumerate(['A','B','A','A','A','A','A','A','A','A'], 1):
    db.execute('INSERT INTO invoice_headers VALUES (?,?,?,?,?,?,?,?)',
               (i, i, i, customer, 'SALES_RETURN' if i == 3 else 'SALES',
                'DRAFT' if i == 4 else 'POSTED', int(i == 5), 'USD' if i == 6 else 'YER'))
    db.execute('INSERT INTO invoice_details VALUES (?,?,?,?,?,?,?,?,?)',
               (i, i, i, 'p', 'box' if i == 7 else None, 12 if i == 7 else 1,
                i * 100, 0 if i == 8 else 1, int(i == 9)))

def price(customer=None, unit=None, factor=1, currency='YER'):
    row = db.execute(sql, dict(customer=customer, product='p', unit=unit,
                               factor=factor, currency=currency, current=10)).fetchone()
    return row[0] if row else None

assert price('A') == 100
assert price() == 200
assert price('C') is None
assert price('A', 'box', 12) == 700
assert price('A', 'box', 6) is None
assert price('A', currency='USD') == 600
print('Six sale history checks passed')
