# مصادقة الموظفين برمز بريد — حزمة Firebase Functions مستقلة

## ما الذي تفعله

الموظف يبقى سجلًا داخل `companies/{companyId}/members/{memberId}`، ولا يحتاج حسابًا مستقلاً يديره على Firebase Auth. عند طلب الدخول، تبحث الدالة عن الموظف بواسطة مفتاح البريد/الهاتف الحالي في `employee_login_index`، وتتأكد من نشاط عضويته ومن وجود بريده المسجل، ثم ترسل رمزًا عشوائيًا من ستة أرقام إلى ذلك البريد باسم المنشأة. بعد إدخال الرمز، تتحقق الدالة من صلاحيته ومحاولاته واستخدامه لمرة واحدة، ثم تصدر Firebase Custom Token بهوية `memberId` وادعاءات الشركة والدور. التطبيق يحوّل الرمز إلى جلسة Firebase Auth عبر `signInWithCustomToken`.

لا تُنشأ كلمة مرور Firebase Auth للموظف. رمز Custom Token هو إثبات جلسة مطلوب لقواعد Firestore كي تميز العضو الموثق عن أي مستخدم مجهول. يظل حساب الموظف وبياناته تحت إدارة مالك المنشأة.

## الملفات

- `functions/index.js`: دالتا `requestEmployeeLoginCode` و`verifyEmployeeLoginCode`.
- `functions/package.json`: اعتماديات Node.js 20.

## متطلبات البيانات الحالية

1. سجل `employee_login_index/{em_hash|ph_hash}` يحتوي `companyId`, `memberId`, `isActive`.
2. سجل `companies/{companyId}/members/{memberId}` يحتوي `email`, `name` و`isActive`.
3. البريد في العضوية هو وجهة الرمز، ويجب أن يكون صحيحًا ويملكه الموظف.
4. المفتاح في الفهرس يجب أن يظل مطابقًا لخوارزمية التطبيق الحالية: `em_` أو `ph_` متبوعًا بـ SHA-256 للبريد المطبع أو الهاتف المطبع.

## الإعداد والنشر

نفّذ الأوامر من جذر مشروع Firebase الذي يحتوي `firebase.json` وبعد تثبيت Firebase CLI وتسجيل الدخول. لا تضع أسرار SMTP في `index.js` أو Android.

```bash
firebase use safi-hpp
cd functions
npm install
cd ..
firebase functions:secrets:set EMPLOYEE_SMTP_HOST
firebase functions:secrets:set EMPLOYEE_SMTP_PORT
firebase functions:secrets:set EMPLOYEE_SMTP_USER
firebase functions:secrets:set EMPLOYEE_SMTP_PASS
firebase functions:secrets:set EMPLOYEE_SMTP_FROM
firebase functions:secrets:set EMPLOYEE_OTP_HMAC_KEY
```

استخدم كلمة مرور تطبيق SMTP ومفتاح HMAC عشوائيًا طويلًا. لا تستخدم كلمة مرور البريد المعتادة. بعد نسخ الحزمة وإعداد Firebase CLI:

```bash
firebase deploy --only functions:requestEmployeeLoginCode,functions:verifyEmployeeLoginCode
```

تتطلب Cloud Functions خطة Firebase مدفوعة (Blaze) عادةً، وقد تترتب تكاليف على استدعاءات الوظائف والبريد وFirestore. اختبر أولاً على مشروع Firebase تجريبي وقيّد إنفاق Google Cloud والتنبيهات.

## عقد Android المطلوب

1. يستدعي التطبيق `requestEmployeeLoginCode` مع `{ "identifier": "البريد أو الهاتف" }`.
2. تعرض الشاشة عنوان البريد المقنّع الذي عاد في `maskedEmail`، وتطلب الرمز.
3. يستدعي التطبيق `verifyEmployeeLoginCode` مع `{ "challengeId": "...", "code": "000000" }`.
4. يسجل التطبيق الدخول باستخدام `FirebaseAuth.getInstance().signInWithCustomToken(customToken)`.
5. بعد نجاح الدخول، تُقرأ `companyId` و`memberId` من نتيجة الدالة ويُستكمل تحميل الشركة. يجب ألا يبدأ مزامنة Firestore قبل نجاح تسجيل الدخول.

## حماية Firestore

بعد تحديث التطبيق ونشر الدوال، يجب أن تعتمد قواعد Firestore على `request.auth.uid` ومطابقة العضوية النشطة. يجب منع القراءة والكتابة المباشرتين على `employee_login_index`، وعلى مجموعات التحديات ومحددات المعدل. لا تنشر قواعد تمنع وصول الموظفين قبل نشر الدوال وإصدار نسخة التطبيق التي تستخدم تدفق الرمز؛ وإلا سيتوقف دخول الموظفين والمزامنة لديهم.

في الإنتاج فعّل Firebase App Check بعد دمجه واختباره في Android، ثم غيّر `enforceAppCheck` إلى `true` في الدالتين وانشرهما مجددًا. لا تفعّله قبل جاهزية التطبيق حتى لا ترفض كل الطلبات.

## قيود وتوسعات لازمة قبل الاعتماد الإنتاجي

- الدالتان لا تعدّلان شاشات Android ولا قواعد Firestore تلقائيًا؛ يلزم تنفيذ تعديل العميل والقواعد في المرحلة نفسها.
- اجعل إنشاء/تعديل/حذف `employee_login_index` متاحًا لمالك/مدير موثق فقط أو مرّره عبر Callable Function محمية. لا تخزن `passwordHash` في مستندات يستطيع الأعضاء قراءتها.
- يلزم تنظيف المستندات المنتهية في `employee_login_challenges` و`employee_auth_rate_limits` عبر Firestore TTL policy أو وظيفة مجدولة. الحذف في التحقق يغطي challenge المستخدم فقط.
- يوجد تقييد مبدئي لأربع رسائل خلال 15 دقيقة لكل IP ومفتاح هوية، وخمس محاولات لكل رمز. راجع المعدلات مع مزود البريد قبل الإطلاق.
- لا تعرض وجود البريد أو حالة الموظف علنًا في واجهة المستخدم. أضف تأخيرًا موحدًا ورسائل عامة عند الحاجة لتقليل كشف وجود الحسابات.
- إذا كان اسم المنشأة محفوظًا باسم حقل مختلف، أضف ذلك الاسم إلى `companyLabel`.

## الاختبار المحلي

استخدم Firebase Emulator Suite مع حسابات اختبار وSMTP sandbox. اختبر: بريد صحيح، موظف موقوف، عضو بلا بريد، رمز خطأ خمس مرات، رمز منتهي، إعادة استخدام رمز، وفشل SMTP. لا تستخدم بيانات موظفين حقيقية أثناء الاختبار.
