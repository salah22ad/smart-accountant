"""Check audit/editor label parity and exercise shift names on SQLite."""
from pathlib import Path
import re
import sqlite3
import xml.etree.ElementTree as ET

main = Path(__file__).resolve().parents[1] / "app/src/main"
ui = main / "java/com/hpp/accountantpro/ui"
editor = (ui / "settings/UserEditorBottomSheet.java").read_text()
labels = (ui / "reports/StaffChangeLabels.java").read_text()
checks = dict(re.findall(r'tempUser\.(\w+) = isBoxChecked\("(\w+)"\)', editor))
titles = dict(re.findall(r'\{"(\w+)",\s*String.valueOf\(R.string\.(\w+)\)', editor))
mapping = dict(re.findall(r'case "(\w+)": return R.string.(\w+);', labels))
assert len(checks) >= 28
for field, toggle in checks.items():
    assert mapping[field] == titles[toggle], field
for folder in ["values", "values-ar"]:
    strings = {s.get("name") for path in (main/"res"/folder).glob("*.xml")
               for s in ET.parse(path).findall("string")}
    assert not set(mapping.values()) - strings, set(mapping.values()) - strings

source = (ui / "reports/executive/OperationsReport.java").read_text()
query = re.search(r'SHIFTS = "(.*?)";', source)[1]
db = sqlite3.connect(":memory:")
db.executescript("""
CREATE TABLE users(id, full_name);
CREATE TABLE cash_shifts(id,shift_number,user_name,user_id,status,opened_at,closed_at,
  opening_balance,expected_closing_balance,actual_closing_balance,variance,
  transit_amount,approved_at,notes,approved_by);
CREATE TABLE journal_entries(total_debit,reference_id,reference_type,status,is_deleted);
INSERT INTO users VALUES ('uid','سليم');
INSERT INTO cash_shifts(id,user_name,user_id) VALUES
 (1,NULL,'uid'),(2,'uid','uid'),(3,'نور','uid'),(4,NULL,'missing');
""")
assert [row[2] for row in db.execute(query+"1 ORDER BY s.id")] == ["سليم","سليم","نور",""]
print("PASS",len(checks),"bilingual permission labels and shift name fallbacks")
