# مفكرة التطوير ووثيقة التسليم الحية — مشروع «المحاسب الذكي» (Smart Accountant Pro)

> **الغرض من هذا الملف:** يعمل هذا الملف في جذر المستودع كمفكرة تطوير زمنية رسمية (**Development & Commit Journal**) و**وثيقة تسليم جاهزة ومحدّثة باستمرار** (**Live Handover Document**). يتم تحديثه تلقائياً مع كل مرحلة وكل كوميت لإثبات التاريخ، التعديلات التقنية التفصيلية، الملفات المضافة/المعدّلة/المحذوفة، نتائج البناء، وحالة خارطة الطريق.

---

## 1. بطاقة المشروع والبيئة التقنية (Project Profile & Tech Stack)

| البند | التفاصيل التقنية المعتمدة |
| :--- | :--- |
| **اسم التطبيق** | المحاسب الذكي (`Smart Accountant Pro`) |
| **معرّف الحزمة (`applicationId`)** | `com.hpp.accountantpro` |
| **المستودع الرسمي** | `https://github.com/salah22ad/smart-accountant` |
| **الفرع الرئيسي** | `main` |
| **لغة البرمجة و SDK** | Java 11، `minSdk = 26`، `compileSdk = 36`، `targetSdk = 36` |
| **أداة البناء والتوزيع** | Gradle `9.5.0` (Kotlin DSL `build.gradle.kts`) + GitHub Actions (Signed APK / AAB / R8) |
| **النمط المعماري** | MVVM (`ViewModel` + `LiveData` + `ViewBinding`) + **Offline-First Room DB** |
| **قاعدة البيانات المحلية** | Room `2.8.4` — الإصدار الحالي **`version = 3`** (17 جدولاً، `MIGRATION_1_2`, `MIGRATION_2_3`, schema exported at `app/schemas/.../3.json`) |
| **الخدمات السحابية و GMS** | Firebase BOM `33.14.0` (`auth`, `database`, `messaging`, `crashlytics`) + `play-services-auth:21.3.0` + `play-services-location:21.3.0` + `play-services-code-scanner:16.1.0` (كلها محمية عبر `GmsHelper`) |
| **الرسوم البيانية والوسائط** | `MPAndroidChart:v3.1.0`, `Glide:4.16.0`, `Gson:2.10.1`, `WorkManager:2.11.0` |
| **نظام التصميم والتجربة** | **Android 17 Material 3 Expressive (`1.13.0`)** + فلسفة **Sheet-First UX** + دعم كامل لـ `Edge-to-Edge` |
| **اللغات والخطوط** | العربية (`values-ar/strings.xml`) والإنجليزية (`values/strings.xml`) بتطابق تام (**`943 / 943`** مفتاح)، خط `Cairo` (`res/font/cairo.ttf`) + `NotoSans.ttf` في `assets/` فقط عبر `AppFontHelper` |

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
| **المرحلة A (مُعاد بناؤها وفق الرؤية)** | أساس الشيتات التعبيرية، الدوك والقائمة العائمان، بوابة الدخول والعملة بالشيتات، معالج التهيئة الأول والجولة التعريفية كشيتات، إدارة الموظفين RBAC بالشيتات، وشيت المساعدة التفاعلية | ✅ مكتملة | `1d16e2c` ← `012415b` |
| **المرحلة B** | استكمال الدورة المالية اليومية (شيت سند قبض/صرف سريع، شيت مصروف تشغيلي سريع، شيت مرتجعات المبيعات والمشتريات، التحويل بين الصناديق، العملات وأسعار الصرف، وتحسين POS بوضع الشبكة السريعة وتفعيل قيود `InvoiceSettings`) | 🔜 المرحلة التالية | — |
| **المرحلة C** | الرقابة والجرد وتحصيل الديون (شيت إغلاق الوردية `Z-Report`، جرد وتسوية المخزون وتنبيهات الصلاحية، شيت متابعة الديون وتذكير واتساب) | ⏳ قادمة | — |
| **المرحلة D** | الأمان والاستمرارية وحواجز المنع المحاسبي (النسخ الاحتياطي محلي + Google Drive عبر WorkManager، حواجز منع الحذف وتجاوز رصيد الصندوق، إقفال السنة المالية) | ⏳ قادمة | — |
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

---

## 6. نقطة الانطلاق التالية (Next Up — Phase B)

عند بدء **المرحلة B — استكمال الدورة المالية اليومية (Sheet-First)**، سيتم تقسيمها إلى كوميتات منفصلة وموثقة هنا:
1. **`Phase B.1` — الشيتات المالية السريعة من الرئيسية (`QuickVoucherBottomSheet` + `QuickExpenseBottomSheet`):** ربط بطاقتي «سند قبض/صرف» و«مصروف سريع» في الداشبورد بشيتات ترحّل قيداً مزدوجاً حقيقياً عبر `AccountingEngine` وتحدّث السيولة والنشاطات لحظياً (مطابقة لـ `openVoucherSheet` و`openExpenseSheet` في الرؤية).
2. **`Phase B.2` — واجهة مرتجعات المبيعات والمشتريات (`InvoiceReturnBottomSheet`):** تفعيل `postSalesReturnSync` و`postPurchaseReturnSync` بمرتجع كلي أو جزئي ورد نقدي/خصم من رصيد العميل أو المورد.
3. **`Phase B.3` — التحويل بين الصناديق وإدارة العملات وأسعار الصرف:** شيت التحويل بين الصناديق (`canTransferBoxes`) وشاشة/شيت إدارة العملات وأسعار الصرف اليومية.
4. **`Phase B.4` — تحسين تدفق نقطة البيع (POS UX) وتفعيل قيود `InvoiceSettings`:** اختيار الصنف عبر `BottomSheet`، الشبكة السريعة (Quick Grid)، تبديل (نقدي/آجل) في رأس الفاتورة، وتطبيق قيود منع البيع بأقل من التكلفة وسقف خصم الموظف `maxDiscountPercent` والمخزون السالب.
