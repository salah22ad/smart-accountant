python3 - << 'PYEOF'
import re
from collections import Counter

def utf16_len(s):
    return len(s.encode('utf-16-le')) // 2

def crlf_len(s):
    return utf16_len(s.replace('\n', '\r\n'))

def check(label, s, limit, use_crlf=False):
    cp = len(s)
    u16 = utf16_len(s)
    cl = crlf_len(s)
    target = cl if use_crlf else u16
    ok = target <= limit
    print(f"[{'OK' if ok else 'OVER'}] {label}: cp={cp} | utf16={u16} | crlf_utf16={cl} (limit {limit})")
    assert ok, f"Exceeded limit: {label}"

# ==============================================================================
# ARABIC METADATA
# ==============================================================================
ar_titles = [
    ("A — موصى به (الأقوى في البحث)", "صافي برو: محاسبة وفواتير وERP"),
    ("B — بديل (تركيز الكاشير والمخازن)", "صافي برو: محاسب، كاشير ومخازن"),
    ("C — بديل (تركيز نقطة البيع POS)", "صافي برو: محاسبة ومبيعات POS"),
    ("D — بديل (وصف شامل تقليدي)", "صافي برو - نظام محاسبة متكامل"),
]

ar_shorts = [
    ("A — موصى به (أعلى كثافة بحث بلا تكرار)", "نظام كاشير ومبيعات ومخازن وديون بقيد مزدوج يعمل بدون نت مع مزامنة سحابية 📊"),
    ("B — بديل (تركيز POS والفروع والعملات)", "برنامج محاسبة ونقطة بيع POS ومخازن وفروع وتعدد عملات وطباعة حرارية 🧾"),
    ("C — بديل (تركيز الجرد والباركود والصلاحية)", "محاسبة ERP، فواتير، جرد مخازن، باركود، صلاحية، أقساط وديون بدون إنترنت ☁️"),
]

ar_full = """حوّل هاتفك أو جهازك اللوحي إلى برنامج محاسبة ونظام ERP متكامل ونقطة بيع (POS) سريعة تعمل بدون إنترنت مع مزامنة سحابية مشفرة! 📊✨
مع صافي برو (Safi Pro)، ودّع دفاتر الحسابات الورقية وجداول البيانات المعقدة، وأدِر مبيعاتك ومشترياتك ومخازنك وحسابات العملاء والموردين والديون والأرباح والمصاريف والفروع بدقة محاسبية عالية من أي مكان.

سواء كنت تدير محلاً تجارياً صغيراً أو شركة متعددة الفروع والمستودعات، يمنحك صافي برو نظام محاسبة وإدارة أعمال احترافياً بنظام القيد المزدوج مع واجهة عربية وإنجليزية سلسة تناسب المحاسبين وأصحاب المشاريع والكاشير.

🧾 نقطة البيع (POS)، الكاشير، المبيعات والمشتريات
• واجهة كاشير سريعة متعددة التبويبات لإنجاز فواتير المبيعات دون تأخير العملاء.
• إصدار فواتير مبيعات ومشتريات ومرتجعات وعروض أسعار وتقديرات وطلبات بيع.
• دعم الدفع المتعدد وتقسيم الدفعات (نقد، آجل، بنكي) مع ضبط الخصومات وأسعار البيع.
• نظام فتح وإغلاق الورديات مع ترحيل العهد والرقابة الدقيقة على حركة الصندوق.

📚 نظام محاسبة احترافي بالقيد المزدوج (ERP)
• دليل وشجرة حسابات مرنة قابلة للتخصيص مع أرصدة افتتاحية لحساباتك.
• توليد تلقائي للقيود اليومية من كل فاتورة بيع أو شراء أو سند قبض وصرف ومصروف.
• إدارة مراكز التكلفة، الأصول الثابتة وإهلاكها واستبعادها، وإقفال الفترات المحاسبية اليومية والشهرية.
• قوائم وتقارير مالية دقيقة: الأرباح والخسائر (قائمة الدخل)، الميزانية العمومية، ميزان المراجعة، وحساب رأس المال.

📦 إدارة المخزون والمستودعات والباركود والصلاحية
• إدارة تعدد المستودعات والمخازن والتحويلات المخزنية والجرد الفعلي وتسويات المخزون.
• بطاقة الصنف وتتبع حركة الأصناف ومعدل دوران المخزون ومتوسط التكلفة المرجح.
• تعدد الوحدات والتحويل بينها (حبة، علبة، كرتون) مع تسعير الجملة والتجزئة وسجل تغير الأسعار.
• تتبع التشغيلات (Lots/Batches) وتواريخ الصلاحية مع تنبيهات مبكرة قبل انتهاء الصلاحية.
• ماسح باركود ورمز QR سريع عبر الكاميرا لتسهيل البيع والاستلام والجرد.

💰 الصناديق والبنوك وتعدد العملات ودفتر الديون
• إدارة الصناديق والحسابات البنكية والتحويل النقدي بينها ومتابعة التدفقات النقدية.
• دعم تعدد العملات وأسعار الصرف لحسابات العملاء والموردين والفواتير.
• إصدار سندات القبض والصرف والمصاريف السريعة مع كشف حساب تفصيلي لكل عميل ومورد.
• إدارة الديون والذمم، تقارير أعمار الديون، جدولة الأقساط، وتنبيهات مواعيد الاستحقاق.

👥 الفروع والموظفون والصلاحيات والرقابة الداخلية
• ربط فريق العمل بصلاحيات دقيقة حسب الدور (مدير، محاسب، كاشير، أمين مخزن).
• ضبط الأجهزة المصرح بها وسقف الخصم لكل مستخدم مع سجل تدقيق كامل (Audit Log) لكل حركة.
• إدارة شؤون الموظفين ومسير الرواتب والعمولات بوضوح وتنظيم متكامل.

🖨️ طباعة حرارية، تقارير ذكية وتصدير PDF وExcel
• طباعة إيصالات وفواتير عبر طابعات البلوتوث الحرارية (58mm و80mm).
• تخصيص تصميم فواتير PDF الاحترافية مع دعم التفقيط (تحويل المبالغ إلى كلمات).
• استيراد وتصدير الأصناف والعملاء والموردين ودليل الحسابات عبر ملفات Excel.
• لوحة تحكم تنفيذية بمؤشرات أداء (KPIs)، تحليلات الربحية وتوقعات مالية، ومشاركة فورية للفواتير وكشوف الحساب بصيغة PDF وExcel.

☁️ يعمل بدون إنترنت + مزامنة سحابية آمنة
• معمارية (Offline-First) تضمن استمرار المحاسبة والبيع بسرعة حتى عند انقطاع الإنترنت.
• مزامنة سحابية مشفرة ومعزولة لكل شركة عبر تسجيل دخول آمن بحساب Google أو البريد الإلكتروني.
• نسخ احتياطي محلي وسحابي، ودعم الوضع الداكن والفاتح والشاشات الكبيرة والأجهزة اللوحية.

🏪 مناسب لمختلف الأنشطة والمشاريع التجارية
السوبرماركت والبقالات • الصيدليات والمستلزمات الطبية • شركات الجملة والتوزيع والمستودعات • محلات قطع الغيار ومواد البناء والإلكترونيات • محلات الملابس والعطور والهدايا • المطاعم والمقاهي والكافيهات • مكاتب المحاسبة والمشاريع الصغيرة والمتوسطة والشركات متعددة الفروع.

🚀 ابدأ اليوم بتنظيم حساباتك وفواتيرك ومخازنك وأرباحك في تطبيق محاسبة واحد شامل!
حمّل صافي برو (Safi Pro) وارتقِ بإدارة أعمالك نحو دقة مالية واحترافية حقيقية."""

ar_whats_new = """✨ إطلاق صافي برو لإدارة المحاسبة والأعمال باحترافية:
• نظام محاسبة متكامل بالقيد المزدوج مع شجرة حسابات ومراكز تكلفة وأصول ثابتة.
• نقطة بيع (POS) متعددة التبويبات مع فتح وإغلاق الورديات والدفع المتعدد.
• إدارة مخازن متعددة، جرد، تحويل وحدات، تشغيلات وصلاحية، وماسح باركود.
• تعدد عملات وصناديق وبنوك وجدولة أقساط وتقارير أعمار الديون.
• طباعة حرارية (58/80mm)، تصدير PDF وExcel مع التفقيط، ومزامنة سحابية بدون إنترنت."""

# ==============================================================================
# ENGLISH METADATA
# ==============================================================================
en_titles = [
    ("A — Recommended (Strongest Head Terms)", "Safi Pro: Accounting ERP & POS"),
    ("B — Alternative (Inventory Focus)", "Safi Pro: ERP, POS & Inventory"),
    ("C — Alternative (Billing & Stock)", "Safi Pro: Billing, ERP & Stock"),
    ("D — Alternative (Bookkeeping Focus)", "Safi Pro: Bookkeeping & POS"),
]

en_shorts = [
    ("A — Recommended (Zero-Waste Keywords)", "Offline double-entry bookkeeping, billing, inventory, payroll & multi-branch 📊"),
    ("B — Alternative (POS & Retail Focus)", "Accounting ERP, POS billing, barcode stock, expiry, debts & thermal print 🧾"),
    ("C — Alternative (Cloud & Multi-Currency)", "Offline-first ERP: invoices, multi-currency cash, warehouses & cloud sync ☁️"),
]

en_full = """Turn your Android phone or tablet into a complete offline-first accounting, ERP, billing, POS, and inventory management app with encrypted cloud sync! 📊✨
With Safi Pro, replace messy paper ledgers and fragile spreadsheets with accurate double-entry bookkeeping so you can manage sales, purchases, stock, cashboxes, debts, profits, and branches from anywhere.

Built for retail shops, wholesalers, and multi-branch businesses, Safi Pro unites fast POS invoicing, warehouse control, and reliable double-entry accounting in both English and Arabic.

🧾 Fast Point of Sale (POS), Billing & Purchases
• Multi-tab POS cashier screen to issue invoices quickly without slowing checkout.
• Create sales invoices, purchase bills, returns, quotations, estimates, and orders.
• Multi-payment splits (cash, credit, bank) with discount caps and price controls.
• Shift opening and closing with transit accounts for exact daily cash reconciliation.

📚 Complete Double-Entry Accounting & ERP
• Customizable chart of accounts with opening balances and ready templates.
• Automatic journal entries posted from invoices, receipts, payments, and expenses.
• Cost centers, fixed assets tracking, depreciation, disposal, and daily or monthly period closing with approvals.
• Key financial statements: income statement (P&L), balance sheet, trial balance, and general ledger reports.

📦 Inventory, Warehouses, Barcode & Expiry Alerts
• Multi-warehouse stock control, transfers, physical stocktaking audits, and adjustments.
• Detailed stock card, movement ledger, turnover tracking, and weighted average cost.
• Multi-unit conversions (piece, box, carton) with wholesale/retail pricing and price history.
• Lot/batch and expiry date tracking with early warning alerts before expiration.
• Camera barcode and QR scanner queue for fast billing, receiving, and stock counts.

💰 Cashboxes, Banks, Multi-Currency & Debt Control
• Manage cashboxes, bank accounts, and internal transfers with clear cash flow visibility.
• Multi-currency support with exchange rates across invoices, ledgers, and partners.
• Receipt, payment, and quick expense vouchers with full customer & supplier statements.
• Debt aging reports, installment scheduling, collection tracking, and due reminders.

👥 Multi-Branch Team, RBAC Permissions & Payroll
• Linked team accounts with granular role permissions (owner, accountant, cashier, storekeeper).
• Device limits, max discount rules, and a complete user audit log for tight control.
• Employee records, payroll tracking, and sales commission management.

🖨️ Thermal Printing, PDF Invoices & Excel Tools
• Bluetooth thermal receipt printing (58mm & 80mm) for crisp checkout receipts.
• Custom PDF invoice design with multi-language amount-in-words support.
• Excel import and export for products, customers, suppliers, and chart of accounts.
• Executive dashboard with KPIs, profitability analytics, forecasts, and instant PDF/Excel sharing.

☁️ Offline-First Speed & Encrypted Cloud Sync
• Work continuously offline; data saves locally and syncs securely when back online.
• Encrypted, company-isolated cloud sync via Google Sign-In or email authentication.
• Local and cloud backups, dark/light themes, and tablet-ready responsive design.

🏪 Ideal for Every Business
Supermarkets & Grocery • Pharmacies & Medical Supplies • Wholesale & Distribution • Spare Parts, Electronics & Hardware • Apparel, Cosmetics & Gift Shops • Restaurants, Cafés & Services • Accountants & Multi-Branch SMEs.

🚀 Manage your accounting, billing, inventory, and cash flow in one powerful app.
Install Safi Pro today and run your business with total financial clarity."""

en_whats_new = """✨ Safi Pro is ready to run your accounting and business operations:
• Double-entry accounting ERP with chart of accounts, cost centers & fixed assets.
• Multi-tab POS billing with shift opening/closing and multi-payment splits.
• Multi-warehouse stock, unit conversions, batch/expiry alerts & barcode scanning.
• Multi-currency cashboxes, banks, debt aging & installment reminders.
• Thermal printing (58/80mm), PDF/Excel export & offline-first cloud sync."""

print("=== CHECKING ALL LIMITS ===")
for lbl, t in ar_titles: check(f"AR Title {lbl}", t, 30)
for lbl, s in ar_shorts: check(f"AR Short {lbl}", s, 80)
check("AR Full", ar_full, 4000, use_crlf=True)
check("AR What's New", ar_whats_new, 500, use_crlf=True)

for lbl, t in en_titles: check(f"EN Title {lbl}", t, 30)
for lbl, s in en_shorts: check(f"EN Short {lbl}", s, 80)
check("EN Full", en_full, 4000, use_crlf=True)
check("EN What's New", en_whats_new, 500, use_crlf=True)

# Word counts & Keyword Density Analysis
def word_count(text):
    return len(re.findall(r'[\w\u0600-\u06FF]+', text))

def count_phrase(text, phrase):
    t = text.lower()
    p = phrase.lower()
    return len(re.findall(re.escape(p), t))

ar_wc = word_count(ar_full)
en_wc = word_count(en_full)
print(f"\nAR Full words: {ar_wc} | EN Full words: {en_wc}")

ar_keywords = [
    "محاسب", "حسابات", "فواتير", "فاتورة", "مبيعات", "مشتريات",
    "مخازن", "مخزون", "مستودعات", "كاشير", "نقطة البيع", "POS",
    "ERP", "القيد المزدوج", "شجرة حسابات", "القيود", "ديون", "الديون",
    "أقساط", "العملاء", "الموردين", "عملات", "صناديق", "بنوك",
    "باركود", "صلاحية", "تشغيلات", "جرد", "طباعة", "حرارية",
    "PDF", "Excel", "بدون إنترنت", "مزامنة سحابية", "فروع",
    "صلاحيات", "مراكز التكلفة", "الأصول الثابتة", "الرواتب", "الأرباح", "التفقيط"
]

print("\n=== AR KEYWORD COVERAGE (Title A + Short A + Full) ===")
ar_combined = ar_titles[0][1] + " " + ar_shorts[0][1] + " " + ar_full
ar_kw_rows = []
for kw in ar_keywords:
    cnt_full = count_phrase(ar_full, kw)
    cnt_all = count_phrase(ar_combined, kw)
    dens = (cnt_full / ar_wc) * 100
    ar_kw_rows.append((kw, cnt_full, cnt_all, dens))
    print(f"  {kw}: full={cnt_full} ({dens:.2f}%), total_with_meta={cnt_all}")

en_keywords = [
    "accounting", "ERP", "POS", "billing", "invoice", "invoices",
    "sales", "purchase", "inventory", "stock", "warehouse", "barcode",
    "expiry", "batch", "lot", "cashbox", "bank", "multi-currency",
    "debt", "installment", "double-entry", "bookkeeping", "chart of accounts",
    "journal", "cost center", "fixed asset", "depreciation", "payroll",
    "commission", "thermal", "PDF", "Excel", "offline", "cloud sync",
    "multi-branch", "permissions", "audit log", "shift", "KPI", "profit"
]

print("\n=== EN KEYWORD COVERAGE (Title A + Short A + Full) ===")
en_combined = en_titles[0][1] + " " + en_shorts[0][1] + " " + en_full
en_kw_rows = []
for kw in en_keywords:
    cnt_full = count_phrase(en_full, kw)
    cnt_all = count_phrase(en_combined, kw)
    dens = (cnt_full / en_wc) * 100
    en_kw_rows.append((kw, cnt_full, cnt_all, dens))
    print(f"  {kw}: full={cnt_full} ({dens:.2f}%), total_with_meta={cnt_all}")


PYEOF