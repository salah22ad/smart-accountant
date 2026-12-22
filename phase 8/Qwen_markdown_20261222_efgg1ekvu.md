# خطة إصلاح وتطوير مشروع Smart-Accountant (الإصدار 2 - تركيز على كود الأندرويد)

> **⚠️ ملاحظة:** تم استبعاد تعديلات `firestore.rules` مؤقتاً حتى يتم إعداد Firebase Functions. التركيز الآن على منع تسريب البيانات محلياً وإصلاح المنطق المحاسبي والمزامنة.

## طريقة التنفيذ:
1. افتح الطرفية (Terminal).
2. انتقل لمجلد المشروع: `cd /home/ha-linux/sf_Android_Application/Smart-Accountant`
3. انسخ الكود الموجود داخل كل مرحلة والصقه في الطرفية واضغط Enter.
4. راجع المخرجات (Output) وانسخها لي في ردك القادم.

---

## المرحلة 1: عزل البيانات المحلي عند تسجيل الخروج (P0)
**الهدف:** مسح مفاتيح الجلسة الحساسة (`KEY_ACTIVE_COMPANY_ID`, `KEY_SYNC_CURSOR_MS`, إلخ) من `SharedPreferences` عند تسجيل الخروج لمنع عرض بيانات شركة سابقة لمستخدم جديد على نفس الجهاز.

```bash
python3 - <<'PYEOF'
import os
from pathlib import Path

BASE_DIR = Path("/home/ha-linux/sf_Android_Application/Smart-Accountant")
results = []

# البحث عن LoginActivity.java أو أي نشاط يتعامل مع تسجيل الخروج
logout_paths = list(BASE_DIR.rglob("LoginActivity.java")) + list(BASE_DIR.rglob("MainActivity.java"))

# نفضل LoginActivity إذا وجد
target_path = None
for p in logout_paths:
    if "LoginActivity.java" in str(p):
        target_path = p
        break
if not target_path and logout_paths:
    target_path = logout_paths[0]

if target_path:
    content = target_path.read_text()
    target_path.with_suffix(".java.backup").write_text(content)
    
    if "clearLocalSessionData" not in content:
        # إضافة دالة مسح البيانات الآمنة
        helper_method = """
    // [AUTO-FIX P0]: مسح بيانات الجلسة المحلية عند تسجيل الخروج لمنع تسريب بيانات الشركات
    private void clearLocalSessionData(android.content.Context context) {
        try {
            android.content.SharedPreferences prefs = android.preference.PreferenceManager.getDefaultSharedPreferences(context);
            prefs.edit()
                .remove("KEY_ACTIVE_COMPANY_ID")
                .remove("KEY_SYNC_CURSOR_MS")
                .remove("KEY_LAST_BEACON_SIG")
                .remove("user_session")
                .apply();
            android.util.Log.i("SECURITY_FIX", "Local session data cleared on logout");
        } catch (Exception e) {
            android.util.Log.e("SECURITY_FIX", "Error clearing session data", e);
        }
    }
"""
        # إدراج الدالة قبل القوس المغلق الأخير للكلاس
        new_content = content.rstrip()
        if new_content.endswith("}"):
            new_content = new_content[:-1] + helper_method + "}\n"
            target_path.write_text(new_content)
            results.append(f"✅ {target_path.name}: تم إضافة دالة clearLocalSessionData بنجاح.")
        else:
            results.append(f"⚠️ {target_path.name}: لم يتم العثور على نهاية الكلاس لإضافة الدالة.")
            
        # محاولة إضافة استدعاء للدالة داخل دالة logout أو onClick إذا وجدت
        if "logout" in content.lower() or "signOut" in content.lower():
            results.append("💡 تلميح: يرجى يدوياً إضافة `clearLocalSessionData(this);` داخل دالة تسجيل الخروج في الملف أعلاه.")
    else:
        results.append(f"⚠️ {target_path.name}: دالة مسح البيانات موجودة مسبقاً.")
else:
    results.append("❌ لم يتم العثور على LoginActivity.java أو MainActivity.java للتعديل.")

print("\n--- 🛡️ نتائج المرحلة 1: عزل البيانات المحلي ---")
for r in results: print(r)
PYEOF