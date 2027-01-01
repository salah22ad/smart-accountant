python3 - << 'PYEOF'
import re

def utf16_len(s):
    return len(s.encode('utf-16-le')) // 2

def crlf_len(s):
    return utf16_len(s.replace('\n', '\r\n'))

def check(label, s, limit, use_crlf=False):
    cp = len(s)
    u16 = utf16_len(s)
    cl = crlf_len(s)
    target = cl if use_crlf else u16
    assert target <= limit, f"OVER LIMIT: {label} ({target} > {limit})"
    return cp, u16, cl

# ==============================================================================
# ARABIC METADATA (FINAL OPTIMIZED)
# ==============================================================================
ar_titles = [
    ("A — موصى به (أعلى قوة فهرسة وتوازن)", "صافي برو: محاسبة وفواتير وERP"),
    ("B — بديل (تركيز الكاشير والمخازن)", "صافي برو: محاسب، كاشير ومخازن"),
    ("C — بديل (تركيز نقطة البيع POS)", "صافي برو: محاسبة ومبيعات POS"),
    ("D — بديل (شامل مباشر)", "صافي برو - نظام محاسبة متكامل"),
]

ar_shorts = [
    ("A — موصى به (تغطية شاملة بلا حشو مكرر مع الاسم)", "نظام كاشير ومبيعات ومخازن وديون بقيد مزدوج يعمل بدون نت مع مزامنة سحابية 📊"),
    ("B — بديل (تركيز POS والفروع وتعدد العملات)", "برنامج محاسبة ونقطة بيع POS ومخازن وفروع وتعدد عملات وطباعة حرارية 🧾"),
    ("C — بديل (تركيز الجرد والباركود والصلاحية)", "محاسبة ERP، فواتير، جرد مخازن، باركود، صلاحية، أقساط وديون بدون إنترنت ☁️"),
]

ar_full = """حوّل هاتفك أو جهازك اللوحي إلى برنامج محاسبة وفواتير ونظام ERP متكامل ونقطة بيع (POS) سريعة تعمل بدون إنترنت مع مزامنة سحابية مشفرة! 📊✨
مع صافي برو (Safi Pro)، ودّع دفاتر الحسابات الورقية وجداول البيانات المعقدة، وأدِر المبيعات والمشتريات والمخازن وحسابات العملاء والموردين والديون والمصروفات والأرباح والفروع بدقة محاسبية احترافية من أي مكان.

سواء كنت تدير محلاً تجارياً صغيراً أو شركة متعددة الفروع والمستودعات، يجمع لك صافي برو برنامج حسابات وإدارة مبيعات ومخزون بنظام القيد المزدوج مع واجهة عربية وإنجليزية سريعة تناسب المحاسبين وأصحاب المشاريع والكاشير.

🧾 نقطة البيع (POS)، الكاشير، المبيعات والمشتريات
• واجهة كاشير متعددة التبويبات لإصدار فواتير المبيعات بسرعة فائقة دون تعطيل العملاء.
• إصدار فواتير مبيعات ومشتريات ومرتجعات وعروض أسعار وتقديرات وطلبات بيع احترافية.
• دعم الدفع المتعدد وتقسيم الدفعات (نقد، آجل، بنكي) مع ضبط الخصومات وأسعار البيع.
• نظام فتح وإغلاق الورديات مع ترحيل العهد والرقابة الدقيقة على حركة الصندوق وسجل المبيعات.

📚 نظام محاسبة متكامل بالقيد المزدوج (ERP)
• دليل وشجرة حسابات مرنة قابلة للتخصيص مع دعم الأرصدة الافتتاحية.
• توليد تلقائي للقيود المحاسبية في دفتر اليومية من كل فاتورة بيع أو شراء أو سند قبض وصرف ومصروف.
• إدارة مراكز التكلفة، الأصول الثابتة وإهلاكها واستبعادها، وإقفال الفترات المحاسبية اليومية والشهرية.
• قوائم وتقارير مالية دقيقة: الأرباح والخسائر (قائمة الدخل)، الميزانية العمومية، ميزان المراجعة، وحساب رأس المال.

📦 إدارة المخزون والمستودعات والباركود والصلاحية
• دعم تعدد المستودعات والمخازن والتحويلات المخزنية والجرد الفعلي وتسويات المخزون.
• بطاقة الصنف وتتبع حركة المخزون ومعدل دوران الأصناف ومتوسط التكلفة المرجح.
• تعدد الوحدات والتحويل بينها (حبة، علبة، كرتون) مع تسعير الجملة والتجزئة وسجل تغير الأسعار.
• تتبع التشغيلات (Lots/Batches) وتواريخ الصلاحية مع تنبيهات مبكرة قبل انتهاء الصلاحية.
• ماسح باركود ورمز QR سريع عبر الكاميرا لتسريع المبيعات والاستلام وجرد المخازن.

💰 الصناديق والبنوك وتعدد العملات ودفتر الديون
• إدارة الصناديق والحسابات البنكية والتحويل النقدي بينها ومتابعة المقبوضات والمدفوعات والتدفقات النقدية.
• دعم تعدد العملات وأسعار الصرف لحسابات العملاء والموردين والفواتير.
• إصدار سندات قبض وصرف ومصاريف سريعة مع كشف حساب تفصيلي لكل عميل ومورد.
• إدارة الديون والذمم، تقارير أعمار الديون، جدولة الأقساط، وتنبيهات مواعيد الاستحقاق.

👥 الفروع والموظفون والصلاحيات والرقابة الداخلية
• ربط فريق العمل بصلاحيات دقيقة حسب الدور (مدير، محاسب، كاشير، أمين مخزن).
• ضبط الأجهزة المصرح بها وسقف الخصم لكل مستخدم مع سجل تدقيق كامل (Audit Log) لكل حركة.
• إدارة شؤون الموظفين ومسير الرواتب والعمولات بوضوح وتنظيم متكامل.

🖨️ طباعة حرارية، تقارير ذكية وتصدير PDF وExcel
• طباعة إيصالات وفواتير عبر طابعات البلوتوث الحرارية (58mm و80mm).
• تخصيص تصميم فواتير PDF الاحترافية مع دعم التفقيط (تحويل المبالغ إلى كلمات بعدة لغات).
• استيراد وتصدير الأصناف والعملاء والموردين ودليل الحسابات عبر ملفات Excel.
• لوحة تحكم تنفيذية بمؤشرات أداء (KPIs)، تحليلات الربحية وتوقعات مالية، ومشاركة فورية للفواتير وكشوف الحساب بصيغة PDF وExcel.

☁️ يعمل بدون إنترنت + مزامنة سحابية آمنة
• معمارية (Offline-First) تضمن استمرار المحاسبة والبيع بسرعة عالية حتى عند انقطاع الإنترنت.
• مزامنة سحابية مشفرة ومعزولة لكل شركة عبر تسجيل دخول آمن بحساب Google أو البريد الإلكتروني.
• نسخ احتياطي محلي وسحابي، ودعم الوضع الداكن والفاتح والشاشات الكبيرة والأجهزة اللوحية.

🏪 مناسب لمختلف الأنشطة والمشاريع التجارية
السوبرماركت والبقالات • الصيدليات والمستلزمات الطبية • شركات الجملة والتوزيع والمستودعات • محلات قطع الغيار ومواد البناء والإلكترونيات • محلات الملابس والعطور والهدايا • المطاعم والمقاهي والكافيهات • مكاتب المحاسبة والمشاريع الصغيرة والمتوسطة والشركات متعددة الفروع.

🚀 ابدأ اليوم بتنظيم حساباتك وفواتيرك ومخازنك وأرباحك في تطبيق محاسبة واحد شامل!
حمّل صافي برو (Safi Pro) لإدارة محلك أو شركتك بدقة مالية واحترافية عالية."""

ar_whats_new = """✨ إطلاق صافي برو لإدارة المحاسبة والأعمال باحترافية:
• نظام محاسبة متكامل بالقيد المزدوج مع شجرة حسابات ومراكز تكلفة وأصول ثابتة.
• نقطة بيع (POS) متعددة التبويبات مع فتح وإغلاق الورديات والدفع المتعدد.
• إدارة مخازن متعددة، جرد، تحويل وحدات، تشغيلات وصلاحية، وماسح باركود.
• تعدد عملات وصناديق وبنوك وجدولة أقساط وتقارير أعمار الديون.
• طباعة حرارية (58/80mm)، تصدير PDF وExcel مع التفقيط، ومزامنة سحابية بدون إنترنت."""

# ==============================================================================
# ENGLISH METADATA (FINAL OPTIMIZED)
# ==============================================================================
en_titles = [
    ("A — Recommended (Top Head Keywords)", "Safi Pro: Accounting ERP & POS"),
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
With Safi Pro, replace paper ledgers and fragile spreadsheets with accurate double-entry bookkeeping, an all-in-one invoice maker, cashbook, and stock manager so you can track sales, purchases, cashboxes, debts, profits, and branches from anywhere.

Built for retail shops, wholesalers, and multi-branch businesses, Safi Pro unites fast POS invoicing, inventory control, and reliable small business accounting in both English and Arabic.

🧾 Fast Point of Sale (POS), Billing & Purchases
• Multi-tab POS cashier screen to process invoices quickly without slowing checkout.
• Create sales invoices, purchase bills, returns, quotations, estimates, and orders.
• Multi-payment splits (cash, credit, bank) with discount caps and price controls.
• Shift opening and closing with transit accounts for exact daily cash reconciliation.

📚 Complete Double-Entry Accounting & ERP
• Customizable chart of accounts with opening balances and ready templates.
• Automatic journal entries posted to the general ledger from invoices, receipts, payments, and business expenses.
• Cost centers, fixed assets tracking, depreciation, disposal, and daily or monthly period closing with approvals.
• Key financial statements: income statement (P&L), balance sheet, trial balance, and executive ledger reports.

📦 Inventory Management, Warehouses, Barcode & Expiry
• Multi-warehouse stock control, inter-warehouse transfers, stocktaking audits, and adjustments.
• Detailed stock card, movement ledger, turnover tracking, and weighted average cost.
• Multi-unit conversions (piece, box, carton) with wholesale/retail pricing and price history.
• Lot/batch and expiry date tracking with early warning alerts before items expire.
• Camera barcode and QR scanner queue for fast billing, receiving, and stock counts.

💰 Cashboxes, Banks, Multi-Currency & Debt Control
• Manage cashboxes, bank accounts, and cash transfers with clear cash flow visibility.
• Multi-currency support with exchange rates across invoices, ledgers, and partners.
• Receipt, payment, and quick expense vouchers with full customer & supplier statements (AR/AP).
• Debt aging reports, installment scheduling, collection tracking, and due reminders.

👥 Multi-Branch Team, RBAC Permissions & Payroll
• Linked team accounts with granular role permissions (owner, accountant, cashier, storekeeper).
• Device limits, max discount rules, and a complete user audit log for tight internal control.
• Employee records, payroll tracking, and sales commission management.

🖨️ Thermal Printing, PDF Invoices & Excel Tools
• Bluetooth thermal receipt printing (58mm & 80mm) for crisp checkout receipts.
• Custom PDF invoice design with multi-language amount-in-words support.
• Excel import and export for products, customers, suppliers, and chart of accounts.
• Executive dashboard with KPIs, profitability analytics, forecasts, and instant PDF/Excel sharing.

☁️ Offline-First Speed & Encrypted Cloud Sync
• Keep selling and bookkeeping offline; data syncs securely when you reconnect.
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

# Verify limits
meta_checks = []
for lbl, t in ar_titles:
    meta_checks.append((f"AR Title {lbl}", check(f"AR Title {lbl}", t, 30), 30))
for lbl, s in ar_shorts:
    meta_checks.append((f"AR Short {lbl}", check(f"AR Short {lbl}", s, 80), 80))
ar_full_c = check("AR Full", ar_full, 4000, use_crlf=True)
ar_wn_c = check("AR What's New", ar_whats_new, 500, use_crlf=True)

for lbl, t in en_titles:
    meta_checks.append((f"EN Title {lbl}", check(f"EN Title {lbl}", t, 30), 30))
for lbl, s in en_shorts:
    meta_checks.append((f"EN Short {lbl}", check(f"EN Short {lbl}", s, 80), 80))
en_full_c = check("EN Full", en_full, 4000, use_crlf=True)
en_wn_c = check("EN What's New", en_whats_new, 500, use_crlf=True)

# Accurate counts
def word_count(text):
    return len(re.findall(r'[\w\u0600-\u06FF]+', text))

def count_en_wb(text, phrase):
    pattern = r'(?<![A-Za-z0-9])' + re.escape(phrase) + r'(?![A-Za-z0-9])'
    return len(re.findall(pattern, text, flags=re.IGNORECASE))

def count_ar_stem(text, stem):
    return len(re.findall(re.escape(stem), text))

ar_wc = word_count(ar_full)
en_wc = word_count(en_full)

ar_combined = f"{ar_titles[0][1]} {ar_shorts[0][1]} {ar_full}"
en_combined = f"{en_titles[0][1]} {en_shorts[0][1]} {en_full}"

ar_kw_list = [
    ("محاسب / محاسبة / محاسبي", "محاسب"),
    ("حسابات", "حسابات"),
    ("فواتير / فاتورة", "فاتور"),
    ("فواتير (جمع)", "فواتير"),
    ("مبيعات", "مبيعات"),
    ("مشتريات", "مشتريات"),
    ("مخازن", "مخازن"),
    ("مخزون", "مخزون"),
    ("مستودعات", "مستودعات"),
    ("كاشير", "كاشير"),
    ("نقطة البيع", "نقطة البيع"),
    ("POS", "POS"),
    ("ERP", "ERP"),
    ("القيد المزدوج / بقيد مزدوج", "قيد مزدوج"),
    ("القيود المحاسبية / دفتر اليومية", "قيود"),
    ("شجرة حسابات", "شجرة حسابات"),
    ("ديون", "ديون"),
    ("أقساط", "أقساط"),
    ("عملاء", "عملاء"),
    ("موردين", "موردين"),
    ("عملات", "عملات"),
    ("صناديق", "صناديق"),
    ("بنوك / بنكية", "بنك"),
    ("باركود", "باركود"),
    ("صلاحية", "صلاحية"),
    ("تشغيلات", "تشغيلات"),
    ("جرد", "جرد"),
    ("طباعة حرارية", "حرارية"),
    ("PDF", "PDF"),
    ("Excel", "Excel"),
    ("بدون إنترنت / بدون نت", "بدون إنترنت"),
    ("مزامنة سحابية", "مزامنة سحابية"),
    ("فروع", "فروع"),
    ("صلاحيات", "صلاحيات"),
    ("مراكز التكلفة", "مراكز التكلفة"),
    ("الأصول الثابتة", "الأصول الثابتة"),
    ("الرواتب", "الرواتب"),
    ("الأرباح / الربحية", "ربح"),
    ("التفقيط", "التفقيط"),
]

# Handle regex carefully for Arabic pairs
def ar_cnt(txt, stem):
    if stem == "قيد مزدوج":
        return len(re.findall(r'قيد\s+مزدوج', txt))
    if stem == "قيود":
        return len(re.findall(r'قيود', txt))
    if stem == "فاتور":
        return len(re.findall(r'(?:فواتير|فاتورة)', txt))
    if stem == "بنك":
        return len(re.findall(r'(?:بنوك|بنكية|بنكي)', txt))
    if stem == "ربح":
        return len(re.findall(r'(?:أرباح|الربحية)', txt))
    if stem == "بدون إنترنت":
        return len(re.findall(r'بدون\s+(?:إنترنت|نت)', txt))
    if stem == "عملاء":
        return len(re.findall(r'عملاء', txt))
    if stem == "موردين":
        return len(re.findall(r'موردين', txt))
    return count_ar_stem(txt, stem)

ar_table_rows = []
for label, stem in ar_kw_list:
    cf = ar_cnt(ar_full, stem)
    ct = ar_cnt(ar_combined, stem)
    dens = (cf / ar_wc) * 100
    ar_table_rows.append(f"| {label} | {cf} | {ct} | {dens:.2f}% |")

en_kw_list = [
    ("accounting", "accounting"),
    ("ERP", "ERP"),
    ("POS", "POS"),
    ("billing", "billing"),
    ("invoice / invoices", "invoice"),
    ("sales", "sales"),
    ("purchase / purchases", "purchase"),
    ("inventory", "inventory"),
    ("stock", "stock"),
    ("warehouse / warehouses", "warehouse"),
    ("barcode", "barcode"),
    ("expiry", "expiry"),
    ("batch / lot", "batch"),
    ("cashbox / cashboxes", "cashbox"),
    ("bank / banks", "bank"),
    ("multi-currency", "multi-currency"),
    ("debt / debts", "debt"),
    ("installment", "installment"),
    ("double-entry", "double-entry"),
    ("bookkeeping", "bookkeeping"),
    ("chart of accounts", "chart of accounts"),
    ("general ledger / ledger", "ledger"),
    ("journal entries", "journal entries"),
    ("cost centers", "cost centers"),
    ("fixed assets", "fixed assets"),
    ("depreciation", "depreciation"),
    ("payroll", "payroll"),
    ("commission", "commission"),
    ("thermal", "thermal"),
    ("PDF", "PDF"),
    ("Excel", "Excel"),
    ("offline / offline-first", "offline"),
    ("cloud sync", "cloud sync"),
    ("multi-branch", "multi-branch"),
    ("permissions", "permissions"),
    ("audit log", "audit log"),
    ("shift", "shift"),
    ("KPIs", "KPIs"),
    ("cash flow", "cash flow"),
    ("profit / profitability", "profit"),
]

def en_cnt(txt, kw):
    if kw == "invoice":
        return count_en_wb(txt, "invoice") + count_en_wb(txt, "invoices")
    if kw == "purchase":
        return count_en_wb(txt, "purchase") + count_en_wb(txt, "purchases")
    if kw == "warehouse":
        return count_en_wb(txt, "warehouse") + count_en_wb(txt, "warehouses")
    if kw == "cashbox":
        return count_en_wb(txt, "cashbox") + count_en_wb(txt, "cashboxes")
    if kw == "bank":
        return count_en_wb(txt, "bank") + count_en_wb(txt, "banks")
    if kw == "debt":
        return count_en_wb(txt, "debt") + count_en_wb(txt, "debts")
    if kw == "batch":
        return count_en_wb(txt, "batch") + count_en_wb(txt, "lot")
    if kw == "offline":
        return count_en_wb(txt, "offline") + count_en_wb(txt, "offline-first")
    if kw == "profit":
        return count_en_wb(txt, "profit") + count_en_wb(txt, "profits") + count_en_wb(txt, "profitability")
    return count_en_wb(txt, kw)

en_table_rows = []
for label, kw in en_kw_list:
    cf = en_cnt(en_full, kw)
    ct = en_cnt(en_combined, kw)
    dens = (cf / en_wc) * 100
    en_table_rows.append(f"| `{label}` | {cf} | {ct} | {dens:.2f}% |")

md_content = f"""# حزمة نشر تطبيق صافي برو (Safi Pro) في Google Play Console — تحسين محركات بحث المتجر (ASO)

> **التطبيق:** صافي برو (Safi Pro)  
> **المعرّف البرمجي (Package Name):** `com.hpp.safi.accounting` *(ميزة خوارزمية مدمجة: يحتوي المعرّف على كلمة `accounting`)*  
> **المطوّر:** Haddad Inc.  
> **التصنيف الموصى به:** الأعمال (`Business`)  
> **اللغات المشمولة:** العربية (`ar`) والإنجليزية (`en-US`)  
> **تاريخ الإعداد:** 1 يناير 2027  

---

## 1. الدراسة التحليلية لهيكلة خوارزميات Google Play والتطبيقات المنافسة (ASO Benchmark)

تعتمد خوارزمية البحث والترتيب في متجر **Google Play** على مزيج من **مطابقة الكلمات المفتاحية الدلالية (Semantic Indexing)** و**معدل التحويل (CVR)** و**جودة الاحتفاظ بالمستخدم (Android Vitals)**. وعند تحليل أنماط المتصدرين في فئة المحاسبة ونقاط البيع وإدارة المخزون (سواء الأنظمة السحابية المتكاملة ERP، أو تطبيقات الدفاتر والديون البسيطة، أو تطبيقات الكاشير ونقاط البيع POS)، تظهر القواعد المشتركة التالية:

| العنصر الخوارزمي | الوزن التقريبي في البحث | أنماط التطبيقات المنافسة الناجحة | كيف طبّقناها في صافي برو (Safi Pro) |
| :--- | :---: | :--- | :--- |
| **معرّف الحزمة (Package Name)** | مرتفع (ثابت) | إدراج كلمة المجال الرئيسية بالإنجليزية | يحتوي بالفعل على `accounting` مما يعزز الظهور الإنجليزي تلقائياً. |
| **اسم التطبيق (Title — 30 حرفاً)** | **الأعلى** | دمج الاسم التجاري مع 2–3 كلمات بحث عالية الحجم بدون إيموجي أو صفات ممنوعة (`مجاني`/`#1`). | دمج `صافي برو` مع `محاسبة` + `فواتير` + `ERP` (وبالإنجليزية: `Accounting ERP & POS`). |
| **الوصف المختصر (Short Desc — 80 حرفاً)** | **عالٍ جداً** | تلخيص القيمة التنافسية مع **عدم تكرار نفس كلمات الاسم** لتوسيع شبكة الفهرسة. | تغطية `كاشير`، `مبيعات`، `مخازن`، `ديون`، `قيد مزدوج`، `بدون نت`، `مزامنة سحابية` (وبالإنجليزية: `Offline double-entry bookkeeping, billing, inventory, payroll & multi-branch`). |
| **أول 200 حرف في الوصف الكامل (Above the Fold)** | مرتفع جداً (بحث + تحويل) | طرح المشكلة والحل المباشر بأهم الكلمات المفتاحية قبل زر «قراءة المزيد». | بداية حاسمة تدمج المحاسبة، الفواتير، ERP، POS، بدون إنترنت، والمزامنة المشفرة. |
| **جسم الوصف الكامل (4,000 حرف)** | متوسط–مرتفع (فهرسة دلالية LSI) | تقسيم بعناوين واضحة وإيموجي متزن + قسم «مناسب لـ» لالتقاط **الكلمات الطويلة (Long-Tail)**. | 8 أقسام منظمة بإيموجي + استهداف 7 قطاعات تجارية (بقالات، صيدليات، جملة، قطع غيار، ملابس، مطاعم، شركات فروع). |
| **الفجوة التنافسية لصافي برو** | عامل تحويل حاسم | كثير من التطبيقات المنافسة إما **سحابية فقط** وتتوقف بدون نت، أو **دفتر ديون بسيط** بلا قيد مزدوج ولا مخازن ولا تشغيلات. | إبراز الجمع النادر بين: **Offline-First + قيد مزدوج ERP + تشغيلات وصلاحية + تعدد عملات + ورديات كاشير + طباعة حرارية + صلاحيات RBAC**. |

> **تنبيه سياسات مهم (Google Play Metadata Policy):**  
> • لا يُسمح بإدراج **أسماء العلامات التجارية للمنافسين** أو **قوائم كلمات مفتاحية مفصولة بفواصل في نهاية الوصف** (Keyword Stuffing)؛ فقد يؤدي ذلك لرفض التحديث أو تقييد الظهور.  
> • لا يُسمح بوضع **إيموجي أو كلمات ترويجية** مثل (`الأفضل`، `#1`، `مجاني`، `Best`، `Free`) داخل **اسم التطبيق**.

---

## 2. النسخة العربية (`ar`) — جاهزة للنسخ واللصق في Google Play Console

### أ) اسم التطبيق (App Name — الحد الأقصى: 30 حرفاً)

| الخيار | النص الجاهز للنسخ | الطول الفعلي (UTF-16) |
| :--- | :--- | :---: |
| **{ar_titles[0][0]}** | `{ar_titles[0][1]}` | **{utf16_len(ar_titles[0][1])} / 30** |
| {ar_titles[1][0]} | `{ar_titles[1][1]}` | {utf16_len(ar_titles[1][1])} / 30 |
| {ar_titles[2][0]} | `{ar_titles[2][1]}` | {utf16_len(ar_titles[2][1])} / 30 |
| {ar_titles[3][0]} | `{ar_titles[3][1]}` | {utf16_len(ar_titles[3][1])} / 30 |

### ب) الوصف المختصر (Short Description — الحد الأقصى: 80 حرفاً)

| الخيار | النص الجاهز للنسخ | الطول الفعلي (UTF-16) |
| :--- | :--- | :---: |
| **{ar_shorts[0][0]}** | `{ar_shorts[0][1]}` | **{utf16_len(ar_shorts[0][1])} / 80** |
| {ar_shorts[1][0]} | `{ar_shorts[1][1]}` | {utf16_len(ar_shorts[1][1])} / 80 |
| {ar_shorts[2][0]} | `{ar_shorts[2][1]}` | {utf16_len(ar_shorts[2][1])} / 80 |

### ج) الوصف الكامل (Full Description — الحد الأقصى: 4,000 حرف)
*الطول الفعلي:* **{ar_full_c[0]} حرفاً** | *وحدات UTF-16:* **{ar_full_c[1]}** | *شاملاً CRLF على Windows:* **{ar_full_c[2]} / 4,000** | *عدد الكلمات:* **{ar_wc} كلمة**

```text
{ar_full}

PYEOF