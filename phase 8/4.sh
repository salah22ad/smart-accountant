python3 - <<'PYEOF'
import os
from pathlib import Path
from datetime import datetime

BASE_DIR = Path("/home/ha-linux/sf_Android_Application/Smart-Accountant")
report_file = BASE_DIR / "repair_report_v2.txt"

report = [
    "=== تقرير التحقق من إصلاحات Smart-Accountant (v2) ===",
    f"التاريخ: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}",
    "ملاحظة: تم استبعاد firestore.rules مؤقتاً انتظاراً لـ Firebase Functions",
    "==================================================\n"
]

backup_files = list(BASE_DIR.rglob("*.backup"))
report.append(f"عدد الملفات التي تم عمل نسخة احتياطية لها: {len(backup_files)}")
for bf in backup_files:
    report.append(f"  - {bf.relative_to(BASE_DIR)}")

report.append("\n--- فحص التعديلات المحددة ---")

# 1. فحص عزل البيانات
logout_paths = list(BASE_DIR.rglob("LoginActivity.java")) + list(BASE_DIR.rglob("MainActivity.java"))
found_clear = False
for p in logout_paths:
    if "clearLocalSessionData" in p.read_text():
        found_clear = True
        break

if found_clear:
    report.append("✅ عزل البيانات: تم إضافة دالة clearLocalSessionData لمنع تسريب الجلسة.")
else:
    report.append("❌ عزل البيانات: لم يتم العثور على دالة مسح الجلسة.")

# 2. فحص SapAccountGuard
guard_paths = list(BASE_DIR.rglob("SapAccountGuard.java"))
if guard_paths and ("level == 3" in guard_paths[0].read_text() or "getLevel() == 3" in guard_paths[0].read_text()):
    report.append("✅ SapAccountGuard.java: تم إصلاح فلتر مستويات الحسابات.")
else:
    report.append("❌ SapAccountGuard.java: لم يتم العثور على إصلاح مستويات الحسابات.")

# 3. فحص AppRepository
repo_paths = list(BASE_DIR.rglob("AppRepository.java"))
if repo_paths and "@Deprecated" in repo_paths[0].read_text():
    report.append("✅ AppRepository.java: تم وسم دوال الاختراق المحاسبي بـ Deprecated.")
else:
    report.append("❌ AppRepository.java: لم يتم وسم الدوال المخالفة.")

report_str = "\n".join(report)
report_file.write_text(report_str)
print("\n" + report_str)
print(f"\n💾 تم حفظ التقرير في: {report_file}")
print("📤 يرجى نسخ المخرجات أعلاه أو محتوى ملف repair_report_v2.txt وإرسالها في ردك القادم.")
PYEOF