python3 - << 'PYEOF'
import re

def utf16_len(s):
    return len(s.encode('utf-16-le')) // 2

def stats(label, s, limit):
    cp = len(s)
    u16 = utf16_len(s)
    ok = (cp <= limit) and (u16 <= limit)
    print(f"[{ 'OK' if ok else 'OVER' }] {label}: {cp} codepoints | {u16} utf16 (limit {limit})")
    return ok

# --- ARABIC METADATA OPTIONS ---
ar_titles = [
    ("A (موصى به - توازن المحاسبة والـ ERP)", "صافي برو: محاسبة وفواتير وERP"),
    ("B (تركيز الكاشير والمخازن)", "صافي برو: محاسب، كاشير ومخازن"),
    ("C (تركيز نقطة البيع POS)", "صافي برو: محاسبة ومبيعات POS"),
    ("D (شامل تقليدي)", "صافي برو - نظام محاسبة متكامل"),
]

ar_shorts = [
    ("A (موصى به - أعلى تغطية بحث)", "نظام كاشير ومبيعات ومخازن وديون بقيد مزدوج يعمل بدون نت مع مزامنة سحابية 📊"),
    ("B (تركيز POS والفروع)", "برنامج محاسبة ونقطة بيع POS ومخازن وفروع وتعدد عملات وطباعة حرارية 🧾"),
    ("C (تركيز الجرد والصلاحية)", "محاسبة ERP، فواتير، جرد مخازن، باركود، صلاحية وديون بدون إنترنت ☁️"),
]

ar_full = """حوّل هاتفك أو جهازك اللوحي إلى نظام محاسبة وإدارة أعمال متكامل (ERP) ونقطة بيع (POS) سريعة تعمل بدون إنترنت مع مزامنة سحابية مشفرة! 📊✨
مع صافي برو (Safi Pro)، ودّع الدفاتر الورقية وجداول البيانات المعقدة، وأدِر مبيعاتك ومشترياتك ومخازنك وحساباتك وديونك وفروعك بدقة محاسبية عالية من أي مكان.

سواء كنت تدير متجراً صغيراً أو شركة متعددة الفروع والمستودعات، يمنحك صافي برو بيئة محاسبية احترافية بنظام القيد المزدوج مع واجهة عربية وإنجليزية سريعة وسلسة تناسب المحاسبين وأصحاب المشاريع والكاشير.

🧾 نقطة بيع (POS) سريعة ومبيعات ومشتريات احترافية
• واجهة كاشير متعددة التبويبات لإنجاز الفواتير بسرعة فائقة دون تعطيل العملاء.
• إصدار فواتير المبيعات والمشتريات والمرتجعات وعروض الأسعار والتقديرات وطلبات البيع.
• دعم الدفع المتعدد وتقسيم الدفعات (نقد، آجل، بنكي) وتحديد نسب الخصم وسقوف الأسعار.
• نظام فتح وإغلاق الورديات مع ترحيل العهد والرقابة الدقيقة على صندوق الكاشير.

📚 محاسبة متكاملة بنظام القيد المزدوج (ERP)
• دليل وشجرة حسابات مرنة قابلة للتخصيص بالكامل مع أرصدة افتتاحية جاهزة.
• توليد تلقائي للقيود اليومية من كل عملية بيع أو شراء أو سند قبض وصرف.
• إدارة مراكز التكلفة، الأصول الثابتة وإهلاكها واستبعادها، وإقفال الفترات المحاسبية اليومية والشهرية.
• قوائم وتقارير مالية وتنفيذية شاملة: قائمة الدخل، الميزانية العمومية، ميزان المراجعة، وحركة الحسابات.

📦 إدارة المخزون والمستودعات والباركود والصلاحية
• دعم تعدد المستودعات والمخازن والتحويلات المخزنية والجرد الفعلي وتسويات الكميات.
• بطاقة الصنف وتتبع حركة المخزون ومعدل دوران الأصناف ومتوسط التكلفة المرجح.
• تعدد الوحدات والتحويل بينها (حبة، علبة، كرتون) مع تسعير الجملة والتجزئة وسجل تغير الأسعار.
• تتبع التشغيلات (Batches/Lots) وتواريخ الصلاحية مع تنبيهات مبكرة قبل انتهاء الصلاحية.
• ماسح باركود ورمز QR مدمج عبر الكاميرا لتسريع المبيعات والمشتريات والجرد.

💰 الصناديق والبنوك وتعدد العملات وتحصيل الديون
• إدارة غير محدودة للصناديق والحسابات البنكية والتحويل النقدي بينها.
• دعم كامل لتعدد العملات وأسعار الصرف لحسابات العملاء والموردين والفواتير.
• إصدار سندات القبض والصرف والمصاريف السريعة مع كشف حساب تفصيلي لكل شريك.
• متابعة الديون والذمم، تقارير أعمار الديون، جدولة الأقساط، وتنبيهات مواعيد الاستحقاق.

👥 الفروع والموظفون والصلاحيات والرقابة
• ربط فريق العمل بصلاحيات دقيقة حسب الدور (مدير، محاسب، كاشير، أمين مخزن).
• تحديد الأجهزة المصرح بها وسقف الخصم المسموح لكل مستخدم مع سجل تدقيق كامل (Audit Log) لكل حركة.
• إدارة بيانات الموظفين والعمولات لمتابعة الأداء والحسابات الداخلية بكل وضوح.

🖨️ طباعة حرارية، تقارير ذكية وتصدير Excel وPDF
• طباعة إيصالات وفواتير عبر طابعات البلوتوث الحرارية (58mm / 80mm) بتصميم أنيق.
• تخصيص تصميم فواتير PDF الاحترافية مع دعم التفقيط (تحويل المبالغ إلى كلمات).
• استيراد وتصدير الأصناف والعملاء والموردين ودليل الحسابات بسهولة عبر ملفات Excel.
• لوحة تحكم تنفيذية بمؤشرات أداء (KPIs)، تحليلات الربحية وتوقعات مالية، ومشاركة فورية للتقارير بصيغة PDF وExcel.

☁️ يعمل بدون إنترنت + مزامنة سحابية آمنة
• معمارية (Offline-First) تضمن استمرار البيع والمحاسبة بسرعة عالية حتى عند انقطاع الإنترنت.
• مزامنة سحابية مشفرة ومعزولة تماماً لكل شركة مع تسجيل دخول آمن عبر حساب Google أو البريد الإلكتروني.
• نسخ احتياطي محلي وسحابي، ودعم الوضع الداكن والفاتح والشاشات الكبيرة والأجهزة اللوحية.

🏪 مثالي لمختلف الأنشطة التجارية
السوبرماركت والبقالات • الصيدليات ومستلزمات الطب (بفضل تتبع الصلاحية والتشغيلات) • شركات الجملة والتوزيع والمستودعات • محلات قطع الغيار ومواد البناء والإلكترونيات • محلات الملابس والعطور والهدايا • المطاعم والكافيهات والخدمات • المحاسبين والشركات متعددة الفروع.

🚀 ابدأ الآن بتنظيم حساباتك ومبيعاتك ومخازنك بذكاء ودقة في تطبيق واحد!
حمّل صافي برو (Safi Pro) وارتقِ بإدارة نشاطك التجاري نحو احترافية ووضوح مالي كامل."""

ar_whats_new = """✨ إصدار صافي برو جاهز لإدارة أعمالك باحترافية:
• نظام محاسبي متكامل بالقيد المزدوج مع شجرة حسابات ومراكز تكلفة وأصول ثابتة.
• نقطة بيع (POS) متعددة التبويبات مع فتح وإغلاق الورديات والدفع المتعدد.
• إدارة مخازن متعددة، تحويل وحدات، تشغيلات وتواريخ صلاحية، وماسح باركود.
• تعدد عملات وصناديق وبنوك وجدولة أقساط وتقارير أعمار ديون.
• طباعة حرارية (58/80mm)، تصدير PDF وExcel مع التفقيط، ومزامنة سحابية آمنة بدون إنترنت."""

# --- ENGLISH METADATA OPTIONS ---
en_titles = [
    ("A (Recommended - Top Head Keywords)", "Safi Pro: Accounting ERP & POS"),
    ("B (Inventory & POS Focus)", "Safi Pro: ERP, POS & Inventory"),
    ("C (Billing & Stock Focus)", "Safi Pro: Billing, ERP & Stock"),
    ("D (Bookkeeping Focus)", "Safi Pro: Bookkeeping & POS"),
]

en_shorts = [
    ("A (Recommended - Max Indexing)", "Offline double-entry bookkeeping, billing, inventory, payroll & multi-branch 📊"),
    ("B (POS & Retail Focus)", "Accounting ERP, POS billing, barcode stock, expiry, debts & thermal print 🧾"),
    ("C (Cloud & Multi-Currency Focus)", "Offline-first ERP: invoices, multi-currency cash, warehouses & cloud sync ☁️"),
]

en_full = """Turn your Android phone or tablet into a complete offline-first accounting, ERP, billing, POS, and inventory management system with encrypted cloud sync! 📊✨
With Safi Pro, replace messy paper ledgers and fragile spreadsheets with precise double-entry accounting so you can manage sales, purchases, stock, cashboxes, debts, and branches from anywhere.

Whether you run a retail shop or a multi-branch wholesale enterprise, Safi Pro delivers reliable double-entry bookkeeping, fast billing, and executive financial clarity in both English and Arabic.

🧾 Fast Point of Sale (POS), Billing & Purchases
• Multi-tab POS cashier interface to process invoices quickly without slowing down checkout.
• Create sales invoices, purchase bills, returns, quotations, estimates, and sales orders.
• Multi-payment splits (cash, credit, bank) with configurable discounts and price controls.
• Shift opening and closing with transit accounts for accurate daily cashbox reconciliation.

📚 Complete Double-Entry Accounting & ERP
• Customizable chart of accounts with ready-to-use templates and opening balances.
• Automatic journal entries posted from every invoice, payment, receipt, and expense voucher.
• Cost centers, fixed assets tracking, depreciation, disposal, and daily or monthly period closing with approval workflows.
• Comprehensive financial statements: income statement, balance sheet, trial balance, and executive ledger reports.

📦 Inventory, Warehouses, Barcode & Expiry Tracking
• Multi-warehouse stock control, inter-warehouse transfers, stocktaking audits, and adjustments.
• Detailed stock card, movement ledger, inventory turnover analytics, and weighted average cost.
• Multi-unit conversions (piece, box, carton) with wholesale and retail pricing plus price history.
• Lot/batch and expiry date tracking with early warning alerts before items expire.
• Built-in camera barcode and QR scanner queue for faster billing, receiving, and stock counts.

💰 Cashboxes, Banks, Multi-Currency & Debt Control
• Manage multiple cashboxes, bank accounts, and internal cash transfers seamlessly.
• Full multi-currency support with exchange rates across invoices, ledgers, and partners.
• Record receipt, payment, and quick expense vouchers with detailed customer and supplier statements.
• Debt aging reports, installment scheduling, collection tracking, and due date reminders.

👥 Multi-Branch Teams, RBAC Permissions & Audit Log
• Add linked team members with granular role-based permissions (owner, accountant, cashier, storekeeper).
• Configure authorized device limits and max discount caps per user for tight internal control.
• Full user activity audit log plus employee and commission tracking records.

🖨️ Thermal Printing, PDF Invoices & Excel Tools
• Bluetooth thermal receipt printing (58mm & 80mm) for fast, clean counter receipts.
• Customizable PDF invoice design with multi-language amount-in-words support.
• Import and export products, partners, and chart of accounts easily via Excel files.
• Executive dashboard with KPIs, profitability analysis, financial forecasts, and instant PDF/Excel sharing.

☁️ Offline-First Architecture & Encrypted Cloud Sync
• Keep selling and recording accounting entries smoothly even without an internet connection.
• Encrypted, company-isolated cloud synchronization via Google Sign-In or email authentication.
• Local and cloud backups, responsive phone/tablet layouts, and dark & light themes.

🏪 Ideal for Every Business Type
Supermarkets & Grocery Stores • Pharmacies & Medical Supplies (batch & expiry tracking) • Wholesale & Distribution • Spare Parts, Electronics & Hardware Shops • Apparel, Cosmetics & Gift Retail • Restaurants, Cafés & Service Businesses • Accountants & Multi-Branch SMEs.

🚀 Take control of your accounting, billing, inventory, and cash flow in one powerful app.
Install Safi Pro today and run your business with clarity and confidence."""

en_whats_new = """✨ Safi Pro is ready to power your business operations:
• Complete double-entry accounting ERP with chart of accounts, cost centers & fixed assets.
• Multi-tab POS billing with shift opening/closing and multi-payment splits.
• Multi-warehouse inventory, unit conversions, batch/expiry alerts & barcode scanning.
• Multi-currency cashboxes, banks, debt aging & installment due reminders.
• Bluetooth thermal printing (58/80mm), PDF/Excel export & offline-first cloud sync."""

print("=== ARABIC COUNTS ===")
for lbl, t in ar_titles: stats(f"AR Title {lbl}", t, 30)
for lbl, s in ar_shorts: stats(f"AR Short {lbl}", s, 80)
stats("AR Full", ar_full, 4000)
stats("AR What's New", ar_whats_new, 500)

print("\n=== ENGLISH COUNTS ===")
for lbl, t in en_titles: stats(f"EN Title {lbl}", t, 30)
for lbl, s in en_shorts: stats(f"EN Short {lbl}", s, 80)
stats("EN Full", en_full, 4000)
stats("EN What's New", en_whats_new, 500)

PYEOF