
# -*- coding: utf-8 -*-
# P1-2: منع تجاوز قلب الأستاذ + عكس سند السداد المرتبط بفاتورة + حراسة زر العكس
import os, re, sys

def fail(msg):
    print("❌ فشل: " + msg); sys.exit(1)

def read(p):
    if not os.path.exists(p): fail("الملف غير موجود: " + p)
    with open(p, encoding="utf-8") as f: return f.read()

def write(p, t):
    with open(p, "w", encoding="utf-8") as f: f.write(t)

def anchored(text, needle, n, label):
    c = text.count(needle)
    if c != n: fail(f"المرساة [{label}] وردت {c} مرة والمتوقع {n}")

def remove_method(src, signature, label):
    i = src.find(signature)
    if i < 0: fail("لم أجد توقيع الدالة: " + label)
    j = src.find("{", i)
    if j < 0: fail("قوس فاتح مفقود: " + label)
    depth, k = 0, j
    while k < len(src):
        if src[k] == "{": depth += 1
        elif src[k] == "}":
            depth -= 1
            if depth == 0: break
        k += 1
    if depth != 0: fail("أقواس غير متوازنة: " + label)
    end = k + 1
    if end < len(src) and src[end] == "\n": end += 1
    return src[:i] + src[end:]

changed = []

# ============ 1) AppRepository: حذف addPaymentToBox و updateAccountBalance ============
p = "app/src/main/java/com/hpp/accountantpro/data/AppRepository.java"
s = read(p)
sig1 = "    public void addPaymentToBox(String boxId, double amount, String desc) {"
sig2 = "    public void updateAccountBalance(String accountId, double amount) {"
anchored(s, sig1, 1, "addPaymentToBox")
anchored(s, sig2, 1, "updateAccountBalance")
if "addPaymentToBox" in s.replace(sig1, "") :
    fail("يبدو أن addPaymentToBox لها مراجع أخرى — راجع يدوياً")
s = remove_method(s, sig1, "addPaymentToBox")
s = remove_method(s, sig2, "updateAccountBalance")
s = re.sub(r"\n{3,}", "\n\n", s)
write(p, s); changed.append(p)
print("✅ AppRepository: حُذفت addPaymentToBox و updateAccountBalance (قلب الأستاذ معزول)")

# ============ 2) AccountingEngine: عكس سند قبض/صرف يحدّث سداد الفاتورة ============
p = "app/src/main/java/com/hpp/accountantpro/accounting/AccountingEngine.java"
s = read(p)
anchor = (
'''        original.status = "REVERSED";
        original.reversedByEntryId = reversal.id;
        original.updatedAt = System.currentTimeMillis();
        original.isSynced = false;
        journalDao.updateEntry(original);''')
anchored(s, anchor, 1, "updateEntry(original)")
inject = anchor + '''

        // P1-2: عكس سند قبض/صرف مرتبط بفاتورة يحدّث سداد الفاتورة داخل نفس المعاملة (ذرّياً)
        if ("RECEIPT".equals(refType) || "PAYMENT".equals(refType)) {
            Voucher linkedVoucher = (original.referenceId != null && !original.referenceId.trim().isEmpty())
                    ? voucherDao.getVoucherByIdSync(original.referenceId.trim()) : null;
            if (linkedVoucher != null && linkedVoucher.invoiceId != null && !linkedVoucher.invoiceId.trim().isEmpty()) {
                InvoiceHeader linkedInvoice = invoiceDao.getInvoiceHeaderByIdSync(linkedVoucher.invoiceId.trim());
                if (linkedInvoice != null) {
                    double refunded = Math.max(0.0, linkedVoucher.amount);
                    linkedInvoice.paidAmount = Math.max(0.0, linkedInvoice.paidAmount - refunded);
                    linkedInvoice.remainingAmount = Math.max(0.0, linkedInvoice.remainingAmount + refunded);
                    linkedInvoice.paymentType = linkedInvoice.remainingAmount > 0.005 ? "CREDIT" : "CASH";
                    linkedInvoice.updatedAt = System.currentTimeMillis();
                    linkedInvoice.isSynced = false;
                    invoiceDao.updateHeader(linkedInvoice);
                }
            }
        }'''
s = s.replace(anchor, inject)
# ضمان الاستيرادات
if "import com.hpp.accountantpro.data.entities.Voucher;" not in s \
   and "import com.hpp.accountantpro.data.entities.*;" not in s:
    imp_anchor = "import com.hpp.accountantpro.data.enums.InvoiceStatus;"
    anchored(s, imp_anchor, 1, "InvoiceStatus import")
    s = s.replace(imp_anchor, imp_anchor + "\nimport com.hpp.accountantpro.data.entities.Voucher;")
if "import com.hpp.accountantpro.data.entities.InvoiceHeader;" not in s \
   and "import com.hpp.accountantpro.data.entities.*;" not in s:
    imp_anchor = "import com.hpp.accountantpro.data.enums.InvoiceStatus;"
    s = s.replace(imp_anchor, imp_anchor + "\nimport com.hpp.accountantpro.data.entities.InvoiceHeader;")
write(p, s); changed.append(p)
print("✅ AccountingEngine: عكس سند RECEIPT/PAYMENT يحدّث paid_amount/remaining/paymentType ذرّياً")

# ============ 3) JournalEntriesActivity: حجب القيود المولدة + صلاحية canManageJournals ============
p = "app/src/main/java/com/hpp/accountantpro/ui/reports/JournalEntriesActivity.java"
s = read(p)
old = '''                boolean canReverse = !"REVERSED".equals(entry.status) && !"REVERSAL".equals(entry.referenceType);'''
anchored(s, old, 1, "canReverse")
new = '''                // P1-2: حجب زر العكس عن القيود المولدة آلياً + فرض صلاحية canManageJournals
                java.util.Set<String> blockedReverseTypes = new java.util.HashSet<>(java.util.Arrays.asList(
                        "SALES", "PURCHASE", "SALES_RETURN", "PURCHASE_RETURN",
                        "COGS", "COGS_RETURN", "STOCK_AUDIT", "OPENING_STOCK", "REVERSAL"));
                String refTypeForUi = entry.referenceType != null
                        ? entry.referenceType.trim().toUpperCase(java.util.Locale.US) : "";
                User rbacUser = SessionManager.getInstance(this).getCurrentUser();
                boolean canManageJournals = rbacUser != null
                        && (rbacUser.canManageJournals || rbacUser.isSuperAdmin);
                boolean canReverse = canManageJournals
                        && !"REVERSED".equals(entry.status)
                        && !"REVERSAL".equals(refTypeForUi)
                        && !blockedReverseTypes.contains(refTypeForUi);'''
s = s.replace(old, new)
old2 = '''    private void confirmReverseEntry(JournalEntry entry) {
        new MaterialAlertDialogBuilder(this)'''
anchored(s, old2, 1, "confirmReverseEntry")
new2 = '''    private void confirmReverseEntry(JournalEntry entry) {
        // P1-2: حارس صلاحية إدارة القيود
        User rbacUser = SessionManager.getInstance(this).getCurrentUser();
        if (rbacUser == null || !(rbacUser.canManageJournals || rbacUser.isSuperAdmin)) {
            Toast.makeText(this, getString(R.string.err_no_journal_permission), Toast.LENGTH_LONG).show();
            return;
        }
        new MaterialAlertDialogBuilder(this)'''
s = s.replace(old2, new2)
write(p, s); changed.append(p)
print("✅ JournalEntriesActivity: زر العكس محجوب عن القيود المولدة + RBAC مفرود")

# ============ 4) الموارد النصية ============
for path, txt in [
    ("app/src/main/res/values/strings.xml",
     '    <string name="err_no_journal_permission">You do not have permission to manage journals</string>'),
    ("app/src/main/res/values-ar/strings.xml",
     '    <string name="err_no_journal_permission">لا تملك صلاحية إدارة القيود المطلوبة</string>'),
]:
    s = read(path)
    if 'err_no_journal_permission' in s:
        print("ℹ️ موجود مسبقاً:", path); continue
    anchored(s, "</resources>", 1, "</resources> في " + path)
    s = s.replace("</resources>", txt + "\n</resources>")
    write(path, s); changed.append(path)
    print("✅ أُضيف النص إلى", path)

print("\n" + "=" * 60)
print("🎉 P1-2 اكتمل. الملفات المعدّلة:")
for c in changed: print("  -", c)
print("=" * 60)
print("""
الخطوات التالية (نفّذها بنفسك في Termux):
  1) ./gradlew :app:compileDebugJavaWithJavac :app:testDebugUnitTest
  2) إذا نجح البناء والتوليد أنشأ مخططات Room:
     git add app/schemas  (وأرفق 7.json إن تولّد — بند P1-11)
  3) git add -A
     git commit -m "P1-2: isolate general ledger, reverse payment vouchers update invoice settlement atomically, RBAC-guard reverse button"
""")

