# خطة الإصلاح الشاملة لمشروع «صافي برو» (Safi Pro)
**تاريخ الإعداد:** 2026-12-19  
**المبنية على:** `SAFI_PRO_FULL_AUDIT_2026-12-19.md` (جميع البنود مثبتة مباشرة في الكود)  
**الهدف:** تحويل التطبيق من نسخة عاملة بها ثغرات عزل ومزامنة ومحاسبة إلى تطبيق إنتاجي آمن ومتوازن 100% وخفيف على الأجهزة الضعيفة.

---

## ملخص المراحل وترتيب التنفيذ المقترح

| الأولوية | الهدف | عدد المهام | الأثر المتوقع |
| :---: | :--- | :---: | :--- |
| **P0 — حرجة جداً** | إغلاق ثغرات الأمان والعزل بين المنشآت ومنع فقدان/تلف بيانات المزامنة | 7 مهام | حماية كاملة لبيانات العملاء في Firestore ومنع التضارب بين الأجهزة |
| **P1 — عالية** | تصحيح قلب الأستاذ، المستوى الرابع، المرتجعات، العملات، الصلاحيات، والطباعة | 12 مهمة | دقة محاسبية 100% وتجربة مستخدم مكتملة بلا ثغرات مالية |
| **P2 — متوسطة (`G.2` + `G.3`)** | تنظيف المكتبات والملفات الميتة، رفع R8، توحيد الخيوط والذاكرة، و`Sheet-First` | 7 مهام | خفض حجم APK والرام ورفع تمويه R8 فوق 60% |
| **P3 — توسعية (`Phases D & E`)** | النسخ الاحتياطي، إقفال السنة المالية، التقارير الناقصة، الدفع الحقيقي، والمساعدة التفاعلية | 8 مهام | جاهزية تجارية كاملة للمتاجر (`Google Play`) |

> **منهجية العمل في Termux / Git:** نفّذ كل دفعة في Commit مستقل محلياً مع التحقق (`./gradlew :app:compileDebugJavaWithJavac :app:testDebugUnitTest`) ولا تدفع (`git push`) حتى تنجح حزمة الدفعة كاملة.

---

## أولاً: P0 — إصلاحات حرجة جداً (لا يُطلق التطبيق بدونها)

### P0-1: إغلاق ثغرة العزل متعدد المستأجرين في `firestore.rules` والمصادقة
- **الملفات:** `firestore.rules`, `CloudEmployeeRepository.java`, `LoginActivity.java`, `SecurityHelper.java`, `EmployeeAuthHelper.java` (+ Firebase Cloud Functions مقترحة).
- **المشكلة:** `isValidCompanyScope(companyId)` يمنح أي شخص غير مسجل وصول `read/create/update` لكل بيانات المنشأة، و`employee_login_index` يكشف `companyId` و`passwordHash` (`SHA-256` غير مملّح).
- **الحل المعتمد:**
  1. إلغاء `isValidCompanyScope` كلياً من `isAuthorizedCompanyActor` في `firestore.rules` وحصر كل القراءة/الكتابة بـ `isActiveMember(companyId)` (مع `request.auth != null`).
  2. اعتماد إحدى الآليتين للموظفين:
     - **الخيار الإنتاجي الأفضل:** دالة Cloud Function (`loginEmployee`) تتحقق من الهاتف/البريد وكلمة المرور (مملّحة بـ `Argon2id` أو `scrypt`/`PBKDF2`) على الخادم وتُصدر **Firebase Custom Token** يحمل `uid = memberId` و`claims: { companyId, role }`، ويُغلَق `employee_login_index` تماماً (`allow read, write: if false`).
     - **الخيار السريع المؤقت (قبل Cloud Functions):** منع `read` لغير المالك على `companies/{companyId}` وتفعيل Firebase Auth (Email/Password) لكل موظف باستخدام بريد فعلي أو alias داخلي، مع الإبقاء على تسجيل الهاتف عبر lookup في Cloud Function.
  3. إيقاف كلمة المرور الثابتة `"123456"` للمالك المحلي في `LoginActivity.completeOwnerLocalSession` (استبدالها بـ token/hash عشوائي غير معروف للمستخدمين المسجلين بـ Google/Email).
  4. **الاعتماد:** إنشاء `firestore.indexes.json` لتوثيق الفهارس المركّبة (`branchId ASC, serverUpdatedAt ASC`) ونشر القواعد والفهارس في Firebase Console.
- **التحقق:** محاولة قراءة `companies/{companyId}/sales` أو `employee_login_index/{key}` بدون token عبر Firebase Rules Emulator يجب أن تُرجع `PERMISSION_DENIED`.

### P0-2: عزل وتصفير Room والتفضيلات عند تسجيل الخروج وتبديل الحساب
- **الملفات:** `MainActivity.java` (`ACT_LOGOUT` و`handleRemoteSessionRevoked`), `LoginActivity.java` (`completeOwnerLocalSession` و`completeEmployeeSession`), `PrefsManager.java`.
- **المشكلة:** عند خروج مستخدم A ودخول مستخدم B (أو موظف شركة أخرى) على نفس الجهاز، تبقى بيانات Room ومفاتيح `KEY_ACTIVE_COMPANY_ID`/`KEY_SYNC_CURSOR_MS`/`KEY_LAST_BEACON_SIG` مما يخلط البيانات بين الشركات!
- **الحل:**
  1. في `ACT_LOGOUT`: تحذير المستخدم بـ `ConfirmActionBottomSheet` إن وُجدت سجلات `is_synced = 0` لم تُرفع بعد (محاولة `SyncManager.triggerSyncNow` قبل الخروج).
  2. دالة مركزية `SessionResetHelper.clearCompanyLocalStateSync(appCtx)`: تستدعي `db.clearAllTables()` (ضمن خيط خلفي) + تعيد زرع البيانات المرجعية الأساسية النظيفة فقط أو تمسحها قبل سحب الشركة الجديدة + تصفّر `KEY_ACTIVE_COMPANY_ID`, `KEY_ACTIVE_MEMBER_ID`, `KEY_SYNC_CURSOR_MS`, `KEY_LAST_BEACON_SIG`, `KEY_DEFAULT_BOX_ID`, `KEY_DEFAULT_BRANCH_ID`, `KEY_DEFAULT_WAREHOUSE_ID`, `KEY_ONBOARDING_DONE`, `KEY_TOUR_DONE`, و`KEY_IS_DEMO_MODE`.
  3. في `LoginActivity`: إذا تغيّر `companyId` الجديد عن `KEY_ACTIVE_COMPANY_ID` المخزن، يُنفّذ `clearCompanyLocalStateSync` تلقائياً قبل استيراد الشركة الجديدة.
- **التحقق:** تسجيل دخول حساب A وإضافة صنف، ثم خروج ودخول حساب B — يجب ألا يظهر صنف A لدى B أو يُرفع لسحابة B.

### P0-3: إصلاح `totalPushed` وابتلاع أخطاء `commitBatchedWritesSafe` في `CloudSyncEngine`
- **الملف:** `sync/CloudSyncEngine.java`.
- **المشكلة:** `totalPushed += ...; touched* = true;` تقع **خارج** شرط `if (commitBatchedWritesSafe(...))` لكل المجموعات عدا `employees`، فترتفع المنارة وتعود `Result.success()` رغم فشل الدفع!
- **الحل:**
  1. نقل `totalPushed += ...; touched* = true;` **داخل** `if (commitBatchedWritesSafe(...))` لجميع المجموعات العشر.
  2. إضافة متغير `boolean pushHadError = false;` وإعادته ضمن نتيجة `syncNowSync` (`return !outcome.hadPartialError && !pushHadError;`) كي يعيد `CloudSyncWorker` المحاولة تلقائياً عند فشل أي مجموعة!
  3. تطبيق نفس الحماية على `pushAllUnsyncedSync` عند رفع `sync_beacons/master` (لا يُرفَع إلا إذا `totalPushed > 0` بنجاح فعلي).
- **التحقق:** قطع الاتصال أثناء المزامنة أو إجبار خطأ كتابة — يجب أن تبقى `is_synced = 0` وألا تزيد المنارة وأن يعيد `WorkManager` المحاولة (`Result.retry()`).

### P0-4: إصلاح مزامنة القيد العكسي (`REVERSED`) وعدم إسقاط السطور/الأصناف بصمت
- **الملفات:** `firestore.rules`, `sync/CloudSyncEngine.java`, `accounting/AccountingEngine.java`.
- **المشكلة:** `journal_entries` مغلق ضد `update`، لذا عند عكس قيد يُرفض تحديث `status = "REVERSED"`، ثم يبتلع `commitAppendOnlyWrites` الخطأ ويمرره كنجاح! كما أن `upsertPulledJournalEntry` يرفض تحديث القيد الموجود مسبقاً ويُسقط السطور التي لا يُحلَّ `accountId` لها! و`upsertPulledInvoice` يُسقط البنود عند غياب الصنف!
- **الحل:**
  1. في `firestore.rules`: السماح لـ `journal_entries` بـ `update` **حصراً** لانتقال `status` من `'POSTED'` إلى `'REVERSED'` بشرط:
     `resource.data.status == 'POSTED' && request.resource.data.status == 'REVERSED' && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['status', 'reversedByEntryId', 'serverUpdatedAt', 'clientUpdatedAt', 'deviceId'])`. (أو الأفضل معمارياً: الاعتماد على وجود قيد `REVERSAL` يشير لـ `referenceId = original.id` لحساب السندات المعكوسة!).
  2. تعديل `JournalDao.getReversedVoucherIdsSync()` ليعتمد أيضاً على `EXISTS (SELECT 1 FROM journal_entries rev WHERE rev.reference_type = 'REVERSAL' AND rev.reference_id = original.id AND rev.is_deleted = 0)` — بذلك حتى لو تأخر تحديث `status`، لا يُضاعف أثر السند المعكوس على الجهاز الثاني!
  3. في `commitAppendOnlyWrites`: عدم ابتلاع `PERMISSION_DENIED` إلا عند محاولة إنشاء سجل `POSTED` مطابق تماماً للموجود؛ إذا اختلف `status` (`REVERSED`) يُعاد رمي الخطأ ولا يُوسَم `is_synced = 1`.
  4. في `upsertPulledJournalEntry`: تحديث `status` و`reversedByEntryId` للقيد الموجود إذا أصبح `REVERSED` بالسحابة؛ وعدم إدراج أي قيد ناقص السطور (تسجيل خطأ جزئي لإعادة المحاولة بعد وصول الحسابات).
  5. في `upsertPulledInvoice`: إذا غاب `productId` لأي سطر، وضع `hadPartialError[0] = true` لمنع تقدم `cursorMs` وعدم حفظ فاتورة مبتورة السطور!
- **التحقق:** عكس سند قبض على الجهاز A ثم مزامنة الجهاز B — يجب أن يتطابق رصيد الصندوق ورصيد العميل وحالة القيد `REVERSED` على الجهازين.

### P0-5: مزامنة تعديلات المستخدمين الحساسة (`ResetPassword`, `ToggleActive`) والمخازن و`WAC`
- **الملفات:** `ui/settings/ResetPasswordBottomSheet.java`, `ui/settings/UsersActivity.java`, `ui/inventory/ProductViewModel.java`, `data/dao/ProductDao.java`, `data/dao/ProductUnitDao.java`, `sync/CloudSyncEngine.java`.
- **المشكلة:**
  - تغيير كلمة مرور الموظف أو إيقافه محلياً لا يصل لـ Firestore (`members` و`employee_login_index`)، فتُلغى التغييرات عند أول سحب!
  - `ProductViewModel.createStore()` لا يستدعي `SyncManager.triggerSync()`.
  - `ProductDao.updateCostPrice` و`ProductUnitDao.updateUnitCostsFromBaseSync` لا يضبطان `is_synced = 0`.
- **الحل:**
  1. في `ResetPasswordBottomSheet` و`UsersActivity.onToggleActive`: تمرير التعديل إلى `CloudEmployeeRepository.saveEmployeeToCloud(...)` (أو دالة `updateMemberStatusAndPassword` ذرّية تحدّث `members` و`employee_login_index` معاً) مع تنبيه واضح عند عدم وجود إنترنت.
  2. في `ProductViewModel.createStore()`: استدعاء `SyncManager.triggerSync(getApplication())`، وفي `firestore.rules` السماح لعضو يمتلك `canEditStock` أو دور `admin`/`owner` بإنشاء/تعديل `warehouses`.
  3. في `ProductDao.updateCostPrice` و`ProductUnitDao.updateUnitCostsFromBaseSync`: إضافة `is_synced = 0` وتفعيل المزامنة عبر المحرك.
  4. في `CloudSyncEngine`: إضافة `code`/`name` fallback لـ `storeId` و`boxId` (أو منع حذف/استبدال المعرّفات وتوحيد UUIDs عند التأسيس!) في `resolveValidStoreId` و`resolveValidBoxId` بحيث لا ينهار الربط أثناء السحب التزايدي.
- **التحقق:** إيقاف موظف على جهاز المدير ثم محاولة دخوله على جهاز آخر — يجب رفضه بـ `err_account_disabled`.

### P0-6: منع تكرار العملات والمخازن عند التأسيس الأولي (`cur_base` / `wh_main`) ورفع دقة المؤشر الزمني
- **الملفات:** `data/cloud/CloudAuthRepository.java`, `utils/CountryCurrencyResolver.java`, `sync/CloudSyncEngine.java`.
- **المشكلة:** `uploadOnboardingCompanySetupBatch` يستخدم docIds ثابتة (`cur_base`, `cur_usd`, `wh_main_xxxx`) تختلف عن UUIDs داخل Room؛ فيرفع `CloudSyncEngine` لاحقاً مستندات مكررة، ويؤدي `cursorMs` العالمي الواحد بهامش 5 ثوانٍ لاحتمال فقدان مستندات متزامنة.
- **الحل:**
  1. قراءة المعرفات الفعلية (`id`) من Room داخل `uploadOnboardingCompanySetupBatch` واستخدامها نفسها كـ Firestore Document IDs للعملات والمخزن الرئيسي والصندوق الرئيسي.
  2. إيقاف إعادة تعيين `KEY_SYNC_CURSOR_MS = 0L` عند كل تسجيل دخول للمستخدم العائد على نفس الجهاز (تصفيره فقط عند جهاز جديد أو تغيير `companyId`).
  3. زيادة هامش التداخل `CURSOR_OVERLAP_MS` من `5000L` إلى `60000L` (دقيقة) واستخدام مؤشر مستقل لكل نوع (مثال: `masterCursorMs`, `txCursorMs`) مع `.orderBy("serverUpdatedAt").limit(250)` وحلقة Pagination.
- **التحقق:** إنشاء شركة جديدة ثم إتمام مزامنتين — يجب أن يكون في Firestore عملتان فقط ومخزن رئيسي واحد فقط.

### P0-7: حماية `AndroidManifest.xml` ومفاتيح التوقيع
- **الملفات:** `AndroidManifest.xml`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`, `app/build.gradle.kts`, `ActivationActivity.java`.
- **الحل:**
  1. ضبط `backup_rules.xml` و`data_extraction_rules.xml` لاستبعاد `AppSession.xml` و`AccountantProPrefs.xml` (أو ضبط `android:allowBackup="false"` حتى اكتمال النسخ الاحتياطي المشفّر في Phase D).
  2. قراءة `signingConfigs` في `app/build.gradle.kts` من `local.properties` أو `System.getenv(...)` بدلاً من المسار `F:\Android\key3.jks` وكلمة السر `"123456"` (مع إبقاء توافق سطر `sed` في GitHub Actions أو تبسيط الـ Workflow).
  3. تعطيل التفعيل الوهمي المجاني في `ActivationActivity` بوضع رسالة واضحة "قريباً عبر Google Play" حتى ربط `Google Play Billing Library` في `P3`.

---

## ثانياً: P1 — إصلاحات عالية الأولوية (المحاسبة، المستوى الرابع، العمليات، الطباعة، RBAC)

### P1-1: توحيد معمارية المستوى الرابع وحل تعارض `SapAccountGuard` مع المصروفات
- **الملفات:** `AppDatabase.java`, `SapAccountGuard.java`, `QuickExpenseBottomSheet.java`, `AccountsActivity.java`, `AccountingEngine.java`.
- **المشكلة:** `ensureRank4HierarchyAndReconcile` يُنفّذ في `onOpen()` بشكل غير متزامن (سباق زمني)، ويغفل حسابات `4103`–`5206` و`3102`، و`reassignJournalAccountSync` يغيّر سطور القيود محلياً بلا مزامنة، وشرط `a.level == 4` يُخفي كل المصروفات القياسية والمضافة تحت `52` (مستوى 2)!
- **الحل:**
  1. زرع `3102` (`CODE_OPENING_OFFSET`) وتجميع كل الحسابات التشغيلية عند المستوى الرابع (`isLeaf = true`, `level = 4`) من البداية في `seedInitialData()` و`ensureSystemAccountsAndBoxLink()` (مثال: `520101`..`520601`, `410301`, `410401`, `420101`, `510101`, `510201`).
  2. نقل ترقية القواعد القديمة من `onOpen()` إلى `MIGRATION_6_7` صريحة ومتزامنة في `AppDatabase` (مع رفع `version = 7` وتصدير `app/schemas/.../7.json` وكذلك `4.json`, `5.json`, `6.json`!).
  3. تصحيح `SapAccountGuard.filterVoucherGeneralAccounts` إلى `if (!a.isLeaf) continue;` مع استبعاد `a.level < 3` وحسابات الرقابة (`1101`, `1102`, `1103`, `1104`, `2101`, `2103`, `5101`) — أو توحيد جميع الحسابات القابلة للترحيل فعلياً على `level == 4` أولاً!
  4. في `AccountingEngine.ensureSystemLeafAccountSync` و`QuickExpenseBottomSheet.ensureExpenseAccountSync`: عدم إنشاء حساب مصروف `level=3, isLeaf=true`، بل استخدام/إنشاء مجموعة مستوى 3 (`5204`) وتحتها فرع مستوى 4 (`520401`).
  5. إزالة التعديل الموضعي على `journal_entry_lines.account_id` في قواعد البيانات المتزامنة سحابياً (أو إنشاء قيد نقل رصيد متوازن `RECLASSIFICATION` عند الترقية السحابية).

### P1-2: منع تجاوز قلب الأستاذ في `AppRepository` وإصلاح عكس سند السداد المرتبط بفاتورة
- **الملفات:** `data/AppRepository.java`, `accounting/AccountingEngine.java`, `ui/reports/JournalEntriesActivity.java`.
- **الحل:**
  1. حذف أو إيقاف `AppRepository.addPaymentToBox()` و`AppRepository.updateAccountBalance()` وتحويل أي استخدام محتمل لهما لـ `AccountingEngine.postVoucherSync` / `postJournalEntrySync`.
  2. داخل `reverseJournalEntrySync`: إذا كان القيد المعكوس من نوع `RECEIPT` أو `PAYMENT` ومرتبطاً بسند له `voucher.invoiceId != null`، تحديث `invoice_headers.paid_amount` و`remaining_amount` (و`paymentType` و`isSynced = false` و`updatedAt`) ذرّياً داخل نفس المعاملة!
  3. في `JournalEntriesActivity`: إخفاء زر «عكس القيد» تلقائياً للقيود المحظورة (`SALES`, `PURCHASE`, `SALES_RETURN`, `PURCHASE_RETURN`, `COGS`, `COGS_RETURN`, `STOCK_AUDIT`, `OPENING_STOCK`, `REVERSAL`)، وإضافة فحص صلاحية `currentUser.canManageJournals || currentUser.isSuperAdmin`.

### P1-3: تصحيح المسار المفرد للفواتير (`postSalesInvoiceSync` / `postPurchaseInvoiceSync`) والدفع المتعدد
- **الملفات:** `accounting/AccountingEngine.java`, `ui/sales/InvoiceFragment.java`, `ui/sales/MultiPaymentBottomSheetFragment.java`.
- **الحل:**
  1. في `postPurchaseInvoiceSync`: إضافة حراسة `if (netAmount > 0.0)` مثل `postPurchaseInvoiceMultiSync` لمنع انهيار الخصم 100%.
  2. في `postSalesInvoiceSync` / `postPurchaseInvoiceSync`: تحديث `header.paymentType` (`CREDIT` عند بقاء رصيد على شريك) ومنع `effectivePaidLocal > netAmount` أو تحويل الفائض لمسار الفكة `MultiSync`.
  3. في `MultiPaymentBottomSheetFragment.applyOptionCurrencyToRow`: عرض رصيد الصندوق دائماً برمز **عملة الصندوق الأصلية** (`opt.box.currencyId`) وليس رمز عملة الدفع (`opt.symbol`).
  4. في `postSalesInvoiceMultiSync` / `postPurchaseInvoiceMultiSync`: لسندات الفكة `!hasPartner` في صندوق أجنبي، حفظ `changeBoxRate` و`changeBoxAmount` الفعليين وتضمين `currencySymbol` الصحيح أو إنشاء `JournalEntry` صريح للسند حتى لا تعتمد المطابقة على `liveRate`.
  5. في `InvoiceFragment`: توضيح عملة `etPaidAmount` أو توجيه الدفع النقدي دائماً عبر `MultiPaymentBottomSheetFragment` عند وجود صناديق أجنبية.

### P1-4: إصلاح المرتجعات (الخصم/الضريبة، المرتجع الجزئي المتعدد، والتكلفة التاريخية)
- **الملفات:** `ui/sales/InvoiceReturnBottomSheet.java`, `accounting/AccountingEngine.java`, `data/dao/InvoiceDao.java`.
- **الحل:**
  1. إزالة حظر `countPostedReturnsForInvoiceSync > 0` وتفعيل `InvoiceDao.getReturnedQuantitySync(invoiceId, productId, unitId)` لحساب الكمية المتبقية القابلة للإرجاع لكل سطر!
  2. توريث نسبة خصم الفاتورة الأصلية (`orig.discountAmount / orig.totalAmount`) وضريبتها نسبياً على `returnHeader` قبل الترحيل لمنع رد مبالغ أكبر مما دُفع!
  3. في `postSalesReturnSync`: جلب `costPrice` من `invoice_details` للفاتورة الأصلية (بواسطة `referenceInvoiceId`) عند توفره بدل `product.costPrice` الحالي.
  4. في `postPurchaseReturnSync`: إعادة حساب متوسط التكلفة المرجح `WAC` عند إرجاع مشتريات بسعر يختلف عن التكلفة الحالية.
  5. التقاط `appContext` على خيط الواجهة في `InvoiceReturnBottomSheet.submitReturn()` و`ShiftClosingBottomSheet.executeShiftClosing()` و`StockAuditBottomSheet.executePostAudit()`.
  6. تنفيذ خيار «المرتجع الحر بدون فاتورة» إن كان `KEY_ALLOW_RETURN_NO_INVOICE == true` (أو إخفاء السويتش من `InvoiceSettingsActivity` مؤقتاً حتى يُنفّذ!).

### P1-5: إضافة عملة وسعر صرف لـ `VoucherActivity` (أو تحويلها لـ `QuickVoucherBottomSheet`)
- **الملفات:** `ui/vouchers/VoucherActivity.java`, `ui/vouchers/VoucherViewModel.java`, `MainActivity.java`.
- **الحل:** بما أن `QuickVoucherBottomSheet` يدعم العملات وأسعار الصرف والأثر التاريخي على الصندوق بالكامل (ويوافق فلسفة `Sheet-First`)، إما ترقية `VoucherActivity` لإضافة قائمة العملة وسعر الصرف، أو تحويلها إلى غلاف رقيق يفتح `QuickVoucherBottomSheet` ثم يغلق نفسها لمنع ازدواجية الكود.

### P1-6: تصحيح `AddProductActivity` (`SERVICE`, `taxPercent`, حارس المراقبة)
- **الملفات:** `ui/inventory/AddProductActivity.java`, `res/layout/activity_add_product.xml`, `ui/inventory/ProductListActivity.java`.
- **الحل:**
  1. إضافة محوّل `GOODS` / `SERVICE` (`MaterialButtonToggleGroup` أو Dropdown) وعدم إجبار `ProductType.GOODS.name()` عند الحفظ.
  2. إضافة حقل `etTaxPercent` (نسبة الضريبة) وربطه بحساب `header.taxAmount` في `SalesViewModel`/`AccountingEngine`.
  3. إضافة علم `productLoadedOnce` في `loadProductData` لعدم مسح ما يكتبه المستخدم أثناء المزامنة.
  4. توحيد كل `Double.parseDouble(raw.replace(",", ""))` إلى `NumericInputHelper.parseDouble` في `AddProductActivity`, `EmployeeEditorBottomSheet`, `CurrencyManagerBottomSheet`, `InvoiceHeaderBottomSheet`.
  5. إضافة حالة فارغة + زر أرشفة (Soft Delete) في `ProductListActivity` وحذف الاستدعاء المزدوج في `onCreate`/`onResume`.
  6. حماية `ProductViewModel.createStore()` بالمزامنة الفورية واستخدام `NumericInputHelper`.

### P1-7: إصلاح تقرير إغلاق الوردية (`ShiftClosingBottomSheet`) ومطابقته للصندوق
- **الملفات:** `ui/vouchers/ShiftClosingBottomSheet.java`, `data/dao/DashboardDao.java`, `utils/PrefsManager.java`.
- **الحل:**
  1. إضافة استعلامات مفلترة بـ `box_id` (و`user_id` اختيارياً) في `DashboardDao` لعرض مبيعات/مرتجعات/قبض/صرف الصندوق المختار نفسه في Z-Report.
  2. تخزين وقت آخر إغلاق وردية **لكل صندوق** (`last_shift_close_<boxId>`) ومزامنته.
  3. نقل `exportZReportPdf()` لخيط خلفي + فتح/مشاركة ملف PDF بـ `FileProvider`.
  4. استبدال `Locale.getDefault()` بـ `BasicActivity.getSavedLanguage()` (وهنا أيضاً في `DebtCollectionBottomSheet`).

### P1-8: إصلاح الأرصدة السالبة وشركاء `BOTH` وكشف الحساب Legacy
- **الملفات:** `ui/partners/PartnersListActivity.java`, `ui/partners/DebtCollectionBottomSheet.java`, `ui/reports/ReportsViewModel.java`.
- **الحل:**
  1. في `PartnersListActivity.updateSummaryTotals()`: تصنيف الأرصدة بناءً على الإشارة الفعلية (الموجب على عميل/BOTH = لنا، السالب على عميل/BOTH = علينا، الموجب على مورد = علينا، السالب على مورد = لنا).
  2. في `DebtCollectionBottomSheet`: تمرير `Math.abs(row.currentBalance)` للمبلغ المقترح واستبعاد الأرصدة ذات الإشارة المعاكسة من تبويبها.
  3. في `ReportsViewModel.loadStatement` (مسار legacy): معالجة `SALES_RETURN` و`PURCHASE_RETURN` بالإشارة الصحيحة وعدم معاملتهما كفواتير `SALES`.
  4. في `ReportListFragment.generateReport`: استخدام `SingleLiveEvent` أو Callback بدل إنشاء `MutableLiveData` جديدة ومراقب متراكم عند كل نقرة.

### P1-9: تطبيق صلاحيات RBAC المفقودة على جميع الشاشات
- **الملفات:** `SalesActivity.java`, `PurchasesActivity.java`, `InvoiceFragment.java`, `ProductListActivity.java`, `JournalEntriesActivity.java`, `MainActivity.java`.
- **الحل:** إضافة فحوصات الدخول والعمليات: `canOpenPOS`, `canAddPurchaseInvoice`, `canDeleteItem` (عند السحب للحذف), `canAccessInventory`, `canManageJournals`, وحراسة `currentUser != null` في `MainActivity`.

### P1-10: إصلاح `PdfReportManager`, `ExportHelper`, و`ThermalPrinterManager`
- **الملفات:** `utils/PdfReportManager.java`, `utils/ExportHelper.java`, `utils/ThermalPrinterManager.java`, `ui/settings/PrintSettingsActivity.java`, `res/layout/activity_print_settings.xml`.
- **الحل:**
  1. تعديل `PdfReportManager.printInvoice()` و`createReportPdf()` لإرجاع `File` وفتح `Intent.ACTION_SEND` / `ACTION_VIEW` عبر `FileProvider` (على غرار `createStatementPdf`)، وإضافة تعدد الصفحات `Pagination` في `createReportPdf`.
  2. ربط كل سويتشات `PrintSettingsActivity` (`KEY_PRINT_HEADER`, `KEY_PRINT_LOGO`, `KEY_PRINT_TAX_NUMBER`, `KEY_PRINT_CR_NUMBER`, `KEY_PRINT_FOOTER`, `KEY_PRINT_QR`, `KEY_TAFQEET`) فعلياً في كلا المديرين، واستبدال `#EEE` الثابت في `activity_print_settings.xml` بـ `@color/divider_color`.
  3. في `ThermalPrinterManager`:
     - تحويل الإيصالات العربية وتقرير الوردية إلى **صورة نقطية (Bitmap Raster `GS v 0`)** كما في ملصقات الباركود لضمان سلامة الحروف العربية ورمز `﷼`.
     - إضافة منتقي الطابعة المقترنة (حفظ `printer_mac_address`) في `PrintSettingsActivity` بدل `bonded.iterator().next()`.
     - إضافة مفتاح مستقل `KEY_PRINTER_WIFI_IP` بدل استعارة `KEY_LOCAL_SERVER_IP`.
     - تنفيذ طباعة USB (`UsbManager`) أو تعطيل خيارها مؤقتاً بشارة "قريباً".
  4. في `ExportHelper.exportInvoiceToExcel`: تهريب قيم CSV (اقتباس مزدوج)، استخدام `SimpleDateFormat`، ومشاركة الملف بـ `FileProvider`.

### P1-11: تصحيح منع تصادم الحسابات والصناديق وتصدير مخططات Room
- **الملفات:** `CashTransferBottomSheet.java`, `AppRepository.java`, `app/schemas/.../`.
- **الحل:**
  1. في `CashTransferBottomSheet.createNewBoxInline()`: إضافة فحص تكرار اسم الصندوق واستخدام `AppDatabase.nextRank4Code`.
  2. في `AppRepository.createPartnerWithAccount()`: لف `Long.parseLong` بـ `try/catch` والتحقق من عدم تصادم `getAccountByCodeSync`.
  3. تشغيل `./gradlew :app:assembleDebug` محلياً والتحقق من وجود ورفع `app/schemas/com.hpp.accountantpro.data.AppDatabase/4.json`, `5.json`, `6.json` (و`7.json` بعد `P1-1`).

### P1-12: إصلاح أخطاء واجهة بسيطة ومربكة
- `SalesPagerAdapter.getItemId()`: استبدال `id.hashCode()` بـ `Map<String, Long>` ثابت أو hash 64-bit لتجنب التصادم.
- `AccountsActivity`: ربط `action_tree_view` (تبديل طي/توسيع الكل) أو إزالته من `menu_accounts.xml`، وإزالة `action_display_settings` غير المربوط من `menu_statement.xml`.
- `activity_main.xml`: تغيير `contentDescription` لزر `btnMenu` إلى `@string/nav_menu`.
- `CatalogPrefsHelper.java`: تصحيح التعليقات ودمج/إزالة التكرار المعنوي بين `unit_bag` و`unit_bag1`.

---

## ثالثاً: P2 — التنظيف، الأداء، R8، و`Sheet-First` (المرحلتان `G.2` و`G.3`)

### P2-1 (`G.2`): إزالة المكتبات الميتة وتوحيد `libs.versions.toml`
- حذف `firebase-database` (بعد إزالة `@PropertyName` من الكيانات)، و`firebase-messaging`، و`glide` (+ `annotationProcessor`).
- استبدال `Gson` في `SessionManager` بـ `JSONObject` اليدوي (أو الإبقاء عليها فقط إذا لزم للنسخ الاحتياطي، والأفضل `JSONObject` لإزالة تبعية كاملة وتقوية R8).
- توحيد إصدارات `appcompat` و`material` في `app/build.gradle.kts` مع `gradle/libs.versions.toml`.

### P2-2 (`G.2`): حذف الملفات الميتة ومخلفات التدقيق
- حذف الكلاسات الميتة (بعد `grep` تأكيدي): `PurchasesViewModel.java`, `PaymentBottomSheetFragment.java`, `CartAdapter.java`, `ProductGridAdapter.java`, `ProductSearchAdapter.java`, `AuthViewModel.java`, `NotificationHelper.java`.
- حذف الموارد الميتة: `res/raw/beep.mp3`, `click.mp3`, `error.mp3` (44 بايت)، `bottom_nav_menu.xml`, `menu_reports.xml`, `reports_menu.xml`, `menu_users.xml`، والتخطيطات المهجورة (`activity_sales_enhanced.xml`, `content_dashboard.xml`, `content_sales_enhanced.xml`, `dialog_add_partner.xml`, `dialog_invoice_settings.xml`, `dialog_payment_bottom_sheet.xml`, `dialog_product_search.xml`).
- تنظيف الجذر/الحزمة من `.audit_backups/`، `apply_fixes_part5.py`، `patch_step0_item1_hotfix.py`، `split_audit.py`، `audit_missing_snippets.txt`، `Compilation`، `Task`.

### P2-3 (`G.2`): إعادة هندسة `app/proguard-rules.pro` لرفع التمويه فوق 60%
- إضافة `-repackageclasses 'c.h.d'`.
- تضييق قواعد `MPAndroidChart` لتشمل `BarChart` ومكوّناته فقط بدل `**`.
- استبدال `-keep class ...data.entities.** { *; }` بـ `-keepclassmembers,allowobfuscation` لحفظ الحقول المرمَّزة مع تمويه أسماء الكلاسات والدوال.
- إزالة قواعد `Glide` و`PropertyName`.
- التحقق عبر Workflow `R8 Config Analysis & Reports.yml` وفحص `r8.json`.

### P2-4 (`G.3`): إنشاء `AppExecutors` وتحويل `AppRepository` إلى Singleton
- إنشاء `utils/AppExecutors.java` (يوفّر `io()`, `disk()`, `main()`).
- استبدال جميع `Executors.newSingleThreadExecutor()` المسرّبة (~30 موضعاً) بـ `AppExecutors.io()` أو `AppDatabase.databaseWriteExecutor`.
- جعل `AppRepository.getInstance(Application)` Singleton بمجموعة خيوط مشتركة واحدة.

### P2-5 (`G.3`): تقليل استهلاك RAM وتكرار المستمعات والخطوط
- إزالة `cloudBeaconWatcher` المكرر من `MainActivity` والاعتماد فقط على `AppSyncLifecycleManager`.
- ضبط كاش Firestore في `SmartAccountantApp` بحد أقصى `20 MB`.
- جعل `ImageMediaManager.MEMORY_CACHE` ديناميكياً (`maxMemory / 16` بحد `2–8 MB`) مع `onTrimMemory(level)` في `SmartAccountantApp`.
- استدعاء `.recycle()` في `PdfReportManager` و`BarcodePrintActivity` (بعد اكتمال الإرسال للطابعة).
- وضع Tag على الـ DecorView لمنع إعادة مسح شجرة الواجهة 3–5 مرات بالخطوط/الأرقام/التلميحات.

### P2-6: استكمال تحويل الحوارات المتبقية إلى `ExpressiveBottomSheetDialogFragment`
- `AccountsActivity` (إضافة حساب / إدارة حساب / تعديل اسم)، `JournalEntriesActivity` (تفاصيل القيد)، `AddProductActivity` (مصدر الصورة / وحدة مخصصة / مخزن مخصص)، `BarcodePrintActivity` (اختيار الصنف/الوحدة/الفاتورة)، `BoxesBanksBottomSheet` (رصيد افتتاحي)، `AccountStatementActivity` (اختيار شريك)، `DeviceLimitBottomSheet` (تأكيد إزالة)، `CrashLogger`.

### P2-7: بناء اختبارات حقيقية (Room Instrumented + AccountingEngine JUnit)
- إضافة اختبارات `androidTest` باستخدام `Room.inMemoryDatabaseBuilder` و`MigrationTestHelper` تغطي:
  - الترقية المتسلسلة `1 → 2 → 3 → 4 → 5 → 6 → 7`.
  - توازن كل عملية في `AccountingEngine` (مبيعات/مشتريات مفردة ومتعددة بعملات متعددة وفكة، مرتجعات جزئية متكررة، تحويل، جرد، وردية، عكس سند سداد مرتبط بفاتورة).
  - مطابقة `recalculateDerivedBalancesSync()` التامة (`delta < 0.01`).

---

## رابعاً: P3 — الميزات والخطط القادمة (`Phase D`، `Phase E`، والتوسعات)

1. **النسخ الاحتياطي والاستعادة المشفّرة (`Phase D.1`):** نسخة محلية (`.db`/ZIP مشفر بـ AES-GCM) + Google Drive `appDataFolder` عبر `WorkManager` مربوطة بصلاحية `canManageBackup`.
2. **حواجز المنع المحاسبي وإقفال السنة المالية (`Phase D.2`):** منع حذف أي سجل مرتبط بحركات، تفعيل `KEY_CHECK_BOX_BALANCE` عند التفعيل، وشاشة إقفال السنة المالية وتدوير الأرباح المحتجزة والأرصدة الافتتاحية.
3. **نظام المساعدة التفاعلية أوفلاين (`Phase E`):** تصميم `assets/help/*.html` ودمج `WebView` معزول داخل `ScreenHelpBottomSheet`.
4. **التقارير المالية الأساسية الناقصة:** الميزانية العمومية (`Balance Sheet`)، قائمة التدفقات النقدية (`Cash Flow`)، كارت حركة الصنف (`Stock Card` UI فوق `getProductStockMovements`)، تقرير الضريبة (`VAT`)، وتقرير أرباح الأصناف والمصروفات.
5. **المزايا التشغيلية الناقصة:** عروض الأسعار (`QUOTATION`) وتحويلها لفاتورة، تحويل مخزني بين مخزنين (`Store Transfer`) وإدارة المخازن، مسير الرواتب والسلف للموظفين (`2103`)، وتعديل سعر/خصم السطر وتاريخ الفاتورة في POS.
6. **تفعيل `Google Play Billing` الحقيقي** في `ActivationActivity` مع التحقق من الاشتراك على الخادم (`Cloud Function` + Firestore).
7. **التفقيط العربي/الإنجليزي (`TAFQEET`) وQR الفاتورة الإلكترونية (ZATCA / مخصص)**.
8. **تنبيهات حقيقية للمخزون/الصلاحية/الديون** وربطها بـ `notifications` (أو إزالة `NotificationHelper` تماماً إن لم يُراد إشعارات محلية).

---

## خامساً: جدول دفعات التنفيذ المقترح (Commit Batches in Termux)

| الدفعة | المهام | أمر التحقق بعد الدفعة |
| :---: | :--- | :--- |
| **Batch 1 (Security & Isolation)** | `P0-1`, `P0-2`, `P0-7` | Rules Emulator + تسجيل خروج/دخول بحسابين |
| **Batch 2 (Sync Integrity)** | `P0-3`, `P0-4`, `P0-5`, `P0-6` | اختبار مزامنة جهازين (عكس، تعديل باسوورد، مخزن، WAC، أوفلاين) |
| **Batch 3 (Rank-4 & Core GL)** | `P1-1`, `P1-2`, `P1-11` | `compileDebugJavaWithJavac` + `testDebugUnitTest` + فحص `schemas/*.json` |
| **Batch 4 (POS, Returns & Vouchers)** | `P1-3`, `P1-4`, `P1-5`, `P1-6` | تجربة فاتورة بخصم/ضريبة/صندوق أجنبي/مرتجع جزئي مرتين/خدمة |
| **Batch 5 (Shift, Partners, RBAC, Print)** | `P1-7`, `P1-8`, `P1-9`, `P1-10`, `P1-12` | تجربة Z-Report لصندوقين + طباعة حرارية عربية + PDF مشاركة |
| **Batch 6 (`G.2` + `G.3`)** | `P2-1` ← `P2-7` | Workflow `R8 Config Analysis & Reports.yml` + فحص حجم APK وتمويه `r8.json` |
| **Batch 7 (`Phases D & E`)** | `P3-1` ← `P3-8` | بناء Signed AAB تجريبي (Internal Testing على Google Play) |
