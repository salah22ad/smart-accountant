# مفكرة التطوير ووثيقة التسليم الحية — مشروع «صافي برو» (Safi Pro)

> **الغرض من هذا الملف:** يعمل هذا الملف في جذر المستودع كمفكرة تطوير زمنية رسمية (**Development & Commit Journal**) و**وثيقة تسليم جاهزة ومحدّثة باستمرار** (**Live Handover Document**). يتم تحديثه تلقائياً مع كل مرحلة وكل كوميت لإثبات التاريخ، التعديلات التقنية التفصيلية، الملفات المضافة/المعدّلة/المحذوفة، نتائج البناء، وحالة خارطة الطريق.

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
| **أداة البناء والتوزيع** | Gradle `9.5.0` (Kotlin DSL `build.gradle.kts`) + GitHub Actions (Signed APK / AAB / R8) |
| **النمط المعماري** | MVVM (`ViewModel` + `LiveData` + `ViewBinding`) + **Offline-First Room DB** |
| **قاعدة البيانات المحلية** | Room `2.8.4` — الإصدار الحالي **`version = 6`** (19 جدولاً، `MIGRATION_1_2` ← `MIGRATION_5_6`, schema exported at `app/schemas/.../6.json`) |
| **الخدمات السحابية و GMS** | Firebase BOM `33.14.0` (`auth`, `firestore`, `database`, `messaging`, `crashlytics`) + `play-services-auth:21.3.0` + `play-services-location:21.3.0` + `play-services-code-scanner:16.1.0` (كلها محمية عبر `GmsHelper`) |
| **مخطط Cloud Firestore وقواعده** | • `users/{uid}`: للحسابات المسجلة (Google / Email) — خريطة أجهزة واحدة فقط `devices.{deviceId}` + `activeCompanyId`, `companyIds`, `appVersion`, `loginCount`, `createdAt`, `lastLoginAt`<br>• `guests/{guestUid}`: مستند وحيد فقط لكل ضيف بمعرّف محلي دائم `guestUid` وخريطة `device` واحدة (مع حظر أي مجموعات فرعية نهائياً)<br>• `companies/{companyId}`: المنشآت، الأعضاء `members`، الفروع `branches`، المخازن `warehouses`، العملات `currencies`، منارات المزامنة `sync_beacons/{scopeId}`، والعمليات بسطور مضمّنة ودفاتر Append-Only<br>• **قواعد الأمان الجاهزة:** [`firestore.rules`](firestore.rules) في جذر المستودع |
| **الرسوم البيانية والوسائط** | `MPAndroidChart:v3.1.0`, `Glide:4.16.0`, `Gson:2.10.1`, `WorkManager:2.11.0` |
| **نظام التصميم والتجربة** | **Android 17 Material 3 Expressive (`1.13.0`)** + فلسفة **Sheet-First UX** + شاشة الدخول **المقترح 1 (الهيبة المصرفية العائمة)** + سلوك Material القياسي لحركة لوحة المفاتيح IME بدون قص |
| **اللغات والخطوط** | العربية (`values-ar/strings.xml`) والإنجليزية (`values/strings.xml`) بتطابق تام (**`1372 / 1372`** مفتاح)، خط **Cairo الأصلي متعدد الأوزان** (`res/font/cairo.xml` + `cairo_variable.ttf`) + `NotoSans.ttf` في `assets/` فقط عبر `AppFontHelper` و`SmartAccountantApp` |

---

## 2. الهوية البصرية ومعيار التجربة المعتمدة (Android 17 M3 Expressive + Sheet-First)

### أ. لوحة الألوان (Zero-Purple Emerald Palette)
- **إزالة اللون البنفسجي الافتراضي لـ Material 3 بالكامل** في `values/themes.xml` و `values-night/themes.xml`.
- **الوضع الفاتح (Light Mode):** الأخضر الزمردي `#006B4F` (`primary_color`)، حاوية زمردية ناعمة `#E4F2EC`، خلفية `#F2F6F4`، أسطح بطاقات `#FFFFFF`، وحاويات باستيل للأيقونات (زمردي `#E3F3EC`، عنبري `#FEF3C7`، نيلي `#E0E7FF`، وردي `#FEE2E2`، تركوازي `#CCFBF1`).
- **الوضع الداكن (OLED Dark Mode):** الأساسي `#10B981`، خلفية `#0B100E`، أسطح `#141C19`، وحدود ناعمة `#22302B`.

### ب. معمارية الواجهة التفاعلية (Sheet-First Standard)
- **الشيت الأساسي الموحد (`ExpressiveBottomSheetDialogFragment`):** جميع العمليات السريعة والمعالجات والتأكيدات والإعدادات تُفتح كـ `BottomSheet` حقيقي بحواف علوية `28dp` ومقبض سحب علوي (`bg_sheet_handle`) وتوريث تلقائي للخطوط و`Edge-to-Edge`، بدلاً من الشاشات الكاملة الثقيلة أو نوافذ `AlertDialog` التقليدية.
- **الشريط العلوي العائم (`Floating Top AppBar`):** بطاقة عائمة بحواف `22dp–24dp` تحتوي على زر المساعدة التفاعلية `btnScreenHelp`.
- **شريط التنقل السفلي العائم (`Floating Bottom Dock`):** منفصل عن حواف الشاشة بحواف `28dp` وظل ناعم وكبسولة زمردية للعنصر النشط، بدون زر `FAB` زائد في الشاشة الرئيسية.
- **القائمة الجانبية العائمة (`Floating Side Drawer`):** بطاقة عائمة داخل `DrawerLayout` بهوامش `10dp` وزوايا `28dp` وترويسة زمردية متدرجة ومحوّل وضع مدمج (**الوضع السهل للتاجر ↔ الوضع المحاسبي المتقدم**).

---

## 3. القواعد الهندسية الإلزامية (Mandatory Engineering Rules)

1. **تحديث هذه المفكرة في كل مرحلة/كوميت:** إضافة سجل مفصل بالتاريخ والـ Commit Hash والملفات ونتيجة البناء داخل `PROJECT_HANDOVER_LOG.md`.
2. **الفحص القبلي قبل أي تعديل:** قراءة جميع الـ `Entity` و `DAO` و `ViewModel` و `Layout` المرتبطة قبل الكتابة، وعدم تخمين أسماء الحقول.
3. **سلامة قاعدة البيانات (Room Migrations):** أي تغيير في البنية يتطلب رفع `version` وكتابة `Migration` صريح وآمن دون `fallbackToDestructiveMigration`.
4. **تطابق الموارد 100% (AR/EN & Resources):** كل نص يُضاف معاً في `values/strings.xml` و `values-ar/strings.xml` مع تدقيق شامل لغياب أي مراجع مفقودة قبل كل كوميت.
5. **حماية مسار البناء والتوقيع:** عدم تعديل `signingConfigs` أو تعليق `sed` في `app/build.gradle.kts` للحفاظ على عمل GitHub Actions.
6. **دعم الأجهزة بدون GMS:** حماية أي استدعاء لخدمات جوجل عبر `GmsHelper.isGmsAvailable(context)`.
7. **حجم APK والخطوط:** إبقاء `NotoSans.ttf` داخل `app/src/main/assets/` فقط وعدم نسخه إلى `res/font/`.

---

## 4. حالة خارطة المراحل الإجمالية (Roadmap Status)

| المرحلة | النطاق | الحالة | الكوميتات المرتبطة |
| :--- | :--- | :---: | :--- |
| **النواة الأساسية (Pre-A)** | محرك القيد المزدوج `AccountingEngine`، قاعدة Room v3، المبيعات/المشتريات متعددة التبويبات، دليل الحسابات، التقارير والطباعة الحرارية/PDF | ✅ مكتملة | حتى `8e63fd2` |
| **المرحلة A (مُعاد بناؤها + إغلاق نهائي)** | أساس الشيتات التعبيرية، الدوك والقائمة العائمان، هوية «صافي برو» وحزمة `com.hpp.safi.accounting`، شاشة الدخول (المقترح 1) + Google Sign-In محمي من R8 وإخفاء No-GMS، معالج التهيئة والموقع (4 طبقات)، قواعد [`firestore.rules`](firestore.rules) ورفع المنشأة بدفعة ذرّية `WriteBatch` واستعادة المستخدم القديم، إصلاح انهيار `Dialog` وخط Cairo واختبارات JUnit (8/8) | ✅ مكتملة | `1d16e2c` ← `752b2b8` |
| **المرحلة B** | استكمال الدورة المالية اليومية (شيت سند قبض/صرف سريع، شيت مصروف تشغيلي سريع، شيت مرتجعات المبيعات والمشتريات، التحويل بين الصناديق، العملات وأسعار الصرف، ترقية POS بوضع الشبكة السريعة وتبديل نقدي/آجل وقيود `InvoiceSettings` وسقف الخصم، وإصلاح قص نصوص الأزرار وهوامش الشيتات وأيقونات التولبار الملونة والزر العائم بالمنتصف اليميني وتبويبات الإغلاق `×` + اختبارات JUnit 13/13) | ✅ مكتملة | `911ac48` ← `12e86da` |
| **المرحلة C** | الرقابة والجرد وتحصيل الديون (`ShiftClosingBottomSheet` / Z-Report، `StockAuditBottomSheet` وتنبيهات الصلاحية، `DebtCollectionBottomSheet` وتذكير واتساب + إصلاح انهيار `PaymentBottomSheetFragment` ومراجعة الاستقرار `C.4` + اختبارات JUnit 17/17) | ✅ مكتملة | `C.1` ← `C.4` |
| **المرحلة U (الوحدات المتعددة)** | نظام الوحدات المتعددة (`1..N` via `product_units`, `Room v4`)، ترتيب الوحدات (`حبة ← كرتون`)، 16 مجموعة قابلة للتوسيع، القيود الصارمة، محرك `WAC/COGS` بالوحدة الأساسية، الباركود الموحد وتبديل الوحدة في POS والمرتجعات والطباعة | ✅ مكتملة | `95c1ba1` ← `0606fba` |
| **المرحلة S (المستخدمون والأجهزة والصور والمزامنة)** | توحيد حساب المالك/الأدمن (`Room v5`), حصة الأجهزة `max_devices` و`DeviceLimitBottomSheet`, موظفو الشركة بالبريد/الهاتف بدون Firebase Auth, محرك الصور المضغوط `ImageMediaManager`, والمزامنة السحابية الشاملة مع إعادة توازن الأستاذ | ✅ مكتملة | `21fffb5` ← `154dfea` |
| **المرحلة F (حوكمة SAP والهيكلة النهائية)** | حوكمة SAP ودليل الحسابات (`Room v6`), إصلاح المزامنة الفورية والمخزون, قسم الموظفين (`2103`) وإعادة ترتيب المستخدم, العملات والفكة ورمز `﷼`, محرك الأرقام الإنجليزية والفكة الذكية والـ hints, واستوديو طباعة الباركود | ✅ مكتملة | `7f25b09` ← `70fbded` |
| **المرحلة G (الإصلاحات الحرجة والتحصين الشامل)** | `G.1` الترقيم الرسمي، نواة المحرك (المرتجعات/العملات/`BOTH`/الافتتاحي/`WAC`)، القيد العكسي الآمن، الـ DAOs والواجهات ← ثم `G.2` تنظيف المكتبات الميتة ورفع تمويه R8 فوق 60% ← `G.3` تخفيض RAM للهواتف الضعيفة | 🚧 قيد التنفيذ (`G.1`) | يُسجَّل تباعاً |
| **المرحلة D** | الأمان والاستمرارية وحواجز المنع المحاسبي (النسخ الاحتياطي محلي + Google Drive عبر WorkManager، حواجز منع الحذف وتجاوز رصيد الصندوق، إقفال السنة المالية) | ⏳ قادمة (بعد G) | 
| **المرحلة E (النهائية)** | صفحات المساعدة التفاعلية المتحركة (`assets/help/*.html`) داخل `WebView` مدمج في `ScreenHelpBottomSheet` بدون إنترنت | ⏳ قادمة | — |

---

## 5. سجل المراحل والكوميتات التفصيلي (Development & Commit Log)

### خط الأساس قبل إعادة بناء المرحلة A (Baseline — حتى 2026-12-15)
- **`72a5c1a`** *(2026-12-14 23:32 UTC)*: استقرار النواة المحاسبية (`AccountingEngine`) والمبيعات/المشتريات متعددة التبويبات وتحصين المفاتيح الأجنبية للأصناف.
- **`d9992b6` ← `8e63fd2`** *(2026-12-15 02:42 – 14:38 +03:00)*: التنفيذ الأولي للمرحلة A (أضاف `GmsHelper`, `CountryCurrencyResolver`, `DemoDataSeeder`, ترقية `AppDatabase` إلى `version = 3` عبر `MIGRATION_2_3`، `RoleManager` بـ 26 صلاحية و6 قوالب، لوحة الألوان الزمردية، و`AppFontHelper`).
  - **سبب إعادة البناء:** اعتمد التنفيذ الأولي على شاشات `Activity` كاملة (مثل `OnboardingActivity` و`AddUserActivity`) ونوافذ `AlertDialog` تقليدية (للإشعارات، الجولة التعريفية، اللغة/الثيم، نسيت كلمة المرور، تفعيل الموقع، تصفير كلمة المرور، سجل التدقيق، والمساعدة)، بالإضافة إلى شريط سفلي وقائمة جانبية ملتصقين ورسمين بيانيين مكررين في الرئيسية — مما لم يلبِّ معيار **Sheet-First** المعتمد في رؤية التصميم (`android_17_material_3_expressive.html`).

---

### ✅ المرحلة A (إعادة البناء الكاملة وفق معيار Sheet-First + Android 17 M3 Expressive)

#### 1. الخطوة `A.0` — تأسيس نظام الشيتات التعبيرية والهيكل العائم للرئيسية
- **الكوميت:** `1d16e2c`
- **التاريخ:** `2026-12-15 13:31:43 UTC` (`16:31 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.0): build Expressive BottomSheet foundation, floating dock, floating drawer & unified dashboard chart`
- **ما تم معالجته وتطويره:**
  - إنشاء الكلاس الأب الموحد للشيتات [`ExpressiveBottomSheetDialogFragment.java`](app/src/main/java/com/hpp/accountantpro/ui/base/ExpressiveBottomSheetDialogFragment.java) مع الغلاف الموحّد `layout_expressive_sheet_shell.xml` وخلفية `bg_expressive_sheet.xml` وثيم `Theme.AccountantPro.ExpressiveBottomSheet` المربوط بـ `values/themes.xml` و`values-night/themes.xml`.
  - إنشاء [`OptionPickerBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/common/OptionPickerBottomSheet.java) وتحويل مبدّلات اللغة والمظهر ووضع الاستخدام في [`BasicActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/base/BasicActivity.java) من `AlertDialog` إلى بطاقات اختيار تعبيرية داخل شيت.
  - إنشاء [`NotificationsBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/main/NotificationsBottomSheet.java) لاستبدال نافذة الإشعارات النصية القديمة ببطاقات باستيل وحالة فارغة تعبيرية.
  - إعادة بناء [`activity_main.xml`](app/src/main/res/layout/activity_main.xml) و[`MainActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/main/MainActivity.java):
    - استبدال `BottomNavigationView` الملتصق بـ **Floating Bottom Dock** عائم ومنفصل عن الحواف (`28dp` زوايا، كبسولة زمردية `bg_dock_item_active`) وحذف زر `fab_add` الزائد.
    - تحويل القائمة الجانبية إلى **Floating Side Drawer** داخل `MaterialCardView` عائم بهوامش `10dp` وزوايا `28dp` مع دعم `Edge-to-Edge` عبر `setupEdgeToEdgeFloating`.
    - توحيد بطاقة الرسوم البيانية في [`content_dashboard_enhanced.xml`](app/src/main/res/layout/content_dashboard_enhanced.xml) إلى بطاقة واحدة مضغوطة لـ **«أداء المبيعات والأرباح»** (`Grouped BarChart` زمردي + عنبري مع نقاط مفتاح الألوان) متزامنة مباشرة مع فلاتر بطاقة السيولة العلوية (اليوم / أسبوع / شهر).
  - ترقية أنماط البطاقات والأزرار والحقول في `values/styles.xml` إلى زوايا Expressive (`22dp`/`16dp`/`14dp`) وتصدير مخطط Room `app/schemas/com.hpp.accountantpro.data.AppDatabase/3.json`.
- **التحقق:** `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `936 / 936`.

---

#### 2. الخطوة `A.1` — بوابة الدخول والعملة التلقائية بأسلوب الشيتات
- **الكوميت:** `365f18a`
- **التاريخ:** `2026-12-15 13:34:33 UTC` (`16:34 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.1): refactor LoginActivity auth and auto-currency prompts into Expressive BottomSheets`
- **ما تم معالجته وتطويره:**
  - إنشاء [`EmailAuthBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/EmailAuthBottomSheet.java) وتخطيط `sheet_email_auth.xml` لجمع **تسجيل الدخول**، **إنشاء حساب جديد**، و**استعادة كلمة المرور** عبر البريد الإلكتروني داخل شيت واحد متسق دون `AlertDialog`.
  - إنشاء [`LocationCurrencyBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/LocationCurrencyBottomSheet.java) وتخطيط `sheet_location_currency.xml` بديلاً لـ `AlertDialog` طلب تفعيل الموقع لتحديد عملة الدولة تلقائياً (أو اختيار العملة المحلية الافتراضية).
  - تنظيف [`activity_login.xml`](app/src/main/res/layout/activity_login.xml) و[`LoginActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/LoginActivity.java) وإضافة زر اختيار اللغة السريع في ترويسة الترحيب الزمردية مع الحفاظ الكامل على حماية غياب GMS ودخول الموظف.
- **التحقق:** `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `937 / 937`.

---

#### 3. الخطوة `A.2` — معالج التثبيت الأول والجولة التعريفية كـ `BottomSheets` حقيقية
- **الكوميت:** `0ea0879`
- **التاريخ:** `2026-12-15 13:37:09 UTC` (`16:37 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.2): replace OnboardingActivity & GuidedTour dialog with true Expressive BottomSheets`
- **ما تم معالجته وتطويره:**
  - إنشاء [`OnboardingBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/onboarding/OnboardingBottomSheet.java) وتخطيط `sheet_onboarding.xml` (3 خطوات حقيقية داخل شيت عائم: اسم النشاط وشريط العملات الكبسولي ← 5 قوالب نشاط ببطاقات تعبيرية وعلامة صح ← اختيار الوضع السهل/المتقدم + زري «استكشف ببيانات تجريبية» و«ابدأ الآن»).
  - ربط [`LoginActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/LoginActivity.java) و[`MainActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/main/MainActivity.java) ليُفتح `OnboardingBottomSheet` مباشرة فوق الرئيسية عند أول تشغيل أو عند اختياره من القائمة الجانبية.
  - إنشاء [`GuidedTourBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/onboarding/GuidedTourBottomSheet.java) وتخطيط `sheet_guided_tour.xml` (5 خطوات متصلة بمؤشر نقطي داخل نفس الشيت دون وميض) وتحديث [`GuidedTourHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/GuidedTourHelper.java) لضمان عدم تداخل الجولة مع شيت التهيئة.
  - حذف الشاشة القديمة والتخطيطات المستبدلة: `OnboardingActivity.java`، `activity_onboarding.xml`، `dialog_guided_tour.xml`، وإزالة تعريفها من `AndroidManifest.xml`.
- **التحقق:** `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `937 / 937`.

---

#### 4. الخطوة `A.3` — إدارة الموظفين والصلاحيات (`RBAC`) بأسلوب الشيتات
- **الكوميت:** `18cbe3c`
- **التاريخ:** `2026-12-15 13:40:29 UTC` (`16:40 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.3): upgrade Staff & RBAC management to Expressive BottomSheets (Editor, Password Reset, Audit Log)`
- **ما تم معالجته وتطويره:**
  - استبدال شاشة `AddUserActivity` بشيت [`UserEditorBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/settings/UserEditorBottomSheet.java) وتخطيط `sheet_user_editor.xml` مع كامل مزايا RBAC (بيانات الموظف، 6 قوالب وظيفية، الصندوق والمخزن الافتراضيان، سقف الخصم `maxDiscountPercent`، و6 مجموعات صلاحيات قابلة للطي تغطي 26 صلاحية).
  - إنشاء [`ResetPasswordBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/settings/ResetPasswordBottomSheet.java) (`sheet_reset_password.xml`) بديلاً لـ `AlertDialog` إعادة تعيين كلمة المرور.
  - إنشاء [`UserAuditLogBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/settings/UserAuditLogBottomSheet.java) (`sheet_user_audit_log.xml` + `item_audit_log_card.xml`) بديلاً لـ `AlertDialog` سجل التدقيق النصي.
  - تحديث [`UsersActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/settings/UsersActivity.java) وتوحيد ألوان `activity_users_list.xml` و`item_user_card.xml` و`item_permission_group.xml` على الهوية الزمردية، وحذف `AddUserActivity.java` و`activity_add_user.xml` وإزالتها من `AndroidManifest.xml`.
- **التحقق:** `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `939 / 939`.

---

#### 5. الخطوة `A.4` — شيت المساعدة التفاعلية وشيت التأكيد الموحّد والتدقيق الشامل
- **الكوميت:** `012415b`
- **التاريخ:** `2026-12-15 13:42:37 UTC` (`16:42 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.4): add ScreenHelpBottomSheet, ConfirmActionBottomSheet & complete Phase A resource audit`
- **ما تم معالجته وتطويره:**
  - إنشاء [`ScreenHelpBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/common/ScreenHelpBottomSheet.java) (`sheet_screen_help.xml`) وتحديث [`ScreenHelpHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/ScreenHelpHelper.java) ليعرض المساعدة لكل شاشة داخل شيت تعبيري مع زر «إعادة الجولة» وجاهزية تامة لدمج صفحات `assets/help/*.html` في المرحلة E.
  - إنشاء شيت التأكيد القابل لإعادة الاستخدام [`ConfirmActionBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/common/ConfirmActionBottomSheet.java) (`sheet_confirm_action.xml`) وربطه بإجراء مسح البيانات التجريبية في [`MainActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/main/MainActivity.java) (لإزالة آخر `AlertDialog` من الرئيسية).
  - توحيد تقوّس الشريط العائم [`layout_floating_appbar.xml`](app/src/main/res/layout/layout_floating_appbar.xml) إلى `22dp`.
- **التحقق:** `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: **`943 / 943`** | تدقيق الموارد الكامل (`@string`, `@color`, `@drawable`): **0 مراجع مفقودة** | `app/build.gradle.kts` سليم ولم يُعدّل | `NotoSans.ttf` في `assets/` فقط.
- **نتيجة CI على GitHub Actions:** `Build Signed APK & AAB` — Run `#49554256499` — **SUCCESS** (2m 42s).

---

### ✅ تنقيحات المرحلة A بعد التجربة الفعلية على الهاتف (Phase A Revisions: A.5 – A.7)

#### 6. الخطوة `A.5` — إصلاح حشو البطاقات والقائمة الجانبية والبطاقات السريعة وهوية «صافي برو»
- **الكوميت:** `97dab86`
- **التاريخ:** `2026-12-15 17:13:31 UTC` (`20:13 +03:00`)
- **رسالة الكوميت:** `fix(phase-a.5): remove global CardView contentPadding, fix drawer & quick action cards, crisp icons & Safi Pro branding`
- **ما تم معالجته وتطويره:**
  - **حل جذر الخلل البصري في `values/styles.xml`:** كان النمط العام `Widget.AccountantPro.CardView` يفرض `<item name="contentPadding">16dp</item>` على جميع بطاقات `MaterialCardView` بالتطبيق؛ مما تسبّب في فراغات بيضاء حول ترويسة القائمة الجانبية الزمردية، وسحق أيقونات القائمة الجانبية داخل حاويات `40dp`، وإخفاء مسمّيات البطاقات السريعة الأربع في الرئيسية، وتضخيم الشريطين العائمين. تم ضبط `contentPadding` إلى `0dp` وإزالة الحواف الزائدة (`strokeWidth="0dp"`) من جميع حاويات الباستيل.
  - تحديث البطاقات السريعة الأربع في [`content_dashboard_enhanced.xml`](app/src/main/res/layout/content_dashboard_enhanced.xml) (`96dp` ارتفاع، زوايا `22dp`، وحاويات باستيل `42dp`) لتطابق الرؤية البصرية بكامل مسمّياتها وأيقوناتها.
  - تحديث [`item_drawer_group.xml`](app/src/main/res/layout/item_drawer_group.xml)، [`nav_header.xml`](app/src/main/res/layout/nav_header.xml)، [`item_activity.xml`](app/src/main/res/layout/item_activity.xml)، وإضافة أيقونات Expressive حديثة: `ic_space_dashboard.xml` (لزر الرئيسية في الدوك العائم) و`ic_rocket_launch.xml` (لمعالج التهيئة في القائمة الجانبية).
  - اعتماد الهوية التجارية الجديدة **«صافي برو» (`Safi Pro`)** في `values/strings.xml` و`values-ar/strings.xml` (بناءً على دراسة متاجر التطبيقات ASO).
- **التحقق:** `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `943 / 943`.

---

#### 7. الخطوة `A.6` — شاشة الدخول بالمقترح 1 + منطق Google Sign-In و Cloud Firestore (`users` / `guests` + خريطة الجهاز)
- **الكوميت:** `139e113`
- **التاريخ:** `2026-12-15 17:17:35 UTC` (`20:17 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.6): implement Concept 1 Login UI, full Google Sign-In & Cloud Firestore users/guests sync with device map`
- **ما تم معالجته وتطويره:**
  - إضافة تبعية `com.google.firebase:firebase-firestore` داخل `dependencies` في [`app/build.gradle.kts`](app/build.gradle.kts) مع الإبقاء التام على `signingConfigs` وتعليق `sed` دون أي مساس.
  - إنشاء [`DeviceInfoHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/DeviceInfoHelper.java) لتوليد وحفظ `deviceId` فريد وثابت وتاريخ الإنشاء `device_created_at` وبناء خريطة الجهاز الكاملة (`device`: `deviceId`, `deviceName`, `deviceModel`, `manufacturer`, `androidVersion`, `sdkInt`, `createdAt`, `lastSeenAt`) وإرجاع رقم إصدار التطبيق الفعلي.
  - إنشاء [`CloudAuthRepository.java`](app/src/main/java/com/hpp/accountantpro/data/cloud/CloudAuthRepository.java):
    - **للحسابات المسجلة (Google أو البريد الإلكتروني):** فحص `users/{uid}` في Firestore مع مهلة أمان 6 ثوانٍ للأوفلاين؛ إذا كان الحساب جديداً يتم إنشاء مستند المستخدم (`uid`, `fullName`, `email`, `authProvider`, `appVersion`, `createdAt`, `lastLoginAt`, `device`) وإطلاق خطوات تجهيز المشروع، وإذا كان عائداً يتم تحديث آخر ظهور والإصدار وبيانات الجهاز والدخول مباشرة.
    - **للضيوف (Guest):** إنشاء/تحديث مستند وحيد فقط في مجموعة `guests/{deviceId}` (`deviceId`, `appVersion`, `createdAt`, `lastSeenAt`, `device`) دون إنشاء أي مجموعات فرعية أو حسابات أخرى للضيوف، وبأسلوب غير معطّل للأوفلاين.
  - ترقية [`GmsHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/GmsHelper.java) للتمييز الدقيق بين الأجهزة التي تحتاج تحديث خدمات Google Play والأجهزة الخالية تماماً من GMS.
  - إعادة تصميم [`activity_login.xml`](app/src/main/res/layout/activity_login.xml) و[`LoginActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/LoginActivity.java) بالكامل وفق **المقترح 1 المعتمد («الهيبة المصرفية العائمة»)** بخلفية زمردية متدرجة كاملة (`bg_login_hero_gradient.xml`) وشيت سفلي مرتكز بزاوية `32dp` (`bg_login_sheet_top.xml`) يدعم الوضع الفاتح والداكن OLED، مع ربط كامل لتسجيل الدخول بحساب جوجل والبريد والضيف والموظف.
- **التحقق:** `processDebugResources` (AAPT2) + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `955 / 955`.

---

#### 8. الخطوة `A.7` — تنقيح معالج التهيئة (`OnboardingBottomSheet`): عملتان + تنبيه + 10 أنشطة تجارية
- **الكوميت:** `5b6c63e`
- **التاريخ:** `2026-12-15 17:21:44 UTC` (`20:21 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.7): refine OnboardingBottomSheet to 2 smart currency pills with notice & 10 business activities`
- **ما تم معالجته وتطويره:**
  - **الخطوة 1 (العملة الأساسية):** الاكتفاء بخيارين كبسوليين ذكيين فقط في [`sheet_onboarding.xml`](app/src/main/res/layout/sheet_onboarding.xml) و[`OnboardingBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/onboarding/OnboardingBottomSheet.java):
    1. **العملة الافتراضية** (مختارة افتراضياً دائماً): تعرض اسم عملة البلد المكتشفة إذا فعّل المستخدم الموقع، أو «محلي» في حال عدم تفعيله.
    2. **دولار أمريكي ($)**.
    - إضافة بطاقة تنبيه واضحة أسفل العملتين (*«يمكنك إضافة أي عملات أخرى وتعديل أسعار الصرف لاحقاً من الإعدادات»*) مع الإبقاء على زر إظهار وتعديل تفاصيل العملة بالبداية.
  - **الخطوة 2 (الأنشطة التجارية):** توسعة الأنشطة التجارية من 5 إلى **10 أنشطة تجارية** داخل `NestedScrollView` مضبوط الارتفاع (`340dp`) ليبقى زر «التالي» مثبتاً وواضحاً: سوبرماركت وبقالة، جوالات وإلكترونيات، قطع غيار ومواد بناء، ملابس وأحذية وإكسسوارات، صيدلية ومستلزمات طبية، مطعم وكافيه ومخبز، عطور ومستحضرات تجميل، مكتبة وقرطاسية، خدمات وصيانة وورش، وتجارة عامة وجملة — مع إنشاء 7 أيقونات متجهة جديدة (`ic_build`, `ic_checkroom`, `ic_medical_services`, `ic_restaurant`, `ic_spa`, `ic_menu_book`, `ic_storefront`).
- **التحقق:** `processDebugResources` (AAPT2) + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: **`962 / 962`** | تدقيق الموارد الكامل: **0 مراجع مفقودة** | `signingConfigs` سليم | `NotoSans.ttf` في `assets/` فقط.
- **نتيجة CI على GitHub Actions:** `Build Signed APK & AAB` — Run `#49601547159` — **SUCCESS** (4m 3s).

---

#### 9. الخطوة `A.8` — اعتماد `google-services.json` الجديد وتحويل معرّف الحزمة إلى `com.hpp.safi.accounting`
- **الكوميت:** `8aa3c75`
- **التاريخ:** `2026-12-15 20:10:54 UTC` (`23:10 +03:00`)
- **رسالة الكوميت:** `chore(config): update google-services.json & switch applicationId to com.hpp.safi.accounting`
- **ما تم معالجته وتطويره:**
  - تحديث [`app/google-services.json`](app/google-services.json) بالملف الرسمي لمشروع Firebase الجديد (`safi-hpp`، معرّف الحزمة `com.hpp.safi.accounting`، مع OAuth Clients للـ Android والـ Web Client ID).
  - قلب `applicationId` في [`app/build.gradle.kts`](app/build.gradle.kts) إلى **`com.hpp.safi.accounting`** مع الإبقاء التام على `signingConfigs` وتعليق `sed` دون أي تعديل، والتحقق من أن جميع `FileProvider` في [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) والـ Java تعتمد ديناميكياً على `${applicationId}.provider` و`getPackageName()`.
- **التحقق:** `:app:processDebugGoogleServices` — **BUILD SUCCESSFUL**.

---

#### 10. الخطوة `A.9` — إصلاح طبقة لوحة المفاتيح IME في الشيتات + حقل الهاتف RTL/LTR + استبدال ملف `cairo.ttf` التالف بخط Cairo الأصلي
- **الكوميت:** `e6f9a93`
- **التاريخ:** `2026-12-15 20:14:31 UTC` (`23:14 +03:00`)
- **رسالة الكوميت:** `fix(phase-a.9): fix BottomSheet IME keyboard overlay, RTL phone placement & replace corrupted cairo.ttf with authentic Cairo font`
- **ما تم معالجته وتطويره:**
  - **1. حل جذر اختفاء خط Cairo بالكامل:** تبيّن بالفحص الثنائي أن الملف القديم `app/src/main/res/font/cairo.ttf` كان صفحة HTML من GitHub بحجم 297KB وليس ملف خط TrueType حقيقي، مما جعل `ResourcesCompat.getFont` يفشل بصمت ويعود لخط النظام!
    - تم حذف الملف التالف واستبداله بخط **Cairo** الأصلي الرسمي من Google Fonts (`app/src/main/res/font/cairo_variable.ttf` بصيغة `TrueType Font data`) مع عائلة [`res/font/cairo.xml`](app/src/main/res/font/cairo.xml) بأوزان حقيقية (`400`, `500`, `600`, `700`, `800`).
    - ترقية [`AppFontHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/AppFontHelper.java) لتحميل وزني Regular (`400`) وBold (`700`) الحقيقيين وتطبيق الخط أيضاً على `TextInputLayout`، وإضافة `ActivityLifecycleCallbacks` في [`SmartAccountantApp.java`](app/src/main/java/com/hpp/accountantpro/SmartAccountantApp.java) وربط `@font/cairo` مباشرة في ثيم الشيتات `Theme.AccountantPro.ExpressiveBottomSheet` في [`styles.xml`](app/src/main/res/values/styles.xml).
  - **2. حل جذر تغطية الشيت بطبقة بيضاء فوق لوحة المفاتيح (IME):** كان الجمع بين `SOFT_INPUT_ADJUST_RESIZE` وحشو `ime.bottom` الداخلي داخل `expressiveSheetRoot` يضاعف ارتفاع لوحة المفاتيح كمساحة بيضاء صماء تقص الحقول!
    - تم ضبط [`ExpressiveBottomSheetDialogFragment.java`](app/src/main/java/com/hpp/accountantpro/ui/base/ExpressiveBottomSheetDialogFragment.java) وثيم الشيت على `WindowCompat.setDecorFitsSystemWindows(window, false)` + `SOFT_INPUT_ADJUST_NOTHING`، ورفع `design_bottom_sheet` بهامش خارجي (`bottomMargin = imeBottom`) مع ضبط `behavior.setMaxHeight(availableHeight)` وتطبيق حشو شريط التنقل فقط عند إغلاق لوحة المفاتيح.
    - تغليف [`sheet_onboarding.xml`](app/src/main/res/layout/sheet_onboarding.xml) و[`sheet_email_auth.xml`](app/src/main/res/layout/sheet_email_auth.xml) و[`sheet_reset_password.xml`](app/src/main/res/layout/sheet_reset_password.xml) داخل `NestedScrollView` واحد لضمان التمرير السلس فوق لوحة المفاتيح في كل الأجهزة.
  - **3. ترتيب حقل الهاتف ومحاذاة RTL/LTR في معالج التهيئة:** نقل `etBusinessPhone` من القسم المخفي للعملات ليظهر مباشرة أسفل حقل اسم الشركة في الخطوة 1 من [`sheet_onboarding.xml`](app/src/main/res/layout/sheet_onboarding.xml)، وفرض `android:gravity="center_vertical|start"` و`android:textAlignment="viewStart"` و`android:textDirection="locale"` (وبرمجياً في [`OnboardingBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/onboarding/OnboardingBottomSheet.java)) ليتبع العربية (يمين) والإنجليزية (يسار) بدقة، مع إغلاق لوحة المفاتيح وإرجاع التمرير للأعلى عند الانتقال بين الخطوات.
- **التحقق:** `processDebugResources` (AAPT2) + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: **`962 / 962`** | `cairo_variable.ttf` TrueType magic bytes `\x00\x01\x00\x00` | `NotoSans.ttf` في `assets/` فقط | `signingConfigs` سليم.
- **نتيجة CI على GitHub Actions:** `Build Signed APK & AAB` — Run `#49637287448` — **SUCCESS** (4m 21s).

---

#### 11. الخطوة `A.10` — إزالة كافة الأكواد اليدوية للوحة المفاتيح (`IME`) وإرجاع الشيتات لسلوك Material القياسي (مطابق لتطبيق محفظتي)
- **الكوميت:** `ccb4e2e`
- **التاريخ:** `2026-12-15 21:40:21 UTC` (`2026-12-16 00:40 +03:00`)
- **رسالة الكوميت:** `fix(phase-a.10): remove all manual IME/insets hacks from ExpressiveBottomSheet so Material BottomSheet lifts natively`
- **ما تم معالجته وتطويره:**
  - إزالة `ViewCompat.setOnApplyWindowInsetsListener` و`SOFT_INPUT_ADJUST_NOTHING` و`topMargin`/`bottomMargin` اليدوية بالكامل من [`ExpressiveBottomSheetDialogFragment.java`](app/src/main/java/com/hpp/accountantpro/ui/base/ExpressiveBottomSheetDialogFragment.java) وتنظيف `Theme.AccountantPro.ExpressiveBottomSheet` في [`styles.xml`](app/src/main/res/values/styles.xml) إلى `android:windowSoftInputMode="adjustResize"` فقط (دون كسر `paddingBottomSystemWindowInsets` القياسي في Material 1.13.0).
  - ضبط `paddingBottom="24dp"` في [`layout_expressive_sheet_shell.xml`](app/src/main/res/layout/layout_expressive_sheet_shell.xml) و`android:fillViewport="true"` على `NestedScrollView` في شيتات التهيئة والدخول وتصفير كلمة المرور — مطابق تماماً لتصميم `bottom_sheet_account.xml` و`AccountDetailsActivity` في تطبيق محفظتي بحيث يرتفع الشيت تلقائياً فوق الكيبورد وتبقى أزراره واضحة بالكامل فوق شريط التنقل.

---

#### 12. الخطوة `A.11` — مطابقة منظومة الدخول وتفعيل البريد واكتشاف عملة البلد (4 طبقات) مع منطق تطبيق محفظتي
- **الكوميت:** `ca0761e`
- **التاريخ:** `2026-12-15 21:45:31 UTC` (`2026-12-16 00:45 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.11): align Auth, Email Verification polling & 4-layer Country Currency detection with Mahfazati`
- **ما تم معالجته وتطويره:**
  - **اكتشاف عملة البلد الشامل في [`CountryCurrencyResolver.java`](app/src/main/java/com/hpp/accountantpro/utils/CountryCurrencyResolver.java):**
    - 4 طبقات متدرجة بمهلة أمان 4.5 ثوانٍ: `FusedLocationProviderClient` (`getLastLocation` ← `getCurrentLocation`) ← `LocationManager` الأصيل (يعمل حتى بدون GMS أو داخل GBox) ← `Geocoder.GeocodeListener` الحديث (Android 13+) ← `TelephonyManager` ← `TimeZone -> ISO`.
    - دعم جميع دول العالم تلقائياً عبر `java.util.Currency.getInstance(locale)` + تنسيق عربي موحّد + إدراج **العملة الأساسية + الدولار الأمريكي (`USD`)** معاً في Room تلقائياً عند التهيئة الأولى.
  - **منظومة التسجيل وتفعيل البريد الكاملة:**
    - إضافة حقل «تأكيد كلمة المرور» والتحقق الكامل في [`sheet_email_auth.xml`](app/src/main/res/layout/sheet_email_auth.xml) و[`EmailAuthBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/EmailAuthBottomSheet.java).
    - إنشاء شيت [`EmailVerificationBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/EmailVerificationBottomSheet.java) (`sheet_email_verification.xml`) مع فحص تلقائي كل 3 ثوانٍ (`user.reload()`) وعدّاد تنازلي 60 ثانية لإعادة الإرسال.
    - تحديث [`LoginActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/LoginActivity.java) و[`CloudAuthRepository.java`](app/src/main/java/com/hpp/accountantpro/data/cloud/CloudAuthRepository.java) بفحص الشبكة قبل المصادقة السحابية، رسائل خطأ معرّبة واضحة، تسجيل `loginCount` و`devices.{deviceId}` في `users/{uid}`، وإظهار شيت الموقع دائماً في أول تشغيل.
- **التحقق:** `mergeDebugResources` + `processDebugResources` (AAPT2) + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: **`976 / 976`** (0 تكرارات، 0 مراجع مفقودة).
- **نتيجة CI على GitHub Actions:** `Build Signed APK & AAB` — Run `#49655315647` — **SUCCESS** (2m 37s).

---

#### 13. الخطوة `A.12` — ملف قواعد [`firestore.rules`](firestore.rules) الإنتاجي + إصلاح انهيار `MainActivity` القاتل (`colorSurface` الدائري)
- **الكوميت:** `b9a1bab`
- **التاريخ:** `2026-12-15 23:58:04 UTC` (`2026-12-16 02:58 +03:00`)
- **رسالة الكوميت:** `fix(phase-a.12): add production firestore.rules in root, fix cyclic Dialog colorSurface crash & harden CrashLogger`
- **ما تم معالجته وتطويره:**
  - **إنتاج ملف [`firestore.rules`](firestore.rules) في جذر المستودع جاهزاً للنسخ واللصق في Firebase Console:**
    - دالة تحقق عضو محسّنة بـ `get()` واحد فقط دون `exists()` المكرر لخفض كلفة قراءات القواعد للنصف.
    - فصل صارم لـ `users/{uid}` و`guests/{guestUid}` (مستند وحيد فقط مع حظر `match /{subcollection=**}` نهائياً).
    - دعم تأسيس المنشأة (`companies/{companyId}` + `members/{uid}` + `branches` + `warehouses` + `currencies` + `sync_beacons/master`) في دفعة ذرّية واحدة `WriteBatch` عبر `getAfter(...)`.
    - فرض تضمين السطور `items`/`lines` داخل فواتير المبيعات والمشتريات والمرتجعات والقيود (لتوفير ~94% من قراءات/كتابات Firestore)، وقواعد `Append-Only` لـ `stock_movements` و`journal_entries` مع توثيق الفهارس المركّبة (`branchId ASC + serverUpdatedAt ASC`).
  - **إصلاح جذر انهيار `MainActivity.onCreate` على أجهزة No-GMS (`IllegalArgumentException: requires attr/colorSurface`):**
    - تبيّن أن `Theme.AccountantPro.Dialog` في [`styles.xml`](app/src/main/res/values/styles.xml) كان يحتوي على مرجع دائري `<item name="colorSurface">?attr/colorSurface</item>`، ما تسبّب في انهيار حلقي متكرر عند فتح `MaterialAlertDialogBuilder` داخل `CrashLogger.showPendingCrashIfAny`. تم إصلاحه إلى `@color/colorSurface` مع ربط خط `@font/cairo`.
  - **تحصين [`CrashLogger.java`](app/src/main/java/com/hpp/accountantpro/utils/CrashLogger.java):** حذف ملف سجل الانهيار قبل إظهار الحوار وتغليف العرض بـ `try/catch` لمنع أي حلقة انهيار عند التشغيل.

---

#### 14. الخطوة `A.13` — إغلاق Google Sign-In المحمي من R8، إخفاء No-GMS الصارم، `guestUid` المحلي، دفعة تأسيس الشركة الذرّية، واستعادة المستخدم القديم
- **الكوميت:** `9e8b2ea`
- **التاريخ:** `2026-12-16 00:02:11 UTC` (`2026-12-16 03:02 +03:00`)
- **رسالة الكوميت:** `feat(phase-a.13): fix Google Sign-In R8 resource, strict No-GMS hide, single-doc guestUid, atomic Firestore company WriteBatch & returning-user restore`
- **ما تم معالجته وتطويره:**
  - **حماية `default_web_client_id` من حذف R8 في نسخ Release:** استبدال `getIdentifier("default_web_client_id", ...)` في [`LoginActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/auth/LoginActivity.java) بالمرجع المباشر `getString(R.string.default_web_client_id)`.
  - **إخفاء زر Google Sign-In بصرامة على أجهزة No-GMS:** تعديل [`GmsHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/GmsHelper.java) لفحص `status == ConnectionResult.SUCCESS` فقط (دون `isUserResolvableError` الذي كان يُرجع `true` على الأجهزة الخالية من خدمات جوجل)، وإخفاء `btnGoogleSignIn` تماماً عند غياب GMS.
  - **توحيد بنية المستندات في [`CloudAuthRepository.java`](app/src/main/java/com/hpp/accountantpro/data/cloud/CloudAuthRepository.java) و[`DeviceInfoHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/DeviceInfoHelper.java) و[`PrefsManager.java`](app/src/main/java/com/hpp/accountantpro/utils/PrefsManager.java):**
    - إزالة التكرار من `users/{uid}` والاكتفاء بخريطة واحدة `devices.{deviceId}` فقط.
    - توليد `guestUid` محلي دائم وتسجيل الضيف في مستند وحيد `guests/{guestUid}` متطابق مع `isValidGuestPayload` في `firestore.rules`.
    - وسم الحساب الجديد بشكل دائم (`KEY_PENDING_NEW_USER`) يصمد حتى لو خرج المستخدم إلى Gmail لتفعيل رابط التحقق وعاد للتطبيق، ثم يمر بـ: فحص الموقع ← [`OnboardingBottomSheet`](app/src/main/java/com/hpp/accountantpro/ui/onboarding/OnboardingBottomSheet.java) ← الجولة التعريفية، مع رفع المنشأة والفرع والمخزن والعملات ومنارة المزامنة في `WriteBatch` ذرّي واحد (ولا يُستدعى أبداً للضيف).
    - استعادة تلقائية لبيانات الشركة والعملات للمستخدم القديم (`restoreCompanyProfileFromCloud`) عند وجود `activeCompanyId` في `users/{uid}` مع تخطي الموقع والتهيئة والجولة مباشرة إلى `MainActivity`.
  - إضافة نصي `main_branch_default_name` و`main_warehouse_default_name` في `values/strings.xml` و`values-ar/strings.xml`.
- **التحقق:** `processDebugResources` (AAPT2) + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: **`978 / 978`** (0 تكرارات، 0 مراجع مفقودة).

---

#### 15. الخطوة `A.14` — إضافة حزمة اختبارات المحاكاة والتدقيق الآلي [`PhaseAVerificationTest.java`](app/src/test/java/com/hpp/accountantpro/PhaseAVerificationTest.java)
- **الكوميت:** `752b2b8`
- **التاريخ:** `2026-12-16 00:06:19 UTC` (`2026-12-16 03:06 +03:00`)
- **رسالة الكوميت:** `test(phase-a.14): add PhaseAVerificationTest JUnit suite for Auth/Role/Font logic, zero cyclic attrs, string parity & firestore.rules`
- **ما تم معالجته وتطويره:**
  - إنشاء 8 اختبارات JUnit آلية تعمل قبل كل دفع للتحقق من: `DeviceInfoHelper`، `SecurityHelper`، `RoleManager`، `AppFontHelper`، خلو جميع ملفات `values*/*.xml` من المراجع الدائرية `?attr/...`، تطابق 100% لنصوص EN/AR بدون تكرار، سلامة ملف `cairo_variable.ttf` (بايتات TrueType الأصلية)، وجود وسلامة `firestore.rules`، وضمان عدم التراجع عن `R.string.default_web_client_id` و`ConnectionResult.SUCCESS`.
- **التحقق:** `./gradlew :app:testDebugUnitTest` — **BUILD SUCCESSFUL (`8/8 PASSED`, 0 failures, 0 errors)**.
- **نتيجة CI على GitHub Actions (ختام المرحلة A — كوميت `385c49b`):** `Build Signed APK & AAB` — Run `#49680476174` — **SUCCESS** (2m 33s).

---

### ✅ المرحلة B — استكمال الدورة المالية اليومية (Sheet-First + Android 17 M3 Expressive)

#### 16. الخطوة `B.1` — الشيتات المالية السريعة من الرئيسية (`QuickVoucherBottomSheet` + `QuickExpenseBottomSheet`)
- **الكوميت:** `911ac48`
- **التاريخ:** `2026-12-16 00:46:29 UTC` (`2026-12-16 03:46 +03:00`)
- **رسالة الكوميت:** `feat(phase-b.1): add QuickVoucherBottomSheet & QuickExpenseBottomSheet wired to Dashboard & AccountingEngine`
- **ما تم معالجته وتطويره:**
  - إنشاء [`QuickVoucherBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/vouchers/QuickVoucherBottomSheet.java) وتخطيط [`sheet_quick_voucher.xml`](app/src/main/res/layout/sheet_quick_voucher.xml): بطاقتا اختيار تعبيريتان (سند قبض وارد / سند صرف منصرف)، اختيار الشريك أو الحساب العام، اختيار الصندوق مع عرض رصيده، اختيار العملة وسعر الصرف مع حساب المعادل بالعملة الأساسية لحظياً، والترحيل الحقيقي عبر `AccountingEngine.postVoucherSync` مع احترام صلاحيتي `canCreateReceipt` و`canCreatePayment`.
  - إنشاء [`QuickExpenseBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/vouchers/QuickExpenseBottomSheet.java) وتخطيط [`sheet_quick_expense.xml`](app/src/main/res/layout/sheet_quick_expense.xml): 6 بطاقات مصروفات سريعة (إيجار `5202`، كهرباء ومياه `5203`، رواتب `5201`، نقل ومواصلات `5204`، صيانة ونثريات `5205`، أو أي حساب مصروف آخر) مع إنشاء تلقائي لحسابات `5204`/`5205` تحت المصروفات الإدارية `52` عند الحاجة، وتنبيه عند تجاوز رصيد الصندوق، واحترام صلاحية `canAddExpense`.
  - ربط بطاقتي الداشبورد وبطاقة النقدية والقائمة الجانبية في [`MainActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/main/MainActivity.java) مع تحديث فوري للسيولة والنشاطات.
- **التحقق:** `processDebugResources` + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `1006 / 1006`.

---

#### 17. الخطوة `B.2` — شيت مرتجعات المبيعات والمشتريات (`InvoiceReturnBottomSheet`)
- **الكوميت:** `23663f5`
- **التاريخ:** `2026-12-16 00:50:48 UTC` (`2026-12-16 03:50 +03:00`)
- **رسالة الكوميت:** `feat(phase-b.2): add InvoiceReturnBottomSheet for full/partial Sales & Purchase returns via AccountingEngine`
- **ما تم معالجته وتطويره:**
  - إضافة استعلام `getPostedInvoicesByTypeSync` في [`InvoiceDao.java`](app/src/main/java/com/hpp/accountantpro/data/dao/InvoiceDao.java) (دون تغيير بنية قاعدة البيانات).
  - إنشاء [`InvoiceReturnBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/InvoiceReturnBottomSheet.java) وتخطيطات `sheet_invoice_return.xml`، `item_return_invoice_pick.xml`، `item_return_line.xml`: اختيار الفاتورة المرحّلة بالبحث، تعديل الكمية المرتجعة لكل صنف (`-`/`+`) أو «إرجاع الكل»، خيارا التسوية (رد نقدي عبر الصندوق أو خصم من رصيد العميل/المورد)، والترحيل الفعلي عبر `AccountingEngine.postSalesReturnSync` و`postPurchaseReturnSync` (إصدار `SR`/`PR`، عكس المخزون والتكلفة `COGS`، القيد المزدوج وسجل التدقيق).
  - الربط في [`SalesActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/SalesActivity.java) (`menu_sales.xml`)، [`PurchasesActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/purchases/PurchasesActivity.java) (`menu_purchases.xml`)، والقائمة الجانبية والنقر على الفواتير المرحّلة في النشاطات الأخيرة داخل [`MainActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/main/MainActivity.java) مع فحص صلاحيتي `canDoReturn` و`canDoPurchaseReturn`.
- **التحقق:** `processDebugResources` + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `1026 / 1026`.

---

#### 18. الخطوة `B.3` — شيت التحويل بين الصناديق (`CashTransferBottomSheet`) وشيت إدارة العملات وأسعار الصرف (`CurrencyManagerBottomSheet`)
- **الكوميت:** `7140f45`
- **التاريخ:** `2026-12-16 00:54:26 UTC` (`2026-12-16 03:54 +03:00`)
- **رسالة الكوميت:** `feat(phase-b.3): add CashTransferBottomSheet, CurrencyManagerBottomSheet & AccountingEngine.postBoxTransferSync`
- **ما تم معالجته وتطويره:**
  - إضافة دالة `postBoxTransferSync` وبادئة الترقيم `TRF` في [`AccountingEngine.java`](app/src/main/java/com/hpp/accountantpro/accounting/AccountingEngine.java) واستعلام `getCurrencyByIdSync` في [`CurrencyDao.java`](app/src/main/java/com/hpp/accountantpro/data/dao/CurrencyDao.java) لتنفيذ تحويل متوازن بين الصناديق والبنوك مع مراعاة فروق أسعار الصرف وتسجيل قيد مزدوج وسجل تدقيق `BOX_TRANSFER`.
  - إنشاء [`CashTransferBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/vouchers/CashTransferBottomSheet.java) (`sheet_cash_transfer.xml`) مع إمكانية إنشاء صندوق نقدي (`1101`) أو حساب بنكي (`1102`) جديد وربطه بدليل الحسابات مباشرة من داخل الشيت، واحترام صلاحية `canTransferBoxes`.
  - إنشاء [`CurrencyManagerBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/settings/CurrencyManagerBottomSheet.java) (`sheet_currency_manager.xml` + `item_currency_row.xml`) لاستعراض العملات وإضافة عملات جديدة وتحديث أسعار الصرف اليومية مع قفل سعر العملة الأساسية عند `1.0`.
  - ربطهما في [`SettingsActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/settings/SettingsActivity.java) (`activity_settings.xml`) وقسم المالية بالقائمة الجانبية في [`MainActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/main/MainActivity.java).
- **التحقق:** `processDebugResources` + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: `1058 / 1058`.

---

#### 19. الخطوة `B.4` — ترقية تدفق نقطة البيع (POS Sheet-First + Quick Grid) وتفعيل قيود `InvoiceSettings` وسقف الخصم `maxDiscountPercent`
- **الكوميت:** `1a305fa`
- **التاريخ:** `2026-12-16 00:59:12 UTC` (`2026-12-16 03:59 +03:00`)
- **رسالة الكوميت:** `feat(phase-b.4): upgrade POS to Sheet-First Quick Grid, 1-tap Cash/Credit & enforce InvoiceSettings + discount guards`
- **ما تم معالجته وتطويره:**
  - إنشاء [`PosGuardHelper.java`](app/src/main/java/com/hpp/accountantpro/utils/PosGuardHelper.java) لتوحيد ضوابط: منع البيع بأقل من التكلفة (`KEY_PREVENT_SELL_BELOW_COST`)، سقف خصم الموظف (`canApplyDiscount` + `maxDiscountPercent`)، والمخزون السالب (`KEY_ALLOW_NEGATIVE_STOCK` مع استثناء `SERVICE`).
  - إنشاء [`ProductPickerBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/ProductPickerBottomSheet.java) (`sheet_product_picker.xml` + `item_picker_product_card.xml`) بديلاً لـ `AlertDialog` البحث والكمية في المبيعات والمشتريات، مع تبديل فوري بين **الشبكة السريعة (Quick Grid — إضافة `+1` بنقرة واحدة)** والقائمة وتعديل الكمية/السعر مع تطبيق ضوابط التكلفة والمخزون.
  - إنشاء [`InvoiceHeaderBottomSheet.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/InvoiceHeaderBottomSheet.java) (`sheet_invoice_header.xml`) بديلاً لـ `AlertDialog` إعدادات الفاتورة وإضافة العميل/المورد، مع إضافة سريعة للعميل/المورد وتبديل (نقدي/آجل) وحقل خصم الفاتورة الخاضع لسقف `maxDiscountPercent`.
  - ترقية [`fragment_invoice.xml`](app/src/main/res/layout/fragment_invoice.xml)، [`InvoiceFragment.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/InvoiceFragment.java)، و[`SalesViewModel.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/SalesViewModel.java): زر Quick Grid مباشر، تبديل نقدي ↔ آجل بنقرة واحدة، سطر خصم الفاتورة، تفعيل `KEY_SHOW_CURRENT_BALANCE`، واستبدال نافذة تأكيد الترحيل بـ `ConfirmActionBottomSheet`.
  - حماية `GmsBarcodeScanning` في [`SalesActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/SalesActivity.java) و[`PurchasesActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/purchases/PurchasesActivity.java) عبر `GmsHelper.isGmsAvailable(this)`.
- **التحقق:** `processDebugResources` + `compileDebugJavaWithJavac` — **BUILD SUCCESSFUL** | تطابق النصوص: **`1076 / 1076`** (0 تكرارات، 0 مراجع مفقودة، `NotoSans.ttf` في `assets/` فقط).

---

#### 20. الخطوة `B.5` — اختبارات المحاكاة الآلية للمرحلة B ([`PhaseBVerificationTest.java`](app/src/test/java/com/hpp/accountantpro/PhaseBVerificationTest.java))
- **الكوميت:** `683f450`
- **التاريخ:** `2026-12-16 01:00:24 UTC` (`2026-12-16 04:00 +03:00`)
- **رسالة الكوميت:** `test(phase-b.5): add PhaseBVerificationTest JUnit suite for POS cost/discount/stock guards & Phase B architecture`
- **ما تم معالجته وتطويره:**
  - إضافة 4 اختبارات JUnit جديدة لـ `PosGuardHelper` (منع البيع بأقل من التكلفة، سقف خصم الكاشير/المحاسب/المدير، المخزون السالب والخدمات) والتدقيق المعماري لربط جميع شيتات المرحلة B وحماية GMS في POS.
- **التحقق:** `./gradlew :app:testDebugUnitTest` — **BUILD SUCCESSFUL (`12/12 PASSED`: 8 Phase A + 4 Phase B، 0 failures، 0 errors)**.
- **نتيجة CI على GitHub Actions (كوميت `d6a3938`):** `Build Signed APK & AAB` — Run `#49688896452` — **SUCCESS** (2m 54s).

---

#### 21. الخطوة `B.6` — صقل واجهة المرحلة B بعد التجربة الميدانية (نصوص الأزرار، هوامش الشيتات، أيقونات التولبار الملونة، موضع الزر العائم `+`، وإغلاق التبويبات بـ `×` حمراء)
- **الكوميت:** `12e86da`
- **التاريخ:** `2026-12-16 01:38:31 UTC` (`2026-12-16 04:38 +03:00`)
- **رسالة الكوميت:** `fix(phase-b.6): fix clipped MaterialButton text, add 20dp sheet margins, colored toolbar icons, middle-right FAB & red X closeable tabs`
- **ما تم معالجته وتطويره:**
  - **إصلاح اختفاء/قص نصوص الأزرار المصمتة عالمياً:** معالجة السبب الجذري في `Widget.AccountantPro.Button` داخل [`styles.xml`](app/src/main/res/values/styles.xml) (`paddingTop/Bottom` من `12dp` إلى `6dp` مع `insetTop="0dp"` و`insetBottom="0dp"` و`gravity="center"` و`textColor/iconTint="@android:color/white"`)، وتثبيت `insetTop/Bottom="0dp"` و`paddingVertical="0dp"` على جميع أزرار الشيتات السبعة الجديدة و[`sheet_confirm_action.xml`](app/src/main/res/layout/sheet_confirm_action.xml) وشريط ذيل الفاتورة [`fragment_invoice.xml`](app/src/main/res/layout/fragment_invoice.xml)، مع استبدال `setBackgroundColor` بـ `setBackgroundTintList` في [`InvoiceFragment.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/InvoiceFragment.java) للحفاظ على زوايا `14dp`.
  - **ضبط الهوامش الأفقية للشيتات (`20dp`):** إضافة `android:paddingHorizontal="20dp"` و`paddingBottom="12dp"` لجميع شيتات المرحلة B السبعة (`sheet_quick_voucher`، `sheet_quick_expense`، `sheet_invoice_return`، `sheet_cash_transfer`، `sheet_currency_manager`، `sheet_product_picker`، `sheet_invoice_header`) لمنع التصاق المحتوى بحواف الشاشة.
  - **توحيد وتلوين أيقونات شريط المبيعات والمشتريات وحل تكرار `⋮ ⋮`:** إزالة عنصر `action_more` المزدوج من [`menu_sales.xml`](app/src/main/res/menu/menu_sales.xml) و[`menu_purchases.xml`](app/src/main/res/menu/menu_purchases.xml)، اختصار عنوان المشتريات إلى «المشتريات» لمنع القطع، وتلوين أيقونات الشريط العلوي بألوان الهوية البصرية (زمردي للبحث، عنبري للمرتجعات/إضافة صنف، نيلي لإعدادات الفاتورة، ومرجاني لمرتجع المشتريات).
  - **نقل الزر العائم `+` إلى منتصف يمين الشاشة:** تعديل [`activity_sales.xml`](app/src/main/res/layout/activity_sales.xml) و[`activity_purchases.xml`](app/src/main/res/layout/activity_purchases.xml) إلى `layout_gravity="center_vertical|right"` (`fabSize="mini"`) لمنع تداخله نهائياً مع حقول المبلغ المدفوع والمتبقي.
  - **تزويد تبويبات الفواتير بعلامة إغلاق `×` حمراء ذكية:** إنشاء [`item_invoice_tab.xml`](app/src/main/res/layout/item_invoice_tab.xml) وإضافة `getDraftInvoicesByTypeSync` و`deleteHeaderById` في [`InvoiceDao.java`](app/src/main/java/com/hpp/accountantpro/data/dao/InvoiceDao.java) ومنطق `requestCloseDraftTab` / `deleteDraftTabConfirmed` في [`SalesViewModel.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/SalesViewModel.java) وربطه في [`SalesActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/sales/SalesActivity.java) و[`PurchasesActivity.java`](app/src/main/java/com/hpp/accountantpro/ui/purchases/PurchasesActivity.java) (إغلاق فوري إذا كان التبويب فارغاً، وشيت تحذير وتأكيد [`ConfirmActionBottomSheet`](app/src/main/java/com/hpp/accountantpro/ui/common/ConfirmActionBottomSheet.java) إذا كان يحتوي على أصناف).
  - إضافة 6 مفاتيح لغة جديدة في `values/strings.xml` و`values-ar/strings.xml` + اختبار رجوع آلي جديد في [`PhaseBVerificationTest.java`](app/src/test/java/com/hpp/accountantpro/PhaseBVerificationTest.java).
- **التحقق:** `processDebugResources` + `compileDebugJavaWithJavac` + `testDebugUnitTest` — **BUILD SUCCESSFUL (`13/13 PASSED`: 8 Phase A + 5 Phase B، 0 failures، 0 errors)** | تطابق النصوص: **`1082 / 1082`** (0 تكرارات، 0 مراجع مفقودة).

---

---

### ✅ المرحلة C — الرقابة والجرد وتحصيل الديون + حزمة الاستقرار (`C.1` – `C.4`)

#### 22. الخطوات `C.1` – `C.3` — إغلاق الوردية (`Z-Report`)، جرد المخزون والصلاحية، ومتابعة الديون وأعمار الذمم
- **ما تم معالجته وتطويره:**
  - **`C.1` — إغلاق الوردية ومطابقة الصندوق:** إنشاء `ShiftClosingBottomSheet.java` و`ShiftClosingHelper.java` وتخطيط `sheet_shift_closing.xml`، وإضافة `postShiftClosingSync` وبادئة `SHF` وحسابي عجز/فائض الصندوق (`5206` / `4201`) في `AccountingEngine` واستعلامات الوردية في `DashboardDao` والطباعة عبر `ThermalPrinterManager.printPlainText` وPDF.
  - **`C.2` — جرد وتسوية المخزون وتنبيهات الصلاحية:** إنشاء `StockAuditBottomSheet.java` و`StockAuditHelper.java` وتخطيطي `sheet_stock_audit.xml` و`item_stock_audit_row.xml`، وإضافة `postStockAuditSync` وبادئة `ADJ` في `AccountingEngine` (ترحيل الفروق تلقائياً بين `1104` و`5102`) وربط شريط تنبيه الصلاحية `cardExpiryAlertBanner` في `MainActivity` و`ProductListActivity`.
  - **`C.3` — متابعة الديون وأعمار الذمم وتذكير واتساب:** إنشاء `DebtCollectionBottomSheet.java` و`DebtCollectionHelper.java` وتخطيطي `sheet_debt_collection.xml` و`item_debt_partner_row.xml`، وإضافة `PartnerDao.getPartnersWithDebtSync()` وتصنيف شرائح (0–30 / 31–60 / +60 يوماً) مع تذكير واتساب جاهز (`wa.me`) وقبض/سداد سريع عبر `QuickVoucherBottomSheet.newInstanceForPartner`.
  - **الاختبارات:** إنشاء `PhaseCVerificationTest.java` (4 اختبارات JUnit، الإجمالي 17/17) ورفع تطابق النصوص العربية/الإنجليزية إلى **`1158 / 1158`**.

#### 23. الخطوة `C.4` — إصلاح انهيار `PaymentBottomSheetFragment` (`ArrayAdapter` NPE) وحزمة إصلاحات التدقيق الشامل
- **الكوميت:** `e04af8f`
- **التاريخ:** `2026-12-17`
- **ما تم معالجته وتطويره:**
  - **إصلاح جذر الانهيار الملتقط (`NullPointerException` في `LayoutInflater.from` عبر `ArrayAdapter.<init>`):** إزالة مراقبي `LiveData` المتسربين في `InvoiceFragment.showPaymentBottomSheet()`، ونقل المراقبة داخل `PaymentBottomSheetFragment` عبر `getViewLifecycleOwner()` مع تصفير `binding = null` في `onDestroyView()` وحماية التدوير (`ARG_TOTAL_REQUIRED`) وفحص `getContext() != null`.
  - **الطباعة والتخزين (`targetSdk = 36`):** توجيه رسائل `Toast` في `PdfReportManager` و`ExportHelper` إلى `Looper.getMainLooper()` لمنع انهيار الخيط الخلفي، واستبدال `Environment.getExternalStoragePublicDirectory` بـ `getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)`.
  - **سلامة البيانات والمخزون:** التحقق من المفتاح الأجنبي `userId` قبل إدراج رأس المرتجع في `InvoiceReturnBottomSheet`، وحماية `GmsBarcodeScanning` في `AddProductActivity` بـ `GmsHelper.isGmsAvailable` مع تعبئة جميع حقول الصنف عند التعديل، ومنع تراكم مراقبي `LiveData` في `ProductListActivity`.
  - **صقل واجهة المرحلة C وحماية R8:** تصحيح تباين نص الكبسولات المختارة إلى الأبيض في `StockAuditBottomSheet` و`DebtCollectionBottomSheet`، تغليف `sheet_shift_closing.xml` بـ `NestedScrollView` مع `ExposedDropdownMenu`، وإضافة `-keep class com.hpp.accountantpro.data.dao.PartnerDao$* { *; }` في `app/proguard-rules.pro`.

  - **صقل إضافي لـ UI والمحاسبة (`C.4b`):** ضبط الحشو الأفقي لقوائم `actShiftBox`/`actAuditStore`، مساواة ارتفاع بطاقتي ملخص الوردية، تغليف شيتي الجرد والديون بـ `NestedScrollView`، توحيد زر الاشتراك وإزالة الخلفيات البيضاء الثابتة في الوضع الداكن، ومراعاة سعر صرف الصندوق في المرتجعات والبيع النقدي.

  - **إصلاحات عرض الشيتات (`C.4c`):** تصفير `paddingBottom` الخارجي في `layout_expressive_sheet_shell.xml` لإزالة الحاجز الأبيض السفلي في إغلاق الوردية، وضبط `rvStockAudit`/`rvDebts` على `visibility="gone"` مبدئياً لمنع تعويم الشيت بمنتصف الشاشة عند فراغ القائمة، وضبط عرض زري الطباعة والمشاركة دون اقتطاع.

---

---

### ✅ المرحلة U — نظام الوحدات المتعددة (`Multi-UoM 1..N`) والمجموعات الموسّعة (`U.1` – `U.4`)

#### 24. الخطوة `U.1` — بنية `Room v4` (`product_units`)، القيود الصارمة، ودليل الوحدات والمجموعات القابل للتوسيع
- **الكوميت:** `95c1ba1`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `ProductUnit` و`ProductUnitDao`، إضافة `unit_id` و`conversion_factor` في `InvoiceDetail`/`InvoiceDetailItem`/`InvoiceDao`، ترقية `AppDatabase` إلى `version = 4` عبر `MIGRATION_3_4`، إنشاء `UnitConversionHelper` (منع معامل التحويل `≤ 1` وتكرار الأسماء والباركود + تنسيق الرصيد الذكي)، إنشاء `CatalogPrefsHelper` (ترتيب `حبة، علبة، كيلو، متر، كرتون` + 16 مجموعة مع الإضافة المخصصة)، استبدال «قطعة» بـ «حبة»، وإنشاء اختبارات `UnitConversionVerificationTest`.

#### 25. الخطوة `U.2` — واجهة إضافة/تعديل الصنف متعددة الوحدات وعرض الرصيد الذكي
- **الكوميت:** `a55d571`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `item_product_unit_editor.xml` لدعم `1..N` وحدة تعبئة بتحويل متسلسل ومعاينة حية وسعر بيع مقترح وباركود مستقل، وترقية `AddProductActivity` و`ProductViewModel` لحفظ الوحدات ذرّياً وإدخال التكلفة/الرصيد الافتتاحي بالوحدة الكبرى وأزرار إضافة وحدة/مجموعة مخصصة، وترقية `ProductListAdapter` لعرض الرصيد الذكي (`9 كرتون + 21 حبة`).

#### 26. الخطوة `U.3` — ترقية المحرك المحاسبي (`AccountingEngine`) والمستودع (`AppRepository`) والتقارير
- **الكوميت:** `71018e4`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `BarcodeMatch`، وتحديث `AccountingEngine` (المبيعات والمشتريات والمرتجعات) للتعامل بالوحدة الأساسية (`quantity × conversionFactor`) مع تحديث تكلفة جميع الوحدات وتدقيق `WAC`/`COGS` بـ 4 منازل عشرية، وتوفير البحث الموحد بالباركود (`findProductByBarcodeSync`) ووحدة الشراء الافتراضية، وتحديث استعلامات `DashboardDao` و`ReportsDao`.

#### 27. الخطوة `U.4` — ربط نقطة البيع والمشتريات والمرتجعات والجرد والطباعة بالوحدات المتعددة
- **الكوميت:** `0606fba`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** ترقية `SalesViewModel` بمسح باركود الكرتون/الحبة تلقائياً وفحص المخزون المجمّع بالوحدة الأساسية وتبديل وحدة السطر (`switchInvoiceItemUnit`)، وإضافة كبسولة الوحدة التفاعلية في `item_invoice_detail.xml` و`InvoiceFragment` عبر `OptionPickerBottomSheet`، وقائمة الوحدة في `ProductPickerBottomSheet`، وتمرير `conversionFactor` في `InvoiceReturnBottomSheet`، والرصيد المفصّل في `StockAuditBottomSheet`، وطباعة اسم الوحدة في `PdfReportManager` و`ThermalPrinterManager`. تطابق النصوص: **`1213 / 1213`**.

- **تحديث حد التنبيه للوحدة الأكبر وإصلاح `SalesViewModel` (`U.4b` — كوميت `1fd2d5e`):** ربط حقل «حد التنبيه (الأدنى)» في `AddProductActivity` تلقائياً بأكبر وحدة تعبئة (مثل الكرتون) مع معاينة المعادل بالوحدة الأساسية (`5 كرتون = 120 حبة`) وتحويله آلياً، وإصلاح علامة `@Nullable` في `SalesViewModel.java`.

- **إصلاح تواقيع Generics (`U.4c` — كوميت `31ede9b`):** استعادة توقيع `Consumer` في `SalesViewModel.loadAllProductUnitsMapAsync` و`ProductViewModel.loadAllUnitsMapAsync` لحل خطأ `compileReleaseJavaWithJavac`.

- **إصلاح انهيار R8 واستعادة الداشبورد وضبط قلب الأستاذ (`U.5` — كوميت `82fe969`):** استبدال `TypeToken` في `CatalogPrefsHelper` بـ `JSONArray` وحماية `TypeToken` في `proguard-rules.pro`، ضبط تواريخ الترحيل ونطاقات اليوم/الأسبوع و`ChartBundle` والبطاقات في `MainViewModel`/`MainActivity`، احتساب مرتجعات المبيعات في `DashboardDao`، ترحيل قيود الرصيد الافتتاحي للمخزون (`1104`/`3101`) والحسابات اليدوية، وتوحيد أثر الصندوق النقدي.

---

---

### ✅ المرحلة S — نظام المستخدمين والأجهزة والصور والمزامنة السحابية الشاملة (`S.1` – `S.5`)

#### 28. الخطوة `S.1` — توحيد حساب المالك/الأدمن + `Room v5` + قواعد `firestore.rules`
- **الكوميت:** `21fffb5`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إلغاء زرع حساب `admin` المكرر وتوحيد حساب المالك/المدير الوحيد في `AppDatabase` و`LoginActivity`، ترقية `Room v4 → v5` (`MIGRATION_4_5`: عمود `max_devices` لجدول `users` وعمودا `image_media_id`/`image_hash` للأصناف)، وتحديث `firestore.rules` لحماية `max_devices` وإضافة `employee_login_index` و`boxes` و`vouchers` و`media`.

#### 29. الخطوة `S.2` — حصة الأجهزة (`max_devices`) وشيت إزالة الأجهزة ومراقب الجلسة
- **الكوميت:** `40928ea`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `ActiveDeviceInfo` و`DeviceLimitBottomSheet` (`sheet_device_limit.xml` + `item_active_device_row.xml`) و`DeviceSessionWatcher`، وفرض قيد `max_devices` (الافتراضي `1` مع دعم التوسعة من لوحة Firebase Console للمدير فقط) وإخراج الجهاز تلقائياً عند إزالته عن بُعد أو تحرير مقعده عند الخروج اليدوي.

#### 30. الخطوة `S.3` — نظام الموظفين السحابي والدخول بالبريد أو الهاتف (بدون Firebase Auth)
- **الكوميت:** `5145d7c`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `EmployeeAuthHelper` و`CloudEmployeeRepository`، إلزامية **(الاسم، البريد، الهاتف، كلمة المرور)** في `UserEditorBottomSheet`، فهرسة الموظف عبر جميع الشركات في `employee_login_index` (قراءة `get` فقط وممنوع `list`)، وترقية دخول الموظف في `LoginActivity` بالبريد أو الهاتف مع فحص `max_devices` والعمل أوفلاين لاحقاً.

#### 31. الخطوة `S.4` — المحرك العام للصور (`ImageMediaManager`) وإصلاح اختفاء الصور
- **الكوميت:** `f774433`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `ImageMediaManager` لضغط الصور (`360px`, JPEG تكيّفي ~15–28 KB) وحفظها دائماً في `filesDir/media/` ورفعها كـ `Blob` إلى `companies/{companyId}/media/{mediaId}` واستيرادها تلقائياً على أي جهاز آخر، وإصلاح ثبات صور الأصناف والشعار والختم والتوقيع في `AddProductActivity` و`ProductListAdapter` و`ShopProfileActivity`.

#### 32. الخطوة `S.5` — محرك المزامنة السحابية الشامل وإعادة توازن دفتر الأستاذ
- **الكوميت:** `154dfea`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `CloudSyncEngine` و`CloudSyncWorker` و`CloudBeaconWatcher` وتفعيل `SyncManager` تلقائياً لحسابات المنشآت المسجّلة، مع الاستعادة الكاملة عند الدخول من جهاز جديد، وربط `AccountingEngine.recalculateDerivedBalancesSync()` لإعادة مطابقة أرصدة المخزون ودليل الحسابات والشركاء والصناديق من الدفاتر غير القابلة للتعديل. تطابق النصوص: **`1241 / 1241`**.

- **إصلاح ترتيب التهيئة في `MainActivity` (`S.5b` — كوميت `8a79c9c`):** تحويل `cloudSyncRefreshListener` إلى مرجع دالة `this::refreshDashboardFromCloudSync` لحل خطأ `illegal forward reference` على `viewModel`.

---

---

### ✅ المرحلة F — حوكمة معيار SAP والهيكلة النهائية (`F.1` – `F.6`)

#### 33. القسم `F.1` — حوكمة SAP لدليل الحسابات والسندات وفصل الشركاء + `Room v6`
- **الكوميت:** `7f25b09`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** ترقية موحّدة `Room v5 → v6` (`MIGRATION_5_6`: `accounts.is_system`، `currencies.subunit_name`، `users.job_description`/`employee_id`، وجدول `employees` وحساب الرقابة `2103`)، قفل دليل الحسابات على المدير والمحاسب فقط (`RoleManager.canAccessChartOfAccounts`)، حماية الحسابات الأساسية والسماح بتعديل/حذف اليدوية الخالية من العمليات، قصر «حساب عام» في السندات على الحسابات الفرعية النهائية، وفصل الشركاء في المبيعات (`CUSTOMER+BOTH`) والمشتريات (`SUPPLIER+BOTH`).

#### 34. القسم `F.2` — إصلاح المزامنة الفورية واستعادة المخزون الكاملة للموظفين
- **الكوميت:** `a2bb2d8`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `AppSyncLifecycleManager` لإبقاء `CloudBeaconWatcher` نشطاً عبر جميع الشاشات، تحويل جدولة `SyncManager` لسياسات غير مُلغية (`KEEP`/`APPEND_OR_REPLACE`)، عزل أخطاء كل مجموعة في `CloudSyncEngine` مع لقطة مخزون احتياطية `stockBalances`، وتفعيل المزامنة الفورية عند حفظ وتعديل العملاء والموردين والصناديق.

#### 35. القسم `F.3` — قسم الموظفين المربوط بالأستاذ العام (`2103`) وإعادة هيكلة شاشة المستخدم
- **الكوميت:** `29a72d9`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `EmployeesActivity` و`EmployeeEditorBottomSheet` وربط كل موظف تلقائياً بحساب فرعي تحت `2103` ومزامنة `employees` في Firestore، وإعادة ترتيب حقول `sheet_user_editor.xml` إلى *(الاسم ← الهاتف ← البريد ← كلمة المرور)* مع إضافة الوصف الوظيفي وخيار الربط بموظف قائم أو إنشاء سجل موظف جديد تلقائياً.

#### 36. القسم `F.4` — شيت العملات التفاعلي + الفكة التلقائية + رمز الريال البرمجي `﷼`
- **الكوميت:** `dd3c480`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `CurrencySubunitHelper`، تحويل شيت العملات للعرض المطوي افتراضياً مع زر `+ إضافة عملة جديدة` وإظهار `حفظ التعديل`/`حفظ العملة` حسب الوضع، إضافة حقل الفكة التلقائية (`فلس/هللة/سنت/قرش/بيسة...`) للعملات والموقع الجغرافي، واعتماد الرمز البرمجي `﷼` (`\uFDFC`) بدلاً من `ر.ي`.

#### 37. القسم `F.5` — محرك الإدخال والأرقام الإنجليزية + التعليمات التوضيحية + إصلاح اللغة والفواتير الفارغة
- **الكوميت:** `dd730b6`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إنشاء `NumericInputHelper` (إلزامية الأرقام الإنجليزية `0-9`، فواصل الآلاف الحية، التحديد الكامل عند التركيز، وإزالة خطر `.replace(",", ".")` في كامل المشروع) و`InputHintHelper` (توحيد أحجام `hint` وتفعيل التعليمات التوضيحية التي تختفي عند الكتابة)، تفعيل الفكة الذكية `UIHelper.formatSmartAmount` في الواجهة وPDF والحراري، إصلاح تبديل لغة بطاقات `StatsCardAdapter` و`MainViewModel`، ومنع فتح شيت التأكيد لفاتورة فارغة.

#### 38. القسم `F.6` — توليد الباركود واستوديو طباعة الملصقات المتكامل
- **الكوميت:** `70fbded`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** إضافة `ZXing Core` و`BarcodeGenerator` و`BarcodeLabelManager` و`BarcodePrintActivity`، زر التوليد التلقائي لباركود `EAN-13` فريد في الصنف ووحدات التعبئة، معاينة حية للملصق (اسم الشركة أعلى، السعر و`﷼` أسفل، الصلاحية، الضريبة، Barcode/QR)، الطباعة الحرارية النقطية `ESC/POS GS v 0`، تصدير شبكات `A4 PDF` (`3×8`/`4×10`/`5×13`)، والاستيراد الجماعي من فواتير المشتريات. تطابق النصوص: **`1372 / 1372`**.

---

### ✅ المرحلة G — الإصلاحات الحرجة والتحصين الشامل (`G.1` ← `G.3`)

#### 39. الخطوة `G1-00` — خط الأساس والتحقق من إصلاحات التجميع
- **الكوميت:** `c57ca92` + `4411b95` (إصلاحا التجميع الفعليان)، وهذا السجل أُضيف في كوميت توثيق المرحلة G.
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** التحقق من أن خطأَي التجميع المذكورين في تقرير `G.1` أُصلحا مسبقاً: `BarcodeGenerator` (`new EnumMap<>(EncodeHintType.class)` — كوميت `c57ca92`) و`MainActivity` (مرجع الدالة `this::refreshDashboardFromCloudSync` ونقل واجهة `OnClick` إلى النطاق الخارجي في `EmployeesActivity` — كوميت `4411b95`)، مع فحص توازن البنية (الأقواس) للملفات الثلاثة. فتح قسم المرحلة G في وثيقة التسليم وتحديث خارطة الطريق ونقطة الانطلاق. **ملاحظة تشغيلية:** يجب تأكيد نجاح `./gradlew :app:compileDebugJavaWithJavac` قبل تطبيق دفعات `G.1` التالية.

---

#### 40. الخطوة `G1-01` — الترقيم التسلسلي الرسمي للمستندات
- **الكوميت:** `bb8199c`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** استبدال فحص البادئة في `AccountingEngine.needsOfficialNumber` بتحقق Regex يطابق الصيغة الرسمية فقط (`PREFIX-YYYY-NNNN` عبر `Pattern.quote`)، وتحويل رقم المسودة المؤقت في `SalesViewModel.createNewTabForType` إلى بادئة صريحة (`TMP-SAL-XXXX` / `TMP-PUR-XXXX`). النتيجة: أي فاتورة تُرحّل تحصل ذرّياً داخل `runInTransaction` على الرقم الرسمي المتسلسل حسب السنة المالية (مثل `SAL-2026-0001`) بدلاً من الرقم المؤقت `SAL-XXXX`.

---

#### 41. الخطوة `G1-02..06 + G1-08 + G1-09 أ` — قلب المحرك المحاسبي وتعدد العملات والسعر التاريخي
- **الكوميت:** `e872134`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:**
  - **`G1-02`** حفظ `boxId` و`exchangeRate` و`receivedAmount` و`paidAmount` و`localEquivalent` و`currencyId` و`paymentType` و`discountAmount`/`taxAmount` في رأس المرتجع النقدي (بيع/شراء) قبل `updateHeader`، وتوحيد `effectiveCashRefund = isCashRefund || !hasPartner`.
  - **`G1-03`** دوال `isPartnerCreditNatureSync` + `applyPartnerBalanceDeltaSync` لتوحيد إشارة رصيد الشريك مع طبيعة حسابه في الأستاذ العام في المبيعات والمشتريات والمرتجعات والسندات (يشمل `BOTH` تحت `1103`).
  - **`G1-04`** الرصيد الافتتاحي بقيد `OPENING` متوازن دائماً (`3101` عبر `3102` `CODE_OPENING_OFFSET` المحمي نظامياً)، وتحديث رصيد الصندوق عند `OPENING` وإعادة المطابقة فقط للحسابات المملوكة لصندوق نشط واحد حصراً عبر `resolveBoxAccountIdSync`. **ملاحظة ترحيل:** أرصدة `3101` الافتتاحية القديمة بدون قيد يلزم إعادة إدخالها مرة واحدة عبر مسار الرصيد الافتتاحي بعد التحديث.
  - **`G1-05`** توزيع خصم المشتريات الكلي نسبياً على البنود المادية المسعَّرة فقط (`item.total > 0`) مع حماية البنود المجانية وسقف `[0, item.total]` قبل حساب `WAC`.
  - **`G1-06`** الحفاظ على `header.date` في الترحيل والمرتجعات إذا كان `> 0`.
  - **`G1-08`** `postVoucherSync` يحوّل أثر السند دائماً إلى عملة الصندوق، ويحفظ السعر التاريخي الفعلي (`voucher.exchangeRate` عند تطابق العملة وإلا `boxRate`) والمبلغ على سطر الصندوق عبر `tagBoxLine`؛ إعادة المطابقة تعتمد `line.foreignAmount` التاريخي أولاً.
  - **`G1-09 أ`** تعبئة `InvoiceHeader.currencyId` بعملة الأساس، وحفظ `discountAmount`/`taxAmount` المقيَّدة، ووسم سطر الصندوق النقدي في الفاتورة بـ `netAmount / boxRate` والسعر التاريخي.
  - **إضافات وتحصينات:** استبعاد السندات المعكوسة (مع فلترة `NULL` والفراغ في `JournalDao.getReversedVoucherIdsSync`) وقيود `REVERSED`؛ حماية المرتجعات القديمة ذات `exchangeRate = 1.0` على صناديق أجنبية بقراءة قيد المرتجع أولاً ثم السعر الحي؛ حفظ السعر التاريخي في التحويل وإغلاق الوردية؛ `BoxDao.getAllActiveBoxesSync`/`getBoxByAccountIdSync` و`StoreDao.getDefaultStoreSync`.
  - النصوص: إضافة `acc_opening_balance_offset` في `values` و`values-ar` معاً (**1373 / 1373**).

---

#### 42. الخطوة `G1-07` — القيد العكسي الآمن وإعادة المطابقة الذرّية
- **الكوميت:** `ab0c760`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:** منع العكس المباشر للقيود المرتبطة بفواتير البيع/الشراء والمرتجعات و`COGS`/`COGS_RETURN` و`STOCK_AUDIT`/`OPENING_STOCK` والقيود العكسية `REVERSAL` مع تطبيع `referenceType` (`trim().toUpperCase(Locale.US)`) ورسالة `err_reverse_use_return` التي توجه المستخدم لإنشاء مرتجع أو قيد تسوية (معيار SAP)، وضبط `original.isSynced = false` لرفع حالة العكس سحابياً، وتفعيل `recalculateDerivedBalancesSync()` ذرّياً داخل نفس `runInTransaction` عقب عكس القيود اليدوية/السندات المسموحة، فتتطابق أرصدة `partners` و`boxes` و`employees` مع الأستاذ العام فوراً (السند المعكوس يُلغى أثره من الصندوق عبر `getReversedVoucherIdsSync`). نُفّذت هذه الدفعة **بعد** اكتمال الدفعة 3 حمايةً من تصفير رأس المال الافتتاحي وإسقاط حركات الصناديق. النصوص الفعلية: **1374 / 1374**.

---

#### 43. الخطوة `G1-10 + G1-12..16` — إصلاح الـ DAOs والمستودع وتوحيد التقارير
- **الكوميت:** `2a0e995`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:**
  - **`G1-10`** `DashboardDao.getCurrentCashBalance()` يربط الصناديق بالعملات ويحسب `SUM(b.balance * CASE WHEN c.exchange_rate > 0.0 THEN c.exchange_rate ELSE 1.0 END)` مع `b.is_deleted = 0` — إجمالي سيولة صحيح متعدد العملات ومحمي من القيم الصفرية أو السالبة. وتوحيد `getLowStockCount()` مع `ReportsDao` (تجميع `GROUP BY p.id` + استبعاد `SERVICE`).
  - **`G1-12`** `InvoiceDao.updateInvoiceTotal` يطابق المحرك (`ROUND(MAX(0.0, sub - MIN(sub, MAX(0.0, discount))) + MAX(0.0, tax), 2)`).
  - **`G1-13`** `ReportsDao`: المبيعات والمشتريات (حسب العميل/المورد والصنف والملخص اليومي) تخصم المرتجعات بإشارة سالبة وتعدّ الفواتير الأصلية فقط مع `is_deleted = 0` و`COALESCE` لمنع `NULL`؛ تقييم المخزون والنواقص تستبعد `SERVICE` والمحذوف وتجمّع عبر `GROUP BY p.id`؛ كشف الحساب يستخدم `NOT EXISTS` بدلاً من `NOT IN` في `getPartnerVouchers` (حماية كاملة من `reference_id = NULL`) مع `je.is_deleted = 0`.
  - **`G1-14`** `AppRepository.checkStockQuantity` يقلّم `storeId` ويرجع رصيد المخزن المحدد الفعلي حتى لو كان `0.0` بالضبط (عبر `getStockBalanceSync`) ولا يرجع لرصيد كل المخازن إلا عند غياب مخزن صالح.
  - **`G1-15`** إزالة `LIMIT 1` من `StoreDao.getAllStoresSync()` مع فلتر الحذف المنطقي (المخزن الافتراضي صراحةً عبر `getDefaultStoreSync()` المضافة في الدفعة 3).
  - **`G1-16`** فلاتر `is_deleted = 0` لقوائم العرض: `BoxDao` (`getAllBoxes`/`getBoxesByCurrency`/`getCurrentBalance`)، `CurrencyDao` (`getAllCurrencies`/`getBaseCurrencySync` + `getAllActiveCurrenciesSync` جديدة)، `ProductDao` (القوائم والبحث مع أقواس حول `OR` وفحص الباركود)، `InvoiceDao` (المسودات والفلترة والمرحّلة)، `VoucherDao` (قوائم العرض) مع حفظ استعلامات المزامنة وTombstones بلا فلتر.
  - **إضافات وتحصينات:** `processInvoicePayment` يقرّب `paidAmount` و`remainingAmount` ويطبّع `-0.0` ويضبط `isSynced = false` و`updatedAt`؛ `processPurchasePosting` يقيّد الخصم غير السالب ويجمع الضريبة غير السالبة مع التقريب؛ `getDefaultBoxIdSync` يعتمد الصناديق النشطة فقط.

---

#### 44. الخطوة `G1-09 ب + G1-11 + G1-17..20` — الـ ViewModel والواجهات وتعدد العملات
- **الكوميت:** `fca55f8`
- **التاريخ:** `2026-12-17`
- **ما تم إنجازه:**
  - **`G1-20`** دالة موحّدة `resolveDefaultBoxIdSync()` في `SalesViewModel` (صندوق الموظف ← تفضيلات الجهاز ← أول صندوق نشط) تُستخدم في `createNewTabForType` و`updateInvoiceHeaderFull` و`toggleQuickPaymentType` و`postCurrentInvoice` — صندوق افتراضي واحد متسق دائماً.
  - **`G1-09 ب`** تعبئة `currencyId`/`exchangeRate` منذ إنشاء المسودة؛ `postCurrentInvoice` يحسب `foreignPaid = paidAmount / boxRate` ويمرر سعر ورمز عملة الصندوق؛ `confirmPosting` يتحقق من عملة الصندوق بالمطابقة مع الرمز/الكود دون المساس بسعر الصرف المخصّص عند تطابق العملة، ويحوّل الدفعة عند الاختلاف.
  - **`G1-19`** إيقاف الكتابة المكررة إلى `totalDiscount` في `updateInvoiceHeaderFull` (الحقل المرجعي `discountAmount` مقيّداً بين `0` و`subTotal`)، مع إبقاء العمود والمزامنة دون ترقية Room.
  - **`G1-18`** `InvoiceFragment`: إضافة `currentTax` و`isCashPayment` و`postedPaidAmount` و`observedPartnerType`؛ الصافي يشمل الضريبة؛ الفاتورة النقدية المرحّلة تعرض المدفوع الفعلي في `etPaidAmount`؛ المتبقي بعد الترحيل = رصيد الشريك الفعلي دون مضاعفة أثر الفاتورة؛ وشريك `BOTH` في فاتورة الشراء تُطرح فاتورته غير المرحّلة (طبيعة 1103 المدينة)؛ واستبدال مقارنة النص المترجم `getString(R.string.cash)` بالمتغير المنطقي `isCashPayment`.
  - **`G1-11`** `QuickVoucherBottomSheet`: خريطة عملات + عرض رصيد الصندوق بعملته الفعلية + تحديث تلميح الرصيد عند وصول العملات + فرض عملة الصندوق على أول تحميل فقط (`boxCurrencyInitialized`) وعند اختيار صندوق جديد + معاينة أثر الصندوق عند اختلاف العملتين حتى لو كان السند بالعملة الأساسية. `CashTransferBottomSheet`: `refreshBoxDropdowns()` يوحّد تحديث القوائم بالعملة الفعلية والنص المعروض في `actFromBox` و`actToBox` من `observeBoxes` و`observeCurrencies` وبعد إنشاء الصندوق الجديد + قائمة اختيار عملة الصندوق الجديد (`actNewBoxCurrency` في `sheet_cash_transfer.xml` افتراضياً العملة الأساسية). `ShiftClosingBottomSheet`: قائمة الصناديق والرصيد الدفتري والفارق بعملة الصندوق، وZ-Report يعرض أسطر الصندوق بعملة الصندوق مع إبقاء الإجماليات بالعملة المحلية (`ShiftClosingHelper` بمعامل `boxCurrencySymbol` جديد مع overload متوافق خلفياً لـ `PhaseCVerificationTest`).
  - **`G1-17`** `createNewBoxInline` يلتقط `appContext` على خيط الواجهة ويستدعي `SyncManager.triggerSync(appContext)` بأمان بعد نجاح المعاملة مع فحص `getActivity()` و`isAdded()`، ويضبط `parent.isSynced = false` و`updatedAt` عند تحويل الأب إلى غير ورقي، و`box.isSynced/updatedAt` للصندوق الجديد.
  - **الأرقام العربية:** `parseActualCash()` في إغلاق الوردية يستخدم `NumericInputHelper.parseDouble` (يدعم `١٢٣` والفواصل) بدلاً من `Double.parseDouble`.
  - النصوص: `new_box_currency_hint` و`voucher_box_equivalent_fmt` في `values` و`values-ar`.

---

## 6. نقطة الانطلاق التالية (Next Up — Phase G.2 / G.3)

بعد اكتمال دفعات `G.1` الست والتحقق الميداني (بناء Debug + مصفوفة المطابقة المحاسبية)، ننطلق إلى:
1. **`G.2`** — حذف المكتبات الميتة (`firebase-database` بعد إزالة `@PropertyName`، `firebase-messaging`، `Glide`) والملفات الميتة (7 كلاسات + 11 تخطيطاً + 4 قوائم + 3 أصوات + 11 مورداً + ملفا الجذر الفارغان)، ثم إعادة هندسة `proguard-rules.pro` (`-repackageclasses 'c.h.d'` + تضييق `MPAndroidChart` إلى `BarChart` + `-keepclassmembers,allowobfuscation` لكلاسات البيانات) لرفع تمويه R8 فوق 60%.
2. **`G.3`** — توحيد الـ Executors (`databaseWriteExecutor` + `AppExecutors.ioExecutor`)، Singleton لـ `AppRepository`، تفريغ Bitmaps بعد الطباعة، كاش صور ديناميكي + `onTrimMemory`، إزالة ازدواج `cloudBeaconWatcher`، توحيد مسح الخطوط، وكاش Firestore بحد 20 MB.
3. **`Phase D`** — الأمان والاستمرارية وحواجز المنع المحاسبي (النسخ الاحتياطي، إقفال السنة المالية) بعد إغلاق G.
