# مفكرة التطوير ووثيقة التسليم الحية — مشروع «صافي برو» (Safi Pro)

> **الغرض من هذا الملف:** يعمل هذا الملف في جذر المستودع كمفكرة تطوير زمنية رسمية (**Development & Commit Journal**) و**وثيقة تسليم جاهزة ومحدّثة باستمرار** (**Live Handover Document**). يتم تحديثه مع كل مرحلة وكل كوميت لإثبات التاريخ، التعديلات التقنية التفصيلية، الملفات المضافة/المعدّلة/المحذوفة، نتائج البناء، وحالة خارطة الطريق.

---

## 1. بطاقة المشروع والبيئة التقنية (Project Profile & Tech Stack)

| البند | التفاصيل التقنية المعتمدة |
| :--- | :--- |
| **اسم التطبيق المعتمد (Brand)** | **صافي برو** (`Safi Pro`) |
| **عنوان المتاجر (ASO Title)** | `صافي برو: محاسبة ومخزون وكاشير` / `Safi Pro: POS, Stock & Accounting` |
| **معرّف الحزمة (`applicationId`)** | **`com.hpp.safi.accounting`** *(مُفعّل ومربوط بمشروع Firebase `safi-hpp` عبر `app/google-services.json`)* |
| **المستودع الرسمي** | `https://github.com/salah22ad/smart-accountant` |
| **الفرع الرئيسي** | `main` |
| **لغة البرمجة و SDK** | Java 11، `minSdk = 26`، `compileSdk = 36`، `targetSdk = 36` |
| **أداة البناء والتوزيع** | Gradle `9.5.0`، AGP `9.3.3` (في `gradle/libs.versions.toml`)، Kotlin DSL `build.gradle.kts` + GitHub Actions (Signed APK / AAB / R8) |
| **النمط المعماري** | MVVM (`ViewModel` + `LiveData` + `ViewBinding`) + **Offline-First Room DB** |
| **قاعدة البيانات المحلية** | Room `2.8.4` — الإصدار الحالي **`version = 6`** (19 جدولاً، `MIGRATION_1_2` ← `MIGRATION_5_6`). *تنبيه تدقيق (2026-12-19): الموجود فعلياً في `app/schemas/.../` هو **`3.json` فقط**؛ يلزم تصدير ورفع `4.json` و`5.json` و`6.json`.* |
| **الخدمات السحابية و GMS** | Firebase BOM `33.14.0` (`auth`, `firestore`, `crashlytics` الفعلية؛ و`database` و`messaging` غير مستخدمتين حالياً) + `play-services-auth:21.3.0` + `play-services-location:21.3.0` + `play-services-code-scanner:16.1.0` (محمية عبر `GmsHelper`) |
| **مخطط Cloud Firestore وقواعده** | • `users/{uid}`: للحسابات المسجلة (Google / Email) — خريطة أجهزة واحدة `devices.{deviceId}` + `max_devices`<br>• `guests/{guestUid}`: مستند وحيد لكل ضيف بمعرّف محلي دائم<br>• `employee_login_index/{lookupKey}`: فهرس دخول الموظفين (`get` فقط، `list` محظور)<br>• `companies/{companyId}`: المنشآت، الأعضاء، الفروع، المخازن، العملات، الصناديق، الحسابات، الشركاء، الموظفون، الأصناف (بوحداتها)، الصور `media`، المنارات `sync_beacons/{scopeId}`، العمليات بسطور مضمّنة ودفاتر Append-Only<br>• **قواعد الأمان:** [`firestore.rules`](firestore.rules) *(⚠️ تنبيه تدقيق 2026-12-19: به ثغرة عزل `isValidCompanyScope` ويلزم إصلاحه فوراً ضمن `P0`؛ كما لا يوجد ملف `firestore.indexes.json` فعلي بعد).* |
| **الرسوم البيانية والوسائط** | `MPAndroidChart:v3.1.0`، `ZXing Core:3.5.3`، `Gson:2.10.1` (مرشح للاستبدال)، `WorkManager:2.11.0`، `Glide:4.16.0` (غير مستخدمة فعلياً، مرشحة للحذف) |
| **نظام التصميم والتجربة** | **Android 17 Material 3 Expressive (`1.13.0`)** + فلسفة **Sheet-First UX** + شاشة الدخول **المقترح 1 (الهيبة المصرفية العائمة)** + سلوك Material القياسي للوحة المفاتيح IME |
| **اللغات والخطوط** | العربية (`values-ar/strings.xml`) والإنجليزية (`values/strings.xml`) — تطابق تام (`≥ 1374` مفتاحاً بالإضافة لنصوص الدفع المتعدد والفكة والصناديق والمخازن — يلزم تأكيد العدد الدقيق عبر `testDebugUnitTest`)، خط **Cairo الأصلي** (`res/font/cairo.xml` + `cairo_variable.ttf`) + `NotoSans.ttf` في `assets/` فقط |

---

## 2. الهوية البصرية ومعيار التجربة المعتمدة (Android 17 M3 Expressive + Sheet-First)

### أ. لوحة الألوان (Zero-Purple Emerald Palette)
- إزالة اللون البنفسجي الافتراضي لـ Material 3 بالكامل في `values/themes.xml` و`values-night/themes.xml`.
- **الوضع الفاتح (Light Mode):** الأخضر الزمردي `#006B4F` (`primary_color`)، حاوية زمردية ناعمة `#E4F2EC`، خلفية `#F2F6F4`، أسطح بطاقات `#FFFFFF`، وحاويات باستيل للأيقونات.
- **الوضع الداكن (OLED Dark Mode):** الأساسي `#10B981`، خلفية `#0B100E`، أسطح `#141C19`، حدود `#22302B`، وتباين محدث لألوان التنبيه الحمراء (`alert_red_text: #FF8A80`، `alert_red_border: #EF5350`، `alert_red_bg: #33EF5350`).

### ب. معمارية الواجهة التفاعلية (Sheet-First Standard)
- **الشيت الأساسي الموحد (`ExpressiveBottomSheetDialogFragment`):** بحواف علوية `28dp` ومقبض سحب علوي (`bg_sheet_handle`) وتوريث للخطوط و`NumericInputHelper` و`InputHintHelper`.
- **الشريط العلوي العائم (`Floating Top AppBar`)**، **شريط التنقل السفلي العائم (`Floating Bottom Dock`)**، و**القائمة الجانبية العائمة (`Floating Side Drawer`)**.

---

## 3. القواعد الهندسية الإلزامية (Mandatory Engineering Rules)

1. تحديث هذه المفكرة مع كل مرحلة/كوميت داخل `PROJECT_HANDOVER_LOG.md`.
2. الفحص القبلي لكل `Entity` / `DAO` / `ViewModel` / `Layout` قبل الكتابة وعدم تخمين أسماء الحقول.
3. سلامة قاعدة البيانات (Room Migrations صريحة بدون `fallbackToDestructiveMigration`) مع تصدير ورفع ملفات `app/schemas/.../<ver>.json`.
4. تطابق الموارد 100% (AR/EN) قبل كل كوميت عبر `PhaseAVerificationTest`.
5. حماية مسار البناء والتوقيع في `app/build.gradle.kts` لعمل GitHub Actions (مع ضرورة نقل بيانات التوقيع الافتراضية لـ `local.properties`/متغيرات البيئة لاحقاً).
6. دعم الأجهزة بدون GMS عبر `GmsHelper.isGmsAvailable(context)`.
7. إبقاء `NotoSans.ttf` داخل `app/src/main/assets/` فقط.

---

## 4. حالة خارطة المراحل الإجمالية (Roadmap Status)

| المرحلة | النطاق | الحالة | الكوميتات المرتبطة |
| :--- | :--- | :---: | :--- |
| **النواة الأساسية (Pre-A)** | `AccountingEngine`، Room v3، المبيعات/المشتريات متعددة التبويبات، دليل الحسابات، التقارير والطباعة | ✅ مكتملة | حتى `8e63fd2` |
| **المرحلة A (Sheet-First)** | أساس الشيتات التعبيرية، الدوك والقائمة العائمان، «صافي برو» وحزمة `com.hpp.safi.accounting`، الدخول المقترح 1، التهيئة، `firestore.rules`، `Cairo`، واختبارات JUnit | ✅ مكتملة | `1d16e2c` ← `752b2b8` (CI `385c49b`) |
| **المرحلة B** | الدورة المالية اليومية (سند/مصروف سريع، مرتجعات، تحويل صناديق، عملات، Quick Grid وقيود POS، صقل UI) | ✅ مكتملة | `911ac48` ← `12e86da` |
| **المرحلة C** | إغلاق الوردية (Z-Report)، جرد المخزون والصلاحية، متابعة الديون وواتساب، إصلاح `PaymentBottomSheetFragment` | ✅ مكتملة | `C.1` ← `C.4` (`e04af8f`) |
| **المرحلة U (Multi-UoM)** | الوحدات المتعددة (`1..N`, `Room v4`), `WAC/COGS`, الباركود الموحد, حد التنبيه الأكبر, R8 safe | ✅ مكتملة | `95c1ba1` ← `82fe969` |
| **المرحلة S (المستخدمون/المزامنة)** | توحيد المالك (`Room v5`), `max_devices`, موظفو السحابة, `ImageMediaManager`, `CloudSyncEngine` | ✅ مكتملة (⚠️ به فجوات أمن ومزامنة — انظر P0) | `21fffb5` ← `8a79c9c` |
| **المرحلة F (حوكمة SAP)** | `Room v6`, حوكمة الدليل والسندات, المزامنة الفورية, قسم الموظفين `2103`, العملات والفكة و`﷼`, محرك الأرقام, استوديو الباركود | ✅ مكتملة | `7f25b09` ← `70fbded` |
| **المرحلة G.1 (إصلاحات حرجة للمحرك والواجهات)** | الترقيم الرسمي، المحرك متعدد العملات، القيد العكسي، الـ DAOs، الـ ViewModel والواجهات | ✅ دفعات `G1-00..20` مطبقة | `c57ca92` ← `fca55f8` |
| **إضافات ما بعد `fca55f8` (غير مؤرّخة بـ hash في نسخة Workspace)** | الدفع المتعدد والفكة (`MultiPayment`), إدارة الصناديق والبنوك (`BoxesBanksBottomSheet`), تدقيق البنود الـ 5 (الأب والترحيل، الرتبة 4، المخزن من الصنف، الافتتاحي، فلترة السندات + `apply_fixes_part5.py`) | ⚠️ مطبَّقة بالكود (تحتاج تثبيت `git log` + إصلاح ملاحظات التدقيق) | `#45` ← `#49` (راجع القسم 5) |
| **المراجعة الشاملة والإصلاح الحرج (`G.0-Audit` / `P0`)** | إصلاح ثغرة `firestore.rules`، عزل Room عند الخروج، إصلاح `CloudSyncEngine` (`REVERSED`/`totalPushed`/كلمات المرور/المخازن)، وحل تعارض المستوى 4 مع المصروفات | 🚧 مطلوبة فوراً | راجع `SAFI_PRO_FIX_PLAN_2026-12-19.md` |
| **المرحلة G.2 و G.3** | حذف المكتبات والملفات الميتة، رفع تمويه R8، توحيد Executors وSingleton وBitmaps وكاش Firestore | ⏳ قادمة (بعد P0/P1) | — |
| **المرحلة D** | النسخ الاحتياطي المشفر/Google Drive، حواجز المنع، إقفال السنة المالية | ⏳ قادمة | — |
| **المرحلة E (النهائية)** | أدلة المساعدة التفاعلية المتحركة (`assets/help/*.html`) أوفلاين | ⏳ قادمة | — |

---

## 5. سجل المراحل والكوميتات التفصيلي (Development & Commit Log)

### خط الأساس قبل إعادة بناء المرحلة A (حتى 2026-12-15)
- **`72a5c1a`** *(2026-12-14 23:32 UTC)*: استقرار النواة المحاسبية (`AccountingEngine`) والمبيعات/المشتريات متعددة التبويبات وتحصين المفاتيح الأجنبية للأصناف.
- **`d9992b6` ← `8e63fd2`** *(2026-12-15 02:42 – 14:38 +03:00)*: التنفيذ الأولي للمرحلة A (`GmsHelper`, `CountryCurrencyResolver`, `DemoDataSeeder`, Room v3 `MIGRATION_2_3`, `RoleManager`, الألوان الزمردية، `AppFontHelper`).

### ✅ المرحلة A (إعادة البناء وفق Sheet-First + Android 17 M3 Expressive)
1. **`A.0` — `1d16e2c`** *(2026-12-15)*: `ExpressiveBottomSheetDialogFragment`, `OptionPickerBottomSheet`, `NotificationsBottomSheet`, Floating Dock & Drawer, unified BarChart, `schemas/3.json`. (936/936)
2. **`A.1` — `365f18a`** *(2026-12-15)*: `EmailAuthBottomSheet`, `LocationCurrencyBottomSheet`, تنظيف `LoginActivity`. (937/937)
3. **`A.2` — `0ea0879`** *(2026-12-15)*: `OnboardingBottomSheet`, `GuidedTourBottomSheet`, حذف `OnboardingActivity`. (937/937)
4. **`A.3` — `18cbe3c`** *(2026-12-15)*: `UserEditorBottomSheet`, `ResetPasswordBottomSheet`, `UserAuditLogBottomSheet`, حذف `AddUserActivity`. (939/939)
5. **`A.4` — `012415b`** *(2026-12-15)*: `ScreenHelpBottomSheet`, `ConfirmActionBottomSheet`, CI Run `#49554256499` SUCCESS. (943/943)
6. **`A.5` — `97dab86`** *(2026-12-15)*: إزالة `contentPadding: 16dp` العام من البطاقات، بطاقات الرئيسية السريعة، وهوية «صافي برو». (943/943)
7. **`A.6` — `139e113`** *(2026-12-15)*: شاشة الدخول المقترح 1، `firebase-firestore`، `DeviceInfoHelper`, `CloudAuthRepository`. (955/955)
8. **`A.7` — `5b6c63e`** *(2026-12-15)*: تنقيح `OnboardingBottomSheet` لعملتين + 10 أنشطة تجارية. CI Run `#49601547159` SUCCESS. (962/962)
9. **`A.8` — `8aa3c75`** *(2026-12-15)*: تحديث `google-services.json` وتحويل `applicationId` إلى `com.hpp.safi.accounting`.
10. **`A.9` — `e6f9a93`** *(2026-12-15)*: استبدال `cairo.ttf` التالف بخط `cairo_variable.ttf` الأصلي + إصلاح IME وحقل الهاتف. CI Run `#49637287448` SUCCESS. (962/962)
11. **`A.10` — `ccb4e2e`** *(2026-12-15)*: إزالة أكواد IME اليدوية والاعتماد على `adjustResize` القياسي.
12. **`A.11` — `ca0761e`** *(2026-12-15)*: `CountryCurrencyResolver` بـ 4 طبقات، تأكيد كلمة المرور، `EmailVerificationBottomSheet`. CI Run `#49655315647` SUCCESS. (976/976)
13. **`A.12` — `b9a1bab`** *(2026-12-15)*: إضافة `firestore.rules` في الجذر، إصلاح المرجع الدائري `colorSurface`، تحصين `CrashLogger`.
14. **`A.13` — `9e8b2ea`** *(2026-12-16)*: حماية `R.string.default_web_client_id` من R8، إخفاء No-GMS الصارم، `guestUid`، `WriteBatch` لتأسيس المنشأة، واستعادة المستخدم القديم. (978/978)
15. **`A.14` — `752b2b8`** *(2026-12-16)*: `PhaseAVerificationTest.java` (8/8). CI ختام A (`385c49b`) Run `#49680476174` SUCCESS.

### ✅ المرحلة B — الدورة المالية اليومية
16. **`B.1` — `911ac48`**: `QuickVoucherBottomSheet` + `QuickExpenseBottomSheet`. (1006/1006)
17. **`B.2` — `23663f5`**: `InvoiceReturnBottomSheet` + `getPostedInvoicesByTypeSync`. (1026/1026)
18. **`B.3` — `7140f45`**: `CashTransferBottomSheet` + `CurrencyManagerBottomSheet` + `postBoxTransferSync` (`TRF`). (1058/1058)
19. **`B.4` — `1a305fa`**: `PosGuardHelper` + `ProductPickerBottomSheet` (Quick Grid) + `InvoiceHeaderBottomSheet` + حماية GMS. (1076/1076)
20. **`B.5` — `683f450`**: `PhaseBVerificationTest.java` (12/12). CI (`d6a3938`) Run `#49688896452` SUCCESS.
21. **`B.6` — `12e86da`**: إصلاح قص أزرار Material، هوامش `20dp`، إزالة تكرار `⋮ ⋮`، نقل FAB للمنتصف اليميني، إغلاق التبويبات بـ `×` حمراء. (1082/1082، 13/13)

### ✅ المرحلة C — الرقابة والجرد وتحصيل الديون
22. **`C.1` – `C.3`**: `ShiftClosingBottomSheet` (`SHF`, `5206`/`4201`)، `StockAuditBottomSheet` (`ADJ`, `1104`/`5102`, تنبيه الصلاحية)، `DebtCollectionBottomSheet` (أعمار الذمم وواتساب)، `PhaseCVerificationTest.java`. (1158/1158، 17/17)
23. **`C.4` — `e04af8f` (+ `C.4b`/`C.4c`)** *(2026-12-17)*: إصلاح انهيار `PaymentBottomSheetFragment` (`ArrayAdapter` NPE)، توجيه Toasts في `PdfReportManager`/`ExportHelper` للخيط الرئيسي، `getExternalFilesDir`، حماية R8 لـ `PartnerDao$*`، وصقل عرض الشيتات.

### ✅ المرحلة U — الوحدات المتعددة (`Multi-UoM 1..N`)
24. **`U.1` — `95c1ba1`**: `ProductUnit`, `ProductUnitDao`, `Room v4` (`MIGRATION_3_4`), `UnitConversionHelper`, `CatalogPrefsHelper`, `UnitConversionVerificationTest`.
25. **`U.2` — `a55d571`**: `item_product_unit_editor.xml`, واجهة `AddProductActivity` متعددة الوحدات، الرصيد الذكي في `ProductListAdapter`.
26. **`U.3` — `71018e4`**: `BarcodeMatch`, ترقية `AccountingEngine` (`WAC`/`COGS` بـ 4 منازل), `AppRepository`, `DashboardDao`, `ReportsDao`.
27. **`U.4` — `0606fba`**: ربط POS والمشتريات والمرتجعات والجرد والطباعة بالوحدات المتعددة. (1213/1213)
    - **`U.4b` — `1fd2d5e`**: ربط حد التنبيه الأدنى بأكبر وحدة تعبئة وإصلاح `@Nullable`.
    - **`U.4c` — `31ede9b`**: إصلاح تواقيع `Consumer` في `SalesViewModel`/`ProductViewModel`.
    - **`U.5` — `82fe969`**: إزالة `TypeToken` من `CatalogPrefsHelper` واستعادة الداشبورد وقيود الرصيد الافتتاحي للمخزون والحسابات.

### ✅ المرحلة S — المستخدمون والأجهزة والصور والمزامنة
28. **`S.1` — `21fffb5`**: توحيد حساب المالك/الأدمن، `Room v5` (`MIGRATION_4_5`: `max_devices`, `image_media_id`, `image_hash`)، وتحديث `firestore.rules`.
29. **`S.2` — `40928ea`**: `ActiveDeviceInfo`, `DeviceLimitBottomSheet`, `DeviceSessionWatcher`.
30. **`S.3` — `5145d7c`**: `EmployeeAuthHelper`, `CloudEmployeeRepository`, دخول الموظف بالبريد/الهاتف بدون Firebase Auth.
31. **`S.4` — `f774433`**: `ImageMediaManager` (ضغط 360px + رفع `Blob` + استعادة بين الأجهزة).
32. **`S.5` — `154dfea` (+ `S.5b` — `8a79c9c`)**: `CloudSyncEngine`, `CloudSyncWorker`, `CloudBeaconWatcher`, `SyncManager`, `recalculateDerivedBalancesSync()`. (1241/1241)

### ✅ المرحلة F — حوكمة SAP والهيكلة النهائية
33. **`F.1` — `7f25b09`**: `Room v6` (`MIGRATION_5_6`: `is_system`, `subunit_name`, `job_description`, `employee_id`, جدول `employees` وحساب `2103`)، قفل دليل الحسابات على المدير والمحاسب، فصل الشركاء (`CUSTOMER`/`SUPPLIER`/`BOTH`).
34. **`F.2` — `a2bb2d8`**: `AppSyncLifecycleManager`, سياسات `KEEP`/`APPEND_OR_REPLACE`, عزل أخطاء كل مجموعة ولقطة `stockBalances`.
35. **`F.3` — `29a72d9`**: `EmployeesActivity`, `EmployeeEditorBottomSheet`, ربط الموظف بحساب `2103`, إعادة ترتيب `sheet_user_editor.xml`.
36. **`F.4` — `dd3c480`**: `CurrencySubunitHelper`, شيت العملات القابل للطي، الفكة التلقائية، رمز الريال `﷼` (`\uFDFC`).
37. **`F.5` — `dd730b6`**: `NumericInputHelper`, `InputHintHelper`, `UIHelper.formatSmartAmount`, إصلاح تبديل لغة بطاقات الرئيسية.
38. **`F.6` — `70fbded`**: `ZXing Core`, `BarcodeGenerator`, `BarcodeLabelManager`, `BarcodePrintActivity`, `ESC/POS GS v 0`, `A4 PDF`. (1372/1372)

### ✅ المرحلة G.1 — الدفعات المدوّنة مسبقاً (حتى آخر كوميت مسجل `fca55f8`)
39. **`G1-00` — `c57ca92` + `4411b95`**: إصلاحا تجميع `BarcodeGenerator` (`EnumMap`) و`MainActivity`/`EmployeesActivity`.
40. **`G1-01` — `bb8199c`**: تحقق Regex للترقيم الرسمي (`PREFIX-YYYY-NNNN`) وتحويل مسودة `SalesViewModel` إلى `TMP-SAL-XXXX` / `TMP-PUR-XXXX`.
41. **`G1-02..06 + G1-08 + G1-09 أ` — `e872134`**: حفظ بيانات المرتجع النقدي، توحيد إشارة الشريك (`isPartnerCreditNatureSync`/`applyPartnerBalanceDeltaSync`)، حساب التسوية `3102` (`CODE_OPENING_OFFSET`)، توزيع خصم المشتريات قبل `WAC`، حفظ `header.date`، وسم السعر التاريخي على سطر الصندوق (`tagBoxLine`). (1373/1373)
42. **`G1-07` — `ab0c760`**: منع العكس المباشر للفواتير والمخزون والقيود العكسية (`err_reverse_use_return`) وإعادة المطابقة الذرية بعد العكس المسموح. (1374/1374)
43. **`G1-10 + G1-12..16` — `2a0e995`**: تحويل سيولة `DashboardDao.getCurrentCashBalance` بالعملات، تقريب `InvoiceDao.updateInvoiceTotal`، توحيد `ReportsDao` (`NOT EXISTS` + استبعاد المرتجعات والخدمات)، دقة `checkStockQuantity` لمخزن واحد، إزالة `LIMIT 1` من `StoreDao.getAllStoresSync`، وفلاتر `is_deleted = 0`.
44. **`G1-09 ب + G1-11 + G1-17..20` — `fca55f8`**: `resolveDefaultBoxIdSync()`, تعبئة عملة الفاتورة من المسودة، إيقاف الكتابة المكررة لـ `totalDiscount`، إصلاح حسابات `InvoiceFragment` لـ `BOTH`، تطوير `QuickVoucherBottomSheet`/`CashTransferBottomSheet`/`ShiftClosingBottomSheet` للعملات الفعلية، وتمرير `appContext` للمزامنة بعد إنشاء صندوق.

---

### 🆕 تعديلات وإضافات منفَّذة في الكود الفعلي **بعد `fca55f8`** (استكمال التدقيق في 2026-12-19)

> **ملاحظة أمانة توثيقية:** لا يتوفر مجلد `.git` داخل نسخة Google Drive، لذلك دُوّنت التعديلات التالية من واقع الكود الفعلي وفروقات `.audit_backups/20261219_044218/` دون اختلاق Commit Hashes. يُرجى استبدال `[PENDING_HASH]` محلياً بعد تشغيل:  
> `git log --oneline fca55f8..HEAD`

#### 45. `[PENDING_HASH]` — نظام الدفع المتعدد والفكة المرتجعة بعملات وصناديق متعددة (`Multi-Payment & Change`)
- **الملفات المضافة:**
  - `app/src/main/java/com/hpp/accountantpro/ui/sales/PaymentLeg.java`
  - `app/src/main/java/com/hpp/accountantpro/ui/sales/MultiPaymentBottomSheetFragment.java`
  - `app/src/main/res/layout/sheet_multi_payment.xml`
  - `app/src/main/res/layout/item_payment_leg.xml`
  - `app/src/main/res/drawable/bg_multi_payment_sheet.xml`
- **الملفات المعدّلة:**
  - `AccountingEngine.java`: إضافة `NormalizedLeg`, `normalizePaymentLegsSync`, `resolvePaymentCurrencySync`, `resolveChangeBoxIdSync`, `postSalesInvoiceMultiSync` و`postPurchaseInvoiceMultiSync` (مع `returnChangeInCash`).
  - `AppRepository.java`: إضافة `processInvoicePostingMulti`.
  - `SalesViewModel.java`: إضافة `confirmPostingMulti`.
  - `InvoiceFragment.java`: استبدال فتح `PaymentBottomSheetFragment` بـ `MultiPaymentBottomSheetFragment` واستقبال النتيجة عبر `FragmentResultListener` (`REQ_MULTI_PAYMENT_<id>`).
  - `PdfReportManager.java` و`ThermalPrinterManager.java`: إضافة قسم تفصيل الدفعات والسندات (`label_payments_breakdown`) وإبراز سندات الفكة المرتجعة.
  - `ShiftClosingBottomSheet.java` و`ShiftClosingHelper.java`: إضافة قسم حركة الدرج حسب العملة للمطابقة (`buildCurrencyBreakdownSection`).
  - `values/strings.xml`, `values-ar/strings.xml`, `values/colors.xml`, `values-night/colors.xml` (مفاتيح `multi_payment_*`, `voucher_change_*`, وألوان `mp_*`/`alert_red_*`).
- **ملاحظة تدقيق:** وُجد خطأ عرض في `tvBoxBalanceHint` عند اختيار عملة غير عملة الصندوق، ونقص حفظ السعر التاريخي لسند الفكة إذا كان `changeBoxId` أجنبياً في مسار `!hasPartner` (مسجَّل في خطة الإصلاح).

#### 46. `[PENDING_HASH]` — إدارة الصناديق والبنوك والأرصدة الافتتاحية (`BoxesBanksBottomSheet` — البند 4)
- **الملفات المضافة:**
  - `app/src/main/java/com/hpp/accountantpro/ui/vouchers/BoxesBanksBottomSheet.java`
  - `app/src/main/res/layout/sheet_boxes_banks.xml`
  - `app/src/main/res/layout/item_box_bank_row.xml`
- **الملفات المعدّلة:**
  - `MainActivity.java`: إضافة عنصر القائمة الجانبية `ACT_BOXES_BANKS` وفحص الصلاحية.
  - `SettingsActivity.java` و`activity_settings.xml`: إضافة بطاقة `btnBoxesBanks`.
  - `values/strings.xml` و`values-ar/strings.xml`: إضافة مفاتيح `boxes_banks_*`, `box_*`, `err_box_name_duplicate`.
- **ما تم تنفيذه:** إنشاء صندوق نقدي (`1101xx`) أو بنكي (`1102xx`) بالمستوى الرابع مع منع تكرار الاسم، وخيار ترحيل رصيد افتتاحي متوازن وقت الإنشاء أو لاحقاً عبر `AccountingEngine.postAccountOpeningBalanceSync`.

#### 47. `[PENDING_HASH]` — حوكمة الحساب الأب، الرتبة الرابعة، وإصلاح `.isGroup` (البندان 1 و2 + `patch_step0_item1_hotfix.py`)
- **الملفات المعدّلة:**
  - `SapAccountGuard.java`: إضافة `isValidParentForManualAccount(candidate, byId)` و`isUnderControlGroup(...)` ومنع التفريع تحت أي حساب رقابة (`1101`/`1102`/`1103`/`1104`/`2101`/`2103`) أو حساب فرعي، وتقييد `filterVoucherGeneralAccounts` على `level == 4 && isLeaf` مع إضافة `isEligibleVoucherGeneralAccount`.
  - `AccountsActivity.java` و`AccountsViewModel.java`: مسح `selectedParent[0]` عند التعديل النصي، تعطيل زر الحفظ للأب المقيد، حلقة منع تصادم `generateNextCode`، ودعم callbacks للأخطاء والنجاح.
  - `AppRepository.java`: تطوير `insertAccount(account, onSuccess, onError)` للتحقق من الأب ومنع تكرار الكود (`err_account_code_exists`).
  - `AppDatabase.java`: إضافة `ensureRank4HierarchyAndReconcile(db)` و`nextRank4Code(...)` وتحديث `seedInitialData()` لزرع `110101` و`110401` بالمستوى 4؛ وتطبيق hotfix إزالة `.isGroup`، وحراسة `if (parent.isLeaf)`، وترحيل `Box.accountId` إلى فرع المستوى 4.
  - `AccountDao.java`: إضافة `countEmployeesForAccountSync`, `reassignJournalEntryLinesAccountSync`, `reassignJournalAccountSync`.
  - `AccountingEngine.java`: إضافة `resolvePostingAccountSync` في `requireSystemAccountId`, `getOptionalAccountId`, `recordOpeningStockSync`, `postAccountOpeningBalanceSync`.
- **ملاحظة تدقيق:** يلزم معالجة تعارض قيد `level == 4` مع حسابات المصروفات القياسية/المخصصة (`5201`–`5205`) ونقل الترحيل خارج `onOpen()` غير المتزامن.

#### 48. `[PENDING_HASH]` — إنشاء مخزن جديد من شاشة الصنف (البند 3)
- **الملفات المعدّلة:**
  - `AddProductActivity.java` و`activity_add_product.xml`: إضافة زر `btnAddCustomStore` وحوار `showAddCustomStoreDialog()`.
  - `ProductViewModel.java`: إضافة `createStore(name, location, onSuccess, onError)` مع منع تكرار الاسم (`err_store_name_exists`).
  - `values/strings.xml` و`values-ar/strings.xml`: 6 مفاتيح لغة (`btn_add_custom_store` .. `err_store_name_exists`).
- **ملاحظة تدقيق:** `createStore` لا يستدعي `SyncManager.triggerSync`، و`CloudSyncEngine` يمنع رفع `warehouses` لغير `isSignedInOwner`.

#### 49. `[PENDING_HASH]` — تحصين فلترة حسابات السندات وحزمة إصلاحات التدقيق (`apply_fixes_part5.py` — البند 5)
- *(موثّق بمقارنة مباشرة بين `.audit_backups/20261219_044218/` والكود الحي)*:
  - `QuickVoucherBottomSheet.java`: فرض صلاحيات السند عند الفتح، `suppressBeneficiaryReset`، منع الاحتفاظ بـ ID صندوق محذوف أو حساب الصندوق نفسه، قفل `rate=1.0` للأساسية، فرض `SapAccountGuard.isEligibleVoucherGeneralAccount` قبل الحفظ، تحذير تجاوز رصيد الصندوق، وتمرير `appCtx`/`host` بأمان.
  - `VoucherActivity.java`: فحص الصلاحيات في `onCreate` وعند تبديل التبويب، `resolvePreferredBox`, `resolveTypedBeneficiaryIfNeeded`, فحص `isEligibleVoucherGeneralAccount`, وتعطيل زر الحفظ أثناء المعاملة.
  - `QuickExpenseBottomSheet.java`: مراقبة العملات وعرض رصيد الصندوق بعملته الفعلية (`boxCurrencySymbol`)، `getExecutor()` مع `onDestroy()` shutdown، `TextWatcher` لمسح الحساب المخصص، استبعاد شجرة `COGS` عبر `isUnderControlGroup`، تقريب `voucher.amount` لمنزلتين، التحقق من `isLeaf && EXPENSE` داخل المعاملة، وحراسة `ensureExpenseAccountSync`.
  - `CashTransferBottomSheet.java`: استبدال `requireContext()` بـ `appContext` داخل `AccountingEngine` في الخلفية.
  - `ShiftClosingBottomSheet.java`: إعطاء الأولوية لـ `currentUser.defaultBoxId` قبل `KEY_DEFAULT_BOX_ID`.
  - `UserEditorBottomSheet.java`: تصفير `selectedBoxId`/`selectedStoreId` إذا حُذف الصندوق/المخزن المربوط سابقاً.
  - `SalesViewModel.java`: التحقق في `resolveValidStoreIdSync` من وجود `candidateStoreId` فعلياً في جدول `stores`.
  - `values/strings.xml`, `values-ar/strings.xml`, `values-night/colors.xml`: إضافة `err_no_voucher_permission`, `err_invalid_exchange_rate`, ترجمة `warning_accountant_only` للإنجليزية، وتحسين تباين `alert_red_*` بالوضع الداكن.

#### 50. `2026-12-19` — المراجعة المعمارية والأمنية الشاملة وإصدار خطة الإصلاح
- **المخرجات المرفقة:**
  - `SAFI_PRO_FULL_AUDIT_2026-12-19.md` (تقرير التدقيق الشامل: قلب الأستاذ، المزامنة، الأمان، المنطق، الأداء، والنواقص).
  - `SAFI_PRO_FIX_PLAN_2026-12-19.md` (خطة الإصلاح المرتبة `P0` ← `P3` وخطة دفعات Commits).

---

## 6. نقطة الانطلاق التالية (Next Up)

1. **استكمال hashes في القسم 5 محلياً:** `git log --oneline fca55f8..HEAD` وحذف ملفات المخلفات (`.audit_backups/`, `apply_fixes_*.py`, `patch_*.py`, `split_audit.py`, `audit_missing_snippets.txt`, `Compilation`, `Task`).
2. **تطبيق الدفعة العاجلة `P0` (الأمان وعزل البيانات والمزامنة):** وفق `SAFI_PRO_FIX_PLAN_2026-12-19.md` قبل أي إطلاق أو اختبار متعدد الأجهزة.
3. **تطبيق `P1` (النواة المحاسبية والمستوى 4 والمرتجعات والعملات والطباعة)** ثم **`P2` (`G.2` + `G.3`)** ثم **`P3` (Phases D & E)**.


#### P1-1 — تهيئة أوراق المستوى الرابع
- زُرعت الحسابات التشغيلية الناقصة (3102 و4201 و5204-5206) وأُنشئت لها أوراق posting من الرتبة الرابعة `is_leaf=1` بعد تهيئة الشجرة؛ عُدّل إنشاء الحسابات النظامية والمصروفات لمنع إنشاء أوراق رتبة ثالثة.
- نُقل تشغيل تهيئة الشجرة الجديدة إلى مسار إنشاء قاعدة البيانات، وأزيلت المصالحة غير المتزامنة من `onOpen`. لا يعيد الإصلاح كتابة `journal_entry_lines.account_id`، ويرفض تهيئة مجموعة مرتبطة بقيود تاريخية.
- أُضيف Room v6→v7 migration gate: لا يمسح بيانات ولا يغيّر دفتر الأستاذ؛ يرفض ترقية أي قاعدة v6، ويجب مسح بيانات التطبيق التطويرية قبل أول تشغيل للإصدار الجديد. لا تمثل هذه السياسة ترقية إنتاجية.
- `SapAccountGuard` بقي يقصر "الحساب العام" على `level == 4 && isLeaf` ويستبعد حسابات الرقابة.
- مخططات Room 4/5/6 غير موجودة في خط الأساس (المتوفر 3.json فقط)؛ لن تُنشأ نسخ مخترعة. يتوقع توليد 7.json من Room annotation processor عند نجاح البناء.
- الترقيم الفريد لأرقام المستندات عبر الموظفين مطلب مستقل؛ هذا السكريبت لا يغيّر `invoiceNumber` أو `voucherNumber` أو أرقام المنتجات.

---

## 7. تسليم 26 ديسمبر 2026 — ما بعد P1-1

آخر تدوين في هذا الملف كان `051aade` بتاريخ 19 ديسمبر. يغطي هذا الاستدراك **128 كوميتًا** حتى `4f00248`، ويستكمل طلب القسم السادس بحصر 45 كوميتًا أقدم بعد `fca55f8` حتى `051aade` شاملة. يظل سجل المرحلة الأولى محفوظًا دون تعديل.

- [الفهرس الزمني الكامل مع روابط الفروق وحالات الملفات](HANDOVER_HISTORY_2026-12-26.md)
- [تسليم Firebase حتى 2c30022 وإعداد IAM](https://github.com/salah22ad/safi-firebase/blob/main/HANDOVER.md)

### 7.1 ما تغير في التطبيق

| المراجع | التغييرات وأثرها |
|---|---|
| `ecdab53` – `5f26dae` | عزل دفتر الأستاذ، وتحديث تسوية الفاتورة عند عكس سند السداد في معاملة واحدة. توحيد مسار الفواتير والمرتجعات، وتعديل شيتات السندات والأصناف وتقرير Z والأرصدة والصلاحيات والتصدير وتعارض الرموز. |
| `67ff1f9` – `442c995` | تنظيف الملفات والمكتبات، تحديث R8 وGradle والتخزين المؤقت في CI، معالجة ListenableFuture وإدارة التنفيذ والذاكرة، تصدير مخطط Room 7 وإضافة اختبارات الترحيل والأرصدة. ربط التقارير المالية وإصلاح الخروج الصامت عند التشغيل. |
| `41d43c9` – `3f9d96a` | تطوير التفقيط متعدد اللغات واستعادة NotificationHelper وبناء شاشات التقارير بالمكونات المشتركة وربط بطاقات التقارير السبعة عشر بصفحات التفاصيل. |
| `debc209` – `e88411b` | تحديث المزامنة السحابية وكيانات G.1 وواجهات DAO وترحيل Room 8 وتصدير مخططه. إضافات مصادقة الموظف ووثيقة إغلاق السنة ووحدة العملة الفرعية. |
| `ab00cec` – `57cca69` | توجيه لوحة التحكم ومعاينة المستندات واختيار A4/A5 وتنسيق الفواتير والمرتجعات والسندات وتوطين اتجاه PDF والتذييل وإعداد الطباعة الحرارية وقواعد تصغير Firebase Auth. |
| `d1b0b6a` – `8b2ac7d` | تطوير ترقيم المستندات حسب النوع والسنة ورمز الموظف والتسلسل، وفهرس التفرد وحقل employee_code، وتصحيح ترقيم السند المقابل وحفظ التفضيلات وعزل البيانات وضوابط الحسابات. |
| `490a7b7` – `4b200e0` | ربط التقارير التنفيذية ببيانات Room ولوحة البداية وتحسين عرض الأرباح والضريبة وميزان المراجعة واليومية وكشوف الحساب. بطاقة الصنف تدعم التصفية بالمخزن والصفحات. توحيد PDF والترويسات والتذييل والأعمدة وQR والمشاركة وإعدادات الطباعة. |
| `8142f42` – `c5176f1` | قارئ باركود مدمج وصلاحية الكاميرا وربطه بزر رأس الفاتورة وتحرير الأصناف. إصلاح استعادة إعداد العملة بعد التحقق واكتشاف عملة البلد دون الاعتماد الكامل على خدمات Google. |
| `be2361b` – `480a2c1` | حدود استخدام الضيف وترقية الحساب ونقل البيانات أو تفريغها حسب القرار. ضبط احتساب السندات الداخلية وحدود الموظفين حسب الدور وتشخيص الاستخدام، وإصلاح استعلامات الملكية وتوجيه البطاقات ومعالجة أخطاء بناء محرك المرتجعات. |
| `ebd00c6` – `cb57a66` | استكمال التسلسل لكل موظف وضوابط أوراق الترحيل للمستويين 3 و4 وصافي العملية الصفري، وتفعيل PRO وضبط R8 وGradle. إظهار الباقي متعدد العملات بالفواتير والطباعة واليومية والوردية، وتحسين استعلامات DAO وترقية الضيف وتنبيهات الوحدات. تحديث الإصدار إلى 1.0.1 (2). |
| `ef5f4d4` – `844a630` | ربط وظائف الموظفين وعكس القيود وإغلاق السنة، وإصلاح الأنواع وتصدير مخططي Room 9 و10. إضافة CashShift وحارس الوردية وشيت الفتح ومحرك التسوية وتصحيح ثابت الحساب الوسيط وإدراج أسطر القيد. يتضمن 844a630 أيضًا نسخًا احتياطية خارج مسار التشغيل. |
| `1881ec8` – `4f00248` | توحيد طلب تسجيل الدخول مع Firebase وإرسال حقول جهاز قابلة للتسلسل واستعادة العضوية والصلاحيات، وتمييز أخطاء الدالة والتوقيع عن أخطاء Firebase Auth في واجهة الدخول العربية والإنجليزية. |

### 7.2 الحساب الوسيط الاختياري عند الإغلاق

قرار المالك للكاشير ومندوب المبيعات ومندوب المشتريات ممن لديهم عهدة نقدية هو احترام إعداد الموظف في كل عملية إغلاق. يُضبط `FIN_TRANSIT_SHIFT_CLOSE` في `UserEditorBottomSheet` ويُحفظ باسم `useTransitAccountOnShiftClose` في `User` وينتقل ضمن صلاحيات العضوية عبر `CloudEmployeeRepository`. القيمة الافتراضية معطلة.

| الإعداد | حركة المبلغ الفعلي بعد الجرد | حالة الوردية |
|---|---|---|
| مفعّل | من صندوق الموظف إلى **110199 نقدية تحت التسليم**. عند اعتماد المحاسب أو المدير ينتقل المستلم إلى **110101 الخزينة الرئيسية** وتُعالج فروقات الاستلام. | `PENDING_HANDOVER` حتى الاعتماد |
| معطّل | تحويل مباشر من صندوق الموظف إلى **110101** دون المرور بحساب وسيط. | `CLOSED` بعد التسوية |

يحتوي `ShiftAccountingHelper` على مساري `closeShiftWithSettlementSync` و`approveShiftHandoverSync`. لم نعثر في مصادر التطبيق على استدعاء لهما أو لحارس `ShiftGuard.ensureOpenShift` من شاشات التشغيل. لا يكفي وجود المحرك لإثبات اكتمال الدورة للأدوار الثلاثة. قبل التفعيل يجب منع تصفير الصندوق عند غياب حساب الخزينة أو مطابقته لحساب الموظف في المسار المباشر، واختبار عدم تكرار الترحيل عند إعادة المزامنة.

### 7.3 نتيجة التشغيل وما بقي للنقاش

- أكد المالك ظهور الشركة في Firestore وحفظ الموظف ثم نجاح تسجيل الدخول والمزامنة بعد إسناد صلاحية التوقيع. تفاصيل اختبارات المحاكيات وإصلاح IAM في سجل Firebase. لم يُنفّذ بناء Android جديد خلال استدراك التوثيق.
- ظهر تكرار الصندوق الرئيسي في شيت الدفع. يجلب `SalesViewModel.getBoxes` جميع الصناديق ويولّد `MultiPaymentBottomSheetFragment` خيارًا لكل زوج صندوق وعملة. يلزم مقارنة المعرّفات المحلية والسحابية قبل المعالجة. لا يُحذف صندوق اعتمادًا على الاسم وحده.
- المطلوب لاحقًا صندوق واحد متعدد العملات لكل كاشير مع الحفاظ على شيت الاستلام والمصارفة التلقائية بالعملة الرئيسية وحفظ تفاصيل العملات الأصلية، وفتح الوردية عند أول عملية تتطلبها وإدخال العهدة لكل عملة. عند الإغلاق تبدأ عدادات الوردية التالية من الصفر وتبقى الحركات التاريخية محفوظة.
- مقترح حركة اليوم للكاشير وأمين المخزن ومندوب المبيعات يستخدم تصميم الشاشات والتقارير الحالي مع فصل اليوم عن الوردية وتقييد البيانات حسب الدور. لم تُنفذ هذه التغييرات ضمن هذه الدفعة.

### 7.4 متابعة التدوين

أُضيف فهرس التاريخ وملف `AGENTS.md` لكل مستودع. يُضاف مع كل تعديل مدخل مؤرخ يذكر السبب والملفات والأثر ونتيجة التحقق وما بقي للنشر أو الترحيل. عند تعديل Firebase يُحدّث سجله ويُربط هنا. جرى التحقق من مطابقة المراجع لسجل Git. هذه الدفعة توثيقية فقط ولا تتطلب تحديث التطبيق أو نشر Firebase.

### 2026-12-26 — 01 Stabilize seeded drawer and currency IDs

توحيد معرّفات التهيئة الجديدة ومنع رفع مرجعيات الصناديق والعملات من جهاز الموظف وحذف الصناديق المتشابهة بالاسم. لا ترحيل تلقائي للأرصدة القديمة.

الملفات: AppDatabase.java CloudSyncEngine.java CountryCurrencyResolver.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 02 Provision a dedicated cashier account and drawer

ينشئ محرر المستخدم صندوقًا وحسابًا بعملة المنشأة للكاشير داخل معاملة ويعيد استخدامهما عند التعديل. يتطلب ربط الكاشير السابق إعادة حفظه ومزامنة المدير. إنشاء الصندوق محلي يسبق نتيجة الحفظ السحابي.

الملفات: UserEditorBottomSheet.java DrawerPolicy.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 03 Scope drawer selection and sync to assigned cashiers

قصر قوائم البيع والسندات والورديات على صندوق الكاشير المرتبط. يجب تحديث عضويات الكاشير القديمة قبل نشر قواعد المرحلة 03 في safi-firebase. لا تغيير للقيود.

الملفات: CloudSyncEngine.java InvoiceReturnBottomSheet.java SalesViewModel.java BoxesBanksBottomSheet.java CashTransferBottomSheet.java QuickExpenseBottomSheet.java QuickVoucherBottomSheet.java ShiftClosingBottomSheet.java ShiftOpeningBottomSheet.java VoucherActivity.java DrawerPolicy.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 04 Require a shift and count opening cash by currency

ربط الفتح بالفواتير والمرتجعات والسندات والمصروفات. تجمع العهدة بأسعارها وتحفظ التفاصيل بالملاحظات ويشترط تحويلها مسبقًا. منع تكرار الفتح محليًا فقط.

الملفات: InvoiceFragment.java InvoiceReturnBottomSheet.java QuickExpenseBottomSheet.java QuickVoucherBottomSheet.java ShiftOpeningBottomSheet.java VoucherActivity.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 05 Keep split payments and lock cashier FX rates

تثبيت سعر الصرف للكاشير واستبعاد تكرار زوج الصندوق والعملة بالمعرّف ضمن شيت الدفعات دون تغيير معادلة التحويل أو دمج سجلات تاريخية.

الملفات: MultiPaymentBottomSheetFragment.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 06 Persist shift references on financial and stock postings

ترحيل Room من 10 إلى 11 بإضافة حقول اختيارية للفواتير والسندات وحركات المخزون. يحفظ المحرك الوردية النشطة وينقل معرّفها في المزامنة مع ترك التاريخ السابق دون تخمين.

الملفات: AccountingEngine.java AppDatabase.java InvoiceHeader.java StockMovement.java Voucher.java CloudSyncEngine.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 07 Settle open shifts through cash or transit with atomic guards

اعتماد معرّف الوردية في الملخص وترحيل المبلغ الفعلي عبر 110199 أو الخزينة. منع التسوية المكررة والرصيد المتغير والحسابات الناقصة. يلزم اختبار قيود المنظومة على جهاز تجريبي قبل التشغيل.

الملفات: ShiftAccountingHelper.java ShiftDao.java ShiftClosingBottomSheet.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 08 Show role-specific home actions and hide company-wide panels

تخصيص اختصارات الكاشير وأمين المخزن والمندوب وإخفاء الرسوم والأرباح العامة. أرفق مخطط 11 المولد بعد نجاح ترجمة المرحلة 07 في نسخة بناء مؤقتة باستخدام JDK 21.

الملفات: 11.json MainActivity.java content_dashboard_enhanced.xml. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 09 Add cashier daily and open-shift movement reports

بطاقات تقرير الموظف حسب يوم أو وردية بمعرّف صاحب الجلسة، مع المبيعات والمرتجعات والآجل والسندات وPDF والطباعة الحرارية. قراءة محلية بلا ترحيل.

الملفات: MainActivity.java DailyMovementSheet.java strings.xml strings.xml. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 10 Add warehouse operator movement by item and direction

عرض الوارد والصادر لكل صنف ونوع حركة دون جمع وحدات مختلفة مع تقييد المستخدم والمخزن المعيّن. تفعيل التمرير للتقارير الطويلة.

الملفات: MainActivity.java DailyMovementSheet.java sheet_daily_movements.xml. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 11 Add representative sales and collections per customer

تخصيص حركة المندوب بالمبيعات الصافية حسب العميل والتحصيلات المستقلة مع استبعاد عكس القبض وتجنب احتساب دفعات الفواتير كتحصيل مستقل.

الملفات: MainActivity.java DailyMovementSheet.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 12 Monitor shifts and reserve handovers before approval

متابعة الوردية للمدير والمحاسب واعتماد مبلغ الاستلام وربط التزامن بالتعديل. الحجز يتطلب اتصالًا في الحساب السحابي وعند فشل الحفظ بعد الحجز تعاد المحاولة من الجهاز نفسه. يتطلب نشر قواعد 12 من safi-firebase. نجحت ترجمة Java في النسخة المؤقتة.

الملفات: ShiftDao.java CloudSyncEngine.java ShiftSync.java MainActivity.java HandoverSheet.java ShiftOpeningBottomSheet.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 13 Validate shift flows and reconcile approval and role reports

استكمال حواجز الترحيل وإعادة بناء أرصدة قيود الوردية وقراءة اعتماد المدير على جهاز الموظف دون تكرار القيد. دعم عهدة المندوبين الاختيارية وحركة المشتريات وتقرير X للمفتوحة وZ للمغلقة حسب يوم الإغلاق من المستندات المرتبطة. نجح assembleDebug واختبارات ShiftFlowTest الثلاثة في نسخة مؤقتة مع JDK 21 وتوقيع تجريبي محلي بدل مسار Windows. نجح 36 من 44، والإخفاقات الثمانية مطابقة لأسماء إخفاقات db96792. نجح فحص SQLite لترقية 10 إلى 11 لثلاثة جداول بسجلات تجريبية. نجحت اختبارات المحاكي في safi-firebase عند 8b7d791. يلزم نشر قواعده وتحديث التطبيق وإعادة حفظ الكاشير القديم من الإدارة. لا دمج تلقائي للصناديق القديمة. العهدة تتطلب رصيدًا مطابقًا مسبقًا والجرد الختامي بالأساسية. حجز الاعتماد سحابي، ومنع ازدواج فتح الوردية محلي فقط. لم يجر اختبار هاتفين أو انقطاع الشبكة الفعلي أو الطباعة. تقرير Z محسوب وقت العرض وليس لقطة ثابتة.

الملفات: AccountingEngine.java CloudSyncEngine.java ShiftSync.java MainActivity.java DailyMovementSheet.java MultiPaymentBottomSheetFragment.java SalesViewModel.java UserEditorBottomSheet.java QuickVoucherBottomSheet.java ShiftClosingBottomSheet.java ShiftOpeningBottomSheet.java DrawerPolicy.java EmployeeAuthHelper.java RoleManager.java strings.xml strings.xml ShiftFlowTest.java. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 14 Seed reference data only when creating a company

كان إنشاء ملف Room يولد الحسابات والصندوق والمخزن والعملة عند كل تثبيت، وقد تضيف الاستعادة الدولار تلقائيا. أصبح فتح الملف فارغا، وتنفذ تهيئة الشركة عند حفظ المعالج في معاملة واحدة بمعرف مخزن مطابق للسحابة. يعتمد الدخول القديم والموظف على استيراد المراجع أولا ويؤجل التخزين عند تعذر التحقق من حساب جديد. لا ينشئ محرك الترحيل مخزنا بديلا. بعد موافقة الضيف على الاستبدال يكتمل التفريغ قبل الدخول. لا حذف للمستندات السحابية. أصلحت ترجمة اختبارات Android وأضفت CompanyBootstrapTest. نجح assembleDebug وترجمة اختبارات Android في نسخة JDK 21 بمفتاح اختبار مؤقت. 36 من 44 وحدة ناجحة ونفس الإخفاقات الثمانية السابقة. لا يوجد جهاز لتشغيل اختبارات Android. يلزم تحديث التطبيق فقط دون تغيير مخطط أو قواعد.

الملفات: AccountingEngineBalanceTest.java CompanyBootstrapTest.java DatabaseMigrationTest.java AccountingEngine.java AppDatabase.java CloudAuthRepository.java CloudSyncEngine.java LoginActivity.java OnboardingBottomSheet.java CountryCurrencyResolver.java strings.xml strings.xml. فحص الفروق النصية ناجح. تُجمع نتائج اختبارات التكامل في المرحلة 13.

### 2026-12-26 — 15 Make employee aggregates compatible with Android SQLite

أدى HAVING دون تجميع إلى انهيار حركة الكاشير والمشتريات. التجميع بمعرف الموظف يعيد صفا للمستخدم عند وجود حركة فقط. تحقق SQLite من المبيعات والمرتجع وعزل موظفين وفترة خالية ونطاق الوردية. لا تعديل للبيانات. يثبت مع تحديث التطبيق.

الملفات: DailyMovementSheet.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 16 Assign unique employee codes and confirm cloud registration

تسبب إرسال EMP للجميع وتجاهل CONFLICT_CODE في إظهار نجاح محلي بلا فهرس دخول. أصبح التطبيق يختار ثلاثة أحرف ويتحقق محليا ويعيد المحاولة عند تعارض الحجز السحابي، ويشترط تأكيد الحفظ للحساب المسجل ويحدث كلمة المرور سحابيا قبل اعتمادها محليا. تصحيح اسم الصندوق عند غياب الرمز. نجح بناء Debug المؤقت واختبار ثلاثة أدوار في محاكيات safi-firebase b3b14a3. يلزم إعادة حفظ الموظفين المحليين المتأثرين بعد التحديث. لم يختبر هاتف حقيقي ولم تتغير الدوال.

الملفات: CloudEmployeeRepository.java ResetPasswordBottomSheet.java UserEditorBottomSheet.java ShiftOpeningBottomSheet.java DrawerPolicy.java EmployeeCodeHelper.java strings.xml strings.xml. فحص الفروق النصية ناجح.

### 2026-12-26 — 17 Restore dashboard charts with personal activity by role

أعدنا بطاقة الملخص والمخطط وفلاتر اليوم والأسبوع والشهر بنفس تصميم الشاشة. تقارن بيانات الموظف بين المبيعات أو المشتريات والمرتجعات، ولأمين المخزن عدد حركات الوارد والصادر بمخزنه. لا يعرض ربح المنشأة للموظف. نجح assembleDebug في نسخة البناء المؤقتة دون اختبار عرض هاتف. لا يتطلب تغييرا سحابيا أو ترحيلا.

الملفات: DashboardDao.java MainActivity.java MainViewModel.java StaffReports.java content_dashboard_enhanced.xml strings.xml strings.xml. فحص الفروق النصية ناجح.

### 2026-12-26 — 18 Route staff through the standard reports catalog

أصبح زر التقارير وبطاقة الموظف يفتحان ReportsActivity بالبحث والفترة والبطاقات الحالية. تقييد التصنيفات والملخص والبيانات حسب الدور والمستخدم والمخزن مع بطاقتي X وZ عند تفعيل الوردية. معالجة خطأ SQLite داخل التفاصيل واحترام إذن التصدير. نجح assembleDebug في نسخة مؤقتة. لم يختبر على الجهاز. لا ترحيل.

الملفات: DailyMovementSheet.java ReportListFragment.java ReportsActivity.java ReportsViewModel.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 19 Record confirmed opening floats and reconcile restricted drawers

العهدة في صندوق موظف مخصص فارغ تتطلب تأكيد استلامها من الخزينة. ينفذ قيد SHIFT_FLOAT مدين للصندوق ودائن للخزينة في معاملة الافتتاح ويعاد احتسابه بالمزامنة. لا تكرار عند تطابق الرصيد الممول ويمنع استبدال رصيد غير صفري. الإغلاق المباشر لا يتطلب تنزيل صندوق الخزينة على جهاز الكاشير. التأكيد إقرار بالاستلام ولا يتحقق من كفاية رصيد الخزينة البعيد وقد يظهر رصيد سالب حتى تسجيل التمويل. يلزم تحديث أجهزة الإدارة والموظفين. نجح بناء Debug المؤقت وترجمة اختبارات الجهاز ونجح 38 من 46 اختبار وحدة بما فيها اختبارا الصلاحيات والرموز. تطابق فشل الثمانية مع النسخة الأصلية. أضيف اختبار تحويل 5000 وإعادته عند الإغلاق. لم يتوفر هاتف لتشغيله.

الملفات: CompanyBootstrapTest.java AccountingEngine.java ShiftAccountingHelper.java ShiftOpeningBottomSheet.java strings.xml strings.xml StaffPolicyTest.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 20 Reset personal charts with open shift changes

كانت الرسوم تقرأ كل حركات اليوم. تقرأ الرئيسية الآن حركة الوردية المفتوحة فقط عند اشتراطها وتراقب تغيرها عبر Room. تظل التقارير التاريخية مستقلة. اختبر tests/ledger_reports.py استعلام التطبيق على مخطط 11 مع موظفين وتسليم معلق وإغلاق ووردية ثانية. نجح SQLite. لم يختبر هاتف. لا ترحيل.

الملفات: DashboardDao.java ShiftDao.java MainActivity.java MainViewModel.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 21 Reconcile the chart of accounts from balanced journal lines

اعتمد الدليل على الرصيد المخزن فقط، وتحدثت ذمم الأطراف بمسارات مختلفة. يحسب الدليل صافي السطور المترحلة وعكسها مع تصعيده حسب طبيعة كل مستوى. توحيد تحديث ذمم الشركاء والموظفين عند ترحيل القيد ومنع الترحيل على حساب طرف آخر عند غياب الرابط. التحقق من التوازن واستيراد الرأس والسطور ذريًا. نجح بناء Debug وترجمة اختبارات الجهاز. نجحت مطابقة مجموعتي المدين والدائن 6740.25 ومجاميع الأطراف والعكس على SQLite في tests/ledger_reports.py. 38 من 46 وحدة ناجحة، الإخفاقات القديمة باقية. لا تعديل تاريخي أو ترحيل مخطط. يحتاج جهاز الإدارة مزامنة القيود كاملة.

الملفات: AccountingEngine.java ShiftAccountingHelper.java AccountDao.java JournalDao.java CloudSyncEngine.java AccountsViewModel.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 22 Open read-only journal details for the active shift

تفتح بطاقة X شاشة قيود اليومية الأصلية مباشرة وتشمل السطور المدينة والدائنة والعهدة والفواتير والسندات المرتبطة بمعرف الوردية حتى بعد منتصف الليل. منع العكس وتقييد التصدير وصلاحية الكاشير باستثناء التكلفة. نجح اختبار عزل القيود ونجح بناء Debug وترجمة اختبارات الجهاز. لا ترحيل. يعتمد العرض على مستندات الجهاز المزامنة.

الملفات: JournalDao.java JournalEntriesActivity.java ReportListFragment.java activity_journal_entries.xml strings.xml strings.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 23 Open recent activities in a dedicated searchable history

ربط عرض الكل بسجل جميع النشاطات من نفس استعلامات وبطاقات ومعاينات الرئيسية دون حد العشر أو تاريخ الإغلاق. نجح بناء Debug واختبار SQL لأكثر من 50 مستنداً وبقيت 8 إخفاقات سابقة. لم يختبر على هاتف.

الملفات: AndroidManifest.xml AllMovementsActivity.java MainActivity.java MainViewModel.java activity_all_movements.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 24 Filter all activities by document kind

أضيفت فلاتر الكل والمبيعات والمشتريات والسندات والمرتجعات مع البحث. يعتمد التصنيف على نوع المستند مع الحفاظ على المظهر والمعاينة. اختبار الجهاز معلق.

الملفات: AllMovementsActivity.java MainViewModel.java activity_all_movements.xml. فحص الفروق النصية ناجح.

### 2026-12-26 — 25 Show staff operations and management reports in the executive viewer

استبدلت بطاقات الملخص الفرعية بتقارير تنفيذية للفترة مع مستندات الموظف وتفاصيل المخزن والورديات والتسليمات ونشاط المستخدمين، والنقر على الوردية يعرض قيودها للقراءة. مصدر النشاط المستندات المتاحة وسجل التدقيق المحلي، ولا تعديلات على الترحيل. نجحت اختبارات SQL بما فيها العزل والسند المعكوس، وبناء Debug مع فلاتر المرحلة 24، وبقيت 8 اختبارات سابقة فاشلة من 46. لا ترحيل. اختبار الجهاز والتصدير معلق.

الملفات: DailyMovementSheet.java ReportListFragment.java ExecutiveFinancialReportActivity.java ExecutiveGroupViewBinder.java ExecutiveReportModels.java OperationsReport.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 26 Restore personal shift history and scoped journal lines

بعد 4804a96 أصبح الموظف يستعيد الورديات المنتهية والقيود بحسب معرفه مع مؤشر مستقل. لا يستأنف وردية مفتوحة من جهاز آخر ولا يعيد احتساب دفتر المنشأة من نطاق جزئي. البناء ناجح و38 من 46 اختباراً كما في الأساس. يرتبط بـ safi-firebase 35d681e، يجب نشر فهارس Firestore وانتظار جاهزيتها. لم يختبر على الإنتاج.

الملفات: CloudSyncEngine.java ShiftSync.java SyncScopeHelper.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 27 Preserve scoped operations when printing and sharing

كان مولد PDF يعيد طلب تقرير مالي افتراضي، فصار يستخدم بيانات تقرير الموظف المقيد نفسها في التصدير دون نسب دخل أو عملة للأعداد. لا أثر على الأرصدة أو المزامنة، التحقق المرئي والطباعة الفعلية معلقان.

الملفات: ExecutiveFinancialReportActivity.java ExecutiveReportModels.java ExecutiveReportsLiveBinder.java OperationsReport.java PdfReportDesign.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 28 Display shortage quantities in each configured alert unit

كان تقرير النواقص يعرض ريالاً ويتجاهل وحدة التنبيه. تتم المقارنة بالأساس كما كانت، وتحويل الرصيد والحد بعد جمع المخازن وعرض الوحدة في الشاشة والتصدير. لا تتغير حركة المخزون أو قيمته. تزامن minStockAlertUnitId عند حفظ الصنف، والقديم يعود للأساس إذا تعذر تحديد الوحدة، ويلزم إعادة حفظه من الجهاز الأصلي لنقل الوحدة. نجحت اختبارات SQL للوحدتين والكسور والمعامل غير الصالح والتوريد وبناء Debug مع المرحلة 27. إخفاقات 8 من 46 مطابقة للأساس. لم يختبر الهاتف والطباعة.

الملفات: ReportsDao.java CloudSyncEngine.java ReportsViewModel.java ExecutiveGroupViewBinder.java ExecutiveReportModels.java ExecutiveReportsLiveBinder.java PdfReportDesign.java strings_reports_executive.xml strings_reports_executive.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 29 Test activity categories and respect hidden amounts

كانت نتائج البحث تكشف مطابقة المبلغ المخفي، فأصبح البحث يحترم الخصوصية مع تمييز أنواع المستندات الستة. لا أثر على الأرصدة أو المزامنة. نجح بناء Debug بتوقيع محلي وتجميع اختبارات Android واختبارات الفلاتر والورديات والصلاحيات واختبارات SQL. المجموعة العامة 39 ناجحة من 47 والثمانية نفسها فاشلة قبل التعديلات. لم يختبر على جهاز. تتطلب المرحلة 26 فهارس 35d681e قبل التحديث.

الملفات: ActivityFilter.java AllMovementsActivity.java ActivityFilterTest.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 30 Align staff reports, numeric search and shift validation

استعادة نطاق مخزن الموظف والتحصيل المستقل للمندوب ومنع الرموز المحجوزة منذ أول حفظ وتوحيد مقارنة العهدة والبحث الرقمي. اليوم للوردية والأسبوع والشهر للتاريخ. نجحت اختبارات SQL للنطاق والتحصيل؛ اختبارات JVM ضمن الدفعة التالية. لا ترحيل.

الملفات: ShiftAccountingHelper.java CloudEmployeeRepository.java ShiftSync.java ActivityFilter.java MainViewModel.java ReportsViewModel.java ExecutiveReportsLiveBinder.java OperationsReport.java EmployeeCodeHelper.java ActivityFilterTest.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 31 Use environment signing and align the Android Firebase mirrors

أزيل التوقيع الثابت واستبدال النصوص في CI، ويستخدم Debug المحلي مفتاح Android المعتاد وCI متغيرات SIGNING_*. نُظفت قواعد R8 المتكررة وحُفظت حقول CashShift، وطابقت نسخة القواعد والفهارس مستودع safi-firebase عند 35d681e. إعداد Gradle وتجميع Java ناجحان. لا نشر للقواعد من التطبيق ولا تغيير لهويته أو بياناته، يلزم تدقيق مفاتيح التوقيع خارج Git واختبار Release.

الملفات: Build Debug & Signed APK & AAB.yml Build Signed APK & AAB.yml build.gradle.kts proguard-rules.pro firestore.indexes.json firestore.rules. فحص الفروق النصية ناجح.

### 2026-12-26 — 32 Isolate invalid journals and align personal sync scope

عزل معرف المستند غير المتزن محلياً في journal_rejections قبل تقدم المؤشر مع إبقاء فشل الشبكة والحساب المفقود قابلين للإعادة. التصحيح السحابي يلزمه serverUpdatedAt وإشارة journalVer. توحيد المنارة والسحب الشخصي، وتقييد إعادة المطابقة بتغير البيانات المؤثرة، وتمكين رفع المخازن لمحرر المخزون. نجح Debug وبقيت 8 إخفاقات الأساس من 48. لم تختبر مزامنة الإنتاج.

الملفات: CloudSyncEngine.java SyncScopeHelper.java. فحص الفروق النصية ناجح.

### 2026-12-26 — 33 Guard atomic vouchers, seed document numbers and correct stock costs

منع سند بلا طرف أو قيمة، وتطبيع عملة الدفعة المفردة، وتحديد آخر رقم فعلي محلي وعزل السنة والموظف. استعادة تكلفة البيع من الحركة ومعالجة متوسط مرتجع الشراء عبر المخازن وتطبيق إعداد السالب. العد المحلي يستبعد السند التابع ويشمل الإغلاق والتحويل والجرد. نجح SQL للترقيم والعد؛ البناء قبل حارس السالب ناجح، اختبار الجهاز والعداد السحابي والتزامن غير المتصل بين جهازين غير محسومين.

الملفات: AccountingEngine.java JournalDao.java SequenceDao.java ShiftDao.java VoucherDao.java UsageLimitGuard.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 34 Derive reversal status from immutable journals and batch cash replay

بدلاً من محاولة تحديث قيد سحابي مغلق يرسل العكس كقيد مستقل ويستنتج حالة الأصل محلياً بعد السحب. تطابق العكس المؤكد بإشارة الأصل، واستبدلت قراءات N+1 للسطور بتحميل دفعي. تحقق SQL للعكس وتكرار التنفيذ وبناء Debug، بقيت 8 إخفاقات سابقة. اختبار جهازين وإصلاح البيانات القديمة غير المتزنة غير منفذين.

الملفات: AccountingEngine.java JournalDao.java CloudSyncEngine.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 35 Count shift currencies at closing and preserve the converted total

كانت شاشة الإغلاق تطلب رقماً واحداً. أضيف عد العملات للوردية ذات الصندوق الأساسي مع سعر ومعادل ومجموع، وتسجيل التفصيل ضمن ملاحظات الوردية المنقولة والتقرير والطباعة. منع تعديل العد بعد الترحيل. لا إنشاء لرصيد ثان للعملة المصروفة تلقائياً. نجح تجميع الشاشة واختبار SQL للتقارير، الاختبار على جهاز وطابعة معلق.

الملفات: ShiftAccountingHelper.java OperationsReport.java ShiftClosingBottomSheet.java sheet_shift_closing.xml. فحص الفروق النصية ناجح.

### 2026-12-26 — 36 Index shift joins and validate supported Room upgrades

أضيفت فهارس shift_id ومرجع القيد في Room 12، وinvoice_id مفهرس فعلاً. اختبرت SQL الفعلي للترقيات 7 و8 و9 و10 و11 إلى 12 والتحقق من الأعمدة والفهارس وبقاء التسلسل. ترقية تلقائية ولا مسح. تجميع اختبار Android ناجح دون تشغيل على هاتف. بوابة 6 إلى 7 التطويرية السابقة ما زالت غير مدعومة.

الملفات: 12.json DatabaseMigrationTest.java AppDatabase.java InvoiceHeader.java JournalEntry.java StockMovement.java Voucher.java upgrade_sql.py. فحص الفروق النصية ناجح.

### 2026-12-26 — 37 Repair JVM test fixtures and restrict general-account vouchers to leaf level four

اختبارات قديمة تشير لإصدارات 4–8 وموقع منارة سابق ورقم تحقق EAN خاطئ وواجهات Android وهمية. حدثنا التوقعات مقابل البنية الحالية وأضفنا JSON للاختبارات وحمّلنا Handler عند الحاجة وحافظنا على TypeToken. منع اختيار حساب عام من المستوى الثالث في السندات. نجح بناء Debug وتجميع AndroidTest ومجموعة JVM كاملة في نسخة JDK 21. لا ترحيل. لم يختبر جهاز فعلي.

الملفات: build.gradle.kts proguard-rules.pro ImageMediaManager.java SapAccountGuard.java UnitConversionVerificationTest.java. فحص الفروق النصية ناجح.

### 2026-12-27 — 38 Keep local guests offline until Firebase anonymous authentication

يتوافق مع safi-firebase مرحلة 38، يبقى الضيف محلياً دون مصادقة مجهولة، فلا ترسل بيانات الجهاز بمعرف غير مصادق. طابقت القواعد ونُفذت اختبارات المحاكي. لا تغيير على حسابات المنشأة.

الملفات: CloudAuthRepository.java firestore.rules. فحص الفروق النصية ناجح.

### 2026-12-27 — 39 Scope staff navigation and dashboard to role and shift

تغيير أزرار الكاشير وأمين المخزن وفحص الوردية قبل الفتح وتحديث النشاط والرسم وإخفاء تقارير الإدارة حتى إضافة موظف. نجح بناء الاختبار واختبار JVM وSQL دون تشغيل جهاز.

الملفات: DashboardDao.java UserDao.java AllMovementsActivity.java MainActivity.java MainViewModel.java ReportListFragment.java strings_operations.xml strings_operations.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 40 Localize activity badges and show stock document context

ربط حركة المخزون باسم الصنف ورقم الفاتورة وإزالة المعرفات وعرض نوع الحركة بشارة مترجمة. نجح اختبار استعلامات مخطط 12.

الملفات: OperationsReport.java strings_operations.xml strings_operations.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 41 Refresh shifts and expose unmatched journals separately

إعادة قراءة تاريخ الورديات عند التحديث ومعالجة تواريخ الخادم دون انعكاس Java وعرض القيود غير المرتبطة خارج إجماليات الإغلاق بلا اعتماد تلقائي. نجح SQL وبناء أولي، يلزم تحقق جهازين.

الملفات: JournalDao.java ShiftDao.java CloudSyncEngine.java ShiftSync.java SyncScopeHelper.java HandoverSheet.java ExecutiveFinancialReportActivity.java OperationsReport.java. فحص الفروق النصية ناجح.

### 2026-12-27 — 42 Charge till shortages to employee and review by counter-entry

العجز عند الإغلاق والاستلام على حساب الموظف المرتبط حصرا، وعند غيابه يتوقف القيد. تحويل إداري بقيد مقابل دون إعادة كتابة التاريخ. اختبارات SQL لمبلغ 600 والتوازن وتكرار القرار ونجاح بناء debug. يتطلب مزامنة المالك ودخولا جديدا بعد نشر الدالة.

الملفات: ShiftAccountingHelper.java CloudEmployeeRepository.java DeviceSessionWatcher.java ShiftDao.java User.java HandoverSheet.java UserEditorBottomSheet.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 43 Persist staff ledger links and align statement status filters

ترقية 13 تحفظ الحساب عند استعادة الجلسة دون نسخ الرواتب للمحاسب. قصر السحب الوظيفي على المخوّلين وتوحيد حالات اليومية للميزان والكشف. نجح بناء الاختبارات وترقية قواعد 7 إلى 12 نحو 13.

الملفات: 13.json DatabaseMigrationTest.java AppDatabase.java CloudEmployeeRepository.java DeviceSessionWatcher.java JournalDao.java User.java SyncScopeHelper.java UnitConversionVerificationTest.java ledger_reports.py upgrade_sql.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 44 Show ledger turnover and distinguish settled accounts

إظهار المدين والدائن للحسابات والمجموعات وتمييز الحساب الخالي من الحركة وإتاحة إخفاء الفروع الصفرية. نجح البناء والاختبار والترقية واختبار الرصيد المسدد.

الملفات: AccountDao.java AccountsActivity.java AccountsTreeAdapter.java AccountsViewModel.java menu_accounts.xml strings_operations.xml strings_operations.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 45 Close voucher host, label audit actions and run SQL checks in CI

إغلاق غلاف السند عند إغلاق الشيت دون تكراره بعد التدوير، وإضافة ترجمة التحويل والجرد والعكس، وإدراج اختبار التقارير والترقيات في GitHub Actions. نجح بناء Debug واختبار JVM وترجمة اختبارات الأجهزة.

الملفات: ledger-regression.yml OperationsReport.java QuickVoucherBottomSheet.java VoucherActivity.java strings_operations.xml strings_operations.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 46 Record audit outcomes, test scope and field verification

توثيق المطابقة وقيود التحقق وخطوات اختبار عجز 600. نجح R8 للمرحلة 44 ونجحت اختبارات JVM للمرحلة 45.

الملفات: AUDIT_10_REVIEW_AR.md. فحص الفروق النصية ناجح.

### 2026-12-27 — 47 Post optional main cash opening during first setup

إظهار المعالج للمالك والضيف قبل الإكمال وتحديث القائمة بعده. إنشاء الرصيد بالعملة الأساسية داخل معاملة التهيئة بقيد مقابل رأس المال. إعادة فحص أهلية الصندوق محلياً قبل القيد، وتبقى التهيئة متاحة عند الفشل.

الملفات: AccountingEngine.java BoxDao.java MainActivity.java OnboardingBottomSheet.java sheet_onboarding.xml strings_opening.xml strings_opening.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 48 Show box cards first and lock completed opening balances

عرض الصناديق والبنوك ثم زر إضافة مطابق للعملات وبطاقة قابلة للإلغاء. إخفاء القلم وتعطيل النقر مع رصيد موجب أو سالب أو قيد افتتاحي سابق حتى لو صُرف بالكامل. توحيد القيد عند الإضافة والتعديل. نجح بناء Debug واختبارات JVM وترجمة اختبارات Android.

الملفات: BoxesBanksBottomSheet.java item_box_bank_row.xml sheet_boxes_banks.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 49 Subtract sales returns in financial statements and test three roles

تصحيح عرض إشارة مرتجعات المبيعات في الأرباح والميزانية مع إبقاء رصيد الدليل بطبيعته. نجحت سيناريوهات مدير وكاشير ومحاسب في SQLite واختبارات JVM وبناء Debug. لا تعديل للقيود القديمة.

الملفات: TrialBalanceRow.java ReportsViewModel.java ExecutiveReportsLiveBinder.java OpeningAndShiftTest.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 50 Require unused cash or bank account with zero balance, without age limits

اعتماد قرار المالك النهائي بلا مدة. حجب الافتتاحي عند وجود حركة ولو عاد الصافي صفراً. اختبار سند وفاتورة مسددة ووردية وتحويلين متعاكسين، وقبول حساب قديم غير مستخدم. نجح البناء والاختبار.

الملفات: BoxDao.java ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 51 Document manager, cashier and accountant acceptance tests

ثلاثة ملفات مستقلة تُنفّذ بالتتابع، تشمل الافتتاح والتقرير والتحصيل والعجز والميزانية. طابقت الأرقام سيناريوهات SQL. التجربة الفعلية على الأجهزة لم تنفذ.

الملفات: 01-manager.md 02-cashier.md 03-accountant.md. فحص الفروق النصية ناجح.

### 2026-12-27 — 52 Reset Android local storage on confirmed logout and block stale Room sessions

كان الخروج يمسح معرّفات الجلسة ويترك Room. بعد التحذير والتأكيد يحاول التطبيق تحرير الجهاز قبل إزالة البيانات عبر أندرويد، الذي يغلق العملية ويزيل التفضيلات وRoom وذاكرة Firestore المحلية. أقصى انتظار للتحرير خمس ثوان، ولا يضمن رفع السجلات غير المتزامنة. عند العثور على بيانات متبقية بدون جلسة أو سحب صلاحية الجهاز يمنع الدخول حتى تأكيد المسح. فحص SQL للجداول الـ22 والترقيات و51 اختبار JVM وبناء Debug ناجحة. اختبار Android مترجم فقط لعدم وجود جهاز. يلزم التحقق من إعادة الفتح بين شركتين وموظفين.

الملفات: LogoutIsolationTest.java CloudAuthRepository.java CloudSyncEngine.java LoginActivity.java MainActivity.java LocalSessionReset.java strings_reset.xml strings_reset.xml ledger_reports.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 53 Add edge-to-edge welcome and cover login initialization

شاشة ترحيب عند التشغيل بأيقونة التطبيق وأشرطة شفافة، وتبقى أثناء فحص بيانات الدخول. لا تغيير في الجلسة أو القيود أو السحابة. يلزم اختبار الإقلاع البارد على الهاتف بعد تثبيت التحديث.

الملفات: AndroidManifest.xml LoginActivity.java WelcomeActivity.java activity_welcome.xml welcome.xml welcome.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 54 Render Arabic receipts as ESC POS raster and align print settings

رسم العربية مع الأرقام بعرض 384 أو 576 نقطة على شرائح، وإلزام التذييل للحراري وتصميم PDF وإزالة مفتاحه ورسالة التحرير وتوحيد الختم وتقريب تسميات الخيارات. أضيف اختبار Android لحدود الشرائح. يتطلب فحص الورق طابعة فعلية. لا تغيير محاسبي أو سحابي.

الملفات: ThermalRasterTest.java PrintSettingsActivity.java PdfReportDesign.java ThermalPrinterManager.java activity_print_settings.xml include_pdf_design_settings.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 55 Discover and remember Bluetooth Wi-Fi and USB thermal printers

شيت موحد للاختيار عند أول طباعة وللتبديل من الإعدادات. حفظ الوجهة لكل اتصال وإكمال الطلب بعد الاختيار وإلغاء الإرسال عند الإغلاق. بلوتوث كلاسيكي، شبكة DNS-SD أو إدخال عنوان يدوي، وUSB فئة الطابعات بإذن النظام. إزالة اختيار أول جهاز والتحويل من USB للبلوتوث. نجح بناء Debug و51 اختبار وحدة وتجميع اختبارات Android في نسخة مؤقتة بتوقيع التطوير. لا جهاز موصول. يلزم تجربة الاختيار والإلغاء وإعادة الطباعة والعربية على الورق بمقاسيه. تحديث التطبيق فقط بلا تغيير محاسبي أو سحابي.

الملفات: AndroidManifest.xml SmartAccountantApp.java PrintSettingsActivity.java PrinterSheet.java ThermalPrinterManager.java UsbPrinter.java activity_print_settings.xml include_pdf_design_settings.xml item_thermal_printer.xml sheet_printers.xml printer.xml printer.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 56 Update launch copy, purchase glow and scrollable keyboard layouts

توحيد شفافية شريط الحالة وتعديل الترحيب وخلفية الشراء. تكييف ارتفاع الشيتات مع لوحة المفاتيح وتمرير اختيار الحساب والصنف تلقائيا بمكونات أندرويد. يلزم فحص الخط الكبير على الهاتف. لا تغيير للبيانات.

الملفات: ExpressiveBottomSheetDialogFragment.java bg_purchase_glow.xml activity_purchases.xml sheet_account_picker.xml sheet_product_picker.xml welcome.xml themes.xml themes.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 57 Reopen thermal picker on connection failure before sending

إظهار اختيار الطابعة عند تعذر الاتصال، ومنع إعادة إرسال مستند تلقائيا بعد بدء الكتابة لتفادي التكرار. تمرير خيارات الطابعة والورق عند تكبير الخط. يلزم اختبار جهاز ESC/POS.

الملفات: ThermalPrinterManager.java UsbPrinter.java activity_print_settings.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 58 Prefer posted customer and product prices in sales

خياران معطلان افتراضيا. الأولوية لسعر العميل ثم العام عند تفعيلهما ثم سعر الوحدة. مطابقة العملة والوحدة والمعامل واستبعاد الفاتورة الحالية والمحذوف والمرتجع والمسودة. عرض السعر في الشبكة والمحرر واستخدامه عند الإضافة والباركود قبل منع الخسارة. لا تعديل للقيود السابقة أو السحابة. نجح بناء Debug واختبارات الوحدة وتجميع اختبارات Android وست حالات SQLite. اختبار الجهاز والطابعة معلق.

الملفات: InvoiceDao.java ProductPickerBottomSheet.java SalesViewModel.java InvoiceSettingsActivity.java PrefsManager.java activity_invoice_settings.xml sheet_product_picker.xml price_history.xml price_history.xml price_history.py. فحص الفروق النصية ناجح.

### 2026-12-27 — 59 Fit invoice payment amounts at larger font scales

تعديل حقل المدفوع المشترك للشراء والبيع ليتسع رأسيا مع الخط وتصغير النص بحسب العرض مع السماح بتمرير القيم الطويلة دون تغيير القيمة. يلزم اختبار الهاتف.

الملفات: PaidAmountField.java fragment_invoice.xml. فحص الفروق النصية ناجح.

### 2026-12-27 — 60 Preview thermal raster before selecting or sending to a printer

عنوان مستقل للحراري ثم الاتصال وحجم الورق ومفتاح المعاينة قبل البحث. المعاينة معطلة افتراضيا وتقرأ شرائح الطباعة نفسها مع تأكيد أو إلغاء قبل الإرسال. إعادة اختيار الطابعة لا تعيد المعاينة. نجح بناء Debug وتجميع اختبارات أندرويد واختبارات الوحدة بما فيها مقاسا الورق والبيانات الناقصة. يحتاج تحقق بصري على الهاتف والطابعة. لا تغيير سحابي.

الملفات: PrintSettingsActivity.java PrefsManager.java ThermalBands.java ThermalPreview.java ThermalPrinterManager.java activity_print_settings.xml printer.xml printer.xml ThermalBandsTest.java. فحص الفروق النصية ناجح.

### 2026-12-27 — 61 Adopt emerald ledger launcher and transparent notification glyph

اعتماد الدفتر والأعمدة دون سهم بخمس كثافات ونسخة أحادية اللون وتحديد مورد الإشعار الافتراضي. لا تفعيل للإرسال أو تغيير لقواعد الشركات قبل مناقشة العزل. نجح بناء Debug واختبارات الوحدة. يتطلب فحص الأقنعة على هاتف.

الملفات: AndroidManifest.xml ic_safi_notification.png ic_safi_notification.png ic_safi_notification.png ic_safi_notification.png ic_safi_notification.png ic_launcher_background.xml safi_ledger.xml ic_launcher.xml ic_launcher_round.xml ic_launcher.xml ic_launcher_round.xml ic_launcher.webp ic_launcher_foreground.webp ic_launcher_round.webp ic_launcher.webp ic_launcher_foreground.webp ic_launcher_round.webp ic_launcher.webp ic_launcher_foreground.webp ic_launcher_round.webp ic_launcher.webp ic_launcher_foreground.webp ic_launcher_round.webp ic_launcher.webp ic_launcher_foreground.webp ic_launcher_round.webp. فحص الفروق النصية ناجح.


### 62 — واجهة التقارير والحسابات
إخفاء بطاقتي التصفية في قائمة التقارير فقط وفصل اسم الحساب بسطر كامل. ملفات activity_reports وfragment_report_list وitem_account_picker_row. تعذر بناء Android بسبب توقف البيئة. لا تغيير محاسبي.


### 64 — إشعارات الشركة وأساس رسائل المطور
ربط الجرس والعداد بعضوية المستخدم، خيارات الموظف، شيت التعميم، فصل جلسة الجهاز عند الخروج، واشتراكات عامة للغات الميكروتيك. شاشة notifications فقط مسموحة الآن. لم تنشر الدوال أو القواعد. فحص بنيوي للموارد فقط لتعذر تشغيل البيئة. يلزم بناء التطبيق وتجربة جهازين وشركتين وتبديل اللغة وإعادة الإرسال.
NotificationsBottomSheet.java build.gradle.kts MainActivity.java activity_main.xml AndroidManifest.xml sheet_notifications.xml NotificationHelper.java DeveloperMessages.java BroadcastSheet.java sheet_broadcast.xml bell.xml bell.xml LocalSessionReset.java UserEditorBottomSheet.java sheet_user_editor.xml User.java CloudEmployeeRepository.java

### 66 — 2026-12-28 — Fix sheet resizing, thermal receipt layout and busy actions

أزال القالب المشترك حشوة لوحة المفاتيح المكررة واعتمد تغيير حجم النافذة. أضيف توهج أخضر للترحيب الفاتح وإطار للتعميم وتقدم داخل أزرار البريد والموظف والمنشأة. ينتظر حفظ المنشأة رد الكتابة السحابية عند انطباقها بعد الحفظ المحلي.
تستخدم المعاينة رسم النص مباشرة بدل تكبير نقاط الطابعة، مع فواصل مرسومة وجداول فواتير معكوسة الاتجاه واسم المستخدم بالأسفل. المدفوع في مسودة بلا سندات يؤخذ من الحقل للطباعة فقط. الرصيد السابق يقرأ القيود الأقدم من توقيت إنشاء قيد الفاتورة، وعند غياب القيد المرجعي يقدّر من رصيد الطرف بعد طرح أثر الفاتورة. لا تعديل للقيود أو المخطط أو آلية المزامنة، ولا ترحيل أو نشر Firebase مطلوب. يعتمد على مرحلة 64 في التطبيق 392d920.
نجح assembleDebug وtestDebugUnitTest مع 56 اختبارًا وأربع حالات SQLite مستقلة لاستعلام السابق وفحص الفروق. يلزم تجربة هاتف وطابعتي 58 و80 ملم والتحقق من التدفق المتصل بالخادم. إصدار تجريبي فقط.

الملفات
JournalDao.java EmailAuthBottomSheet.java LoginActivity.java ExpressiveBottomSheetDialogFragment.java WelcomeActivity.java InvoiceFragment.java SalesViewModel.java ShopProfileActivity.java UserEditorBottomSheet.java ButtonProgress.java ThermalMath.java ThermalPage.java ThermalPreview.java ThermalPrinterManager.java welcome_glow.xml welcome_glow.xml activity_welcome.xml sheet_notifications.xml thermal_table.xml thermal_table.xml ThermalMathTest.java

### 67 — 2026-12-28 — Lighten launcher emerald to match the liquidity card
كانت الخلفية معتمة داخل الصورة نفسها. استبدلت موارد ic_launcher وic_launcher_round وic_launcher_foreground لكل الكثافات بتدرج زمردي أفتح وعدّلت ic_launcher_background.xml إلى وسط تدرج البطاقة. أيقونة الإشعارات محفوظة. لا أثر محاسبي أو تغيير للبيانات والمزامنة. نجح بناء Debug واختبارات الوحدة، ولم تختبر على هاتف. يلزم تحديث التطبيق فقط.

### 68 — 2026-12-28 — Narrow R8 retention and verify release mapping
بعد مرحلة 67 (6d902e8) ألغيت الاستثناءات الواسعة في proguard-rules.pro للمحاسبة والمزامنة والسحابة وواجهات الربط، وأبقيت اسم عامل المزامنة لتوافق المهام القديمة. استخدم PdfReportDesign.java استدعاء QR مباشرًا. أضفت tests/release_check.py لفحص الأثر.
بناءا Release بمفتاح اختبار محلي، من 6864708 إلى 6799100 بايت، وتغيرت نسبة أسماء الدوال المموهة في الخريطة من 870/1367 إلى 959/1085. نجحت اختبارات Debug الـ56 وفحص التوقيع والخريطة. استثني lintVital لنقص اعتماده ورفع الخرائط. لا ترحيل أو تعديل قيود أو تغيير لبروتوكول المزامنة، ولم تُنشر النسخة. يلزم تحقق تشغيلي وتوقيع الإنتاج وحفظ خريطة كل إصدار داخليًا.

### 69 — 2026-12-28 — Remove unused resources and obsolete product search adapter
بعد تمويه الإصدار 6eec66c فُحصت مراجع Java وXML ومخرجات R8 وموارد APK. حُذف ProductSearchAdapter واستيراداه في المبيعات والمشتريات وPartnerType و5 تخطيطات و17 رسماً و3 أصوات غير مستخدمة و291 مفتاح نص وترجماتها و36 لوناً و51 مقياساً. بقي محرك الإقفال السنوي وموارد التوسعات المحتملة للزكاة والخطط والمستخدمين والوحدات. حُدّث ThermalRasterTest لاستخدام ThermalPage.
نجح بناء Debug واختبارات الوحدة أثناء التنظيف وفحوص ledger_reports وprice_history وupgrade_sql. عند الدفع لا يزال التحقق النهائي بعد حذف آخر الموارد جاريًا، ولم يُختبر على جهاز. لا تغيير محاسبي أو ترحيل بيانات أو تغيير مزامنة أو نشر خدمات. الملفات المعنية موضحة في قائمة تغييرات الكوميت.

### 71 — 2026-12-28 — Move invoice tab action and separate thermal receipts
نقل الزر العائم إلى صف التبويبات في المبيعات والمشتريات وإخفاء الأوامر داخل قائمة النقاط مع إبقاء منطق المسودات. استبدال القص الجزئي للفواتير والتقارير بخمسة أسطر ثم قص كامل وتجميع عمليات الإرسال في طابور. لم يتغير مسار قص الملصقات أو المحاسبة أو البيانات أو المزامنة. حُدث اختبار موضع الزر القديم وأضيف اختبار إيصالين متتاليين. نجح بناء Debug واختبارات الوحدة الـ57. يلزم تحديث التطبيق وتجربة طابعة فعلية، ولا يلزم ترحيل.
PurchasesActivity.java SalesActivity.java ReceiptEnd.java ThermalPrinterManager.java ic_invoice_tabs.xml activity_purchases.xml activity_sales.xml menu_purchases.xml menu_sales.xml strings.xml strings.xml PhaseBVerificationTest.java ReceiptEndTest.java

### 72 — 2026-12-28 — Adopt invoice launcher and receipt notification vectors
استبدلنا الكتاب الذي التبس على المستخدم بفاتورة وعملة تحمل رمز الدولار في ic_launcher_foreground وic_launcher_background وأيقونة المتجر. حُدثت موارد mipmap المتكيفة وأزيلت صور الكثافات القديمة، وأصبح ic_safi_notification فاتورة بعلامة صح أحادية اللون للإشعارات والأيقونة الملوّنة بثيم الهاتف. نجح assembleDebug بعد إضافة الدولار وفُحصت المعاينة. لم تُجرّب على هاتف أو تُنشر. يلزم تحديث التطبيق فقط، ولا أثر على المحاسبة أو البيانات أو المزامنة ولا يلزم ترحيل.

### 73 — 2026-12-28 — Refine cart grid and shrink dollar on invoice icon
بعد c035151 استبدلت الفتحة الواحدة بست فتحات وصغرت الدولار وأضفت حافة العملة في ic_launcher_foreground.xml وic_launcher-playstore.png لمقاربة المرجع. نجح assembleDebug وفحص المعاينة دون تجربة هاتف. يلزم تحديث التطبيق فقط. لم ينشر ولا أثر على الحسابات والبيانات والمزامنة.

### 74 — 2026-12-28 — Adapt merchant reports and review ledger and inbox delivery
بعد 2cb8afa كان الفرق محصورًا في تقريرين. خصصت MerchantReports وReportListFragment وReportsActivity والتقرير التنفيذي والرئيسية للوضع السهل، مع بقاء تقارير الموظفين ضمن صلاحياتهم. أضيف WindowGrid وموارد عرض للفواتير والتقارير والقوائم والشيتات. أضيف LedgerReview واستعلامات ReportsDao وطلب مزامنة عبر SyncManager. الفحص محلي للقراءة ويعرض أول 20 مثالًا لكل مجموعة. لا ترحيل أو تعديل للأرصدة أو نسخ يدوية. عُدلت BroadcastSheet وNotificationsBottomSheet وNotificationHelper وDeveloperMessages بالتنسيق مع safi-firebase 2861fbe لعرض نتيجة التوزيع واستعادة أحدث مئة إشعار عند فشل المستمع. يلزم نشر قواعد ودوال الخادم وتحديث التطبيق. نجح بناء Debug و59 اختبارًا وفحوص ledger_reports وprice_history وupgrade_sql. لم يُختبر على هاتف أو تابلت أو FCM حي، ولا نشر. المراحل اللاحقة لم تُنفذ بهذا التعديل.

### 75 — 2026-12-28 — Harden returns and add debt aging and monthly review
بُني على تنفيذ المرتجع الحر في 3269b7f وأُعيد تطبيق الأيقونات والمرحلة 74 فوقه. يرتبط بتعديل Firebase رقم 6d380c4 Guard monthly posting periods and record approval decisions. كانت مسارات _old مكررة وكان يمكن أن يتجاوز مرتجع الشراء مخزون المستودع. أزيل التكرار من AccountingEngine وفُحصت المسودة والصلاحيات والمرجع والكميات والمبالغ المخزنة، وحدث ReturnMath المتوسط عند استرداد مبيعات بتكلفة تاريخية. فُصلت أسطر الترحيل عن تعديلات InvoiceReturnBottomSheet. يعتمد المرتجع الحر تكلفة الصنف الحالية دون ضريبة تلقائية. حُدّث ic_safi_notification وملف المعاينة ليتوافقا مع الفاتورة والعربة وعلامة التحقق.
أضاف AppDatabase وInvoiceHeader وInvoiceDao وCloudSyncEngine وواجهة الفاتورة استحقاقًا اختياريًا وترحيل Room تلقائيًا من 13 إلى 14. يستخدم PartnerDao وDebtAging وشيت التحصيل قيود الشريك بدل آخر حركة ويخصص الدفعات المرتبطة أولًا ثم الأقدم استحقاقًا ويعزل غير المطابق دون تغيير الدفتر. أضيف PeriodReview بالتقارير المتقدمة وPeriodLock مع دورة المزامنة لرفض الترحيل والعكس قبل آخر حد وصل للجهاز. يلزم نشر قواعد ودوال Firebase ومزامنة جميع الأجهزة قبل الإقفال. لا يضمن وضع عدم الاتصال معرفة آخر إقفال.
نجح بناء Debug والتحقق من التوقيع و64 اختبار وحدة وledger_reports وprice_history وupgrade_sql من 7 إلى 14. لم يُختبر على هاتف أو في الإنتاج أو عبر جهازين. لم يتم نشر الخدمات.

### 76 — 2026-12-29 — Fix employee device handoff and compact layouts
ارتبط بتحديث Firebase ce6085e. عوض حذف الجهاز قبل المصادقة، يمرر DeviceLimitBottomSheet وLoginActivity ومستودع الموظف وCloudFunctionsClient الجهاز المختار للتحقق والاستبدال عند الدخول. انشر resolveEmployeeLogin أولًا. عدلت أسماء التقارير العربية وتمرير التبويبات ونمو شريط الرئيسية وفصل السعر عن المخزون وأزرار طباعة الملصقات وأخفيت زر النشاط في UsersActivity. نجح بناء Debug واختبارات الوحدة. لم يختبر على هاتفين أو بخط مكبر فعليًا. لا تغيير محاسبي أو ترحيل أو تغيير مزامنة المستندات.

### 77 — 2026-12-29 — Add personal dashboard cards and ledger-based profit
كان الربح في الرئيسية قبل المصروفات. يعتمد DashboardDao وMainViewModel الآن على قيود الإيرادات والمصروفات للبطاقات والمخطط، وتبقى بيانات الموظفين الشخصية منفصلة. أضيف HomeCards مع MainActivity وStatsCardAdapter وموارد الرئيسية لترتيب وإخفاء المؤشرات وعرض موجز محلي وقوائم الأعلى للمالك والمحاسب المخول. التفضيلات خاصة بالمستخدم والشركة على الجهاز. لا تعديل للقيود أو المزامنة أو ترحيل. نجحت اختبارات الوحدة وبناء Debug وledger_reports بصافي 5000 بعد المصروفات. لم تختبر على هاتف أو بيانات كبيرة. يتطلب تحديث التطبيق فقط.

### 78 — 2026-12-29 — Present operational forms as sheets and distinguish feedback tones
استبدلت نوافذ الاختيار والإدخال بشيت ActionSheet في الحسابات والأصناف والملصقات والأرصدة والتحصيل والتقارير والإقفال والتسليمات ومعاينة الطباعة. بقيت تنبيهات الخطر والتأكيد. يستخدم FeedbackTone إشارتين من أندرويد عند ارتفاع عدد الإشعارات بعد التحميل وفي تحذير إزالة الجهاز وخطأ الفترة ويحترم وضع الصامت. لا تغيير للبيانات أو الترحيل أو المزامنة. نجح بناء Debug واختبارات الوحدة ولم تختبر تجربة الصوت والتمرير على هاتف. يكفي تحديث التطبيق.

### 79 — 2026-12-29 — Verify pending uploads before optional logout and expand review
كان الخروج يمسح فور التأكيد. أضيف خيار المزامنة أولاً في LocalSessionReset وCloudSyncEngine، يمنع المسح عند فشل المزامنة أو انشغالها أو وجود سجلات معلقة أو مسودة بأصناف أو وردية مفتوحة. يبقى المسح المباشر بعد التحذير. يسجل وقت المزامنة المكتملة للشركة. أضيفت في ReportsDao وLedgerReview مطابقة الصناديق بالعملة الأساسية وفرق المخزون عن 1104 والمستندات المعلقة وتكرار القيود المحتمل للقراءة فقط. نجح بناء Debug واختبارات الوحدة وفحص SQL للمسودات والتكرار والصندوق. لا تعديل للقيود أو ترحيل للبنية. لم يختبر المسح على جهاز فعلي. يكفي تحديث التطبيق.

### 80 — 2026-12-29 — Add warehouse and group stock count sheets with PDF export
لم يكن للجرد كشف ميداني مفصل. أضيف في ReportListFragment وStockCountReport وReportsDao وموارد count80 اختيار المخزن والمجموعة مع فصل رصيد كل مخزن وتقييد أمين المخزن بمخزنه. يشمل المخزن الافتراضي بلا حركة ويستبعد الخدمات والمحذوف ولا يشمل صنفاً بلا مخزن ولا رصيد. يصدر StockCountPdf للمصرح له كشف A4 أو A5 بخانتين للعد والفرق. التقرير لقطة محلية للقراءة فقط ولا يرحل تسويات ولا يغير البيانات أو المزامنة. نجح بناء Debug واختبار الوحدة واختبارات ledger_reports.py بما فيها العزل والصفر والكسور، وprice_history.py وupgrade_sql.py. لم تُختبر الطباعة أو المشاركة على جهاز. يكفي تحديث التطبيق دون ترحيل.

### 81 — 2026-12-29 — Browse staff history by employee, device and operation
أضيف في ReportListFragment وStaffHistory وموارد staff81 شيت للرقابة ضمن المالية للمخولين. يعرض 40 حدثاً في الصفحة مع تحميل المزيد والبحث ضمن المحمّل وتفاصيل التعديل قبل وبعد. كان سجل الدخول والاستبدال غير متاح. لا تغيير مالي أو ترحيل محلي. يقرأ مباشرة من الخادم بعد نشر تعديل Firebase f938058 وقواعده. نجح بناء Debug واختبار الوحدة. لم تختبر الواجهة على هاتف أو بيانات حية.

### 82 — 2026-12-29 — Show estimated gross profit on authorized sales drafts
كان عرض المسودة لا يبيّن ربحها. أضيفت في InvoiceDao وInvoiceFragment وfragment_invoice وموارد estimate82 بطاقة للمستخدم الأعلى والمحاسب المخول بالتكلفة مع شيت تفصيل قبل الضريبة. تطابق تكلفة الكمية الأساسية وتستبعد الخدمات من التكلفة والسطور المحذوفة من الحساب والعرض. لا تغيير في الترحيل أو المزامنة أو بنية البيانات. نجح بناء Debug واختبارات الوحدة وledger_reports.py للخصم والتحويل والحذف والإخفاء بعد الترحيل. لم يجر اختبار مرئي على هاتف. يكفي تحديث التطبيق.

### 83 — 2026-12-29 — Report slow-moving inventory at current cost
لم يكن الركود معروضاً مع قيمة الأموال المجمدة. أضيف في ReportsDao وIdleReport وReportListFragment وموارد idle83 تقرير 30 و90 و365 يوماً منذ آخر بيع مرحل أو أول حركة إدخال عند غياب البيع. يجمع أرصدة المخازن النشطة ويرتب القيمة بالتكلفة ويعرض اقتراحاً حسب العمر للمخول بالتكلفة والمخزون والدفتر الكامل. لا يغير الأسعار أو القيود أو المزامنة ولا يتطلب ترحيلاً. نجحت اختبارات SQL للحدود والمسودات والتكلفة وبناء Debug واختبارات الوحدة. لم يختبر على جهاز فعلي. يكفي تحديث التطبيق.

### 84 — 2026-12-29 — Preview monthly seller commissions with linked returns
أضيفت حاسبة تقديرية في تقارير المبيعات عبر ReportsDao وReportListFragment وCommissionReview وCommissionMath وموارد commission84. تعتمد الشهر بتوقيت عدن والبيع قبل الضريبة بعد الخصومات مع خيار خصم المرتجعات المرتبطة للبائع الأصلي في شهر الإرجاع. يعرض غير المسند منفصلاً ولا تنشأ استقطاعات سالبة. لا حفظ لنسب أو مزامنة أو قيد راتب. نجح Debug و67 اختبار وحدة واختبار ledger_reports.py لحدود الشهر والمرتجع الحر والمرتبط. لم تختبر الواجهة على هاتف. يكفي تحديث التطبيق.

### 85 — 2026-12-29 — Review payroll accruals and pay employees from base currency boxes
بعد الحاسبة أضيف مسير شهري عبر PayrollSheet وPayrollMath وReportListFragment وpay85 مع منع العكس المنفصل في AccountingEngine. يستعرض آخر 12 شهراً ويحسب البدلات والعمولة والخصومات وتسويات المبالغ المقيدة سابقاً، ثم يعتمد الموظف ويصرف مستقلًا. إدخال التسوية يدوي ويتطلب مراجعة الحساب ورصيد الصندوق، ولا يتم تحويل مصرفي. القيدان يصلان بالمزامنة دون ترحيل محلي جديد. نجح Debug و69 اختبار وحدة وفحص SQL والترقية. لم تختبر على جهاز. يتطلب نشر Firebase 0483d66 بالقواعد وpostPayroll وreverseJournalEntry قبل التحديث.

### 86 — 2026-12-29 — Preview committed thermal invoices by official number
كان الترحيل يعرض رسالة فقط. يقرأ SalesViewModel الفاتورة بالمعرف المثبت بعد نجاح البيع أو الشراء والدفع المتعدد، ويتحقق من الرقم الرسمي. يفتح ThermalPrinterManager معاينة إجبارية عند الترحيل الحراري مع تأكيد الطباعة يدوياً، ويبقى خيار المعاينة للطباعة اليدوية. لا تعديل للقيود أو البيانات أو المزامنة. نجح Debug واختبار الوحدة، لم تختبر طابعة فعلية. يكفي تحديث التطبيق.

### 87 — 2026-12-29 — Request employee device removal through the company inbox
أصبحت إزالة جهاز الموظف طلباً في LoginActivity وDeviceLimitBottomSheet وCloudEmployeeRepository وCloudFunctionsClient بدل الدخول البديل. يعرض NotificationsBottomSheet القرار مع موارد device87 ويغلق الخادم نسخ الطلب. لا تغيير مالي أو ترحيل. نجح Debug واختبار الوحدة. لم تختبر على هاتفين. يتطلب نشر Firebase $(git -C ../safi-firebase rev-parse --short HEAD) بالقواعد وresolveEmployeeLogin وdecideDeviceRequest.

### 88 — 2026-12-29 — Apply opaque sheet surfaces and equal summary heights
مرجع Firebase للمرحلة 87 هو 2012123. عالج SurfaceSheet وActionSheet وHomeCards وDocumentPreviewHelper شفافية النوافذ المبنية برمجياً بتطبيق سطح الثيم المعتم وخطوط ومعالجة الأرقام عند العرض. يقيس StatsCardAdapter أكبر ارتفاع عبر بطاقات الملخص كاملة بما فيها خارج الشاشة. تمتد بطاقات المستخدمين لارتفاع الصف في activity_users_list. نجح Debug واختبار الوحدة دون تجربة هاتف. لا أثر محاسبي أو مزامنة أو ترحيل. يكفي تحديث التطبيق.

### 89 — 2026-12-29 — Move high volume operational reports into searchable activities
نقلت نتائج الجرد والركود والرقابة والعمولات والمسير وترتيب الأصناف والموظفين من شيتات إلى OperationalDetailActivity وactivity_operational_detail عبر ReportListFragment وHomeCards. بقيت الخيارات والتفاصيل القصيرة في شيتات. يحتفظ الجرد بالتصدير والمرشحات ويضيف البحث، وتطبق القوائم خط التطبيق والأرقام. أضيفت استعلامات DashboardDao للترتيب الكامل. نجح Debug واختبار الوحدة وledger_reports.py بما فيه عرض 16 نتيجة مقابل عشر في الملخص. لا تعديل مالي أو مزامنة أو ترحيل. لم تختبر أحجام الشاشات على أجهزة حقيقية. يكفي تحديث التطبيق.

### 90 — 2026-12-29 — Explain profit changes by account and underlying entries
أضيف تقرير أسباب تغيّر الربح في DashboardDao وProfitComparison وOperationalDetailActivity وReportListFragment وchange90. يقارن فترتين متتاليتين بطول يوم أو 7 أو 30 أو 90 يوماً شاملة اليوم، ويرتب الحسابات حسب مقدار التأثير ويعرض القيود عند النقر. يستخدم نفس مصدر صافي الربح ويستبعد الإقفال السنوي. لا ترحيل مالي أو تعديل مزامنة. نجح Debug و69 اختبار وحدة وفحص ledger_reports.py لمطابقة الفترتين. لم تختبر الواجهة على جهاز فعلي. يكفي تحديث التطبيق.

### 91 — 2026-12-29 — Select posted advances and shortages for payroll
كان إدخال السلف والعجز يدوياً دون تحديد المصدر يسمح بتكرار الخصم. تربط PayrollSheet وPayrollSelection وJournalDao وموارد pay85 التسوية الجزئية أو الكاملة بالقيود المدينة المتزامنة لحساب الموظف، وتعرض أرقام القيود في المراجعة. يستبعد الاختيار الفترات الملتبسة للمسيرات القديمة لكل نوع. يجب التحقق من كون سند الصرف سلفة قائمة، فلا تغطي المطابقة السداد خارج المسير. لا تغيير لمخطط Room. تُحفظ التخصيصات مع الاستحقاق عبر الخادم وتُزامن القيود كالسابق.
نجح assembleDebug وtestDebugUnitTest والتحقق من توقيع APK وtests/ledger_reports.py بما فيه اختبارات المصادر الجديدة وprice_history.py وupgrade_sql.py. لم تُختبر الواجهة على هاتف ولا الإنتاج. انشر أولاً postPayroll وreverseJournalEntry وقواعد Firestore من safi-firebase 045ffa6 ثم حدّث التطبيق قبل خصم أي سلفة أو عجز. راقب رفض عكس قيد مستخدم عند مزامنة عمليات محلية قديمة.

### 92 — 2026-12-29 — Check payroll sources before local reversal and shortage transfer
كان العكس يحفظ محلياً قبل اكتشاف ارتباطه بالمسير. يفحص PayrollSourceGuard من AppRepository وHandoverSheet حالة سند الصرف والعجز قبل العكس أو تحويل العجز للحسابات السحابية، ويوقف العملية عند تعذر الفحص أو التسوية مع رسائل pay85. يتطلب اتصالاً ومزامنة للأصل، دون تغيير Room أو وضع الضيف. الفحص ليس حجزاً وقد يحدث تعارض عند تسوية متزامنة بعد الفحص. نجح assembleDebug وtestDebugUnitTest وledger_reports.py وفحص توقيع APK. لم تختبر على هاتف أو في الإنتاج. انشر reverseJournalEntry من safi-firebase b289b08 قبل تحديث التطبيق.

### 94 — 2026-12-29 — Suggest replenishment from net base unit demand
أضيف إلى المخزون تقرير بحث مستقل للمخولين بالشراء عبر ReportListFragment وOperationalDetailActivity وReorderReport وReportsDao وReorderMath وorder94. يحسب صافي آخر 30 يوماً مع المرتجعات ووحدات التعبئة، ويقترح كمية صحيحة تكفي مدة التوريد وسبعة أيام احتياطية. مشاركة مسودة نصية لصنف واحد بعد تحرير الكمية، دون حفظ أمر شراء أو ترحيل أو مزامنة. لا يحتسب الطلبات المعلقة. نجح بناء Debug واختبارات الوحدة ومنها ReorderMathTest وledger_reports.py بحدود التوريد والمخازن. لم تختبر المشاركة على الهاتف. يكفي تحديث التطبيق.

### 95 — 2026-12-29 — Forecast partner cash flows from outstanding dues
أضيف إلى التقارير المالية عبر ReportListFragment وOperationalDetailActivity وCashForecast وForecastTotals وDashboardDao وcash95 توقع 7 و30 و90 يوماً من أرصدة الصناديق وحركات الشركاء ضمن قراءة متسقة. يستبعد المتأخر وغير المطابق ويعرضهما منفصلين. هذا تقدير لا يشمل الالتزامات خارج حسابات الشركاء ولا ينشئ قيوداً أو مزامنة. نجح Debug واختبارات الوحدة ومنها ForecastTotalsTest وledger_reports.py لمطابقة السيولة بالواجهة. لم يختبر على جهاز. يكفي تحديث التطبيق.

### 96 — 2026-12-29 — Run Android and Firebase regression checks together
أضيف tests/regression.sh بدل تشغيل المجموعات منفردة لمقارنة إصدار التطبيق مع safi-firebase d2a7eab. لا تغيير للأرصدة أو المزامنة ولا نشر. نجحت مجموعات SQL الثلاث وبناء Debug و72 اختبار وحدة وأربع مجموعات قواعد وثمانية اختبارات دوال. يشترط محاكي Firestore محلياً ومستودعي التطبيق والخادم وتبعياتهما. لم تختبر أجهزة فعلية أو الإنتاج أو واجهات أندرويد آلياً.

### 97 — 2026-12-29 — Connect financial indicators to ledger and invoice details
أضيفت شاشة مؤشرات عبر ReportListFragment وOperationalDetailActivity وProfitComparison وDashboardDao وPerformanceMetrics وkpi97 لمراجعة هامشي الربح والنمو من الأستاذ ومتوسط البيع ونسبة المرتجعات قبل الضريبة من المستندات. يفتح الضغط مقارنة الحسابات أو قائمة الفواتير. لا كتابة مالية أو تغيير مزامنة. نجح التشغيل المشترك مع safi-firebase d2a7eab بما فيه SQL و73 اختبار أندرويد و4 مجموعات قواعد و8 اختبارات للدوال وفحص توقيع Debug. لا جهاز متصل لاختبار الواجهة. يكفي تحديث التطبيق للمؤشرات. لا تشمل المؤشرات بعد دوران المخزون ونقطة التعادل.

### 98 — 2026-12-29 — Issue and review sales quotations before posting
أضيفت للمسودة السحابية عبر InvoiceFragment وfragment_invoice وQuoteSheet وq98 وPdfReportManager إمكانية حفظ عرض ومشاركة PDF بمدة وشروط ثم تسجيل موافقة العميل أو رفضه مع السبب. يقارن التحويل العرض بالمسودة نفسها ثم يفتح تأكيد البيع المعتاد دون حركة مخزنية أو مالية عند الإصدار. لا يمنع البيع العادي المستقل. تتطلب المراجعة من التبويب بقاء المسودة. نجح regression.sh بما فيه 73 اختبار وحدة و8 للدوال وأربع مجموعات قواعد واستعلامات SQL. لم تختبر مشاركة الملف على هاتف. انشر قواعد safi-firebase 3f02945 أولاً.

### 99 — 2026-12-29 — Browse personal sales quotations in paged reports
أضيف سجل عروض المستخدم عبر QuoteSheet وReportListFragment وOperationalDetailActivity وq99 لاسترجاع حالة العرض بعد إغلاق التبويب. بحث ضمن الصفحة من 30 عرضاً مع تنقل ودعم المراجعة ومشاركة العرض الساري. يبقى التحويل من المسودة المطابقة. لا كتابة مالية. نجح بناء Debug واختبارات الوحدة. لم يختبر التصفح على هاتف. يعتمد على قواعد 3f02945.

### 100 — 2026-12-29 — Explain overdue debt and projected credit exposure at sale
أضيف تقييم إرشادي عند البيع الآجل لمن لديه الأستاذ الكامل وإظهار الرصيد. يستخدم InvoiceFragment وfragment_invoice وPartnerDao وCreditReview وc100 التأخير والحد المتوقع بعد الدفع. يبدأ التنبيه عند 80٪ أو وجود تأخير ويرتفع فوق الحد أو 60 يوماً. لا منع تلقائي أو تغيير في القيود والمزامنة. نجحت استعلامات العزل و74 اختبار وحدة و8 للدوال وأربع مجموعات قواعد. لم يختبر على جهاز. يكفي تحديث التطبيق.

### 101 — 2026-12-29 — Schedule monthly installments against posted credit balances
أضيفت جدولة شهرية من 2 إلى 120 دفعة عبر InstallmentSheet وشاشة البيع والعرض وAccountingEngine. يثبت الأصل بعد الدفعة الأولى في الترحيل العادي والمتعدد. يوزع DebtAging المدفوعات المرتبطة ثم الأقدم دون إنشاء قيود إضافية. أضيف الحقلان إلى InvoiceHeader وCloudSyncEngine وPartnerDao وInvoiceDao وترقية Room 15. نجح تشغيل regression.sh مع 76 اختبار أندرويد و8 للدوال و4 مجموعات قواعد وترقية 7–14 إلى 15. لم يختبر على هاتفين. يلزم تحديث كل الأجهزة لحفظ الحقول عند المزامنة ولا تتغير الفواتير السابقة.

### 102 — 2026-12-29 — Show outstanding installments and reconcile reversed receipts
كان إجمالي الدين لا يبين المتبقي من كل قسط. يحتفظ DebtAging بأصل القسط ويعرض CashForecast وOperationalDetailActivity وReportListFragment تقرير الأقساط مع تنبيه HomeCards للمخولين وإجمالي المستحق حتى اليوم. يستبعد PartnerDao إيصالاً وصل عكسه فيما ظل الأصل مرحلاً محلياً. لا إنشاء لقيود أو تغيير للمزامنة. نجح البناء والتوقيع و78 اختبار وحدة و32 فحص ledger_reports.py ومنها حالة العكس و8 اختبارات للدوال و4 مجموعات قواعد. أعيد البناء بعد تعديل استعلام العكس. لم يختبر على هاتفين أو في الإنتاج. يكفي تحديث الأجهزة بعد المرحلة 101.

### 103 — 2026-12-29 — Reconcile cost centers with ledger profit
أضيف CenterReport وCostAllocation واستعلام DashboardDao وربط ReportListFragment وOperationalDetailActivity وموارد cc103. يوزع التقرير الإيراد والتكلفة حسب المرجع مع بند لغير الموزع وتطبيق التوزيع على العكس. يخزن التوزيع عبر دالة سحابية دون تغيير قيود الأستاذ أو Room. نجحت 80 حالة وحدة و33 فحص SQL و9 اختبارات للدوال و4 مجموعات قواعد وفحص توقيع Debug. لم تختبر واجهة الهاتف أو النشر. انشر functions:costCenters من safi-firebase 5fdf24e قبل التحديث.

### 104 — 2026-12-29 — Inspect cost allocation changes and record reasons
أضيف إلى CenterReport وموارد cc104 سبب التعديل الاختياري وشاشة سجل موزعة على صفحات توضح المنفذ والتاريخ ونسب قبل وبعد. يقرأ المخول سجل الشركة عبر الدالة دون تعديل الأرصدة أو بنية Room. نجح regression.sh و80 اختبار وحدة و9 اختبارات دوال و4 مجموعات قواعد والتحقق من توقيع Debug. لم يختبر الهاتف أو الإنتاج. انشر functions:costCenters من safi-firebase 75a03f0.

### 105 — 2026-12-29 — Review and approve monthly depreciation from financial reports
كان تقرير الأصول والإهلاك غائبًا. أضيف AssetReport في ReportListFragment وOperationalDetailActivity مع موارد asset105 بالعربية والإنجليزية لسجل أصول الشركة بصفحات من 50 والبحث ضمن الصفحة. التسجيل للأصول المشتراة قبل بدء الإهلاك ولا يكرر الشراء. اعتماد شهر مكتمل يرحّل المصروف والمجمع بالعملة الأساسية ويفعّل المزامنة، ويمنع AccountingEngine عكس القيد منفردًا. لا ترحيل Room. نجح regression.sh واختبارات SQL و80 اختبار أندرويد و10 اختبارات دوال وقواعد المحاكي وتوقيع Debug. لم يختبر هاتف فعلي أو الإنتاج. انشر manageAssets وreverseJournalEntry والقواعد من safi-firebase 715489c قبل التجربة. ما زال التصحيح والبيع والاستبعاد خارج هذه المرحلة.

### 106 — 2026-12-29 — Restore opaque sheet surfaces and align operational reports with financial cards
فرض الثيم صبغة شفافة وأعاد الشيت الأساسي والدفع تطبيقها. وحّدنا خلفية styles وSurfaceSheet وExpressiveBottomSheetDialogFragment وMultiPaymentBottomSheetFragment مع سطح النهار والليل. استبدلنا صفوف النظام في OperationalDetailActivity وStockCountReport وStaffHistory بمكوّن ReportPanel وموارد operational_report وreport106 من ألوان وبطاقات التقارير المالية. فصلنا كميات الجرد ومؤشرات ProfitComparison وراعينا مواضع النقر بعد إضافة رأس متحرك. لا تغيير محاسبي أو في التخزين أو المزامنة. نجح بناء Debug والتحقق من التوقيع و80 اختبار وحدة وفحوص SQL والأسعار والترقيات وفحص report_surfaces المضاف إلى regression.sh. لم يتوفر جهاز للفحص البصري. يلزم تحديث أندرويد فقط وتجربة الوضعين والخط الكبير.

### 107 — 2026-12-29 — Integrate dashboard brief, report charts and designed quotations
كان الموجز داخل خلفية بيضاوية وعرض السعر يستخدم قالبًا قديمًا والحقول بخط سفلي والتقارير الإضافية تزاحم المالية. عدّلنا HomeCards وcontent_dashboard_enhanced لإخفاء التخصيص أثناء التوسيع، وProductPickerBottomSheet لمحاذاة المخزون مقابل السعر في القائمة. حدّثنا ActionSheet وحقول AssetReport وCenterReport وQuoteSheet وعرض PDF عبر PdfReportManager بقالب A4/A5 مع الصلاحية والشروط. نقلنا الإضافات والموظفين إلى أخرى عبر ReportsActivity وReportListFragment مع بقاء فئات البيع والمخازن. أضفنا ReportChart وموارد ui107 ورأس التقرير وصفوف القيم في ReportPanel وOperationalDetailActivity للمؤشرات والربح والسيولة والمراكز والعروض. إحصاء العروض يخص الصفحة الحالية. لا تغيير في الحسابات أو المزامنة أو قاعدة البيانات. نجح بناء Debug وتوقيعه و80 اختبار وحدة وreport_surfaces وledger_reports وprice_history وupgrade_sql. لا جهاز متصل لاختبار الرسم والخط الكبير وطباعة PDF فعليًا. يكفي تحديث أندرويد.

### 108 — 2026-12-29 — Separate quotation workspace and print issued offers
كان العرض داخل مسودة البيع. يفتح MainActivity الآن SalesActivity بوضع Quotation حسب صلاحية البيع والجلسة. يفصل SalesViewModel التبويبات الجديدة ببادئة TMP-SAL-Q- وبالمستخدم دون ترحيل Room أو تغيير المسودات القديمة. يوجه InvoiceFragment وQuoteSheet الإصدار إلى PDF أو الطباعة الحرارية ويشترطان مراجعة العرض المقبول قبل تأكيد الترحيل. يستخدم ThermalPrinterManager الصلاحية والشروط دون أرصدة ويكرر PdfReportManager رأس التقرير على الصفحات اللاحقة. لا قيد عند الإصدار، وحفظ العرض عبر Firestore الحالي. نجح بناء Debug وتوقيعه و80 اختبار وحدة وفحوص الموارد والتقارير. لم يُختبر هاتف أو طابعة أو إصدار سحابي فعلي. حدّث أندرويد فقط. دراسة Hosting في safi-firebase a964300 غير منشورة.

### 109 — 2026-12-29 — Connect screen help, localize seeded accounts and reorder navigation
بعد 1ad0211 استبدلنا الرسالة المؤقتة في ScreenHelpBottomSheet وsheet_screen_help بخطوات محلية عربية وإنجليزية في screen_steps وstrings وروابط متصفح ثابتة للأدلة المتاحة، مع تثبيت أسماء الأنشطة في proguard-rules. نقل MainActivity عرض السعر بعد المرتجعات والورديات بعد التقارير المالية دون تعديل الصلاحيات. يعرض AccountsTreeAdapter وAccountsActivity الأسماء الافتراضية المطابقة للرمز والاسم بلغة الواجهة في الشجرة والبحث وعناوين الكشف والتصدير. لا تعديل للأرصدة أو الأسماء المخزنة أو المزامنة ولا ترحيل. نجح assembleDebug وtestDebugUnitTest وفحص report_surfaces وتغطية موارد 28 نشاطًا باللغتين. لم يُختبر هاتف فعلي أو إصدار مصغر. انشر Hosting من safi-firebase عند 7b2cdb1 Add hosted sales, dashboard and quick expense walkthroughs قبل التوزيع وراجع الروابط وتبديل اللغة على جهاز.

### 110 — 2026-12-30 — Link recorded tutorials and explain multi-currency payment steps
بعد 77f1bb1 كانت تعليمات الدفع مختصرة ولا روابط للمشتريات وإضافة الصنف والسند السريع. يفتح ScreenHelpBottomSheet مع sheet_screen_help الأدلة الجديدة من زر المساعدة. توضح ملفات screen_steps العربية والإنجليزية موضع + وتبديل الصندوق ومراجعة المعادل والفكة والفرق عن توزيع الدفعات، وخطوات التوريد والوحدات والسندات والمصروف والعرض. لا تغيير في المحاسبة أو التخزين أو المزامنة، ولا فيديوهات مضافة إلى APK. نجحت 80 وحدة اختبار وassembleDebug وفحص التوقيع وreport_surfaces وتطابق 44 مفتاح تعليمات. نجح اختبار الأدلة السبعة في Chromium. لم يُختبر هاتف حقيقي أو نشر حي. انشر Hosting من safi-firebase 203b5cb Build interactive guides from recorded Safi screens قبل التوزيع. لا ترحيل.

### 111 — 2026-12-30 — Prevent repeated quotation opens during server checks
كانت كل نقرة تنشئ طلب تحقق من Firestore وشيتًا مستقلًا. يعطّل InvoiceFragment زري العرض والطباعة مع نص انتظار في موارد quote108 ويستهلك QuoteSheet الرد مرة واحدة مع إهمال الطلب السابق بعد مغادرة التبويب وإعادة الزرين عند الاكتمال أو الفشل. بقي التحقق من الخادم دون تغيير البيانات أو المزامنة أو المحاسبة. نجحت assembleDebug وtestDebugUnitTest والتوقيع ومحاكاة معزولة لمنطق الحماية مع 50 نقرة ورد متأخر وتبديل التبويب. لم يُختبر الجهاز أو زمن الشبكة الحي. وزع التطبيق دون ترحيل، ونشر الأدلة منفصل في safi-firebase 0ec5453 Align walkthrough hotspots with recorded controls.

### 112 — 2026-12-30 — Inspect ledger discrepancies in searchable operational reports
كان LedgerReview يقتطع النتائج بعد عشرين مرجعًا. أصبح مركزًا في OperationalDetailActivity يعرض سبع مقارنات ورسمًا ملخصًا، وقوائم قابلة للبحث، وسطور القيود والفواتير المتأثرة وكشوف الحسابات وإرشادات المراجعة. فُصل انتظار التسليم والرفع عن الفروق. يحتفظ PrefsManager بوقت وأعداد آخر عشرة فحوص لكل منشأة ومستخدم محليًا. عدلت ReportsDao وReportPanel وScreenHelpBottomSheet وموارد health112 واختبار ledger_reports.py. الفحص قراءة فقط ولا يعتمد تصحيحًا آليًا. لا تغيير للمخطط أو المزامنة أو Firebase. نجحت اختبارات SQL وreport_surfaces ووحدات Debug. لم يختبر جهاز فعلي. يلزم تحديث التطبيق. تبقى الموافقات والإصلاحات الموثقة منفصلة.
نطاق المراحل التالية يستبعد العروض الترويجية والكوبونات والهدايا من 117 مع إبقاء مستويات الأسعار. يستمر استبعاد الكاشير المستقل والنسخ المحلي اليدوي.

### 113 — 2026-12-30 — Add approval center and refer ledger findings for review
كانت طلبات الأجهزة والإقفال متفرقة. يجمع ApprovalCenter في تبويب أخرى طلبات الأجهزة والمراجعات مع مدخل الإقفال الشهري. يتيح LedgerReview إحالة الفاتورة أو القيد مع السبب عبر ledgerReview. يرتبط بـ NotificationsBottomSheet وOperationalDetailActivity وReportListFragment وStaffHistory ومساعدة ثنائية اللغة. القرار يوثق المراجعة ولا يرحّل أو يتجاوز قيود البيع. بقية استثناءات المبيعات والمخزون تحتاج ربطًا منفصلًا. نجح بناء Debug واختبار الوحدات ومحاكي الدالة. لم نختبر جهازًا أو ننشر. انشر functions:ledgerReview من safi-firebase b1461a3 Route document reviews to independent company approvers أولًا. لا ترحيل بيانات.

### 114 — 2026-12-30 — Add synchronization and employee device reports
كانت متابعة السجلات المعلقة وإزالة الاقتران موزعة بين عدة شاشات. أضيف SyncCenter بتبويب أخرى عبر ReportListFragment وOperationalDetailActivity والمساعدة بالعربية والإنجليزية. يفصل CloudSyncEngine وقت المحاولة عن آخر نجاح، ويجمع ReportsDao أعداد الرفع، مع طلب مزامنة عبر المسار الحالي دون ترحيل مالي. الإزالة تتحقق من نسخة الجهاز وتحتاج نشر functions:revokeEmployeeDevice من safi-firebase ea745a5 Allow authorized managers to remove a specific device binding. لا تغيير لمخطط البيانات. نجح بناء Debug واختبارات الوحدات وledger_reports وreport_surfaces. لم يختبر على هاتف ولم ينشر.

### 115 — 2026-12-30 — Estimate commissions from posted gross profit and summarize payroll
كانت العمولة مبنية على المبيعات فقط. أضاف ReportsDao وCommissionReview خيار مجمل الربح بعد المرتجعات المسندة والضريبة المستبعدة مع تعطيله عند غياب قيد التكلفة أو تكراره أو اختلاله. أضاف PayrollSheet مقارنة المستحق والمصروف والعمولات وبات StaffHistory يبحث داخل التغييرات. تقديرات فقط دون ترحيل أو تعديل مزامنة أو مخطط أو حاجة لنشر Firebase. نجح بناء Debug واختبار الوحدات وledger_reports وreport_surfaces. لم يختبر على هاتف. عمولات التحصيل والتخصيص الدائم لم تنفذ هنا.

### 116 — 2026-12-30 — Search local documents and reference data from the dashboard
أضفنا CatalogSearch من MainActivity وHomeCards وقالب التقارير ومساعدة اللغتين. يبحث ReportsDao محليًا في ست فئات بحد 100 نتيجة، مع معاينة الفواتير والقيود عبر LedgerReview وفتح كشف الحساب وتفاصيل الأصناف والسندات. للمدير الأعلى والمحاسب كامل الصلاحيات المطلوبة، ويتعطل الزر عند إخفاء الأرصدة. بقي زر التخصيص ظاهرًا عند التوسيع. لا تغيير مالي أو مزامنة أو نشر Firebase. نجح بناء Debug والوحدات واختبارات ledger_reports وreport_surfaces وprice_history وupgrade_sql. لم يختبر على هاتف.

### 117 — 2026-12-30 — Apply customer wholesale pricing and show the suggested source
كانت المبيعات تقترح آخر سعر أو التجزئة. أضفنا خيار الجملة للعميل بإذن تغيير السعر، وخيارًا محليًا لأولوية القائمة على آخر سعر للعميل، مع مصدر السعر في محرر الصنف وتطبيقه عند تبديل الوحدة عبر SellingPrice وSalesViewModel وProductPickerBottomSheet. يضيف AppDatabase ترقية 15 إلى 16 بقيمة افتراضية معطلة في Partner ويمرر CloudSyncEngine الحقل مع بيانات العميل. لا إعادة تسعير للمستندات المرحلة ولا تغيير للقيود، ولا نشر دوال. نجح بناء Debug و81 اختبارًا بعد تحديث اختبارات إصدار Room، وترقية 7–15 إلى 16 وprice_history وreport_surfaces. لم يختبر على هاتف أو مزامنة حية. لم تضف أسعار التعاقد والموزع بعد.

### 118 — 2026-12-30 — Record purchase lot dates and protect existing customer data
كانت الصلاحية للصنف فقط. أضاف InvoiceDetail وLotSheet وProductPickerBottomSheet وSalesViewModel تسجيل تشغيلة اختيارية لسطر شراء ومنع دمج تشغيلتين مختلفتين للصنف والوحدة. يعرض ReceiptLots الكمية المستلمة حسب الصلاحية والمخزن مع عدد السطور غير الموثقة. لا صرف تلقائي أو أرقام تسلسلية في هذه الدفعة. يضيف AppDatabase الحقلين اختياريًا في 17 ويترك غير المعروف فارغًا دون اختلاق تواريخ أو تعديل القيود والكميات. يحفظ CloudSyncEngine البيانات الموجودة للسطر المطابق إذا غابت الحقول في نسخة قديمة. لا نشر دوال. نجح Debug و82 اختبارًا وledger_reports وreport_surfaces وprice_history وترقيات 7–16 إلى 17 مع فحص قيم تسعة جداول وسجل الترقيم في upgrade_sql. لم تختبر مزامنة حية أو ترقية هاتف. يُعتمد فحص حفظ البيانات وتعبئة الافتراضيات في الترقيات القادمة.

### 119 — 2026-12-30 — Review and share multi-item purchase requests
كانت اقتراحات الشراء تشارك صنفًا واحدًا. أضاف ReorderReport مسودة مؤقتة متعددة الأصناف ومراجعة وتعديلًا وإزالة قبل المشاركة، يحتفظ بها ViewModel عند الدوران ويحذّر OperationalDetailActivity عند الرجوع. حدّثنا تعليمات اللغتين. لا ترحيل أو تخزين دائم أو تأثير على المخزون والمزامنة ولا تغيير قاعدة البيانات. نجح Debug والوحدات وreport_surfaces. لم تختبر المشاركة على هاتف. لم ينفذ الجرد الجماعي في هذه الدفعة.

### 120 — 2026-12-30 — Analyze receivables by due date and open customer statements
أضفنا إلى أخرى تقرير الأعمار عبر CashForecast وDebtAging وOperationalDetailActivity وReportListFragment. يفصل استحقاق اليوم عن المتأخر ويستبعد غير المطابق من المتأخرات مع عرض الأقساط والانتقال للكشف ومساعدة اللغتين. لا تغيير على توزيع التحصيل أو البيانات أو المزامنة ولا نشر. نجح Debug والوحدات ومنها حدود الأيام والرصيد غير المطابق، واختبارات الترقية والواجهات والتقارير والأسعار. لم يختبر على هاتف ولم يضف تخصيص سند يدوي.

### 121 — 2026-12-30 — Preview signed bank CSV movements against ledger accounts
أضفنا BankReport وBankComparison وbankLines في ReportsDao وربطنا تبويب أخرى والمساعدة. مطابقة محلية لملف CSV من اختيار المستخدم مع حساب 1102 وفروعه بالعملة الأساسية بين أول وآخر حركة. التاريخ والمبلغ والإشارة لمطابقة محتملة فقط والتكرار للمراجعة. لا رفع للملف أو تعديل للقيود أو ترقية بيانات أو نشر. نجح Debug والوحدات واختبارات المطابقة والتقارير والترقيات والأسعار والواجهات. لم يختبر على هاتف. لا اعتماد للتسويات أو استيراد Excel أو مصروفات متكررة في هذه الدفعة.

### 122 — 2026-12-30 — Review period history and outstanding depreciation
أصبح PeriodReview يوضح الإهلاك الذي يمنع الإقفال ويربطه بالأصول ويقصر اعتماد إعادة الفتح على المالك. أضفنا سجلًا للطلبات والقرارات بصفحات عبر OperationalDetailActivity وفتح CenterReport لشهر القرار بتوقيت عدن مع مساعدة باللغتين. لا إعادة ترحيل أو ترقية بيانات. نجح Debug والوحدات وreport_surfaces ومحاكي Firestore للفترات والأصول. لم يُختبر هاتف أو نشر إنتاجي. انشر functions:managePeriod من safi-firebase 1f0611c Check outstanding depreciation before locking a month.

### 123 — 2026-12-30 — Preview and import new products from an Excel template
أضفنا للمدير الأعلى قالب products.xlsx ومعاينة ProductImport وقراءة ProductWorkbook حتى 1000 صنف مع أسعار ووحدات أساسية. يتحقق ProductDao من التعارض مع الأصناف والتعبئات ويعيد الفحص داخل معاملة واحدة دون استبدال أو قيود أو أرصدة افتتاحية. يستخدم مسار المزامنة الحالي. لا تغيير مخطط أو نشر. نجح بناء Debug والوحدات بما فيها ملف تجريبي وأصفار الباركود ورفض الصيغ والسعر السالب، واختبارات التقارير والترقية والواجهات. لم يختبر منتقي الملفات على هاتف أو التزامن بين جهازين. يقتصر على الأصناف الجديدة.

### 124 — 2026-12-30 — Trace performance metrics to documents and current balances
كانت المؤشرات تنتهي بقائمة نصية. ربطنا ProfitComparison وOperationalDetailActivity بمعاينة الفاتورة والقيد، وأضفنا نسبة التداول ورأس المال العامل وتفاصيل حسابات 11 و21 حتى نهاية الفترة بصلاحية عرض رأس المال عبر DashboardDao وPerformanceMetrics. قراءة فقط دون تغيير المخطط أو المزامنة أو الأرصدة. نجح بناء Debug و89 اختبار وحدة واختبارات ledger_reports وupgrade_sql وprice_history وreport_surfaces. لم يختبر التنقل على جهاز. يكفي تحديث التطبيق.

### 125 — 2026-12-30 — Offer eight optional dashboard orders by business activity
كان الترتيب يدوياً فقط. أضفنا في HomeCards عبر ActivityOrder وموارد activities125 ثمانية خيارات حسب النشاط مع استعادة الترتيب السابق أثناء فتح الشيت. يبقى ترتيب المستخدم وإخفاء البطاقات كما هو حتى الاختيار، ويحفظ الترتيب محلياً حسب المنشأة والمستخدم. لا تغيير للقيود أو قاعدة البيانات أو المزامنة والصلاحيات. نجح بناء Debug و90 اختبار وحدة وreport_surfaces وتطابق توقيع 121. لم يختبر على هاتف. يكفي تحديث التطبيق. لا يشمل معالج التهيئة.

### 126 — 2026-12-30 — Post partner opening balances from manual and invoice creation
بعد تحديث أندرويد 27b7cc3 وFirebase 65c105b، عالجنا إنشاء الطرف برصيد صفري فقط وإظهار النجاح قبل الحفظ. أضفنا OpeningField وPartnerOpening في AddPartnerActivity وInvoiceHeaderBottomSheet مع استبدال الهاتف في الإضافة السريعة وتثبيت معرّف الطرف الجديد. يسمح للمدير الأعلى أو مدير الحسابات أو القيود بتحديد الاتجاه بالعملة الأساسية. يجمع AppRepository الطرف والحساب وقيد OPENING غير الصفري في معاملة واحدة عبر AccountingEngine مع ربط سطر الطرف ومراعاة الإقفال والمزامنة بعد النجاح. أضيف فلتر في JournalEntriesActivity. لا ترحيل أو تغيير للبيانات القديمة. فصلنا فحوص القواعد عن اختبارات التطبيق لتقرأ safi-firebase المجاور أو SAFI_FIREBASE_RULES بعد حذف النسخة المحلية، وتتخطى فحوص القواعد فقط إذا غاب المصدران. نجح بناء Debug و95 اختباراً دون تخطٍ وقواعد المستودع المقابل وledger_reports وupgrade_sql وprice_history وreport_surfaces وتطابق توقيع 125. لم تُختبر الواجهات على هاتف أو المزامنة الفعلية. يكفي تحديث التطبيق دون نشر Firebase.

### 127 — 2026-12-30 — Import partners and opening balances from reviewed Excel batches
كان الاستيراد محصورًا بالأصناف. أضفنا للمدير الأعلى في أخرى عبر ReportListFragment وOperationalDetailActivity وProductImport وScreenHelpBottomSheet قالب partners.xlsx ومعاينة الطرف والاتجاه والمجاميع. يعيد AppRepository عبر PartnerDao وPartnerWorkbook فحص التعارض مع الأرشيف والدفعة داخل معاملة واحدة حتى 100 طرف، ويستخدم قيد المرحلة 126 ثم يطلب المزامنة. لا تغيير مخطط أو نشر خادم. نجح بناء Debug و97 اختبار وحدة وفحوص ledger_reports وupgrade_sql وprice_history وreport_surfaces. لم يُختبر منتقي الملفات أو الاستيراد المتزامن عبر جهازين أو الترحيل على هاتف. يكفي تحديث التطبيق.

### توثيق 127 — 2026-12-30 — Document Safi Pro workflows and delivery status across forty plan items
جمع SAFI_PRO_PLAN.md ما كان متفرقًا في سجلات المراحل. يشرح الأهداف ومبادئ التشغيل والخطوات وحدود التنفيذ والمستبعد واختبارات القبول، ومنها استيراد الأطراف 738f917. تحققنا من تسلسل البنود الأربعين والروابط المحلية. ملف مرجعي فقط دون أثر محاسبي أو تغيير بيانات أو مزامنة أو نشر. لا تمثل سيناريوهات القبول اختبارات ميدانية مكتملة.

### 128–129 — 2026-12-30 — Connect bilingual imports and guarded openings for existing partners
أضيفت قوالب Excel الإنجليزية ودعم اللغتين عبر ProductWorkbook وImportTemplates والجولة والإعدادات مع ملفات Hosting في 1008dd3. يتيح AddPartnerActivity وExistingOpening قيدًا مستقلًا للطرف القائم ويعرض أثره قبل الحفظ. يراجع JournalDao الافتتاحيات المحلية ويمنع التكرار ويستخدم AccountingEngine وقت الخادم ويراعي الإقفال. يحافظ AppRepository على الرصيد عند تعديل البيانات. لا ترقية مخطط. نُشرت القوالب وتحققت مطابقتها، ونُشرت partnerOpeningWindow بعد تعديل 7fe5158 لتعمل فورًا للمنشآت المنشأة قبل 1 يناير 2027 فقط حتى نهاية يناير بتوقيت عدن. نجح بناء Debug و98 اختبار وحدة وفحوص SQL والترقية والأسعار والواجهات وتوقيع 127. لم يختبر هاتف أو مستخدم حقيقي أو التزامن بين جهازين. منع التكرار محلي ويستلزم المزامنة قبل التنفيذ. يكفي تحديث التطبيق.

### 130 — 2026-12-30 — Add local accounting questions with source reports
لم يكن هناك مساعد أسئلة. أضيف LocalAssistant وربط ReportListFragment وOperationalDetailActivity والمساعدة بست إجابات ضمن صلاحيات مالية ومخزنية مع فتح التقارير. قراءة محلية فقط دون ترحيل أو تغيير مخطط أو مزامنة. نجح بناء Debug واختبارات الوحدة وقواعد المحاكي و14 اختبار دوال. لم تُختبر شاشة الهاتف. يتطلب تحديث التطبيق. لا يدعم نصوصًا حرة.

### 131 — 2026-12-30 — Link bilingual help and practice topics
كانت الروابط محدودة. يختار ScreenHelpBottomSheet وموارد practice131 لغة الجولات ويضيفان تدريبات الشاشات، ووُثّق المسار في SAFI_PRO_PLAN. لا أثر على القيود أو البيانات أو المزامنة. نجح البناء و98 اختبار وحدة وفحوص SQL والترقية والأسعار والتقارير. نُشر Hosting بنجاح من safi-firebase af9dd48، يلزم تحديث التطبيق وتجربة فتح المتصفح على هاتف. المساعد السابق 2fe7e04.

### 132 — 2026-12-30 — Measure period inventory turnover from ledger balances
كانت المؤشرات تفتقر لدوران المخزون. تجمع PerformanceMetrics وProfitComparison رصيدي 1104 مع صافي 5101 في معاملة قراءة للمخولين وتعرض المدخلات بلغتين عبر turnover132. تحديث مرجع الخطة واختبار PerformanceMetricsTest. لا تغيير للمخطط أو القيود أو المزامنة. نجح Debug واختبار الوحدة والحالات الحدية وفحوص الترقية والتقارير والأسعار. يلزم تحديث التطبيق ومراجعة العرض على الهاتف. الربط السابق 3d3cdc7.

### 133 — 2026-12-30 — Audit requested milestones against both delivery logs
لمنع الخلط بين ترقيم المرفق وتسليمات المستودعين أضيف SAFI_PRO_AUDIT.md بموانع الإغلاق ومعايير القبول. تحقق الفهرس من 40 بندًا و132 رقم تسليم حتى Android 290b819 وFirebase af9dd48. توثيق فقط بلا أثر على الحسابات أو البيانات أو المزامنة أو حاجة لنشر التطبيق. لم تُعد محاكاة الإصدارات التاريخية.

### 134 — 2026-12-30 — Localize amount words and track purchase expiry separately
عولج اعتماد Tafqeet على لغة السياق العام واستبدلت الكتابة اليدوية في AssetReport بمنتقي شهر وسنة. أضيف خيار محلي مفعّل في InvoiceSettingsActivity وPrefsManager لتاريخ الوارد في LotSheet وProductPickerBottomSheet وPurchasesActivity، مع مرجع EXP عند ترك الرمز. رُبط ReportsDao وStockCountReport وReceiptLots بفلتر ExpiryFilter، وInvoiceDao وInvoiceDetailItem بطباعة تاريخ السطر في BarcodePrintActivity بدل تاريخ الصنف مع فصل الملصقات المختلفة. لا تغيير للأرصدة أو الترحيل أو المخطط. تستخدم الصلاحية حقول السطر المتزامنة القائمة ولا تمثل رصيد دفعة. نجح بناء Debug و100 اختبار وحدة والتحقق من التوقيع وفحوص ledger_reports بما فيها تاريخ الأصل ووارد مخزنين، وupgrade_sql وprice_history وreport_surfaces. لم يُجرّب هاتف أو طابعة أو تزامن جهازين. يلزم تحديث التطبيق. الأدلة في safi-firebase 1e813bf تتطلب Hosting فقط.

### 135 — 2026-12-30 — Show receipt expiry on invoice rows and filtered count PDFs
لم يكن تاريخ السطر ظاهرًا في الفاتورة ولم يوضح PDF فلتر التواريخ. يعرض InvoiceItemsAdapter وitem_invoice_detail تاريخ الوارد. يعرض StockCountReport وExpiryFilter التواريخ المطابقة فقط ويطبع StockCountPdf أقربها وعدد الباقي مع توضيح إجمالي الصنف، وتحديث مرجع الخطة. تغيير عرض فقط دون قيود أو تعديل بيانات أو مزامنة. نجح بناء Debug واختبارا ExpiryFilterTest وفحوص SQL والترقية والأسعار والواجهات. لم تُجرّب الطباعة أو شاشة هاتف فعلي. يلزم تحديث التطبيق فقط. نُشر Hosting للمرحلة 134 بنجاح.

### 136 — 2026-12-31 — Queue employee membership atomically and refresh cashier access
كان إنشاء الحساب وشؤون الموظفين يسبق تأكيد العضوية فتضيع محاولة الحفظ، وكانت القائمة تحتفظ بصلاحيات سابقة عند ثبات نطاق المزامنة. يكتب UserEditorBottomSheet بيانات المستخدم ورمزه مع الموظف والحساب والصندوق في معاملة واحدة، وتتابع MemberDelivery وCloudSyncEngine التأكيد عبر saveEmployee الحالية مع رمز طلب خاص بالمنشأة وحماية التعديلات المعلقة. تشمل الطوابير التفعيل وكلمة المرور وتظهر التعارضات بإدارة المستخدمين. يحدّث DeviceSessionWatcher وMainActivity القائمة عند تغير الصلاحيات. ترقية Room 17 إلى 18 تضيف أعمدة اختيارية فارغة دون إعادة إرسال القديم أو تغيير الأرصدة. اجتازت ترقيات 7–17 إلى 18 وفحوص SQL والتقارير والأسعار و103 اختبارات وحدة بينها 28 مفتاح صلاحية واختبار دخول محاكي Firebase. يلزم تحديث هاتف المدير والكاشير ومزامنتهما. لا نشر خادم. لم تختبر شبكة متقطعة على هاتفين، والسجل المالي القديم بلا مستخدم يحتاج ربطًا يدويًا موضحًا في SAFI_PRO_PLAN.

### 137 — 2026-12-31 — Give company announcements a dedicated tone and optional silent mode playback
كانت التعميمات تستخدم صوت القناة العام وقد يصاحبه تنبيه داخلي إضافي. أضيف owner_notice.wav وقناة خاصة في DeveloperMessages وخيار لكل حساب ومنشأة على الهاتف في NotificationsBottomSheet وsheet_notifications وNotificationHelper. يُستخدم مستوى المنبه عند تفعيل الخيار في الصامت مع احترام تعطيل الإشعارات وعدم الإزعاج. لا تعديل للصوت العام أو المحاسبة أو المخطط أو المزامنة. نجح بناء Debug و103 اختبارات وحدة وفحص الصوت والتوقيع. يتطلب تحديث جهاز المستلم وتفعيل الخيار. لم يُختبر وصول FCM أثناء الصامت على هاتف حقيقي. المرحلة السابقة f2742fe.

### 138 — 2026-12-31 — Serialize monthly closing requests and show localized progress
كانت النقرات المتتابعة تكرر قراءة الفترة والشيت. يحجز PeriodReview جلسة للشاشة ويعرض انتظاراً أثناء القراءة والإرسال ويرفض السبب الفارغ ويتجاهل الرد المتأخر بعد مهلة القراءة. استُخرج MonthPicker من AssetReport لاختيار الشهر وأضيفت موارد period138 باللغتين. لا تغيير في الترحيل أو المخطط أو المزامنة. نجح بناء Debug واختبار الوحدة، وبقي اختبار النقر السريع على هاتف مع اتصال ضعيف. يكفي تحديث التطبيق. المرحلة السابقة 55a2963.

### 139 — 2026-12-31 — Localize staff audit changes and resolve report names
كان سجل الرقابة يعرض رموز الصلاحيات والقيم المنطقية والمعرفات دون انتظار واضح. أضيف مؤشر تحميل للصفحات واسترجاع أسماء محلي ثم سحابي للمفقود ضمن المنشأة في StaffHistory، وتسميات محرر الصلاحيات عبر StaffChangeLabels وموارد staff139. عولجت معرفات العمولات والورديات والنشاط وتاريخ مراكز التكلفة في CommissionReview وOperationsReport وCenterReport. عند غياب الاسم يظهر وصف محلي. حُدّث SAFI_PRO_PLAN. لا تعديل للمخطط أو القيود أو كتابة المزامنة. نجح بناء Debug والتوقيع و103 اختبارات وحدة وفحوص staff_history وledger_reports وupgrade_sql وprice_history وreport_surfaces. لم تُجر تجربة فعلية على جهاز بحسابين. يكفي تحديث التطبيق. المرحلة السابقة 2fee148.

### 140 — 2026-12-31 — Trace stock ledger gaps to posted invoices
كان LedgerReview يكرر الفرق الإجمالي دون تفاصيل. يفصل ReportsDao قيمة الرصيد عن الأستاذ 1104 ويقارن تكلفة الحركات بالأثر الدفتري لكل فاتورة مرحّلة مع تمييز المرتجع الحر وفتح المستند وإحالته للمراجعة حسب الصلاحية. هذا فحص للقراءة فقط لا يثبت سبب الفرق ولا يغير الأرصدة أو المزامنة أو المخطط. نجح بناء Debug واختبار الوحدة وledger_reports.py على بيانات اصطناعية تشمل التجزئة والحذف والعكس. لم تختبر بيانات منشأة فعلية. يكفي تحديث التطبيق. المرحلة السابقة 22ee937.

### 141 — 2026-12-31 — Include live monthly requests in the approvals inbox
كان ApprovalCenter يحصي إشعارات الأجهزة والمراجعات فقط. يتابع الآن طلب الفترة للمشرفين ويعرض نوعه وشهره ويحدّث العدد عند القرار أو انتهاء المهلة ويوقف المؤقت بمغادرة الشاشة. تبقى صلاحية القرار للخادم. لا تعديل للقيود أو المخطط أو الكتابة السحابية. نجح بناء Debug واختبارات الوحدة ومنها ApprovalCenterTest واختبارات periods وledgerReviews وfixedAssets في محاكي Firestore من safi-firebase دون تغيير الخادم. بقيت تجربة واجهة جهازين. يكفي تحديث التطبيق. المرحلة السابقة 37ef25e.

### 142 — 2026-12-31 — Connect period decisions to staff names and audit coverage
لم تعرض PeriodReview مقدّم طلب الفترة وصاحب القرار ووقته. رُبطت مع StaffHistory عبر MemberDirectory لقراءة الأسماء ضمن المنشأة وعلى دفعات مع بديل محلي وموارد period142، وأضيف MemberDirectoryTest وفحص staff_history إلى regression.sh. حُدّث SAFI_PRO_AUDIT وSAFI_PRO_PLAN. لا تغيير محاسبي أو ترحيل أو تعديل للمزامنة، وتوجد قراءات إضافية للأعضاء في سجل الفترات. نجح بناء Debug والتوقيع و105 اختبارات Android وخمسة فحوص Python و14 اختبار دوال على محاكي محلي مع safi-firebase عند 1e813bf. لم تختبر واجهة هاتفين أو بيانات حقيقية. يكفي تحديث التطبيق. المرحلة السابقة 7b2532b.

### 143 — 2026-12-31 — Route stock discrepancies separately from missing journals
كانت إحالة المرحلة 140 تتعامل مع وجود القيد باعتباره انتهاء المشكلة. يمرر LedgerReview وApprovalCenter قيم المقارنة لمسار مستقل ويعرضانها قبل الإرسال مع إرشاد مزامنة عند تعذر التحقق. لا تعديل للقيود أو مخطط البيانات أو المزامنة. نجح بناء Debug والوحدة واختبار إحالات المحاكي. بقيت تجربة هاتفين. انشر ledgerReview من safi-firebase عند dcb262d قبل التحديث. المرحلة السابقة 1b88d09.

### 144 — 2026-12-31 — Open the owner dashboard from company settings
أضيف مدخل المالك في SettingsActivity وactivity_settings وportal144 للوحة المستقلة بلغة التطبيق. لا تمرير للهوية في الرابط أو تعديل للقيود أو المزامنة أو المخطط. نجح بناء Debug والوحدة. بقي التحقق من المتصفح على هاتف حقيقي. يتطلب نشر قواعد ودالة ولوحة safi-firebase عند e7abd76 قبل التحديث. المرحلة السابقة 4a438da.

### 144ب — 2026-12-31 — Remove the standalone owner settings link
استُبعدت لوحة المالك حسب الطلب فأزيل رابط SettingsActivity وactivity_settings وموارد portal144. سيُبحث تطبيق لابتوب HTML حسب الموظف وصلاحياته لاحقًا. تأكد غياب الرابط ويعاد البناء في المرحلة التالية. لا تغيير محاسبي أو ترحيل أو مزامنة. يقابله Retire the standalone owner portal before deployment في safi-firebase. المرحلة السابقة 2f90042.

### 145 — 2026-12-31 — Connect saved seller commissions to payroll review
أضيف في ReportsDao وCommissionPlan وCommissionReview أساس التحصيل والصنف وحفظ قاعدة للموظف. يعبئ PayrollSheet اقتراحًا قابلًا للمراجعة مع إبقاء الترحيل والاعتماد كما هما. لا تعديل للمسيرات المرحّلة أو مخطط Room. نجح بناء Debug والوحدة وledger_reports.py على التحصيل الجزئي والعكس والمرتجع وتوزيع الصنف. لم يختبر هاتف فعلي. تنشر قواعد Restrict commission plans to payroll managers من safi-firebase قبل التحديث. السابقة 13753af.

### 146 — 2026-12-31 — Compare Excel statements and confirm unambiguous bank matches
دعم BankComparison وProductWorkbook وBankReport وOperationalDetailActivity قراءة XLSX بجانب CSV مع رفض المعادلات والتقويم غير المدعوم. يظهر اعتماد منفصل عند تطابق الحركات دون التباس بتوقيت عدن. نجح بناء Debug والوحدة وBankWorkbookTest ومحاكي الدالة. لا تغيير للترحيل أو المخطط أو المزامنة. تنشر confirmBankStatement من safi-firebase عند ceb031e قبل التحديث. لم تختبر أجهزة فعلية أو ترحيل فروق. السابقة 61ead38.

### 147 — 2026-12-31 — Trace customer profitability and collection time from financial metrics
أضيفت استعلامات DashboardDao ومؤشرات PerformanceMetrics وشاشات ProfitComparison وموارد metrics147 لمتوسط التحصيل المرجّح وربحية العميل وفتح الفواتير وحساب التعادل بالتكاليف الإضافية المدخلة. حُدّث مرجع الخطة والتدقيق. نجح بناء Debug والوحدة وledger_reports.py بما فيه المرتجعات وفقد التكلفة وعكس السند. لم تختبر الواجهة على هاتف. قراءة فقط دون مخطط أو مزامنة جديدة. يكفي تحديث التطبيق. السابقة 458770b.

### 148 — 2026-12-31 — Include linked payment history in credit sale reviews
أضيف إلى PartnerDao وCreditReview وInvoiceFragment تاريخ أول بيع ومتوسط التحصيل المرجّح وتأخر الفواتير خلال 365 يومًا. تُستبعد السندات المعكوسة ويحسب تكرار التأخر لكل فاتورة مرة واحدة دون الأقساط المتعددة أو غياب الاستحقاق. أضيف تنبيه إرشادي عند تأخر فاتورتين دون تغيير منع البيع أو القيود أو البيانات أو المزامنة. نجح بناء Debug واختبار الوحدة وledger_reports.py. لم تختبر شاشة حقيقية. يلزم تحديث التطبيق فقط. السابقة 8058de5.

### 149 — 2026-12-31 — Explain profit changes with price and quantity effects
يحلل DashboardDao وProfitDrivers وProfitComparison سعر الوحدة الأساسية والكميات وتغير التشكيلة وأثر الخصومات والمرتجع والتكلفة والمصروفات ويطابق الباقي مع إجمالي تغير الربح. حُدّث التدقيق والمرجع. لا تعديل للبيانات أو المزامنة أو القيود. نجح بناء Debug والوحدة وفحوص Python الخمسة واختبارات الدوال في المحاكي. لم تختبر بيانات منشأة حقيقية أو شاشتان فعليتان. يكفي تحديث التطبيق للتحليل. السابقة e23bade.

### 150 — 2026-12-31 — Apply customer contracts and configurable selling price lists
اقتصر التسعير على الجملة والتاريخ والتجزئة. أضيف PriceBook وPriceSettings وربطهما بإعدادات الفاتورة وSalesViewModel وSellingPrice لعقد وقائمة بالعملة الأساسية والوحدة، مع ترتيب محلي وتنبيه عند تعذر التحقق. لا تعديل لقاعدة Room أو الفواتير القديمة أو القيود. الأسعار عبر Firestore وتتطلب نشر قواعد 7bd3989. نجح بناء Debug و113 اختبار وحدة وخمسة فحوص Python. لم تختبر أجهزة فعلية أو بيانات إنتاج. السابقة b641288.

### 151 — 2026-12-31 — Import reviewed base unit price lists from Excel
بعد إدخال الأسعار منفردة أضيفت معاينة دفعة في InvoiceSettingsActivity وPriceWorkbook وPriceImport. يتحقق التطبيق من المطابقة والتكرار ويقارن نسخة كل سعر داخل معاملة Firestore. لا تعديل للمخزون أو القيود أو Room. نجح Debug والتحقق من التوقيع و116 اختبار وحدة وخمسة فحوص Python وقراءة نسختين من القالبين بعد التعبئة. نجح اختبار الدفعة بالمحاكي في 2e660b5. انشر Hosting وقواعد الأسعار قبل التحديث. لم يختبر جهاز فعلي أو إنتاج. السابقة 6f1dd37.

### 152 — 2026-12-31 — Schedule permission scoped installment reminders
كان التقرير يتطلب فتحه يدويًا. يربط SyncManager مهمة InstallmentWorker بتصفية DebtAging وبيانات CashForecast المحلية لفتح التقرير من تذكير مجمع مرة يوميًا. لا تعديل للقيود أو المخطط أو الرفع. نجح بناء Debug و117 اختبارًا تشمل السداد الجزئي والكامل وعدم المطابقة وحدود الوقت. لم يختبر تشغيل الخلفية والإذن على هاتف. يلزم تحديث التطبيق فقط. السابقة 6cfe0d1.

### 153 — 2026-12-31 — Convert reorder baskets into supplier purchase drafts
كانت السلة للمشاركة فقط. يربط PurchaseRequest وReorderReport الأصناف بمعرفاتها ومورد ومخزن في معاملة Room واحدة. يفصل ReportsDao المسودات المفتوحة عن الرصيد الفعلي. لا تغيير للمخطط أو المزامنة، ولا قيد قبل الترحيل المعتاد. نجح بناء Debug والوحدة وledger_reports.py بما فيه تحويل الوحدة والحذف والإلغاء والترحيل. لم يختبر الاستلام على جهاز. التحديث للتطبيق فقط. السابقة 64206d5.

### 154 — 2026-12-31 — Review recurring quick expenses before posting
كان إدخال المصروف يدويًا في كل مرة. أضيف ExpenseSchedule وجرى ربطه بشيت QuickExpenseBottomSheet مع تثبيت بيانات الحفظ والتحقق من العملة والصندوق وإعادة أخطاء الحفظ إلى واجهة المستخدم. جدول محلي للحساب، ومعرف ثابت لكل استحقاق وفحص سابق للسند داخل المعاملة. لا تغيير للمخطط أو مزامنة السند ولا صرف تلقائي. نجح Debug و118 اختبارًا وخمسة فحوص Python، منها اختبار التواريخ وثبات المعرف. لم تختبر استعادة العملية على هاتف أو أجهزة متعددة. يكفي تحديث التطبيق. السابقة 0284f82.

### 155 — 2026-12-31 — Import leaf accounts with reviewed opening balances
أضيف AccountWorkbook وقالبان وربط الإعدادات وOperationalDetailActivity وProductImport بمعاينة للمالك وتحقق متكرر ضمن معاملة Room. تنشأ حسابات جديدة وقيود افتتاحية عبر المحرك ثم تطلب المزامنة المعتادة دون تغيير المخطط. نجح Debug و122 اختبارًا تشمل القالبين واتجاه الرصيد والتكرار والحساب المحمي. لم تختبر المزامنة على جهازين أو بيانات حقيقية. حدّث التطبيق وانشر Hosting للقوالب في 7a50504. السابقة 50825e3.

### 156 — 2026-12-31 — Import opening inventory alongside new products
كان الاستيراد بلا مخزون. أضيف عمودان اختياريان إلى قوالب المنتجات وProductWorkbook وProductImport. يطابق التطبيق المخزن ويعيد التحقق منه قبل حفظ الصنف وحركته وقيده. يرفض AccountingEngine غياب حساب المخزون أو رأس المال أو تعطيله بدل تخطي القيد. المزامنة المعتادة دون ترقية مخطط. نجح Debug و123 اختبارًا تشمل القالب القديم والجديد ورفض كمية غير صالحة. لم يختبر ترحيل على جهاز حقيقي. حدّث التطبيق قبل نشر Hosting من 84c2c46. السابقة c3bc968.

### 157 — 2026-12-31 — Review daily and monthly period locks
أضيف الإقفال اليومي إلى PeriodReview وApprovalCenter والموارد بجوار الشهري. يستخدم حد القفل القائم دون تغيير القيود. نجح البناء و123 اختبارًا قبل دمج تحديث الأصول. لم يختبر جهاز. انشر managePeriod من Preserve period boundaries across daily and monthly approvals. السابقة 1ba1355.

### 158 — 2026-12-31 — Bind validated category and depreciation accounts
كان حساب الأصل معروضًا فقط وسمح المحرر باستبدال الاختيار. عُدّل AssetReport وAssetCategorySeeder لربط الحسابات والتحقق من طبيعتها ومزامنتها وعدم تحويل حساب له حركة إلى مجموعة. صححت الموارد وأضيف مخطط 19. اجتاز Debug والوحدة واختبار الترقية من 7–18. نجح اختبار مولد ١ بالمحاكي في e536158. لا قيد شراء عند تسجيل أصل قائم. لم يختبر هاتف. حدّث التطبيق وانشر manageAssets. السابقة 955f069.

### 159 — 2026-12-31 — D1 clarify report chart shares and reference marks
طُوّر ReportChart بمسارات وتدرج وعزل اتجاه الأرقام، وحصص ومتوسط للفئات القابلة للجمع فقط، ومحصلة موقعة لأثر الربح. لا تغيير للبيانات أو المحاسبة أو المزامنة. نجح بناء Debug والوحدة. لم يختبر بصريًا على هاتف. حدّث التطبيق فقط. السابقة f750a54.

### 160 — 2026-12-31 — D2 structure operational report cards and ratio badges
بعد مراجعة item_operational_report.xml استُبدل عرض القيم كنص واحد بحقول وشارات وشريط نسبة في ReportPanel وReportValue مع إبقاء النص الحر. نجحت الوحدة والبناء وreport_surfaces.py. لا أثر للبيانات أو المزامنة أو القيود. لم تختبر شاشة فعلية. يلزم تحديث التطبيق. السابقة 92dc17e.

### 161 — 2026-12-31 — D3 display scoped report indicators and sections
السابقة b7db6ce. كانت الملخصات نصوصاً متتابعة. أضفنا في ReportPanel وOperationalDetailActivity وReportChart شريط مؤشرات وفواصل مع موارد report161 باللغتين. تعرض CashForecast وCenterReport وProfitComparison مؤشرات التقرير، ويحدث StockCountReport وStaffHistory والقوائم العامة عدادات النتائج عند البحث. لا يغير البحث إجماليات الفترة المالية. نجح بناء Debug والتحقق من التوقيع و125 اختباراً وفحوص ledger_reports وupgrade_sql وprice_history وreport_surfaces وstaff_history. لم تتوفر تجربة مرئية على هاتف. لا تعديل للبيانات أو القيود أو المزامنة ولا نشر سحابي لهذه الدفعة.

### 162 — 2026-12-31 — Cache asset pages and cost allocations by company and user
السابقة f41ec55. كان AssetReport وCenterReport يطلبان السجل والتوزيع عند كل فتح. يقرأ ReportStore نسخة SQLite محلية معزولة عن النسخ الاحتياطي، ويجلب الصفحات والمفاتيح المفقودة ويحفظ التوزيع المؤكد حتى عند إلغائه. أضفنا وقت النسخة والتحديث اليدوي في OperationalDetailActivity وموارد local162. لا تغيير لقاعدة Room أو القيود أو دوال الخادم. يلزم اتصال لأول قراءة وللحفظ وتحديث تغييرات الأجهزة الأخرى. نجح بناء Debug واختبار الوحدات وledger_reports. لم يختبر على هاتف. يكفي تحديث التطبيق.

### 163 — 2026-12-31 — Guide cost center assignment and preview balanced shares
السابقة 031427d. كان إدخال النسب يدوياً دون توضيح المبالغ. في CenterReport وCostAllocation ينشأ المركز من أول عملية محفوظة باسمه ويُقترح من توزيعات الجهاز، مع كامل المبلغ تلقائياً أو تقسيم متساوٍ قابل للتعديل ومعاينة ضمن الفترة. حدّثنا تعليمات screen_steps وlocal162 بالعربية والإنجليزية. لا إنشاء حساب أو قيد جديد، ولا تغيير لآلية ربط الفاتورة بتكلفتها. عند تعذر الجلب نفصل التوزيع المجهول عن غير الموزع، ويمسح ReportStore نسخة المستخدم للمنشأة عند رفض صلاحية القراءة في AssetReport أو المراكز. لا ترحيل أو تعديل للسحابة، يكفي تحديث التطبيق. نجح بناء Debug والتحقق من توقيعه و126 اختبار وحدة منها CostAllocationTest وفحوص report_store وledger_reports وreport_surfaces واختبار costCenters.test.js بمحاكي Firestore. لم تختبر الواجهة على هاتف أو بيئة الإنتاج.

### 164 — 2026-12-31 — Show daily cash balances and the first projected shortfall
السابقة 5e8c0ec. أضفنا في CashForecast وForecastTotals وموارد forecast164 كشفًا يوميًا مع أدنى رصيد وأول عجز لتوضيح ما يخفيه إجمالي نهاية الفترة. تحقق ForecastTotalsTest من عجز مؤقت يسبق تحصيلًا. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف. لا ترحيل لقاعدة البيانات أو تغيير للقيود والمزامنة. يكفي تحديث التطبيق.

### 165 — 2026-12-31 — Include optional monthly obligations in cash projections
السابقة f0b6bba. لم تدخل الالتزامات الشهرية غير المسجلة في التقرير. أضفنا في CashForecast وForecastTotals وموارد forecast164 تقديرات مؤقتة للرواتب والإيجار والمبالغ الأخرى بالعملة الأساسية. يراعي الاحتساب قصر الشهر دون تغيير موعد الشهر التالي. اختبر ForecastTotalsTest فبراير الكبيس وحدود الفترة. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف. لا ترحيل لقاعدة البيانات أو تغيير للقيود والمزامنة. يكفي تحديث التطبيق.

### 166 — 2026-12-31 — Compare partial collection scenarios and funding needs
السابقة d47e9fa. كان التوقع يفترض التحصيل الكامل. أضفنا في CashForecast وForecastTotals والموارد باللغتين سيناريوهات التحصيل وتغطية العجز وإعادة الضبط وحدثنا الخطة والتدقيق. اختُبر توازن التقريب وثبات الدفعات وفحوص ledger_reports وreport_store وreport_surfaces وupgrade_sql. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف. لا ترحيل لقاعدة البيانات أو تغيير للقيود والمزامنة. يكفي تحديث التطبيق.

### 167 — 2026-12-31 — Populate depreciation accounts when preparing the chart
السابقة e9e4169. كانت ترقية 19 تملأ التصنيفات فقط ولا يستدعى AssetCategorySeeder إلا من نموذج الأصل. يستدعيه AppDatabase عند إنشاء المنشأة وAccountsActivity عند تحميل الدليل للمدير أو مخوّل إدارة الحسابات بعد ظهور 12 و52. يضيف الحسابات الناقصة بمعرفات مشتقة من الأب والرمز ويتركها للمزامنة، ويحذّر من التعارض دون نقل حركات أو تغيير أرصدة. يترجم AccountsTreeAdapter التسميات الافتراضية. نجح بناء Debug وتحقق التوقيع واختبارات الوحدات ومنها AssetCategorySeederTest للتكرار والأرشفة وحماية الحساب المستخدم ونجح upgrade_sql وledger_reports. لم يختبر على هاتف أو مزامنة إنتاجية. لا تعديل للمخطط أو للدوال، يكفي تحديث التطبيق وفتح الدليل.

### 168 — 2026-12-31 — Prepare depreciation choices before editing and validate individual fields
السابقة 47d14f7. كان تعديل الأصل لا يجهز الحسابات الناقصة ويعرض خطأ التكلفة عند تعذر تحديد الحساب. وحّدنا تجهيز القوائم في AssetReport وربطنا الاختيار بالرمز وأضفنا موارد asset168 للحقول والتعارضات باللغتين. يدعم AssetCategorySeeder استعادة المجموعات المفقودة تحت الجذور السليمة والمستوى القديم ويرفض تحويل مجموعة مستخدمة. لا ترحيل لمخطط القاعدة أو إنشاء قيد أو تعديل أرصدة. الحسابات المضافة تتبع المزامنة القائمة. نجح بناء Debug والتوقيع واختبارات الوحدات ومنها AssetCategorySeederTest وفحوص ledger_reports وupgrade_sql وreport_surfaces واختبار fixedAssets في محاكي Firestore. لم تتوفر بيانات المنشأة أو تجربة لمس على هاتف. يكفي تحديث التطبيق لهذه الدفعة.

### 169 — 2026-12-31 — Resolve debt reminder language from app and system locale
السابقة 6fb2919. استبدل DebtCollectionBottomSheet وDebtCollectionHelper مقارنة ar الحرفية بحل لغة الشاشة عند اختيار النظام واسم المنشأة بحسب اللغة مع بديل. اختبر ReminderTest العربية والإنجليزية والتاريخ والرصيد. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف ولم تُرسل رسائل. لا ترحيل أو تغيير للقيود والمزامنة. يكفي تحديث التطبيق.

### 170 — 2026-12-31 — Preview due-only reminders and use transaction dates
السابقة 6e89144. أضفنا معاينة ونسخ رسالة المستحق حتى اليوم أو الفئة المختارة في DebtCollectionBottomSheet وDebtAging وموارد debt170. استبعد PartnerDao تعديل بيانات الطرف من تاريخ آخر حركة. تحقق DebtAgingTest وledger_reports من السداد الجزئي والمستقبل والأرصدة غير المطابقة وتاريخ الفاتورة. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف ولم تُرسل رسائل. لا ترحيل أو تغيير للقيود والمزامنة. يكفي تحديث التطبيق.

### 171 — 2026-12-31 — Separate today from overdue and verify Room 20 upgrades
السابقة c992b85 ثم a1fdf06. فصلنا مستحقات اليوم في DebtCollectionBottomSheet وDebtAging وربطنا تصفية أعمار الذمم بالبحث والمجموع في CashForecast وOperationalDetailActivity. أرفقنا مخطط Room 20 وحدثنا اختبارات الإصدار. نجح upgrade_sql من 7 حتى 19 إلى 20 مع بقاء حقول التشغيلات القديمة فارغة دون تخمين. يكفي تحديث التطبيق. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف ولم تُرسل رسائل. لا تغيير للقيود أو المزامنة.

### 172 — 2026-12-31 — Connect drawer and screen help to the published bilingual guide and normalize building labels
بعد 1a1fb63 أضفنا في MainActivity وScreenHelpBottomSheet وتخطيط المساعدة والموارد رابط الدليل قبل الخروج وداخل التعليمات. طابقنا safi_pro_guide.html مع نشر Firebase ed60aac بعد حذف السيناريو والروابط والرموز وإعادة تصميم الصلاحيات. تحققنا من HTTP 200 وتطابق البصمة وعرض 320 بكسل. صحح AppDatabase وFixedAssetCategoryDao وAssetCategorySeeder اسم مباني للسجلات الافتراضية المطابقة فقط، وتتم مزامنة الأسماء المصححة بالآلية القائمة. نجحت اختبارات ledger_reports وupgrade_sql وreport_surfaces وreport_store. يلزم تحديث التطبيق دون ترحيل جديد. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف ولم تُرسل رسائل. لا تغيير للقيود أو المزامنة.

### 173 — 2026-12-31 — Exclude disposed assets from active page totals and refresh disposal postings
بعد 6b70086 وفي مقابل 4c8bea7 للخادم، صحح AssetReport وملفا strings احتساب الأصل المستبعد ضمن مؤشرات الصفحة ومنعا تعديل حساباته وميّزا حالته، مع طلب تحديث فوري عبر المزامنة القائمة بعد الاستبعاد. حدّثنا SAFI_PRO_PLAN. نجح اختبار الإعدام على المحاكي. يلزم تحديث التطبيق والتحقق من الدالة قبل البيع الفعلي. لا ترحيل أو تعديل بيانات قديمة. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف ولم تُرسل رسائل. لا تغيير للقيود أو المزامنة.

### 174 — 2026-12-31 — Carry purchased lots through stock sync and issue tracked sales by earliest valid expiry
بعد d0a2fcb ومراجعة 4c8bea7 لم يكن مسارا ترحيل الشراء يكتبان حقلي الإصدار 20. ربطنا InvoiceDao وInvoiceDetailItem وAccountingEngine وStockMovementDao وLotIssue وCloudSyncEngine للحركات الجديدة دون تخمين التاريخ القديم. اختبرنا التجزئة وعزل المخازن والصلاحية عبر LotIssueTest وledger_reports ونجحت اختبارات الترقية والتقارير والأسعار والموظفين. لا تغيير للقيد أو متوسط التكلفة أو بروتوكول المزامنة عدا تمرير حقلي التشغيلة الاختياريين. يلزم تحديث الأجهزة واختبار التزامن والمرتجعات قبل التعميم. نجح بناء Debug واختبارات الوحدات. لم تُختبر الواجهة على هاتف ولم تُرسل رسائل. لا تغيير للقيود أو المزامنة.

### 175 — 2027-01-01 — Expire accounting requests in the approval inbox
بعد 51b1e56 كان عداد مركز الموافقات يحتفظ بالمراجعات منتهية المهلة. يحسب ApprovalCenter أقرب مهلة للمراجعة أو الإقفال ويعيد العرض عندها دون حذف الإشعارات القديمة التي لا تحمل مهلة. يرتبط بتغيير ledgerReview بعد 4c8bea7 في سجل الخادم. نجح بناء Debug واختبارات الوحدة ولم يُختبر هاتف. يتطلب تحديث التطبيق ونشر الدالة للطلبات الجديدة، دون ترحيل أو تغيير قيود أو مزامنة.

### 176 — 2027-01-01 — Preserve unambiguous linked return lots
بعد c9fce83 كانت حركات مرتجعات البيع والشراء تفقد التشغيلة حتى عند معرفة المصدر. ربط AccountingEngine وLotIssue الحركة بالمصدر المتطابق دون اختلاق بيانات للمرتجع الحر أو المختلط. تنتقل الحقول مع مزامنة 174، ولا تغيير في التكلفة أو القيود أو المخطط أو بيانات الماضي. نجح Debug و144 اختبارًا بينها LotIssueTest وفحص ledger_reports. يلزم تحديث التطبيق واختبار هاتفين، لا تغيير للخادم 6c0d24f.

### 177 — 2027-01-01 — Reject stale local stock counts before settlement
بعد a9101ce كانت تسوية الفرق تستخدم رصيد بدء العد حتى بعد تغيّره. يفحص AccountingEngine وStockAuditHelper الرصيد والتكلفة والمخزن والتكرار قبل أي حركة داخل معاملة Room. يمنع StockAuditBottomSheet خلط نتائج تحميل المخازن ويقصر أمين المخزن على مخزنه، ويشرح الرفض باللغتين. نجح Debug واختبار StockCountGuardTest وفحوص SQL والترقية والتقارير والأسماء والأسعار. لا تغيير لحسابات التسوية أو ترحيل للبيانات أو تغيير للمزامنة. يلزم تحديث التطبيق. لم يُختبر التزامن بين هاتفين. نُشرت دالة مراجعة الخادم 6c0d24f بنجاح.

### 178 — 2027-01-01 — Edit warehouse contact details in a localized sheet
بعد e75ba64 طوّرنا شيت إضافة المخزن داخل AddProductActivity وأضفنا تعديل المحدد. أضاف Store وAppDatabase والمخطط 21 ثلاثة حقول نصية اختيارية مع إبقاء الموقع والأرصدة دون تغيير. يحفظ ProductViewModel في معاملة ويمرر CloudSyncEngine الحقول مع المخزن دون استبدال الحقول الغائبة بقيم من هاتف قديم. لا تغيير قيود أو صلاحيات للأمين. نجح Debug واختبارات الوحدة وupgrade_sql للمسارات 7–20 إلى 21 وفحوص التقارير والأسعار والموظفين. يلزم تحديث التطبيق ومراجعة الشيت على هاتف، ولا يلزم نشر خادم لتلك الحقول مع 795900d.

### 179 — 2027-01-01 — Review cloud expense occurrences before posting
بعد a4358c3 ونشر دالة 795900d في 53058068656 ربط QuickExpenseBottomSheet وExpenseSchedule والموارد الثنائية جدولًا سحابيًا اختياريًا دون تغيير الجداول المحلية. يسبق الحجز إنشاء السند المعتاد ومعرفه من الدورة نفسها ويُطلب تحديث المزامنة عند الحفظ. لا ترحيل تلقائي ولا تعديل للمخطط. نجح Debug و147 اختبارًا منها ExpenseScheduleTest، واختبار تنافس طلبين على المحاكي. يلزم تحديث التطبيق واختبار هاتفين، وقد يبقى الحجز عند فقد الجهاز قبل المزامنة.

### 180 — 2027-01-01 — Transfer saved products between warehouses
بعد a83d774 وربطًا بالخادم 476d5c2 أضفنا WarehouseTransfer وزرًا في AddProductActivity وتخطيطه مع موارد عربية وإنجليزية. يمنع الخادم التكرار واختلاف الرصيد والنقل بين فروع مختلفة. تظهر حركتان متقابلتان في المزامنة المعتادة دون إعادة تقييم المخزون أو قيد مالي أو ترحيل لقاعدة البيانات. نجح بناء Debug واختبار الوحدات ومحاكاة التحويل المتزامن. يتطلب تحديث التطبيق ونشر transferStock. لم يُختبر هاتف أو مخزون إنتاج فعلي.

### 181 — 2027-01-01 — Submit and review shared warehouse counts
بعد d32018b رُبط StockAuditBottomSheet وتخطيطه وموارده الثنائية بجلسات الخادم 564d58f المنشورة في 53059401680. الإرسال لا يرحل. الاعتماد يرحّل الحركات والقيد الصافي ويستدعي المزامنة دون ترقية. نجح بناء Debug واختبارات الوحدة ومحاكاة اعتمادين متزامنين. يلزم تحديث التطبيق وفحص هاتفين ومراجعة دليل الحسابات الفعلي قبل الجرد. لا يوجد قفل لأجهزة البيع غير المتصلة.

### 182 — 2027-01-01 — Quarantine expired stock and record deliberate disposal
بعد 5a70097 ومع نشر 3d650c2 عبر 53125628246 عالجنا في AccountingEngine وStockMovementDao وLotIssue الالتفاف على الصلاحية عبر كمية غير متتبعة، ووحدنا نهاية اليوم في StockAuditHelper. أضيف ExpiredInventory ضمن AddProductActivity باللغتين. الترحيل على الخادم فقط ويزامن الحركة والقيد دون ترحيل مخطط. نجح بناء Debug و149 اختبار وحدة وفحص SQL و3 اختبارات محاكي. يتطلب تحديث التطبيق. لم يُختبر هاتف أو إتلاف حقيقي، ولا يمكن تتبع بيانات مفقودة تاريخيًا.

### 183 — 2027-01-01 — تنبيه مبكر قابل للتعديل
بعد af08325 ومع خادم 3d650c2 استبدلنا المهلة الثابتة بإعداد محلي لكل منشأة من 1 إلى 365 يومًا افتراضيه 30. ربطنا InvoiceSettingsActivity والموارد الثنائية وDashboardDao وMainActivity وMainViewModel وReceiptLots وStockAuditHelper وProductListActivity وStockAuditBottomSheet وExpiryWorker وSyncManager لتنبيه المستخدم النشط ضمن المخازن المسموحة وفتح الجرد. لا تغيير في القيود أو المخطط أو المزامنة السحابية. يلزم تحديث التطبيق فقط. نجح بناء Debug و150 اختبار وحدة وفحوص SQL والترقية ومنها حد 30 و31 ونفاد الدفعة. لم يختبر وصول الإشعار على هاتف فعلي.

### 184 — 2027-01-01 — Show remaining batches alongside purchase history
بعد de51623 كان تقرير ReceiptLots يعرض الاستلام فقط. أضيف استعلام ReportsDao لصافي الحركات حسب المخزن والدفعة، وزر للسجل وموارد lots118 باللغتين. نجحت فحوص ledger_reports وreport_surfaces وبناء Debug واختبارات الوحدة. لا تعديل للقيود أو البيانات أو المزامنة، يلزم تحديث التطبيق فقط. لم يفحص التبديل على هاتف فعلي.

### 185 — 2027-01-01 — Guard purchase returns against exhausted batches
بعد a8d0f11 كان فحص المخزن الإجمالي في AccountingEngine يسمح بإرجاع وحدات من تشغيلة نفدت. يتحقق الآن داخل معاملة الترحيل من رصيد التشغيلة الأصلية أو المتاح غير المتتبع للمرتجع الحر عبر StockMovementDao مع رسائل lots118 باللغتين. يمنع الحركة والقيد عند الفشل دون تغيير طريقة التكلفة. لا ترقية أو تغيير سحابي، يلزم تحديث الأجهزة ومزامنتها. نجح بناء Debug واختبارات الوحدة وledger_reports وreport_store. اختُبرت استعلامات العزل والنفاد محليًا ولم تُجرّب فاتورة على جهاز أو عمليتا إرجاع متزامنتان من جهازين.

### 186 — 2027-01-01 — Move transfers and expired stock disposal to the inventory drawer
بعد 7980d4b تطلبت العمليتان فتح محرر كل صنف. أزيل الزران من AddProductActivity وتخطيطه وأضيف مساران في MainActivity ضمن الأصناف والمخازن حسب الصلاحية. سجلنا StockOperationsActivity في Manifest بواجهتين مشتركتَي التخطيط وموارد operations186 باللغتين. يفصل StockMovementDao الرصيد القابل للتحويل عن المنتهي حسب المخزن والتشغيلة وتاريخ الصنف للرصيد القديم، ويرصد التحديثات المحلية. يثبّت WarehouseTransfer المصدر ويفلتر ExpiredInventory الدفعات بالمخزن قبل الاعتماد. لا تغيير للقيود أو البيانات أو مخطط Room أو المزامنة أو دوال الخادم 3d650c2. يلزم تحديث التطبيق فقط. نجح بناء Debug وفحص توقيعه واختبارات الوحدة وledger_reports وreport_surfaces وreport_store وupgrade_sql. لم يُختبر العرض على جهاز فعلي أو تنفيذ تحويل أو إتلاف حقيقي.

### 187 — 2027-01-01 — Allocate one partner voucher across open invoices
بعد 9b9226a ومع اختبار الأجهزة 2c46348، كان التحصيل العام يتوزع بالأقدم فقط. أضيف اختيار التوزيع للسند السريع في QuickVoucherBottomSheet وموارده واحتساب الأنصبة في DebtAging وPartnerDao والتحقق من الأرصدة داخل معاملة AppRepository. سند وقيد واحد بالقيمة الأصلية. يحفظ Voucher وCloudSyncEngine الأنصبة بالعملة الأساسية. ترقية AppDatabase إلى 22 تضيف debt_split اختياريًا، ويعني غيابه استمرار المعالجة السابقة. يلزم تحديث جميع الأجهزة لعرض التوزيع. نجح Debug و151 اختبارًا وفحص ledger_reports وترقيات 7 إلى 21 نحو 22 مع حفظ السندات. لم يختبر جهاز فعلي أو سداد متزامن دون اتصال.

### 188 — 2027-01-01 — Reconcile centers and expose period, approval and sync checks
بعد 7ae17bf وبالارتباط مع 2c46348 أضيف في ReportsDao وPeriodReview فحص نهاية السنة السابقة دون استدعاء الإقفال القديم غير المتزامن، وفي CenterReport مطابقة الإجماليات قبل العرض. أضاف StockAuditBottomSheet وApprovalCenter المهل وSyncCenter وUsersActivity مراجعة التكرارات وتوجيه تعارض الموظف للمخوّل مع موارد phase188 باللغتين. للقراءة فقط بلا تعديل للقيود أو المخطط بعد 22 أو قواعد السحابة. نجح Debug و151 اختبار وحدة وستة فحوص Python وسبعة اختبارات دوال وقواعد الفترات والإشعارات بالمحاكي. يلزم تحديث التطبيق فقط. لم تُختبر أجهزة فعلية. الإقفال السنوي النهائي واستثناءات البيع ودمج نسخ المستندات غير مكتملة كما يوضح SAFI_PRO_PLAN.

### 189 — 2027-01-01 — Configure product expiry alerts and guide closed draft correction
بعد 4f73304 كان حد الأيام عامًا ورسالة القفل مبتورة. أضاف Product وAppDatabase وترقية 22 إلى 23 حقل expiry_warning_days اختياريًا، وتعني NULL توريث الإعداد السابق دون مسح البيانات. حفظه AddProductActivity وCloudSyncEngine وربطته استعلامات DashboardDao وReportsDao والرئيسية والجرد وExpiryWorker وReceiptLots بالتشغيلات المتبقية. حسّن PeriodLock استقبال تأكيد الخادم بعد الكاش وعرض تاريخي المستند والقفل. يعرض InvoiceFragment تصحيحًا صريحًا للمسودة قبل الترحيل العادي والمتعدد. لا تجاوز للقفل ولا تعديل للقيد أو المستند المرحّل. نجح بناء Debug وتوقيعه و152 اختبار وحدة وستة فحوص Python تشمل حدود الأيام وترقيات 7–22 إلى 23 وتعديل تاريخ المسودة فقط. يتطلب تحديث الأجهزة دون نشر دوال. لم تُفحص بيانات المنشأة أو هاتف فعلي أو مزامنة جهازين.

### 190 — 2027-01-01 — Show credit controls only for overdue balances and highlight due dates
بعد مراجعة 611f62b وd6000d8 وFirebase ‏8f485cf، عالجنا ظهور الأقساط والتقييم دون متأخرات في InvoiceFragment وCreditReview، واستبدلنا نص الاستحقاق بزر تقويم في fragment_invoice. بقيت الخطة السابقة متاحة من الزر. لا تغيير للقيود أو البيانات أو الصلاحيات أو المزامنة، يلزم تحديث التطبيق فقط. نجح بناء Debug وتوقيعه واختبارات الوحدة ومنها CreditReviewTest وفحص report_surfaces. لم تتم المعاينة على هاتف. صفحة حذف الحساب تتضمن إعدادات مؤقتة ولم نجد دالتها في المستودع، ولا نشر سحابي في هذه المرحلة.

## 2027-01-01 | 191 | إتاحة طلب حذف الحساب ومراجعة وصف المتجر
لم يكن طلب الحذف متاحًا من الإعدادات وكانت مقترحات المتجر تتضمن وعودًا غير مؤكدة. ربطنا SettingsActivity وactivity_settings وموارد strings بالعربية والإنجليزية بصفحة الحذف بلغة التطبيق. يشير Safi_Pro_Google_Play_Listing_ASO.md إلى GOOGLE_PLAY_FINAL.md بنصوص مراجعة مستقلة. يقابلها safi-firebase 07b7940 المرحلة 161. لا تغيير محاسبي أو ترحيل أو تعديل للمزامنة. نجح assembleDebug و153 اختبار وحدة وقياس الحقول الستة. لم يُختبر هاتف فعلي أو حساب حي ولم يُنشر إصدار Google Play. يلزم تحديث التطبيق وتكليف الدعم بمعالجة الطلبات بعد المهلة.

## 2027-01-01 | 192 | تنبيه حذف المنشأة ونقل تنبيه الصلاحية للإشعارات
كان تنبيه الصلاحية في الرئيسية ولا توجد متابعة للطلب. حدّثنا MainActivity وNotificationsBottomSheet وتخطيطي content_dashboard_enhanced وsheet_notifications وموارد اللغتين. للمالك عداد وأمر إلغاء وفتح تأكيد الحذف الفوري عبر المتصفح. يتحدث عند العودة وكل خمس دقائق في الواجهة. انتقل تنبيه المخزون لشيت الإشعارات مع فتح تقرير الصلاحية. حدّثنا PhaseCVerificationTest ليتحقق من الموضع الجديد وGOOGLE_PLAY_FINAL.md. نجح assembleDebug و153 اختبارًا بعد تصحيح فحص الموضع القديم. لا ترحيل أو تغيير للقيود أو المزامنة محليًا. الحذف السحابي دائم حسب safi-firebase 8622e24 مرحلة 162. يلزم تحديث التطبيق والدالتين. لم نختبر هاتفًا فعليًا أو حسابًا حقيقيًا.

## 2027-01-01 | 193 | تحديث تقارير المراكز والأصول بإشارة المزامنة
كانت القيم القديمة تستمر حتى التحديث اليدوي. يقرأ CloudBeaconWatcher إشارتين منفصلتين من المنارة الحالية ويقارن ReportStore النسخة عبر ReportRevision عند فتح CenterReport وAssetReport مع الاحتفاظ بالنسخة السابقة دون شبكة. لا ترحيل أو تعديل للقيود. نجح بناء التطبيق و156 اختبارًا منها ReportRevisionTest. لم يُختبر جهازان حقيقيان. يلزم تحديث التطبيق ودالتي safi-firebase 27bdd98 مرحلة 164. حُدّث SAFI_PRO_PLAN.md.

## 2027-01-01 | 194 | توحيد المعلقات وتفصيلها
كان العدد يشمل الورديات دون أرقامها. وحّدنا المصدر في ReportsDao وربطنا PendingSummary وSyncCenter وموارد sync114 باللغتين. إضافة تفصيل 13 نوعًا. قراءة فقط دون ترحيل أو تغيير حركة الرفع أو المحاسبة. نجح البناء و157 اختبارًا ومنها PendingSummaryTest وفحص SQLite في tools/check_pending_uploads.py. لا اختبار هاتف. تحديث التطبيق فقط. تأكد نشر دالتي المرحلة السابقة safi-firebase 27bdd98.

## 2027-01-01 | 195 | معاينة أرصدة نهاية السنة
كان فحص السنة يعرض عدد الفجوات والمعلقات فقط. يقرأ PeriodReview وAnnualReview صافي الحسابات في معاملة واحدة حتى نهاية السنة مع فتح التقارير وربط موارد phase188. لا تسجيل أو مزامنة أو ترحيل. نجح فحص tools/check_annual_cutoff.py و159 اختبارًا منها AnnualReviewTest. لم يختبر هاتف. تحديث التطبيق فقط وتوثيق SAFI_PRO_PLAN.md.

## 2027-01-01 | 196 | تأكيد أرصدة السنة سحابيًا قبل الحفظ المحلي
كان YearClosingEngine يحفظ الرصيد الحالي والسنة محليًا قبل التأكيد. الآن تُحسب الأرصدة إلى حدّ السنة وتُرفع للمطابقة ولا تُحفظ إلا بعد رد مطابق داخل معاملة محلية. يتيح PeriodReview التأكيد الصريح عند استيفاء شروط الفحص بموارد phase188 العربية والإنجليزية. يثبت أرصدة السنة ولا يرحّل أرباحًا. لا ترحيل قاعدة أو تعديل اعتماد سابق. يلزم إصدار التطبيق مع closeFiscalYear وmanagePeriod من safi-firebase 8136a9d مرحلة 165. نجح البناء و159 اختبارًا وفحصا SQLite ومجموعات المحاكي الأربع. لا اختبار هاتف أو بيانات حقيقية أو حمل كبير. الشرح والقيود في SAFI_PRO_PLAN.md.

## 2027-01-02 | 197 و198 | شارة الصلاحية وتوقيت المنشأة
كان الجرس يحسب إشعارات السحابة فقط. تجمع NotificationHelper وExpiryNotice عداد السحابة مع تنبيه محلي واحد وتثبت القراءة حسب المستخدم والمنشأة على الجهاز. ربطنا DashboardDao وMainViewModel وMainActivity وNotificationsBottomSheet وExpiryWorker وProductListActivity بصلاحيات CloudEmployeeRepository وDeviceSessionWatcher. لا تعديل مخزون أو ترحيل قاعدة.

كان حد السنة ثابتًا. أصبحت PeriodLock وPeriodReview وYearClosingEngine وCloudFunctionsClient وموارد phase188 تستخدم منطقة المالك المحفوظة عند أول تهيئة، وتحافظ على حد الإقفال السابق. وثقنا الخطوات في SAFI_PRO_PLAN.md. يلزم تحديث التطبيق ودالتي safi-firebase 3ac051a مرحلة 166. نجح بناء النسخة و162 اختبارًا بينها ExpiryNoticeTest وفحصا SQLite لأربع مناطق والمعلقات وأربعة اختبارات للخادم. لم تُختبر شارة هاتف حقيقي أو حساب منشأة حقيقية.

## 2027-01-02 | 198 متابعة | مطابقة استعلام شارة الصلاحية مع التنبيه
دُمج تحديث المستودع 895b7d5 مع 2fdc765. كان tests/ledger_reports.py يفكك نص الاستعلام القديم. يستخدم الآن قارئ ثوابت SQL المشترك ويقارن عدد الأصناف المميزة مع استعلام الشارة. نجحت 57 مجموعة SQLite. اختبارات فقط بلا ترحيل أو تغيير محاسبي أو مزامنة. تأكد نشر managePeriod وcloseFiscalYear في 3ac051a. لم يُختبر هاتف فعلي.

## 2027-01-02 | 199 | حماية الفواتير والسندات أثناء المزامنة
كان الرفع يستبدل تعديلات جهاز آخر والسحب يستبدل المعلّق. يقارن CloudSyncEngine وDocumentRevision المحتوى داخل معاملة ويؤجلان المتعارض والحركات والقيود ذات المرجع نفسه. يعرض SyncCenter وموارد phase199 أرقامها. حدّثنا SAFI_PRO_PLAN. تترقى Room من 23 إلى 24 في AppDatabase ومخطط 24 وInvoiceHeader وVoucher وواجهات InvoiceDao وVoucherDao وReportsDao بإضافة بصمة اختيارية وعلامة تعارض صفرية، دون تغيير مبلغ أو إعادة ترحيل. يلزم تحديث الأجهزة ولا تغيير على safi-firebase عند 3ac051a. نجح assembleDebug و165 اختبارًا بينها DocumentRevisionTest وتحقق الإصدار في UnitConversionVerificationTest وفحوص check_document_delivery وcheck_pending_uploads وledger_reports. لم تُختبر مزامنة هاتفين أو تسوية يدوية.

## 2027-01-02 | 200 | موافقة المالك على حد البيع
كان الخصم يُرفض في الواجهة وحد الائتمان لا يمكن تعيينه فيها. أضفنا للمالك الحقل في AddPartnerActivity وactivity_add_partner وAppRepository. تسمح InvoiceHeaderBottomSheet وSalesViewModel بإدخال تجاوز قابل للمراجعة لمن يملك صلاحية الخصم. يوقف AccountingEngine وSaleApproval الترحيل قبل حركة المخزون والسند والقيد، ويعيد AppRepository قراءة المسودة بعد موافقة المالك من ApprovalCenter. نصوص phase200 وSAFI_PRO_PLAN توضح الحدود. لا ترقية جديدة. يعتمد التحقق على رصيد الجهاز وعلى saleApproval في safi-firebase 68b7e2c، تأكد نشرها في التشغيل 53211595018. نجح assembleDebug و166 اختبارًا بينها SaleApprovalTest وتحقق توقيع APK وفحص الحدود السنوية. نجحت محاكاة قرارات الخادم. لم يختبر مسار الهاتفين أو انقطاع الشبكة بعد استهلاك القرار وقبل الحفظ المحلي. التحديث مطلوب لكل الأجهزة.

## 2027-01-02 | 201 | منع تزاحم التوزيع اليدوي عند رفع السندات
كان جهازان قادرين على تخصيص الرصيد نفسه. يستخدم CloudSyncEngine دالة settleVoucher المنشورة في safi-firebase d1656e6 بالتشغيل 53212533369، ويتحقق من النسخة بعد الرد أو فقده. يعرض SyncCenter مع موارد phase201 وVoucherDao حسم التخصيص المعلق للمالك بالتوزيع التلقائي بعد التحقق من غياب السند سحابيًا ومطابقة النسخة المحلية. لا ترقية أو تغيير مبلغ أو قيد. يلزم تحديث الأجهزة. وثقنا حدود التسوية في SAFI_PRO_PLAN. نجح assembleDebug و166 اختبارًا والتحقق من التوقيع وtools/check_document_delivery.py ومحاكاة الخادم. لم تختبر هواتف فعلية أو حسم اختلاف المبالغ.

## 2027-01-02 | 202 | مراجعة اختلاف المبلغ مع القيد
كانت الفواتير والسندات المتعارضة تُعلّق بلا حسم للمبلغ. يعرض SyncCenter وموارد phase202 للمالك مقارنة الجهاز والسحابة والقيد. يتحقق AmountReview من الفترة وتطابق النسختين عدا المبلغ ومن سطور القيد وتوازنه قبل التصحيح وبعد تأكيد المالك. يعيد استخدام ترميز CloudSyncEngine وقائمة InvoiceDao. لا يُعدّل القيد ولا المخزون، وتعيد المزامنة فحص المستند. لا ترقية أو نشر خادم، يرتبط بإصدار safi-firebase d1656e6. وثق النطاق في SAFI_PRO_PLAN. نجح بناء Debug وتوقيع APK وأربعة اختبارات DocumentRevisionTest. لم تُختبر المعاملة على منشأة فعلية أو هاتفين، إذ لم يظهر أي جهاز في ADB. تبقى التعارضات المركبة للمراجعة.

## 2027-01-02 | 203 | تقارير التاجر ونتيجة السنة وتتبع التشغيلات والفواتير
كانت الفترات مخفية في الوضع السهل، وكانت نتائج التشغيلات والأقساط دون انتقال مباشر للمصدر. أضفنا تسميات MerchantReports وOperationalDetailActivity وموارد phase203، وربطنا ReceiptLots وCashForecast عبر ReportsDao بالمستند للمخوّل. يوحّد PeriodReview وAnnualReview وphase188 نطاق فحص الفجوات مع الاعتماد ويعرض نتيجة السنة ومعاينة توزيع دون ترحيل. يوزع AccountingEngine وLotIssue وStockMovementDao المرتجع المرتبط الكامل المعلوم بين حركات التشغيلات مع الحفاظ على إجمالي الكمية والقيد. لا ترقية أو دالة جديدة. تستخدم الحركات المزامنة الموجودة مع safi-firebase d1656e6. راجع SAFI_PRO_PLAN للحدود. نجح بناء Debug والتحقق من التوقيع و169 اختبارًا بينها AnnualReviewTest وLotIssueTest و58 فحصًا في tests/ledger_reports.py. لم تختبر واجهة هاتف أو مزامنة جهازين.

## 2027-01-02 | 204 | اعتماد النتيجة السنوية وتوزيع الأرباح
كانت شاشة الفترات تعرض مقترحًا فقط. تربط PeriodReview وAnnualSettlement المالك بمعاينة واعتماد نهائي عبر safi-firebase 570e31d و8fdc657. ينشئ الخادم حسابات النتائج والمستحقات وقيود الإقفال والتخصيص بلا صرف ثم يطلب التطبيق المزامنة. يفصل JournalDao وReportsViewModel وExecutiveReportsLiveBinder الأداء عن التصفير، مع تسميات AccountsTreeAdapter وموارد phase188 وphase204 بالعربية والإنجليزية. راجع SAFI_PRO_PLAN.md للمثال وحدود الاعتماد. لا ترحيل Room. يلزم نشر settleFiscalYear. نجح بناء Debug والتحقق من توقيعه و169 اختبار وحدة و59 فحصًا في tests/ledger_reports.py منها اختبار بقاء الأداء بعد التصفير. لم تختبر الواجهة على هاتف أو بيانات منشأة حقيقية.

## 2027-01-02 | 205 | ربط أرقام البيع والضمان وإدارة الفروع
كانت الخطة تعرض البندين 21 و39 كتصور. أضفنا BranchDesk ومداخل MainActivity وموارد phase205 لإسناد الموارد ومقارنة الفروع وربط الأرقام بحركات الفواتير وفحص الضمان. يتحقق AccountingEngine وSerialHold من الحجز قبل بيع الصنف المفعّل، ويربط CloudSyncEngine البيع عند وصول الحركة والسطر. يشمل WarehouseTransfer الرقم في طلب النقل. يحدّ BranchScope من الترحيل والسحب بعد المزامنة، ويُقرأ كتالوج الفرع عبر الدالة. لا ترحيل Room ولا قيد مالي جديد. راجع SAFI_PRO_PLAN.md لحدود البيانات السابقة وتفعيل التتبع وإلغاء الحجز. يقابل ذلك safi-firebase في 1f120c7 وf21e24a وcd18d5e و90f24d2 ويحتاج نشر branchDesk وtransferStock وقواعد Firestore. نجح بناء Debug والتحقق من التوقيع و169 اختبار وحدة و59 فحصًا محاسبيًا، واختبارات محاكي الدوال والقواعد. لم يُختبر جهازان فعليان أو نقل قاعدة محلية قديمة بين الفروع. لا تغطي القواعد عزل كل البيانات المشتركة.

## 2027-01-02 | 206 | فحص الإصدار اليومي للضيف والمستخدم
كان الترحيب يفتح الرئيسية بلا شرط وسعر Pro ثابتًا في الواجهة. تربط SmartAccountantApp وWelcomeActivity وDailyConfig وUpdatePolicy وActivationActivity وتخطيطات الترحيب والاشتراك وموارد phase206 إعدادات Firebase العامة المحفوظة بحد الإصدار والمتجر وسعر العرض. محاولة شبكة واحدة لكل يوم محلي عند توفر شبكة على الجهاز، وآخر حد صالح يسري دون اتصال. تظهر رسالة عربية أو إنجليزية وزر تحديث عند انخفاض رقم الإصدار. لا تأثير على القيود أو Room أو مزامنة المنشآت. لا تفعيل إعلانات أو فوترة حقيقية. انظر SAFI_PRO_PLAN.md وsafi-firebase عند f478055 و47a3dd1 للدالة androidAppConfig. نجحت 172 حالة وحدة منها UpdatePolicyTest وبناء Debug وتوقيعه. لا تجربة على هاتف فعلي أو تثبيت من المتجرين لأن التطبيق لم ينشر بعد. يُعدّل المسؤول الروابط قبل رفع الحد.

## 2027-01-02 | 207 | حماية نقل الموظف بين الفروع
كان تبديل النطاق يسبق رفع العمل المحلي القديم. يوقف BranchScope وBranchBoundary وCloudSyncEngine المزامنة عند اكتشاف النقل أو سحب مورد، ويحجب SmartAccountantApp المحتوى برسالة phase207 مع إعادة التحقق أو مسح محلي اختياري بعد فحص المعلقات والمسودات والوردية والتعارضات. لا مسح آلي ولا تغيير قيود أو ترحيل Room. يكفي تحديث التطبيق مع branchDesk الحالي من safi-firebase عند 47a3dd1. نجح تجميع Java واختبار BranchBoundaryTest بستة تحققات. لم تختبر الواجهة والنقل على هاتفين أو إصدار APK. القيود في SAFI_PRO_PLAN.md.
