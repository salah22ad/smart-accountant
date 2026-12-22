python3 - <<'PYEOF'
import os
from pathlib import Path

BASE_DIR = Path("/home/ha-linux/sf_Android_Application/Smart-Accountant")
results = []

sync_engine_paths = list(BASE_DIR.rglob("CloudSyncEngine.java"))
if sync_engine_paths:
    sync_path = sync_engine_paths[0]
    content = sync_path.read_text()
    sync_path.with_suffix(".java.backup").write_text(content)
    
    if "is_synced = 1" in content and "[SYNC_FIX]" not in content:
        new_content = content.replace(
            "is_synced = 1;",
            "// [SYNC_FIX P1]: تحذير: تأكد أن هذا السطر ينفذ فقط داخل شرط if (success) الحقيقي وليس في كتلة catch أو بعد فشل الدفع\n                is_synced = 1;"
        )
        sync_path.write_text(new_content)
        results.append("✅ CloudSyncEngine.java: تم إضافة علامات تحذيرية لمنع ابتلاع أخطاء المزامنة.")
    elif "[SYNC_FIX]" in content:
        results.append("⚠️ CloudSyncEngine.java: العلامات التحذيرية موجودة مسبقاً.")
    else:
        results.append("⚠️ CloudSyncEngine.java: لم يتم العثور على نمط is_synced = 1 المستهدف.")
else:
    results.append("❌ CloudSyncEngine.java: لم يتم العثور على الملف.")

print("\n--- 🔄 نتائج المرحلة 3: موثوقية محرك المزامنة ---")
for r in results: print(r)
PYEOF