
# -*- coding: utf-8 -*-
# Batch 5: P1-7 (Z-Report) + P1-8 (الأرصدة وكشف الحساب) + P1-9 (RBAC)
#          + P1-10 (PDF/Excel/طابعة) + P1-11 (تصادم الأكواد) + P1-12 (واجهة)
import os, re, sys

def fail(msg):
    print("❌ فشل: " + msg); sys.exit(1)

def read(p):
    if not os.path.exists(p): fail("الملف غير موجود: " + p)
    with open(p, encoding="utf-8") as f: return f.read()

def write(p, t):
    with open(p, "w", encoding="utf-8") as f: f.write(t)

def must_replace(s, old, new, label):
    c = s.count(old)
    if c != 1: fail(f"المرساة [{label}] وردت {c} والمتوقع 1")
    print("✅ " + label)
    return s.replace(old, new)

def try_replace(s, old, new, label):
    c = s.count(old)
    if c != 1:
        print(f"⚠️ [{label}] وردت {c} — تخطٍ (راجع يدوياً)")
        return s, False
    print("✅ " + label)
    return s.replace(old, new), True

def find_file(name):
    for root, dirs, files in os.walk("app/src/main/java"):
        if name in files: return os.path.join(root, name)
    return None

# ============ ترقيع متبقٍّ من Batch 4: سند فكة المشتريات (نوعه RECEIPT) ============
p = "app/src/main/java/com/hpp/accountantpro/accounting/AccountingEngine.java"
s = read(p)
s = must_replace(s, '''                boxDao.updateBoxBalance(changeBoxId, changeBoxAmount);
                Voucher cv = buildInvoiceVoucher("RECEIPT", header, changeBoxId, changeLocal,
                        changeLocal, 1.0, baseSymbol, changeDesc, invDate);''',
'''                boxDao.updateBoxBalance(changeBoxId, changeBoxAmount);
                // P1-3: سند الفكة يحمل سعر ورمز عملة صندوق الفكة الفعليين
                String changeBoxSymbol = resolveCurrencySymbol(changeBoxCur, baseSymbol);
                Voucher cv = buildInvoiceVoucher("RECEIPT", header, changeBoxId, changeLocal,
                        changeBoxAmount, changeBoxRate, changeBoxSymbol, changeDesc, invDate);''',
"P1-3(ترقيع): سند فكة المشتريات حمل سعر ورمز صندوق الفكة")
write(p, s)

# ============================ P1-7: Z-Report ============================
# 7-أ: مفاتيح جديدة في PrefsManager
p = "app/src/main/java/com/hpp/accountantpro/utils/PrefsManager.java"
s = read(p)
s = must_replace(s, '    public static final String KEY_LAST_SHIFT_CLOSE_TIME = "last_shift_close_time";',
'''    public static final String KEY_LAST_SHIFT_CLOSE_TIME = "last_shift_close_time";
    // P1-7: وقت آخر إغلاق وردية لكل صندوق + P1-10: هوية الطابعة
    public static final String KEY_LAST_SHIFT_CLOSE_BOX_PREFIX = "last_shift_close_";
    public static final String KEY_PRINTER_MAC = "printer_mac_address";
    public static final String KEY_PRINTER_WIFI_IP = "printer_wifi_ip";''',
"P1-7: مفاتيح PrefsManager (كل صندوق + طابعة)")
write(p, s)

# 7-ب: استعلامات مفلترة بـ box_id في DashboardDao
p = "app/src/main/java/com/hpp/accountantpro/data/dao/DashboardDao.java"
s = read(p)
queries = '''
    // P1-7: استعلامات Z-Report مفلترة بالصندوق المختار
    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'SALES' THEN net_amount WHEN type = 'SALES_RETURN' THEN -net_amount ELSE 0.0 END), 0.0) " +
            "FROM invoice_headers WHERE type IN ('SALES','SALES_RETURN') AND status = 'POSTED' AND is_deleted = 0 " +
            "AND date BETWEEN :start AND :end AND box_id = :boxId")
    double getSalesTotalByBoxSync(long start, long end, String boxId);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'RECEIPT' AND is_deleted = 0 " +
            "AND date BETWEEN :start AND :end AND box_id = :boxId")
    double getReceiptsTotalByBoxSync(long start, long end, String boxId);

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM vouchers WHERE type = 'PAYMENT' AND is_deleted = 0 " +
            "AND date BETWEEN :start AND :end AND box_id = :boxId")
    double getPaymentsTotalByBoxSync(long start, long end, String boxId);'''
idx = s.rstrip().rfind("}")
s = s[:idx] + queries + "\n" + s[idx:]
write(p, s)
print("✅ P1-7: استعلامات DashboardDao المفلترة بـ box_id")

# 7-ج: ShiftClosing — حفظ آخر إغلاق لكل صندوق + PDF في الخلفية + اللغة
p = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/ShiftClosingBottomSheet.java"
s = read(p)
s = must_replace(s, '                prefs.saveLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_TIME, System.currentTimeMillis());',
'''                long closeNow = System.currentTimeMillis();
                prefs.saveLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_TIME, closeNow);
                // P1-7: تخزين وقت آخر إغلاق لكل صندوق على حدة
                prefs.saveLong(PrefsManager.KEY_LAST_SHIFT_CLOSE_BOX_PREFIX + selectedBox.id, closeNow);''',
"P1-7: آخر إغلاق لكل صندوق")

s = must_replace(s, '''        btnConfirmCloseShift.setEnabled(false);
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                AccountingEngine engine = new AccountingEngine(requireContext(), db);''',
'''        btnConfirmCloseShift.setEnabled(false);
        // P1-7: التقاط السياق على خيط الواجهة قبل النزول للخيط الخلفي
        final android.content.Context shiftCtx = requireContext().getApplicationContext();
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                AccountingEngine engine = new AccountingEngine(shiftCtx, db);''',
"P1-7: التقاط السياق في إغلاق الوردية")

s = must_replace(s, '''    private void exportZReportPdf() {
        double actual = parseActualCash();''',
'''    private void exportZReportPdf() {
        // P1-7: التقاط القيم على خيط الواجهة ثم توليد PDF في الخلفية
        final android.content.Context pdfCtx = requireContext().getApplicationContext();
        final double actual = parseActualCash();
        Executors.newSingleThreadExecutor().execute(() -> exportZReportPdfBody(pdfCtx, actual));
    }

    private void exportZReportPdfBody(android.content.Context ctx, double actual) {''',
"P1-7: نقل توليد PDF للخلفية")

s, ok = try_replace(s, "        new PdfReportManager(requireContext()).createReportPdf(",
"        new PdfReportManager(ctx).createReportPdf(",
"P1-7: استخدام السياق الملتقط في PDF")

s, ok = try_replace(s, '        boolean isArabic = Locale.getDefault().getLanguage().startsWith("ar");',
'''        boolean isArabic = "ar".equals(com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(requireContext())); // P1-7''',
"P1-7: لغة التقرير من الإعداد المحفوظ")
write(p, s)

# DebtCollection: نفس إصلاح اللغة
p = "app/src/main/java/com/hpp/accountantpro/ui/partners/DebtCollectionBottomSheet.java"
s = read(p)
s, ok = try_replace(s, '        boolean isArabic = Locale.getDefault().getLanguage().startsWith("ar");',
'''        boolean isArabic = "ar".equals(com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(requireContext())); // P1-7''',
"P1-7: لغة كشف الدين من الإعداد المحفوظ")
write(p, s)

# ============================ P1-8: الأرصدة وكشف الحساب ============================
p = "app/src/main/java/com/hpp/accountantpro/ui/partners/PartnersListActivity.java"
s = read(p)
s, ok1 = try_replace(s, "                if (p.currentBalance > 0) payables += p.currentBalance;",
'''                if (p.currentBalance > 0) payables += p.currentBalance;
                else if (p.currentBalance < 0) receivables += -p.currentBalance; // P1-8: مورد دفعنا له مقدماً''',
"P1-8: تصنيف رصيد المورد بالإشارة")
s, ok2 = try_replace(s, "                if (p.currentBalance > 0) receivables += p.currentBalance;",
'''                if (p.currentBalance > 0) receivables += p.currentBalance;
                else if (p.currentBalance < 0) payables += -p.currentBalance; // P1-8: عميل/BOTH علينا فيه''',
"P1-8: تصنيف رصيد العميل بالإشارة")
write(p, s)

p = "app/src/main/java/com/hpp/accountantpro/ui/partners/DebtCollectionBottomSheet.java"
s = read(p)
s, ok = try_replace(s, 'isPay ? "PAYMENT" : "RECEIPT", row.id, row.currentBalance);',
'isPay ? "PAYMENT" : "RECEIPT", row.id, Math.abs(row.currentBalance)); // P1-8: المبلغ المقترح بقيمة مطلقة',
"P1-8: المبلغ المقترح بالقيمة المطلقة")
write(p, s)

p = "app/src/main/java/com/hpp/accountantpro/ui/reports/ReportListFragment.java"
s = read(p)
s, ok = try_replace(s, "    private void generateReport(ReportItem item) {",
'''    // P1-8: مرجع لآخر LiveData مُراقب لمنع تراكم المراقبين عند كل نقرة
    private androidx.lifecycle.LiveData<java.util.List<com.hpp.accountantpro.data.dao.ReportsDao.ReportRow>> lastReportLiveData;

    private void generateReport(ReportItem item) {''',
"P1-8: حقل آخر LiveData")
s, ok = try_replace(s, "        viewModel.getReportData(item.reportType, fromDate, toDate).observe(getViewLifecycleOwner(), data -> {",
'''        if (lastReportLiveData != null) {
            lastReportLiveData.removeObservers(getViewLifecycleOwner()); // P1-8
        }
        lastReportLiveData = viewModel.getReportData(item.reportType, fromDate, toDate);
        lastReportLiveData.observe(getViewLifecycleOwner(), data -> {''',
"P1-8: إزالة المراقب المتراكم")
write(p, s)

# ============================ P1-9: RBAC ============================
for fname, perm, label in [
    ("SalesActivity.java", "canOpenPOS", "فتح نقطة البيع"),
    ("PurchasesActivity.java", "canAddPurchaseInvoice", "فواتير الشراء"),
    ("ProductListActivity.java", "canAccessInventory", "المخزون"),
]:
    fp = find_file(fname)
    if not fp:
        print("⚠️ P1-9: ملف غير موجود (تخطٍ):", fname); continue
    s = read(fp)
    anchor = "        super.onCreate(savedInstanceState);"
    if s.count(anchor) != 1:
        print(f"⚠️ P1-9: مرساة onCreate غير مفردة في {fname} — تخطٍ"); continue
    guard = anchor + f'''

        // P1-9: حراسة صلاحية {label}
        com.hpp.accountantpro.data.entities.User __u = com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        if (__u != null && !__u.isSuperAdmin && !__u.{perm}) {{
            android.widget.Toast.makeText(this, R.string.err_no_permission, android.widget.Toast.LENGTH_LONG).show();
            finish();
            return;
        }}'''
    s = s.replace(anchor, guard)
    write(fp, s)
    print("✅ P1-9: حراسة", label, "في", fname)

fp = find_file("MainActivity.java")
if fp:
    s = read(fp)
    s, ok = try_replace(s, "        super.onCreate(savedInstanceState);",
'''        super.onCreate(savedInstanceState);
        // P1-9: حراسة الجلسة — لا مستخدم مسجّل ⇒ إنهاء النشاط
        if (com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser() == null) {
            finish();
            return;
        }''',
"P1-9: حراسة currentUser في MainActivity")
    write(fp, s)

# ============================ P1-10: PDF / Excel / طابعة ============================
p = "app/src/main/res/layout/activity_print_settings.xml"
s = read(p)
n = s.count('android:background="#EEE"')
s = s.replace('android:background="#EEE"', 'android:background="@color/divider_color"')
write(p, s)
print(f"✅ P1-10: استبدلت {n} موضعاً من #EEE بـ divider_color")

p = "app/src/main/java/com/hpp/accountantpro/utils/ThermalPrinterManager.java"
s = read(p)
s, ok = try_replace(s, "            BluetoothDevice target = bonded.iterator().next();",
'''            // P1-10: اختيار الطابعة المقترنة المحفوظة أولاً بدل أول جهاز
            String savedMac = prefs.getString(PrefsManager.KEY_PRINTER_MAC, "");
            BluetoothDevice target = null;
            if (savedMac != null && !savedMac.trim().isEmpty()) {
                for (BluetoothDevice d : bonded) {
                    if (savedMac.equalsIgnoreCase(d.getAddress())) { target = d; break; }
                }
            }
            if (target == null) target = bonded.iterator().next();''',
"P1-10: منتقي الطابعة المحفوظة")
s = s.replace('prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "").trim()',
'''prefs.getString(PrefsManager.KEY_PRINTER_WIFI_IP,
                    prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "")).trim()''')
write(p, s)
print("✅ P1-10: مفتاح WiFi IP مستقل مع تراجع آمن للمفتاح القديم")

p = "app/src/main/java/com/hpp/accountantpro/utils/ExportHelper.java"
s = read(p)
s, ok = try_replace(s, '''            writer.append(header.invoiceNumber).append(",")
                    .append(new java.util.Date(header.date).toString()).append(",")''',
'''            writer.append(header.invoiceNumber).append(",")
                    .append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                            .format(new java.util.Date(header.date))).append(",") // P1-10''',
"P1-10: تنسيق تاريخ CSV")

old_items = '''            for (InvoiceDetailItem item : details) {
                writer.append(item.productName).append(",")
                        .append(String.valueOf(item.quantity)).append(",")
                        .append(String.valueOf(item.price)).append(",")
                        .append(String.valueOf(item.total)).append("\\n");
            }'''
new_items = '''            for (InvoiceDetailItem item : details) {
                writer.append(csvEscape(item.productName)).append(",")
                        .append(csvEscape(String.valueOf(item.quantity))).append(",")
                        .append(csvEscape(String.valueOf(item.price))).append(",")
                        .append(csvEscape(String.valueOf(item.total))).append("\\n"); // P1-10
            }'''
s, ok = try_replace(s, old_items, new_items, "P1-10: تهريب قيم CSV")

idx = s.rstrip().rfind("}")
helper = '''
    // P1-10: تهريب قيم CSV بعلامات اقتباس مزدوجة
    private static String csvEscape(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\\"") || v.contains("\\n")) {
            return "\\"" + v.replace("\\"", "\\"\\"") + "\\"";
        }
        return v;
    }'''
s = s[:idx] + helper + s[idx:]
write(p, s)
print("✅ P1-10: دالة csvEscape")

# ============================ P1-11: تصادم الأكواد ============================
p = "app/src/main/java/com/hpp/accountantpro/ui/vouchers/CashTransferBottomSheet.java"
s = read(p)
s = must_replace(s, '''        boolean isBank = toggleNewBoxType.getCheckedButtonId() == R.id.btnNewBoxBank;''',
'''        boolean isBank = toggleNewBoxType.getCheckedButtonId() == R.id.btnNewBoxBank;

        // P1-11: منع تكرار اسم الصندوق
        for (com.hpp.accountantpro.data.entities.Box b0 : boxesCache) {
            if (b0 != null && b0.name != null && b0.name.trim().equalsIgnoreCase(name)) {
                etNewBoxName.setError(getString(R.string.err_box_name_duplicate));
                return;
            }
        }''',
"P1-11: منع تكرار اسم الصندوق")
s = must_replace(s, '''                        String maxCode = db.accountDao().getMaxCodeInParent(parent.id);
                        String nextCode;
                        try {
                            nextCode = (maxCode == null) ? parent.code + "01" : String.valueOf(Long.parseLong(maxCode) + 1);
                        } catch (NumberFormatException e) {
                            nextCode = parent.code + "0" + (boxesCache.size() + 1);
                        }''',
'''                        // P1-11: توليد الرمز عبر nextRank4Code لمنع التصادم
                        String nextCode = com.hpp.accountantpro.data.AppDatabase.nextRank4Code(
                                db.accountDao(), parent.code, parent.code);''',
"P1-11: nextRank4Code للصناديق")
write(p, s)

p = "app/src/main/java/com/hpp/accountantpro/data/AppRepository.java"
s = read(p)
s = must_replace(s, '''                String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                String nextCode = (maxCode == null)
                        ? parentAccount.code + "001"
                        : String.valueOf(Long.parseLong(maxCode) + 1);''',
'''                String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                String nextCode;
                try {
                    nextCode = (maxCode == null)
                            ? parentAccount.code + "001"
                            : String.valueOf(Long.parseLong(maxCode) + 1);
                } catch (NumberFormatException nfe) {
                    nextCode = parentAccount.code + "0" + (System.currentTimeMillis() % 100); // P1-11
                }
                // P1-11: فحص التصادم النهائي في دليل الحسابات
                int __guard = 0;
                while (accountDao.getAccountByCodeSync(nextCode) != null && __guard < 50) {
                    nextCode = nextCode + "1";
                    __guard++;
                }''',
"P1-11: توليد آمن لرمز حساب الشريك")
write(p, s)

# ============================ P1-12: واجهة ============================
p = "app/src/main/java/com/hpp/accountantpro/ui/sales/adapter/SalesPagerAdapter.java"
s = read(p)
s = must_replace(s, '''    @Override
    public long getItemId(int position) {
        // مهم جداً لكي لا يعيد ViewPager إنشاء الفراجمينت عند التحديث
        return invoices.get(position).id.hashCode();
    }''',
'''    // P1-12: معرّفات ثابتة 64-بت لتفادي تصادم hashCode()
    private final java.util.Map<String, Long> stableIdMap = new java.util.HashMap<>();

    private long stableIdOf(String id) {
        if (id == null) return 0L;
        return stableIdMap.computeIfAbsent(id, k -> {
            long h = 1125899906842597L;
            for (int i = 0; i < k.length(); i++) h = 31 * h + k.charAt(i);
            return h;
        });
    }

    @Override
    public long getItemId(int position) {
        // مهم جداً لكي لا يعيد ViewPager إنشاء الفراجمينت عند التحديث
        return stableIdOf(invoices.get(position).id);
    }''',
"P1-12: معرفات ثابتة في SalesPagerAdapter")
s = must_replace(s, "            if (header.id.hashCode() == itemId) return true;",
"            if (stableIdOf(header.id) == itemId) return true; // P1-12",
"P1-12: containsItem بالمعرف الثابت")
write(p, s)

# قوائم الأدوات: إزالة البنود غير المربوطة
for menu_file, item_id in [("menu_accounts.xml", "action_tree_view"),
                            ("menu_statement.xml", "action_display_settings")]:
    p = "app/src/main/res/menu/" + menu_file
    s = read(p)
    s2, n = re.subn(r'\s*<item\s+android:id="@\+id/' + item_id + r'".*?(?:/>|</item>)', '', s, flags=re.S)
    write(p, s2)
    print(f"✅ P1-12: أزلت {item_id} من {menu_file} ({n} عنصر)")

# btnMenu contentDescription
p = "app/src/main/res/layout/activity_main.xml"
s = read(p)
i = s.find('android:id="@+id/btnMenu"')
if i < 0: print("⚠️ P1-12: btnMenu غير موجود — تخطٍ")
else:
    j = s.find('android:contentDescription="', i)
    if j < 0: print("⚠️ P1-12: لا contentDescription بعد btnMenu — تخطٍ")
    else:
        m2 = re.match(r'android:contentDescription="[^"]*"', s[j:])
        s = s[:j] + 'android:contentDescription="@string/nav_menu"' + s[j + m2.end():]
        write(p, s)
        print("✅ P1-12: contentDescription زر القائمة")

# nav_menu + strings جديدة
for path, txt, need in [
    ("app/src/main/res/values/strings.xml", '    <string name="nav_menu">Menu</string>', "nav_menu"),
    ("app/src/main/res/values/strings.xml", '    <string name="err_no_permission">You do not have permission to perform this action</string>', "err_no_permission"),
    ("app/src/main/res/values/strings.xml", '    <string name="err_box_name_duplicate">A box with this name already exists</string>', "err_box_name_duplicate"),
    ("app/src/main/res/values-ar/strings.xml", '    <string name="nav_menu">القائمة</string>', "nav_menu"),
    ("app/src/main/res/values-ar/strings.xml", '    <string name="err_no_permission">لا تملك صلاحية تنفيذ هذا الإجراء</string>', "err_no_permission"),
    ("app/src/main/res/values-ar/strings.xml", '    <string name="err_box_name_duplicate">يوجد صندوق بنفس الاسم مسبقاً</string>', "err_box_name_duplicate"),
]:
    s = read(path)
    key = need
    if f'name="{key}"' in s:
        continue
    s = s.replace("</resources>", txt + "\n</resources>")
    write(path, s)
print("✅ P1-12 + P1-9 + P1-11: الموارد النصية")

# CatalogPrefsHelper: تصحيح التعليقات
p = "app/src/main/java/com/hpp/accountantpro/utils/CatalogPrefsHelper.java"
s = read(p)
s, ok = try_replace(s, '''        list.add(context.getString(R.string.unit_bag1));   // متر
        list.add(context.getString(R.string.unit_packet));   // متر''',
'''        list.add(context.getString(R.string.unit_bag1));    // كيس
        list.add(context.getString(R.string.unit_packet));  // رزمة''',
"P1-12: تصحيح تعليقات الوحدات")
write(p, s)

print("\n" + "=" * 60)
print("🎉 Batch 5 (P1-7..P1-12) اكتمل. الخطوات التالية في Termux:")
print("  1) ./gradlew :app:compileDebugJavaWithJavac :app:testDebugUnitTest")
print("  2) git add -A")
print('  3) git commit -m "Batch 5: P1-7 Z-report, P1-8 balances, P1-9 RBAC, P1-10 print/export, P1-11 code collisions, P1-12 UI fixes"')
print("=" * 60)

