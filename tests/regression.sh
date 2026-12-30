#!/usr/bin/env bash
# Run from either repo layout with Android SDK, both npm installs and the local Firestore emulator ready.
set -euo pipefail
cd "$(dirname "$0")/.."
firebase_dir="${SAFI_FIREBASE_DIR:-../safi-firebase}"
export FIRESTORE_EMULATOR_HOST="${FIRESTORE_EMULATOR_HOST:-127.0.0.1:8181}"
[[ "$FIRESTORE_EMULATOR_HOST" =~ ^127\.0\.0\.1:[0-9]+$ ]] || { echo "Local Firestore emulator required"; exit 2; }
test -f "$firebase_dir/functions/test/payroll.test.js"
git log -1 --oneline
git -C "$firebase_dir" log -1 --oneline
python3 tests/ledger_reports.py
python3 tests/report_surfaces.py
python3 tests/staff_history.py
python3 tests/price_history.py
python3 tests/upgrade_sql.py
bash gradlew "$@" :app:assembleDebug :app:testDebugUnitTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
files=list(Path("app/build/test-results/testDebugUnitTest").glob("TEST-*.xml"))
assert files
suites=[ET.parse(f).getroot() for f in files]
for key in ("tests","failures","errors","skipped"):
    print("Android",key,sum(int(s.get(key,"0")) for s in suites))
PY
(
    cd "$firebase_dir"
    for suite in tests/*.mjs; do node "$suite"; done
    node --test functions/test/*.test.js
)
