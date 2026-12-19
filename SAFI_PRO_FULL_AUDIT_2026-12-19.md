# تقرير المراجعة الشاملة لمشروع «صافي برو» (Safi Pro)
**تاريخ المراجعة:** 2026-12-19  
**نطاق المراجعة:** فحص ساكن شامل لجميع أجزاء حزمة الكود والموارد (`code_part_01` إلى `code_part_08`، `res_part_02`، `res_part_03`، `res_part_06`، `res_part_07`) ومقارنة الحالة الفعلية بملف التسليم `PROJECT_HANDOVER_LOG.md` (حتى آخر كوميت مدوّن `fca55f8`) وبملفات النسخ الاحتياطي `.audit_backups/20261219_044218/`.  
**الحزمة:** `com.hpp.safi.accounting` | **المشروع السحابي:** `safi-hpp` | **Room:** `version = 6` (19 جدولاً)

> **تنبيه منهجي:** نسخة المشروع المرفوعة إلى Workspace لا تحتوي على مجلد `.git`؛ لذلك استُند في الفحص إلى الكود الفعلي، وقواعد `firestore.rules`، وسجل `PROJECT_HANDOVER_LOG.md`، وفروقات `.audit_backups/20261219_044218/`، وملفات الاختبارات. كما لم يُنفَّذ بناء Gradle حي داخل هذه البيئة.

---

## 1. الخلاصة التنفيذية (Executive Summary)

يمتلك «صافي برو» نواة محاسبية جيدة التصميم إجمالاً (قيد مزدوج، ترقيم تسلسلي، WAC، وحدات تعبئة متعددة `1..N`، دفع متعدد `PaymentLeg`، فكة، شيتات M3 Expressive، وخط Cairo الحقيقي). **لكن توجد فجوات حرجة جداً (P0) تمنع اعتماده للإنتاج الآمن قبل إصلاحها:**

| المحور | التقييم الحالي | أبرز خطر مكتشف |
| :--- | :---: | :--- |
| **أمان Firestore والعزل متعدد المستأجرين** | 🔴 حرج جداً | `isAuthorizedCompanyActor` يسمح لأي مستخدم غير مسجّل يمتلك `companyId` (طوله 16–64 حرفاً) بقراءة والكتابة على كل بيانات المنشأة، مع `passwordHash` غير مملّح في `employee_login_index`. |
| **عزل الجلسات بين الحسابات على نفس الجهاز** | 🔴 حرج جداً | `ACT_LOGOUT` ودخول موظف جديد لا يمسحان قاعدة Room ولا `KEY_ACTIVE_COMPANY_ID`/`KEY_SYNC_CURSOR_MS`؛ مما قد يسرّب/يدفع بيانات شركة سابقة إلى شركة أخرى! |
| **المزامنة السحابية (`CloudSyncEngine`)** | 🔴 حرج | (1) عكس القيد (`REVERSED`) يُرفض في Firestore ثم يُبتلع الخطأ وتُوسَم العملية `is_synced=1`! (2) `totalPushed` يزيد حتى عند فشل الدفع. (3) `ResetPasswordBottomSheet` و`UsersActivity.onToggleActive` لا يحدّثان السحابة. |
| **قلب الأستاذ العام وهيكلة المستوى الرابع** | 🟠 مرتفع | (1) `ensureRank4HierarchyAndReconcile` يُنفَّذ بشكل غير متزامن في `onOpen()` (سباق زمني)، ويُعيد تعيين سطور `journal_entry_lines` دون مزامنتها للسحابة، ويغفل حسابات `4103`/`4104`/`4201`/`5101`/`5102`/`5201`–`5206`. (2) قيد `level == 4` في `SapAccountGuard` يُخفي حسابات المصروفات (`5201`–`5205`) وأي حساب يُضاف تحت مجموعات المستوى الثاني (`52`، `12`). |
| **المنطق المحاسبي والعمليات اليومية** | 🟠 مرتفع | (1) المرتجعات لا تورّث الخصم/الضريبة وتمنع المرتجع الجزئي الثاني رغم وجود `getReturnedQuantitySync`. (2) `VoucherActivity` بلا عملة أو سعر صرف. (3) `AddProductActivity` لا يحفظ `SERVICE` ولا `taxPercent`. (4) `AppRepository.addPaymentToBox` و`updateAccountBalance` يتجاوزان القيد المزدوج. |
| **الطباعة والتقارير والاشتراك** | 🟡 متوسط/مرتفع | طباعة الفاتورة PDF لا تفتح المشاركة؛ الطابعة الحرارية ترسل UTF-8 خاماً وتختار أول جهاز بلوتوث مقترن عشوائياً؛ `ActivationActivity` يفعّل النسخة Pro مجاناً بمحاكاة وهمية. |
| **النظافة المعمارية والأداء وR8** | 🟡 متوسط | 3 مكتبات ميتة (`firebase-database`، `firebase-messaging`، `glide`)، `~30+` Executor غير مغلق، تكرار `CloudBeaconWatcher`، مخططات Room `4.json`–`6.json` غير موجودة بالنسخة، وملفات مؤقتة و`.audit_backups/` داخل المجلد. |

---

## 2. مراجعة ربط كل العمليات بقلب الأستاذ (`AccountingEngine`)

### أ. العمليات المربوطة فعلياً بقيد مزدوج متوازن
| العملية | المسار البرمجي | الترقيم / المرجع | حالة الربط |
| :--- | :--- | :--- | :--- |
| فاتورة المبيعات (مفردة) | `AccountingEngine.postSalesInvoiceSync` | `SAL-YYYY-NNNN` / `SALES` + `COGS` | ✅ مرتبطة (بها ثغرات دفع زائد/نوع الدفع) |
| فاتورة المبيعات (دفع متعدد) | `AccountingEngine.postSalesInvoiceMultiSync` | `SAL-YYYY-NNNN` / `SALES` + `COGS` + `RECEIPT`/`PAYMENT` | ✅ مرتبطة (ملاحظة على الفكة بصندوق أجنبي) |
| فاتورة المشتريات (مفردة) | `AccountingEngine.postPurchaseInvoiceSync` | `PUR-YYYY-NNNN` / `PURCHASE` | ⚠️ مرتبطة (تفشل إذا `netAmount == 0` بسبب عدم حراسة `if (netAmount > 0)`) |
| فاتورة المشتريات (دفع متعدد) | `AccountingEngine.postPurchaseInvoiceMultiSync` | `PUR-YYYY-NNNN` / `PURCHASE` + `PAYMENT`/`RECEIPT` | ✅ مرتبطة |
| مرتجع المبيعات / المشتريات | `postSalesReturnSync` / `postPurchaseReturnSync` | `SR` / `PR` + `COGS_RETURN` | ⚠️ مرتبطة (بدون خصم/ضريبة الفاتورة الأصلية وبتكلفة حالية لا تكلفة السطر الأصلية) |
| سند قبض / صرف سريع | `QuickVoucherBottomSheet` → `postVoucherSync` | `RV` / `PV` | ✅ مرتبطة مع وسم عملة الصندوق التاريخية (`tagBoxLine`) |
| سند قبض / صرف كلاسيكي | `VoucherActivity` → `VoucherViewModel` → `postVoucherSync` | `RV` / `PV` | ⚠️ مرتبطة لكن بلا اختيار عملة أو سعر صرف (خطر على الصناديق الأجنبية) |
| مصروف تشغيلي سريع | `QuickExpenseBottomSheet` → `postVoucherSync` | `PV` | ✅ مرتبطة (مع خطر اختفاء `5201`–`5205` من «حساب عام» في السندات) |
| التحويل بين الصناديق | `CashTransferBottomSheet` → `postBoxTransferSync` | `TRF-YYYY-NNNN` / `TRANSFER` | ✅ مرتبطة (تحتاج تحسين `referenceId` بدل السلسلة النصية `from->to`) |
| الرصيد الافتتاحي للصنف | `ProductViewModel` → `recordOpeningStockSync` | `OPENING_STOCK` (`110401` ↔ `310101`) | ✅ مرتبطة |
| الرصيد الافتتاحي لحساب/صندوق/بنك | `postAccountOpeningBalanceSync` | `OPENING` (`account` ↔ `310101`/`310201`) | ✅ مرتبطة |
| إغلاق الوردية (تسوية) | `ShiftClosingBottomSheet` → `postShiftClosingSync` | `SHF-YYYY-NNNN` / `SHIFT_CLOSE` (`5206`/`4201`) | ⚠️ مرتبطة (ملخص الشاشة يجمع كل الصناديق وليس الصندوق المختار فقط!) |
| جرد المخزون (تسوية) | `StockAuditBottomSheet` → `postStockAuditSync` | `ADJ-YYYY-NNNN` / `STOCK_AUDIT` (`110401` ↔ `5102`) | ✅ مرتبطة |
| القيد العكسي | `JournalEntriesActivity` → `reverseJournalEntrySync` | `REVERSAL` + `recalculateDerivedBalancesSync` | ⚠️ محمي ضد عكس الفواتير/المخزون لكن **لا يُزامَن تغيّر `status='REVERSED'` للسحابة!** |

### ب. عمليات / دوال تتجاوز قلب الأستاذ العام أو تكسره
1. **`AppRepository.addPaymentToBox(boxId, amount, desc)`:** يعدّل `boxes.balance` مباشرة دون سند أو قيد يومية أو سجل تدقيق — يُمسَح أثره عند أول `recalculateDerivedBalancesSync()`.
2. **`AppRepository.updateAccountBalance(accountId, amount)`:** يعدّل `accounts.current_balance` مباشرة دون قيد يومية — يُمسَح أثره عند إعادة المطابقة.
3. **الفواتير النقدية بدون شريك (`!hasPartner`):** تُدرج `Voucher` دون قيد `JournalEntry` خاص بها (القيد مدمج في قيد الفاتورة)؛ وعند إعادة احتساب أرصدة الصناديق في `recalculateDerivedBalancesSync()`، لا يجد `getEntriesByReferenceSync(v.id)` قيداً للسند فيلجأ لـ fallback قد يعتمد سعر الصرف الحي (`liveRate`) عند فقدان `currencySymbol` (مثل الفكة أو المسارات التي لا تمرّر رمز العملة).
4. **عكس سند سداد مرتبط بفاتورة (`voucher.invoiceId != null`):** `reverseJournalEntrySync` يعيد حساب أرصدة الحسابات والصناديق والشركاء، لكنه **لا يُحدّث `invoice_headers.paid_amount` و`remaining_amount`**! فتبقى الفاتورة ظاهرةً كمسددة.
5. **أرصدة `3101` الافتتاحية التاريخية وأخطاء المستوى الرابع:**
   - في `AppDatabase.seedInitialData()` تُزرع `110101` و`110401` بالمستوى الرابع، بينما `1201`, `2102`, `3101`, `4101`, `4102`, `4103`, `4104`, `5101`, `5102`, `5201`, `5202`, `5203` تُزرع `level = 3, isLeaf = true`.
   - `ensureRank4HierarchyAndReconcile(db)` يعمل في `onOpen()` (خيط خلفي غير حاجب) مما يسمح بحدوث **سباق زمني** عند فتح التطبيق أول مرة أو أثناء السحب السحابي.
   - `groupCodes` في `ensureRank4HierarchyAndReconcile` تشمل `{1101, 1102, 1104, 1201, 2102, 3101, 3102, 4101, 4102}` وتغفل `{4103, 4104, 4201, 5101, 5102, 5201, 5202, 5203, 5204, 5205, 5206}`!
   - `3102` (`CODE_OPENING_OFFSET`) **لا يُزرع** في `seedInitialData()` ولا `ensureSystemAccountsAndBoxLink()`؛ يُنشَأ كـ `level=2` عند أول استخدام ثم يُحوَّل إلى أب لمستوى رابع `310201` لاحقاً!
   - `SapAccountGuard.filterVoucherGeneralAccounts` يشترط `a.level == 4 && a.isLeaf`؛ والنتيجة أن **كل حسابات المصروفات الأساسية (`5201`–`5205`) وأي حساب مصروف/أصل يُنشئه المحاسب يدوياً تحت `52` أو `12` (مستوى 2) يحصل على `level = 3` ولا يظهر نهائياً في قائمة «حساب عام» بالسندات!**
   - `AccountDao.reassignJournalEntryLinesAccountSync` يعدّل `journal_entry_lines.account_id` محلياً دون تعديل `journal_entries.is_synced` ودون إمكانية تحديث القيود في Firestore (Append-Only)؛ مما يصنع **انحرافاً دائماً** بين الجهاز المحلي والأجهزة الأخرى.

---

## 3. نواقص ومخاطر المزامنة السحابية والأمان (`Sync` & `Firestore`)

### أ. تغطية المزامنة لجميع جداول Room (19 جدولاً)
| الجدول المحلي (Room) | مجموعة Firestore | دفع (Push) | سحب (Pull) | ملاحظات ومشاكل |
| :--- | :--- | :---: | :---: | :--- |
| `currencies` | `currencies` | ✅ | ✅ | تعارض `cur_base`/`cur_usd` الثابتة في `uploadOnboardingCompanySetupBatch` مع UUIDs المحلية (تكرار عملتين!). |
| `accounts` | `accounts` | ✅ | ✅ | إعادة تعيين سطور `journal_entry_lines` من `1101`→`110101` لا تُزامَن. |
| `stores` | `warehouses` | ⚠️ للمالك فقط | ✅ | `if (isSignedInOwner)` يمنع الموظف/المدير غير المالك من رفع مخزن جديد؛ و`ProductViewModel.createStore()` لا يستدعي `SyncManager.triggerSync` أصلاً! |
| `boxes` | `boxes` | ✅ | ✅ | عند السحب التزايدي `boxIdRemap` فارغ ولا يوجد fallback بالكود/الاسم، فيُحوَّل السند/الفاتورة خطأً لـ `boxes.get(0)`. |
| `partners` | `contacts` | ✅ | ✅ | متوازن. |
| `employees` | `employees` | ✅ | ✅ | الوحيد الذي يزيد `totalPushed` داخل شرط نجاح `commitBatchedWritesSafe`. |
| `products` + `product_units` | `products` (مضمّنة) | ⚠️ جزئي | ⚠️ جزئي | تحديث `cost_price` بعد شراء (`WAC`) في `ProductDao.updateCostPrice` و`ProductUnitDao.updateUnitCostsFromBaseSync` **لا يصفر `is_synced = 0`**! كما أن حذف الوحدات hard-delete بلا Tombstone. |
| `stock_balances` | ضمن `products.stockBalances` | ⚠️ ضمني | ⚠️ احتياطي | غير مستقل؛ يُعاد بناؤه من `stock_movements`. |
| `invoice_headers` + `invoice_details` | `sales`/`purchases`/`returns` | ✅ للـ `POSTED` | ⚠️ | عند السحب، إذا كان `productId` غير موجود محلياً يُسقَط السطر بصمت مع إبقاء `netAmount` كاملاً! و`DRAFT` غير مزامن (مقصود). |
| `vouchers` | `vouchers` | ✅ | ✅ | يتأثر بغياب fallback لـ `boxId` في السحب التزايدي. |
| `stock_movements` | `stock_movements` | ✅ Append-Only | ✅ | لا pagination/limit عند النمو. |
| `journal_entries` + `journal_entry_lines` | `journal_entries` | ❌ في العكس | ⚠️ | `allow update: if false` يرفض تحديث `status='REVERSED'` و`commitAppendOnlyWrites` يبتلع الخطأ ويمرّره كنجاح! |
| `users` | `members` + `employee_login_index` | ⚠️ جزئي | ✅ | `ResetPasswordBottomSheet` و`UsersActivity.onToggleActive` يكتبان في Room فقط ولا يحدّثان `members`/`employee_login_index`؛ فيعيد السحب كلمة المرور القديمة ويُفعّل الموقوف! |
| `audit_logs` | — | ❌ لا يوجد | ❌ لا يوجد | غير مزامن مطلقاً. |
| `notifications` | — | ❌ لا يوجد | ❌ لا يوجد | غير مزامن ولا يُستخدم (`NotificationHelper` ميت). |
| `document_sequences` | — | ❌ لا يوجد | ❌ لا يوجد | عدم مزامنة التسلسل يسبب تصادم أرقام الفواتير (`SAL-2026-0001`) بين جهازين يعملان أوفلاين. |

### ب. أخطاء برمجية محددة في `CloudSyncEngine` و`SyncManager` و`CloudAuthRepository`
1. **خداع `totalPushed` عند فشل الدفع (`CloudSyncEngine.pushAllUnsyncedSync`):** جميع الكيانات (عدا `employees`) تزيد `totalPushed` وتفعّل `touched* = true` **خارج** شرط `if (commitBatchedWritesSafe(...))`! فترتفع منارة `sync_beacons/master` وتُرسَل `Result.success()` لـ `WorkManager` رغم فشل الدفع!
2. **ابتلاع فشل تحديث `REVERSED` في `commitAppendOnlyWrites`:** يتحقق فقط من `existing.exists()` ثم يعيد النجاح وتُعلَّم `is_synced = 1` رغم بقاء القيد `POSTED` في السحابة!
3. **إدخال قيود يومية ناقصة (غير متوازنة) في `upsertPulledJournalEntry`:** إذا فشل `resolveAccountId` لأي سطر، يتم `continue;` بصمت، ثم يُدرج القيد ناقصاً!
4. **غياب عزل Room عند تسجيل الخروج وتبديل الحساب:** `MainActivity` (`ACT_LOGOUT`) و`LoginActivity.completeEmployeeSession()` لا يمسحان قاعدة البيانات المحلية ولا `KEY_ACTIVE_COMPANY_ID`/`KEY_SYNC_CURSOR_MS`/`KEY_LAST_BEACON_SIG`.
5. **غياب `Pagination` في `fetchCollection` + مؤشر زمني عالمي واحد بهامش 5 ثوانٍ:** مع فرق ساعات الأجهزة أو تأخر الخادم > 5 ثوانٍ، قد تُفقد سجلات للأبد حتى إعادة المزامنة الكاملة.
6. **تصفير `KEY_SYNC_CURSOR_MS = 0L` عند كل تسجيل دخول:** يعيد قراءة كل مستندات المنشأة بالكامل مع كل دخول (تكلفة قراءات Firestore مرتفعة).
7. **تكرار مراقب المنارة (`CloudBeaconWatcher`):** يعمل مرتين على `MainActivity` (مرة في `BasicActivity` عبر `AppSyncLifecycleManager` ومرة مباشرةً داخل `MainActivity`).
8. **عدم تحديث `sync_beacons` عند تعديل `ShopProfileActivity`:** تعديل بيانات المنشأة والشعار لا يُخطِر بقية الأجهزة.
9. **تكرار `cur_base`/`cur_usd` و`wh_main_xxxx` عند التأسيس:** `CloudAuthRepository.uploadOnboardingCompanySetupBatch` يكتب بمعرّفات ثابتة، بينما Room يولّد UUIDs عشوائية.

### ج. ثغرات أمنية حرجة (`firestore.rules` + `SecurityHelper` + `Manifest`)
1. **`firestore.rules` — ثغرة العزل الكامل:** `isValidCompanyScope(companyId)` يمنح `read`/`create`/`update` لأي متصل غير موثق بمجرد معرفة `companyId` (16–64 حرفاً).
2. **`employee_login_index/{lookupKey}`:** يسمح بـ `get` دون مصادقة ويعيد `passwordHash` (`SHA-256` غير مملّح!) و`companyId`؛ مما يفتح الباب لهجمات التخمين ثم الوصول الكامل لكل بيانات الشركة!
3. **`app/build.gradle.kts`:** كلمة مرور `key3.jks` (`"123456"`) ومسار ويندوز ثابت (`F:\Android\key3.jks`) مدمجة في الملف، وكذلك كلمة مرور المالك المحلية `"123456"` في `LoginActivity`.
4. **`AndroidManifest.xml`:** `android:allowBackup="true"` مع ملفي `backup_rules.xml` و`data_extraction_rules.xml` فارغين (قوالب معلّقة!)، مما يُعرّض بيانات الجلسة (`SharedPreferences`) وقاعدة البيانات للنسخ غير المنضبط.
5. **`ActivationActivity.java`:** اشتراك Pro محاكى محلياً (`activateProVersion()` مجاناً بلا تحقق Google Play Billing أو Firestore).
6. **ثغرات فحص صلاحيات RBAC:**
   - `JournalEntriesActivity` لا يفحص `canManageJournals` (والواجهة تعرض زر «عكس القيد» حتى للفواتير والمخزون!).
   - `SalesActivity.onCreate` لا يفحص `canOpenPOS`.
   - `PurchasesActivity` لا يفحص `canAddPurchaseInvoice` عند إنشاء/ترحيل شراء.
   - `InvoiceFragment` السحب للحذف لا يفحص `canDeleteItem`.
   - `ProductListActivity` لا يفحص `canAccessInventory` في `onCreate` (مفحوص في `AddProductActivity` فقط).
   - `AccountsActivity` لا يتحقق من `canViewCapital` أو صلاحيات التعديل/الحذف بشكل منفصل عن العرض.

---

## 4. الأخطاء المنطقية والوظيفية التفصيلية

### أ. المبيعات والمشتريات والمرتجعات والدفع المتعدد
1. **`postSalesInvoiceSync` / `postPurchaseInvoiceSync` (المسار المفرد من زر «حفظ وترحيل»):**
   - لا يحدّث `header.paymentType` إلى `"CREDIT"` عند الدفع الجزئي لشريك.
   - لا يمنع `paidAmount > netAmount` في `etPaidAmount` (ينتج `remainingAmount` سالب دون معالجة فكة).
   - `postPurchaseInvoiceSync` يفشل باستثناء `err_empty_journal_lines` عند خصم 100% (`netAmount == 0`).
   - `etPaidAmount` يفترض العملة الأساسية حتى لو كان الصندوق الافتراضي للموظف بعملة أجنبية.
2. **`MultiPaymentBottomSheetFragment`:**
   - في `applyOptionCurrencyToRow`، إذا اختار الكاشير عملة مختلفة عن عملة الصندوق الأصلية (مثل دفع دولار داخل صندوق يمني)، يعرض `tvBoxBalanceHint` رصيد الصندوق **برمز العملة المدفوعة** (`50,000 $` بدل `50,000 ﷼`)!
3. **`postSalesInvoiceMultiSync` / `postPurchaseInvoiceMultiSync` (الفكة بعملة أجنبية):**
   - عند غياب صندوق بالعملة الأساسية (`resolveChangeBoxIdSync` يلجأ لصندوق أجنبي)، يُحفظ سند الفكة `cv` بقيم `currencyAmount = changeLocal, exchangeRate = 1.0, currencySymbol = baseSymbol` دون حفظ السعر التاريخي لتحويل الصندوق الأجنبي، مما يربك المطابقة لاحقاً لعمليات `!hasPartner`.
4. **`InvoiceReturnBottomSheet` والمرتجعات:**
   - لا يورّث نسبة الخصم أو الضريبة من الفاتورة الأصلية (خطر رد 1,000 لفاتورة دُفع فيها 900!).
   - يمنع المرتجع الجزئي الثاني تماماً عبر `countPostedReturnsForInvoiceSync(id) > 0` رغم وجود `InvoiceDao.getReturnedQuantitySync` غير المستخدم!
   - `postSalesReturnSync` يستخدم `product.costPrice` الحالي بدل `d.cost_price` التاريخي للسطر المباع؛ و`postPurchaseReturnSync` لا يعيد حساب `WAC`.
   - `submitReturn()` يمرّر `requireContext()` لـ `AccountingEngine` على خيط خلفي (خطر انهيار `IllegalStateException` إذا أُغلق الشيت أثناء الحفظ). نفس الخلل في `ShiftClosingBottomSheet.executeShiftClosing()` و`StockAuditBottomSheet.executePostAudit()`.
5. **نواقص تحرير الفاتورة:** لا يوجد تعديل مباشر لسعر السطر أو خصم السطر أو تاريخ الفاتورة (`header.date` رغم أن المحرك يدعمه!) أو ملاحظات الفاتورة في `InvoiceHeaderBottomSheet`، ولا يوجد حقل ضريبة (`taxPercent`/`taxAmount` دائماً 0!).

### ب. الأصناف والمخزون والشركاء والسندات والورديات
1. **`AddProductActivity`:**
   - **لا يوجد اختيار لنوع الصنف `GOODS` / `SERVICE`**؛ الحفظ يفرض `currentProduct.type = ProductType.GOODS.name()` دائماً (فيحوّل الخدمات إلى سلع!).
   - **لا يوجد حقل `taxPercent`**.
   - **مراقبة `getProductById(id)` بدون حارس one-shot** قد تعيد كتابة الحقول أثناء تحرير المستخدم عند أي تحديث/مزامنة.
   - يستخدم `Double.parseDouble(raw.replace(",", ""))` بدل `NumericInputHelper.parseDouble` (كذلك `EmployeeEditorBottomSheet` و`CurrencyManagerBottomSheet` و`InvoiceHeaderBottomSheet`).
   - لا يوجد حذف/أرشفة للصنف أو شاشة لحالة الفراغ في `ProductListActivity`، واستدعاء `refreshUnitsAndProducts` مكرر في `onCreate` و`onResume`.
2. **`ProductViewModel.createStore()`:** لا يستدعي `SyncManager.triggerSync()`!
3. **`CashTransferBottomSheet.createNewBoxInline()`:** لا يفحص تكرار اسم الصندوق (على عكس `BoxesBanksBottomSheet`) ولا يستخدم `nextRank4Code` لتجنب تصادم أرقام الحسابات.
4. **`AppRepository.createPartnerWithAccount()`:** `Long.parseLong(maxCode) + 1` بلا `try/catch` وبلا فحص تصادم `getAccountByCodeSync`.
5. **`ShiftClosingBottomSheet`:**
   - ملخص حركة الوردية (`Sales`, `Returns`, `Purchases`, `Receipts`, `Payments`) يحسب **لكل الصناديق والمستخدمين** وليس للصندوق المختار، بينما `expectedBookBalance` و`byCurrency` للصندوق المختار فقط!
   - `KEY_LAST_SHIFT_CLOSE_TIME` عام واحد في `PrefsManager` (ليس لكل صندوق ولا متزامناً سحابياً).
   - `exportZReportPdf()` يعمل على الخيط الرئيسي (`UI thread`).
   - يعتمد `Locale.getDefault()` بدل `BasicActivity.getSavedLanguage()` (كذلك `DebtCollectionBottomSheet.sendWhatsAppReminder`).
6. **`PartnersListActivity.updateSummaryTotals()` و`DebtCollectionBottomSheet`:** تجاهل/خلط الأرصدة السالبة وشركاء `BOTH` في حساب «لنا / علينا»، وعدم تمرير `Math.abs` عند اقتراح مبلغ لسداد `BOTH` دائن.
7. **`VoucherActivity`:** بلا اختيار عملة أو سعر صرف (`exchangeRate = 1.0, currencySymbol = null` دائماً!) — يُفسِد أرصدة الصناديق الأجنبية.
8. **`DemoDataSeeder.clearDemoDataSync()`:** يمسح جداول Room فقط (عدا `employees`!) ولا يعزل السحابة — إن كان المستخدم مسجلاً سيعود الديمو مع المزامنة القادمة.
9. **`StockAuditBottomSheet`:** لا يسمح بالإدخال بوحدات التعبئة (كرتون/شدة) رغم عرض التفكيك الذكي.

### ج. الطباعة والتصدير والتقارير (`PdfReportManager` / `ThermalPrinterManager` / `ExportHelper`)
1. **إعدادات الطباعة (`PrintSettingsActivity`) غير مفعّلة فعلياً:** معظم المفاتيح (`KEY_PRINT_HEADER`, `KEY_PRINT_LOGO`, `KEY_PRINT_TAX_NUMBER`, `KEY_PRINT_CR_NUMBER`, `KEY_PRINT_FOOTER`, `KEY_PRINT_QR`, `KEY_TAFQEET`, `KEY_REPEAT_HEADER`) غير مقروءة داخل `PdfReportManager` و`ThermalPrinterManager`.
2. **`PdfReportManager.printInvoice()` و`createReportPdf()`:** تحفظ الملف داخل `getExternalFilesDir` وتعرض Toast فقط دون فتحه أو مشاركته بـ `FileProvider`! كما أن `createReportPdf()` يتوقف عند صفحة واحدة فقط دون تعدد صفحات (`Pagination`).
3. **`ExportHelper.exportInvoiceToExcel()`:** لا يشارك الملف، ولا يهرّب الفواصل/علامات الاقتباس في الأسماء (تتلف أعمدة CSV)، ويستخدم `Date.toString()`.
4. **`ThermalPrinterManager`:**
   - يرسل العربية كنص UTF-8 خاماً في الإيصالات وتقرير الوردية (معظم طابعات 58/80mm لا تطبع العربية الخام وتُخرج رموزاً مشوهة؛ بينما `printBitmapLabels` يستخدم نقطياً `GS v 0` بنجاح!).
   - يختار `bonded.iterator().next()` دون حفظ MAC Address للطابعة المختارة.
   - يستخدم `KEY_LOCAL_SERVER_IP` كعنوان IP للطابعة WiFi، وخيار `USB` غير منفّذ (يسقط للبلوتوث!).
5. **تسريب الـ Bitmaps:** `PdfReportManager` لا يصغّر ولا يستدعي `.recycle()` للشعار والختم؛ `BarcodePrintActivity` لا يحرر Bitmaps بعد الطباعة الحرارية.
6. **`ReportsViewModel` & `ReportListFragment`:**
   - مسار legacy لكشف الحساب يعامل `SALES_RETURN` و`PURCHASE_RETURN` كفواتير `SALES`!
   - `ReportListFragment.generateReport` يضيف Observer جديداً على `MutableLiveData` جديدة مع كل نقرة.
   - قوائم غير مربوطة: `action_tree_view` في `AccountsActivity`، `action_display_settings` في `AccountStatementActivity`، `menu_reports.xml` / `reports_menu.xml` في `ReportsActivity`، و`menu_users.xml` في `UsersActivity`.

---

## 5. النظافة المعمارية، الأداء، التمويه (R8)، ومخالفات `Sheet-First`

### أ. تبعيات ميتة أو غير مستخدمة فعلياً (`app/build.gradle.kts`)
1. `com.google.firebase:firebase-database` — غير مستخدمة (فقط أنوتيشن `@PropertyName` على الـ Entities!).
2. `com.google.firebase:firebase-messaging` — غير مستخدمة (لا يوجد `FirebaseMessagingService`).
3. `com.github.bumptech.glide:glide:4.16.0` + `compiler` — غير مستخدمة (معلّقة في `ProductGridAdapter` والبديل الفعلي `ImageMediaManager`).
4. `com.google.code.gson:gson:2.10.1` — مستخدمة فقط لتخزين `User` واحد في `SessionManager`! يمكن استبدالها بـ `JSONObject` وحذفها.
5. `gradle/libs.versions.toml` غير متسق مع `app/build.gradle.kts` (`appcompat 1.7.1` vs `1.7.0`، `material 1.14.0` vs `1.13.0`).

### ب. ملفات ميتة أو زائدة في المشروع
- **كلاسات Java ميتة:** `ui/purchases/PurchasesViewModel.java`، `ui/sales/PaymentBottomSheetFragment.java`، `ui/adapters/CartAdapter.java`، `ui/adapters/ProductGridAdapter.java`، `ui/sales/adapter/ProductSearchAdapter.java`، `ui/auth/AuthViewModel.java`، `utils/NotificationHelper.java`.
- **تخطيطات قديمة/مكررة:** `activity_sales_enhanced.xml` (ومؤكَّد في فهرس الحزمة وجود `content_dashboard.xml`, `content_sales_enhanced.xml`, `dialog_add_partner.xml`, `dialog_invoice_settings.xml`, `dialog_payment_bottom_sheet.xml`, `dialog_product_search.xml`).
- **قوائم غير مستخدمة:** `menu/bottom_nav_menu.xml`, `menu/menu_reports.xml`, `menu/reports_menu.xml`, `menu/menu_users.xml`.
- **ملفات صوتية فارغة (44 بايت):** `res/raw/beep.mp3`, `res/raw/click.mp3`, `res/raw/error.mp3`.
- **مخلفات جذر المستودع / الحزمة:** `.audit_backups/20261219_044218/`، `apply_fixes_part5.py`، `patch_step0_item1_hotfix.py`، `split_audit.py`، `audit_missing_snippets.txt`، `Compilation`، `Task`.
- **نصوص متعارضة/ملاحظات:** `unit_bag` و`unit_bag1` مكرران معنوياً؛ تعليقات قديمة `// متر` في `CatalogPrefsHelper`؛ ألوان فواصل فاتحة ثابتة `#EEE` في `activity_print_settings.xml`.

### ج. استنزاف الذاكرة والخيوط (RAM / Threads)
- أكثر من **25–30 استدعاءً** لـ `Executors.newSingleThreadExecutor()` دون `.shutdown()` أو Pool مشترك.
- `AppRepository` غير Singleton (كل `new AppRepository(...)` ينشئ `newFixedThreadPool(4)` جديداً!).
- فحص خط Cairo والمدخلات والتلميحات يُكرَّر **3 إلى 5 مرات** في كل شاشة (عبر `SmartAccountantApp` و`BasicActivity` و`ExpressiveBottomSheetDialogFragment`).
- `ImageMediaManager.MEMORY_CACHE` ثابت على 6 MB بلا `onTrimMemory()`.
- ازدواج `CloudBeaconWatcher` في `MainActivity` + `AppSyncLifecycleManager`.
- `firestore.setFirestoreSettings(...)` غير مضبوط لتحديد سقف كاش Firestore المحلي (20 MB) للهواتف الضعيفة.

### د. قواعد `proguard-rules.pro` ومخططات Room
- `-keep class com.github.mikephil.charting.** { *; }` عريض جداً (المستخدم فقط `BarChart`).
- `-keep class com.hpp.accountantpro.data.entities.** { *; }` يمنع تمويه حقول التطبيق رغم وجود `@SerializedName`/`@ColumnInfo`.
- لا يوجد `-repackageclasses 'c.h.d'`.
- **نقص المخططات المصدَّرة:** ملف التسليم يذكر `app/schemas/.../6.json`، بينما الموجود فعلياً في الحزمة **`3.json` فقط** (`4.json`, `5.json`, `6.json` مفقودة).
- **نقص `firestore.indexes.json`:** مذكور توثيقياً ولا يوجد ملف فهارس فعلي في جذر المستودع.

### هـ. مخالفات قاعدة `Sheet-First`
نوافذ `AlertDialog` / `MaterialAlertDialogBuilder` المتبقية بدلاً من `ExpressiveBottomSheetDialogFragment`:
`AccountsActivity` (3 حوارات + `dialog_add_account`), `JournalEntriesActivity` (2)، `AddProductActivity` (3)، `BarcodePrintActivity` (3)، `AccountStatementActivity` (1)، `BoxesBanksBottomSheet` (1)، `DeviceLimitBottomSheet` (1)، `CrashLogger` (1).

---

## 6. المتطلبات التي لم يتم تنفيذها بعد (Unimplemented Requirements)

### أ. متطلبات المرحلة G.2 و G.3 (المعلّقة من خارطة الطريق)
1. **G.2:** حذف المكتبات الميتة (`firebase-database`, `firebase-messaging`, `glide`, واختيارياً `gson`) والملفات الميتة، وإعادة هندسة `proguard-rules.pro` لرفع تمويه R8 فوق 60%.
2. **G.3:** توحيد الـ Executors في `AppExecutors`، تحويل `AppRepository` إلى Singleton، تحرير Bitmaps، كاش صور ديناميكي + `onTrimMemory()`، إزالة ازدواج `CloudBeaconWatcher`، توحيد مسح الخطوط، وضبط كاش Firestore (20 MB).

### ب. متطلبات المرحلة D (الأمان والاستمرارية وحواجز المنع المحاسبي)
1. **النسخ الاحتياطي والاستعادة:** نسخ محلي مشفر + Google Drive عبر WorkManager (مؤهل بصلاحية `canManageBackup` غير المستخدمة حالياً).
2. **إقفال السنة المالية (Fiscal Year Closing):** لا توجد شاشة أو منطق لإقفال حسابات الإيرادات والمصروفات وتدوير الأرصدة الافتتاحية.
3. **حواجز المنع المحاسبي الكاملة:** منع حذف الأصناف/العملاء/الموردين/الصناديق/المخازن المرتبطة بحركات، وإلزام فحص رصيد الصندوق (`KEY_CHECK_BOX_BALANCE`) عند الصرف إن كان التفعيل مشغّلاً.

### ج. متطلبات المرحلة E (نظام المساعدة التفاعلي)
1. صفحات `assets/help/*.html` المتحركة + `WebView` أوفلاين داخل `ScreenHelpBottomSheet` (حالياً نص placeholder فقط).

### د. ميزات محاسبية وتشغيلية أساسية غائبة أو نصف مكتملة
1. **التقارير المالية الأساسية الناقصة:** الميزانية العمومية (`Balance Sheet`)، قائمة التدفقات النقدية (`Cash Flow`)، كارت حركة الصنف UI (`Stock Card`)، تقرير الضريبة (`VAT`)، تقرير أرباح الأصناف، وتقرير المصروفات التفصيلي.
2. **المرتجع الحر بدون فاتورة** (`KEY_ALLOW_RETURN_NO_INVOICE` موجود كزر بدون منطق!).
3. **المرتجع الجزئي المتعدد على نفس الفاتورة** (`getReturnedQuantitySync` غير مستخدم!).
4. **عروض الأسعار (`QUOTATION`)** (موجودة في `InvoiceType` والبادئة `QT` فقط دون شاشة أو تحويل لفاتورة!).
5. **الضريبة (`VAT`) على الأصناف والفواتير** (أعمدة موجودة دون UI ولا حساب تلقائي!).
6. **دعم إنشاء وتعديل الأصناف الخدمية (`SERVICE`)** في `AddProductActivity`.
7. **تعديل سعر السطر وخصم السطر وتاريخ وملاحظات الفاتورة** داخل POS والمشتريات.
8. **إدارة المخازن (تعديل/حذف/تحويل مخزني بين مخزنين `Store Transfer`)** — لا توجد سوى الإضافة من شاشة الصنف!
9. **نظام الرواتب والسلف للموظفين (`2103`)** — ربط الحساب موجود فقط دون مسير رواتب شهري أو صرف سلفة.
10. **إعدادات الطباعة الفعلية + اختيار الطابعة بالبلوتوث/WiFi + دعم USB + طباعة العربية النقطية للفواتير** + **التفقيط (`TAFQEET`)** + **QR للفاتورة الإلكترونية (ZATCA / مخصص)**.
11. **بوابة الدفع الحقيقية (`Google Play Billing`)** بدل المحاكاة الوهمية في `ActivationActivity`.
12. **إدارة الإشعارات الفعلية** (ربط `NotificationHelper` أو بديل تنبيهات المخزون/الديون/الصلاحية الحقيقية).
13. **اختبارات Room Instrumentation / المحرك المحاسبي الفعلية:** الاختبارات الحالية (في `PhaseA/B/C` و`UnitConversionVerificationTest`) هي اختبارات JVM + فحوص ساكنة لنصوص الملفات (`Files.readAllBytes`)؛ **لا يوجد اختبار قاعدة بيانات Room حي واحد يختبر `AccountingEngine` و`MIGRATION_1_2..5_6` فعلياً!**
14. **تدوين `git` الحقيقي ورفع المخططات `4.json`–`6.json` و`firestore.indexes.json`**.

---

## 7. مراجعة حالة البنود الخمسة الأخيرة (2026-12-19)

| البند | الحالة في الكود الفعلي | ملاحظة التدقيق |
| :--- | :---: | :--- |
| **1. قواعد الحساب الأب والترحيل** | ⚠️ مكتمل جزئياً | `SapAccountGuard` و`AccountsActivity` و`AppRepository.insertAccount` و`AccountingEngine.resolvePostingAccountSync` مطبَّقة؛ **لكن** شرط `level == 4` في `SapAccountGuard` يحجب مصروفات المستوى الثالث (`5201`–`5205`)! |
| **2. هيكل المستوى الرابع وترقية Room آمنة** | ⚠️ مكتمل جزئياً (به عيوب) | أُزيل `.isGroup` وأُضيف ترحيل `Box.accountId`؛ **لكن** الهيكلة موضوعة في `onOpen()` غير المتزامن بدل `Migration`، وتغفل حسابات `4103`–`5206`، ولا تزامن إعادة التعيين لـ `journal_entries` في السحابة، و`4.json`–`6.json` غير مصدَّرة! |
| **3. إنشاء مخزن من شاشة الصنف** | ⚠️ مكتمل مع نقص مزامنة | زر `btnAddCustomStore` وحوار الإضافة و`ProductViewModel.createStore` موجودة وتعمل محلياً؛ **لكن** `createStore` لا يستدعي `SyncManager.triggerSync` ولا يُرفع إذا لم يكن المستخدم `isSignedInOwner`! |
| **4. الأرصدة الافتتاحية للصناديق والبنوك** | ✅ مكتمل محلياً | `BoxesBanksBottomSheet` يربط كل صندوق/بنك بحساب مستوى رابع ويرحّل `postAccountOpeningBalanceSync` (مقابل `310101`/`310201`)؛ **تأكد فقط** من استخدام `NumericInputHelper.parseDouble` وتجنب حوار `AlertDialog`. |
| **5. فلترة حسابات السندات وإصلاحات الجزء 5** | ⚠️ مكتمل مع تعارض المستوى 4 | إصلاحات `QuickVoucherBottomSheet`, `VoucherActivity`, `QuickExpenseBottomSheet`, `CashTransferBottomSheet`, `ShiftClosingBottomSheet`, `UserEditorBottomSheet`, `SalesViewModel` مطبَّقة ومطابقة لفروقات `.audit_backups/20261219_044218/`؛ **يتبقى** حل تعارض `level == 4` حتى تظهر حسابات المصروفات القياسية والمخصصة في السندات! |
