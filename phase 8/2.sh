python3 - <<'PYEOF'
import os
from pathlib import Path

BASE_DIR = Path("/home/ha-linux/sf_Android_Application/Smart-Accountant")
results = []

# 1. إصلاح SapAccountGuard
guard_paths = list(BASE_DIR.rglob("SapAccountGuard.java"))
if guard_paths:
    guard_path = guard_paths[0]
    content = guard_path.read_text()
    guard_path.with_suffix(".java.backup").write_text(content)
    
    if "a.level == 4" in content or "getLevel() == 4" in content:
        new_content = content.replace("a.level == 4", "(a.level == 4 || a.level == 3)").replace("getLevel() == 4", "(getLevel() == 4 || getLevel() == 3)")
        guard_path.write_text(new_content)
        
        if "(a.level == 4 || a.level == 3)" in guard_path.read_text() or "(getLevel() == 4 || getLevel() == 3)" in guard_path.read_text():
            results.append("✅ SapAccountGuard.java: تم تعديل الفلتر ليشمل حسابات المستوى 3 و 4 (إصلاح ظهور المصروفات).")
        else:
            results.append("❌ SapAccountGuard.java: فشل في تعديل شرط المستوى.")
    else:
        results.append("⚠️ SapAccountGuard.java: لم يتم العثور على الشرط a.level == 4، يرجى المراجعة اليدوية.")
else:
    results.append("❌ SapAccountGuard.java: لم يتم العثور على الملف.")

# 2. وسم دوال AppRepository المخالفة
app_repo_paths = list(BASE_DIR.rglob("AppRepository.java"))
if app_repo_paths:
    repo_path = app_repo_paths[0]
    content = repo_path.read_text()
    repo_path.with_suffix(".java.backup").write_text(content)
    
    modifications = 0
    if "@Deprecated" not in content and "addPaymentToBox" in content:
        new_content = content.replace(
            "public void addPaymentToBox",
            "@Deprecated // [AUTO-FIX P1]: ممنوع التعديل المباشر للأرصدة، يجب استخدام AccountingEngine\n    public void addPaymentToBox"
        )
        new_content = new_content.replace(
            "public void updateAccountBalance",
            "@Deprecated // [AUTO-FIX P1]: ممنوع التعديل المباشر للأرصدة، يجب استخدام AccountingEngine\n    public void updateAccountBalance"
        )
        repo_path.write_text(new_content)
        modifications += 1
        
    if modifications > 0:
        results.append(f"✅ AppRepository.java: تم وسم الدوال المخالفة للقيد المزدوج بـ @Deprecated.")
    else:
        results.append("⚠️ AppRepository.java: لم يتم العثور على الدوال المستهدفة أو تم وسمها مسبقاً.")
else:
    results.append("❌ AppRepository.java: لم يتم العثور على الملف.")

print("\n--- 📊 نتائج المرحلة 2: سلامة المنطق المحاسبي ---")
for r in results: print(r)
PYEOF