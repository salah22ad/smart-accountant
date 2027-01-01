> مسودة أولية للمقارنة فقط. استخدم [النصوص المراجعة للنشر](GOOGLE_PLAY_FINAL.md) بدلًا من المقترحات أدناه.

# حزمة نشر تطبيق صافي برو (Safi Pro) في Google Play Console — تحسين محركات بحث المتجر (ASO)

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
| **A — موصى به (أعلى قوة فهرسة وتوازن)** | `صافي برو: محاسبة وفواتير وERP` | **29 / 30** |
| B — بديل (تركيز الكاشير والمخازن) | `صافي برو: محاسب، كاشير ومخازن` | 29 / 30 |
| C — بديل (تركيز نقطة البيع POS) | `صافي برو: محاسبة ومبيعات POS` | 28 / 30 |
| D — بديل (شامل مباشر) | `صافي برو - نظام محاسبة متكامل` | 29 / 30 |

### ب) الوصف المختصر (Short Description — الحد الأقصى: 80 حرفاً)

| الخيار | النص الجاهز للنسخ | الطول الفعلي (UTF-16) |
| :--- | :--- | :---: |
| **A — موصى به (تغطية شاملة بلا حشو مكرر مع الاسم)** | `نظام كاشير ومبيعات ومخازن وديون بقيد مزدوج يعمل بدون نت مع مزامنة سحابية 📊` | **75 / 80** |
| B — بديل (تركيز POS والفروع وتعدد العملات) | `برنامج محاسبة ونقطة بيع POS ومخازن وفروع وتعدد عملات وطباعة حرارية 🧾` | 69 / 80 |
| C — بديل (تركيز الجرد والباركود والصلاحية) | `محاسبة ERP، فواتير، جرد مخازن، باركود، صلاحية، أقساط وديون بدون إنترنت ☁️` | 73 / 80 |

### ج) الوصف الكامل (Full Description — الحد الأقصى: 4,000 حرف)
*الطول الفعلي:* **3680 حرفاً** | *وحدات UTF-16:* **3689** | *شاملاً CRLF على Windows:* **3739 / 4,000** | *عدد الكلمات:* **527 كلمة**

```text
حوّل هاتفك أو جهازك اللوحي إلى برنامج محاسبة وفواتير ونظام ERP متكامل ونقطة بيع (POS) سريعة تعمل بدون إنترنت مع مزامنة سحابية مشفرة! 📊✨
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
حمّل صافي برو (Safi Pro) لإدارة محلك أو شركتك بدقة مالية واحترافية عالية.
```

### د) ما الجديد / ملاحظات الإصدار (`What's New` — الحد الأقصى: 500 حرف)
*الطول الفعلي:* **418 / 500** *(CRLF: 423)*

```text
✨ إطلاق صافي برو لإدارة المحاسبة والأعمال باحترافية:
• نظام محاسبة متكامل بالقيد المزدوج مع شجرة حسابات ومراكز تكلفة وأصول ثابتة.
• نقطة بيع (POS) متعددة التبويبات مع فتح وإغلاق الورديات والدفع المتعدد.
• إدارة مخازن متعددة، جرد، تحويل وحدات، تشغيلات وصلاحية، وماسح باركود.
• تعدد عملات وصناديق وبنوك وجدولة أقساط وتقارير أعمار الديون.
• طباعة حرارية (58/80mm)، تصدير PDF وExcel مع التفقيط، ومزامنة سحابية بدون إنترنت.
```

### هـ) تقرير كثافة الكلمات المفتاحية — العربية (الاسم A + المختصر A + الوصف الكامل)

| الكلمة / العنقود البحثي | التكرار بالوصف الكامل | الإجمالي مع الاسم والمختصر | الكثافة بالوصف الكامل |
| :--- | :---: | :---: | :---: |
| محاسب / محاسبة / محاسبي | 10 | 11 | 1.90% |
| حسابات | 8 | 8 | 1.52% |
| فواتير / فاتورة | 9 | 10 | 1.71% |
| فواتير (جمع) | 8 | 9 | 1.52% |
| مبيعات | 7 | 8 | 1.33% |
| مشتريات | 3 | 3 | 0.57% |
| مخازن | 4 | 5 | 0.76% |
| مخزون | 4 | 4 | 0.76% |
| مستودعات | 4 | 4 | 0.76% |
| كاشير | 4 | 5 | 0.76% |
| نقطة البيع | 1 | 1 | 0.19% |
| POS | 2 | 2 | 0.38% |
| ERP | 2 | 3 | 0.38% |
| القيد المزدوج / بقيد مزدوج | 0 | 1 | 0.00% |
| القيود المحاسبية / دفتر اليومية | 1 | 1 | 0.19% |
| شجرة حسابات | 1 | 1 | 0.19% |
| ديون | 4 | 5 | 0.76% |
| أقساط | 1 | 1 | 0.19% |
| عملاء | 4 | 4 | 0.76% |
| موردين | 3 | 3 | 0.57% |
| عملات | 2 | 2 | 0.38% |
| صناديق | 2 | 2 | 0.38% |
| بنوك / بنكية | 3 | 3 | 0.57% |
| باركود | 2 | 2 | 0.38% |
| صلاحية | 3 | 3 | 0.57% |
| تشغيلات | 1 | 1 | 0.19% |
| جرد | 2 | 2 | 0.38% |
| طباعة حرارية | 2 | 2 | 0.38% |
| PDF | 3 | 3 | 0.57% |
| Excel | 3 | 3 | 0.57% |
| بدون إنترنت / بدون نت | 2 | 3 | 0.38% |
| مزامنة سحابية | 3 | 4 | 0.57% |
| فروع | 4 | 4 | 0.76% |
| صلاحيات | 2 | 2 | 0.38% |
| مراكز التكلفة | 1 | 1 | 0.19% |
| الأصول الثابتة | 1 | 1 | 0.19% |
| الرواتب | 1 | 1 | 0.19% |
| الأرباح / الربحية | 4 | 4 | 0.76% |
| التفقيط | 1 | 1 | 0.19% |

---

## 3. English Listing (`en-US`) — Ready to Paste in Google Play Console

### A) App Name (Title — Max 30 Characters)

| Option | Copy-Ready Text | Length (UTF-16) |
| :--- | :--- | :---: |
| **A — Recommended (Top Head Keywords)** | `Safi Pro: Accounting ERP & POS` | **30 / 30** |
| B — Alternative (Inventory Focus) | `Safi Pro: ERP, POS & Inventory` | 30 / 30 |
| C — Alternative (Billing & Stock) | `Safi Pro: Billing, ERP & Stock` | 30 / 30 |
| D — Alternative (Bookkeeping Focus) | `Safi Pro: Bookkeeping & POS` | 27 / 30 |

### B) Short Description (Max 80 Characters)

| Option | Copy-Ready Text | Length (UTF-16) |
| :--- | :--- | :---: |
| **A — Recommended (Zero-Waste Keywords)** | `Offline double-entry bookkeeping, billing, inventory, payroll & multi-branch 📊` | **79 / 80** |
| B — Alternative (POS & Retail Focus) | `Accounting ERP, POS billing, barcode stock, expiry, debts & thermal print 🧾` | 76 / 80 |
| C — Alternative (Cloud & Multi-Currency) | `Offline-first ERP: invoices, multi-currency cash, warehouses & cloud sync ☁️` | 76 / 80 |

### C) Full Description (Max 4,000 Characters)
*Actual Length:* **3746 chars** | *UTF-16 units:* **3755** | *Windows CRLF:* **3805 / 4,000** | *Words:* **500**

```text
Turn your Android phone or tablet into a complete offline-first accounting, ERP, billing, POS, and inventory management app with encrypted cloud sync! 📊✨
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
Install Safi Pro today and run your business with total financial clarity.
```

### D) Release Notes (`What's New` — Max 500 Characters)
*Actual Length:* **456 / 500** *(CRLF: 461)*

```text
✨ Safi Pro is ready to run your accounting and business operations:
• Double-entry accounting ERP with chart of accounts, cost centers & fixed assets.
• Multi-tab POS billing with shift opening/closing and multi-payment splits.
• Multi-warehouse stock, unit conversions, batch/expiry alerts & barcode scanning.
• Multi-currency cashboxes, banks, debt aging & installment reminders.
• Thermal printing (58/80mm), PDF/Excel export & offline-first cloud sync.
```

### E) Keyword Density Matrix — English (Title A + Short A + Full Description)

| Keyword / Search Cluster | Count in Full | Total incl. Title & Short | Density in Full |
| :--- | :---: | :---: | :---: |
| `accounting` | 4 | 5 | 0.80% |
| `ERP` | 2 | 3 | 0.40% |
| `POS` | 4 | 5 | 0.80% |
| `billing` | 4 | 5 | 0.80% |
| `invoice / invoices` | 7 | 7 | 1.40% |
| `sales` | 3 | 3 | 0.60% |
| `purchase / purchases` | 3 | 3 | 0.60% |
| `inventory` | 4 | 5 | 0.80% |
| `stock` | 4 | 4 | 0.80% |
| `warehouse / warehouses` | 3 | 3 | 0.60% |
| `barcode` | 2 | 2 | 0.40% |
| `expiry` | 2 | 2 | 0.40% |
| `batch / lot` | 2 | 2 | 0.40% |
| `cashbox / cashboxes` | 3 | 3 | 0.60% |
| `bank / banks` | 3 | 3 | 0.60% |
| `multi-currency` | 2 | 2 | 0.40% |
| `debt / debts` | 3 | 3 | 0.60% |
| `installment` | 1 | 1 | 0.20% |
| `double-entry` | 2 | 3 | 0.40% |
| `bookkeeping` | 2 | 3 | 0.40% |
| `chart of accounts` | 2 | 2 | 0.40% |
| `general ledger / ledger` | 3 | 3 | 0.60% |
| `journal entries` | 1 | 1 | 0.20% |
| `cost centers` | 1 | 1 | 0.20% |
| `fixed assets` | 1 | 1 | 0.20% |
| `depreciation` | 1 | 1 | 0.20% |
| `payroll` | 2 | 3 | 0.40% |
| `commission` | 1 | 1 | 0.20% |
| `thermal` | 2 | 2 | 0.40% |
| `PDF` | 3 | 3 | 0.60% |
| `Excel` | 3 | 3 | 0.60% |
| `offline / offline-first` | 5 | 6 | 1.00% |
| `cloud sync` | 3 | 3 | 0.60% |
| `multi-branch` | 3 | 4 | 0.60% |
| `permissions` | 2 | 2 | 0.40% |
| `audit log` | 1 | 1 | 0.20% |
| `shift` | 1 | 1 | 0.20% |
| `KPIs` | 1 | 1 | 0.20% |
| `cash flow` | 2 | 2 | 0.40% |
| `profit / profitability` | 2 | 2 | 0.40% |

---

## 4. توصيات إضافية لتعزيز الظهور والتحويل (Google Play Console Extras)

### أ) الفئة والوسوم المقترحة (Category & Tags)
* **الفئة (Category):** الأعمال (`Business`)
* **الوسوم (Tags — حتى 5 وسوم من القائمة الرسمية داخل Play Console):** اختر أقرب وسوم متاحة في حسابك مثل:
  1. المحاسبة / إدارة المالية الشخصية والتجارية (`Accounting` / `Finance` إن وُجدت ضمن الوسوم التجارية، أو `Business`)
  2. الإنتاجية / أدوات العمل (`Productivity`)
  3. المبيعات / نقطة البيع / الفواتير (`Sales` / `Invoicing` إن توفرت)
  4. إدارة المخزون / الأعمال الصغيرة (`Inventory` / `Small business`)
  5. المكتب / إدارة الشركات (`Enterprise` / `Office`)

### ب) نصوص مقترحة لأول 6 لقطات شاشة (Screenshot Captions) لرفع معدل التثبيت (CVR)

| # | النص العربي | English Caption |
| :---: | :--- | :--- |
| **1** | نظام محاسبة ERP ونقطة بيع بدون إنترنت | Offline-First Accounting ERP & POS |
| **2** | كاشير سريع متعدد التبويبات ودفع مجزّأ | Fast Multi-Tab POS & Split Payments |
| **3** | قيد مزدوج، شجرة حسابات وقوائم مالية دقيقة | Double-Entry Ledger & Financial Reports |
| **4** | مخازن متعددة، باركود وتنبيهات صلاحية | Multi-Warehouse, Barcode & Expiry Alerts |
| **5** | تعدد العملات، الصناديق والأقساط والديون | Multi-Currency Cash, Debts & Installments |
| **6** | طباعة حرارية، فواتير PDF وتزامن سحابي مشفر | Thermal Receipts, PDF Export & Cloud Sync |

### ج) استراتيجية اختبارات A/B ومراقبة النتائج (Store Listing Experiments)
1. **ابدأ بالتوليفة A** (العربية والإنجليزية) لمدة 3–4 أسابيع لجمع بيانات الانطباعات والتثبيتات الحقيقية من قسم *Store Listing Acquisition* في Play Console.
2. **اختبر البديل B** للوصف المختصر أو الاسم إذا لاحظت أن معظم عمليات البحث القادمة تتجه نحو مصطلحي «كاشير» أو «جرد مخازن» أكثر من «ERP».
3. **حدّث سطور «ما الجديد»** مع كل تحديث للتطبيق واستخدم كلمات دلالية طبيعية تعكس الميزات الجديدة دون حشو.

---

## 5. قائمة تحقق نهائية قبل النشر (Pre-Publish Checklist)

- [x] **الاسم العربي ≤ 30 حرفاً** بدون إيموجي أو صفات ممنوعة (`29 / 30`).
- [x] **الاسم الإنجليزي ≤ 30 حرفاً** بدون إيموجي أو صفات ممنوعة (`30 / 30`).
- [x] **الوصف المختصر العربي ≤ 80 حرفاً** (`75 / 80` UTF-16).
- [x] **الوصف المختصر الإنجليزي ≤ 80 حرفاً** (`79 / 80` UTF-16).
- [x] **الوصف الكامل العربي والإنجليزي ≤ 4,000 حرف** حتى بعد تحويل الأسطر إلى CRLF على Windows (`3,739` عربي / `3,805` إنجليزي).
- [x] **خلو النصوص من أسماء المنافسين ومن قوائم الكلمات المفتاحية العشوائية (Keyword Stuffing).**
- [x] **مطابقة تامة لمزايا التطبيق الفعلية** (القيد المزدوج، نقطة البيع والورديات، تعدد المستودعات والوحدات والتشغيلات/الصلاحية، تعدد العملات، الديون والأقساط، الأصول الثابتة، مراكز التكلفة، الصلاحيات وسجل التدقيق، مسير الرواتب والعمولات، الطباعة الحرارية 58/80mm، التفقيط، PDF وExcel، Offline-First + المزامنة السحابية المشفرة).
- [ ] رفع **أيقونة التطبيق** (`512×512 PNG`) و**الرسم المميز Feature Graphic** (`1024×500 PNG/JPG`).
- [ ] ربط صفحات **سياسة الخصوصية (`privacy.html`)** و**شروط الاستخدام (`terms.html`)** و**رابط حذف الحساب (`delete-account.html`)** في Google Play Console وإكمال نموذج **أمان البيانات (Data Safety)**.
