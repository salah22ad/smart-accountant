"""Check R8 output without distributing the private mapping or release keys."""
from pathlib import Path
import re
import sys
from zipfile import ZipFile

root = Path(sys.argv[1] if len(sys.argv)>1 else 'app/build/outputs')
apk, = (root/'apk/release').glob('*.apk')
with ZipFile(apk) as package:
    resources = [f for f in package.namelist() if f.startswith('res/')]
    print('APK bytes',apk.stat().st_size, 'DEX bytes', sum(f.file_size for f in package.infolist() if f.filename.endswith('.dex')))
    print('Resources',len(resources),'short paths',sum(len(Path(f).stem)<=3 for f in resources))
    assert not any(f.endswith(('mapping.txt','.java','.kt','.pro')) for f in package.namelist())

prefix = 'com.hpp.accountantpro.'
worker = prefix+'sync.CloudSyncWorker'
engine = prefix+'accounting.AccountingEngine'
classes = {}
methods = set()
renamed = set()
owner = ''
with (root/'mapping/release/mapping.txt').open() as mapping:
    for line in mapping:
        if line.startswith('#') or ' -> ' not in line:
            continue
        source, target = line.strip().split(' -> ',1)
        if not line.startswith(' '):
            owner = source
            if owner.startswith(prefix):
                classes[owner] = target.rstrip(':')
            continue
        if not owner.startswith(prefix) or '(' not in source:
            continue
        signature = source.split(')',1)[0].split()[-1]
        name = signature.split('(',1)[0]
        if '.' in name or name.startswith('<'):
            continue
        key = (owner,signature)
        methods.add(key)
        if name != target:
            renamed.add(key)
print('Renamed app classes',sum(a!=b for a,b in classes.items()),'of',len(classes))
print('Renamed method signatures',len(renamed),'of',len(methods))
print('Engine',classes.get(engine),'Worker',classes.get(worker))
assert classes.get(worker)==worker, 'Pending WorkManager jobs require the stable worker name'
assert classes.get(engine)!=engine, 'AccountingEngine still exposed'
assert not any(c==t and c!=worker and c.startswith((prefix+'sync.',prefix+'data.cloud.')) for c,t in classes.items())
