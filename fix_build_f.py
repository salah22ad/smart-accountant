import pathlib
import re
import sys

root = pathlib.Path("app/src/main/java")
if not root.exists():
    print("❌ نفّذ السكربت من الجذر الرئيسي للمستودع smart-accountant")
    sys.exit(1)

changed = []

# 1) إصلاح EnumMap<EncodeHintType.class> في BarcodeGenerator.java (أو أي ملف مشابه)
for p in root.rglob("*.java"):
    src = p.read_text(encoding="utf-8")
    new_src = re.sub(
        r"new\s+EnumMap<\s*([A-Za-z0-9_]+)\.class\s*>\(\s*\1\.class\s*\)",
        r"new EnumMap<>(\1.class)",
        src,
    )
    if new_src != src:
        p.write_text(new_src, encoding="utf-8")
        changed.append(f"EnumMap fix -> {p}")

# 2) إصلاح تكرار الحزمة و CloudAuthRepository في MainActivity.java
for p in root.rglob("MainActivity.java"):
    src = p.read_text(encoding="utf-8")
    new_src = src.replace(
        "com.hpp.accountantpro.data.cloud.com.hpp.accountantpro.sync.AppSyncLifecycleManager.stopAllOnLogout();",
        "com.hpp.accountantpro.sync.AppSyncLifecycleManager.stopAllOnLogout();",
    )
    # تأهيل CloudAuthRepository بمساره الكامل لضمان عدم فشل الاستيراد
    new_src = re.sub(
        r"(?<![.\w])CloudAuthRepository\.unregisterCurrentDeviceOnLogout\(",
        "com.hpp.accountantpro.data.cloud.CloudAuthRepository.unregisterCurrentDeviceOnLogout(",
        new_src,
    )
    if new_src != src:
        p.write_text(new_src, encoding="utf-8")
        changed.append(f"Logout fix  -> {p}")

if not changed:
    print("⚠️ لم يتم العثور على الأنماط المطلوبة (ربما تم إصلاحها مسبقاً).")
else:
    print("✅ تم إصلاح الملفات التالية بنجاح:")
    for item in changed:
        print("  -", item)
