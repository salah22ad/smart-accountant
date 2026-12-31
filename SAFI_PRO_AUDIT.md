# صافي برو | تدقيق خطة التطوير وموانع الإصدار

31 ديسمبر 2026 · متابعة Android حتى المرحلة 156 · Firebase عند 84c2c46

**القرار الحالي** نسخة لتجربة محدودة. لم تكتمل الخطة. الأولوية قبل التوسع هي ضمان صلاحية الموافقات وعدم تكرار القيود وتطابق المخزون بعد المرتجع والمزامنة. لا توجد بيانات منشأة حقيقية في هذا الفحص تثبت أن المرتجع الحر سبب فرق 1104.

«متاح» يعني وجود مسار في المصدر للنطاق المذكور. «جزئي» يعني أن جزءًا من الطلب يعمل مع بقاء فجوة محددة. «غائب» يعني عدم العثور على مسار مكتمل قابل للاستخدام. نذكر العائق الفني الملاحظ دون افتراض سبب إداري للتأخير. يشير رقم المرحلة هنا إلى **المرفق**، ويعرض الملحق سجل التنفيذ الفعلي. يشرح [مرجع التشغيل](SAFI_PRO_PLAN.md) البنود الأربعين حسب ترتيب الخطة الأصلية.

## متابعة الربط حتى المرحلة 156

هذه متابعة للأجزاء المتغيرة منذ تدقيق المرحلة 132. يبقى جدول المرفق أدناه مرجعًا لنطاق التدقيق الأصلي. أرقام التنفيذ في [سجل التسليم](PROJECT_HANDOVER_LOG_PHASE_2.md).

| مراحل التنفيذ | الربط القائم | المتبقي للتحقق أو التنفيذ |
|---|---|---|
|133–135|تدقيق الخطة ثم فصل صلاحية الوارد وربطها بالفاتورة والجرد والتصدير، واختيار شهر الإهلاك|تواريخ الوارد وحدها لا تثبت الكمية المتبقية من كل تشغيلة بعد البيع. يلزم تتبع الصرف الفعلي لكل دفعة.|
|136–137|حفظ محاولة إنشاء العضوية محليًا وتحديث صلاحيات القائمة، وقناة التعميمات|اختبار انقطاع الشبكة على جهازين ووصول الصوت في الصامت حسب إعدادات النظام.|
|138–139|منع تكرار شيت الإقفال وعرض التقدم، وربط سجل الموظفين بتسميات 28 صلاحية|التحقق البصري من النقر السريع وتكبير الخط وتحديث صلاحية مستخدم آخر أثناء فتح الشاشة.|
|140|فتح فواتير الفروق من مركز السلامة وإحالتها إلى المراجعة. تجمع الحركات والقيود بشكل مستقل للحيلولة دون مضاعفة القيم.|الفرق الإجمالي يشمل الافتتاحيات والجرد وإعادة التقييم أيضًا. لا يساوي بالضرورة مجموع فروق الفواتير. لا تصحيح تلقائي ولا إثبات لسبب فرق بعينه.|
|141–142|متابعة حالة طلب الفترة في الموافقات، وربط سجل القرار بأسماء الأعضاء وتوقيت القرار.|اختبار قرار متزامن على هاتفين. الاسم المسترجع من العضوية هو الاسم الحالي، وقد يتعذر عرضه بعد حذف العضو. لا يشمل الربط تفويض خصومات البيع أو تجاوز الائتمان.|
|143|فصل إحالة فرق المخزون عن القيد المفقود والتحقق من تغيّر الأدلة عند القرار.|يتطلب نشر ledgerReview ولا ينشئ تسوية تلقائية.|
|144 و144ب|استبعاد لوحة المالك المستقلة وحذف المدخل والدالة والصفحات. بقي منع تغيير هوية المالك من التطبيق.|تطبيق اللابتوب HTML حسب حساب الموظف مشروع لاحق.|
|145|حفظ أساس ونسبة العمولة وربط الاقتراح بمسير الموظف، مع التحصيل المرتبط أو صنف بالباركود.|نشر القواعد. قاعدة واحدة للموظف، ولا يوزع التحصيل غير المرتبط تلقائيًا.|
|146|قراءة CSV وXLSX والتحقق من المطابقة السحابية قبل تسجيل الاعتماد.|نشر confirmBankStatement. لا ترحيل للفروق ولا اعتماد جزئي أو معالجة للتكرار الملتبس.|
|147|متوسط التحصيل المرجّح وربحية العميل وصولًا للمستند وتقدير التعادل.|يتطلب التعادل تحديد التكاليف الثابتة والمتغيرة الإضافية. أضيف تحليل السعر والكمية في 149.|
|148|تاريخ التعامل والسداد وربط التأخر المتكرر بتقييم الائتمان.|السندات غير المرتبطة لا تكشف زمن التحصيل لكل فاتورة.|
|149|تفصيل أثر السعر والكمية والأصناف الجديدة والمتوقفة ومطابقة المجموع بتغير الربح.|تحتاج الفروق المتبقية إلى مراجعة القيود، ولا يُفترض أن تكون خطأً.|
|150|تعيين قائمة للعميل وعقد للصنف والوحدة وربط ترتيب المصادر بمقترح البيع.|تجربة انقطاع الشبكة وتغيير السعر على جهاز آخر وتحديث القواعد قبل الاستخدام. الترتيب محلي لكل منشأة على الجهاز.|
|151|استيراد قوائم أسعار الوحدة الأساسية من Excel بمعاينة ومعاملة واحدة لكل 50 صفًا كحد أقصى.|نشر Hosting والقواعد وتجربة التحميل على الجهاز. لا يشمل عقود العملاء أو الوحدات الفرعية أو استيراد دليل الحسابات والكميات الافتتاحية.|
|152|تنبيه محلي يومي يجمع الأقساط المستحقة والمتأخرة ويفتح تقريرها حسب الصلاحية.|تجربة الإذن وتوفير الطاقة وتبديل المنشأة على هاتف. يعتمد على آخر بيانات محلية ولا يضمن توقيتًا دقيقًا.|
|153|تحويل سلة الاقتراح إلى مسودة مشتريات للمورد والمخزن، وخصم المعلق من الاقتراحات اللاحقة فقط.|المسودة لا تتتبع استلامات جزئية متعددة من أمر مستقل. اختبر تغيير المخزن والتكلفة قبل الترحيل.|
|154|جدول مصروفات محلي للحساب على الجهاز. المراجعة عند فتح المصروف السريع، ومعرف ثابت للسند لكل استحقاق.|لا يشمل جدولة القيود العامة أو مزامنة الجدول. راجع إعادة تشغيل الجهاز بعد حفظ السند وقبل تحديث الموعد.|
|155|استيراد الحسابات الفرعية الجديدة تحت مجموعات قائمة مع معاينة أرصدة الافتتاح والتحقق من الحساب الأب.|لا ينشئ شجرة مجموعات ولا يستبدل حسابات موجودة. اختبر تزامن ملفين على جهازين.|
|156|فتح مخزون الصنف الجديد من Excel في مخزن محدد مع حركة وقيد مقابل رأس المال والتحقق من حسابي 1104 و3101.|صنف واحد لكل باركود ومخزن افتتاح واحد. لا يرفع أرصدة لصنف قائم. يلزم فحص أثر المزامنة المتقطعة على جهازين.|

## مطابقة المرفق عند المرحلة 132

| المرحلة | الحالة والدليل | المنجز وما يمنع الإغلاق | اختبار القبول المتبقي |
|---|---|---|---|
|112 السلامة|جزئي · LedgerReview|شاشة مستقلة وفحوص وفتح مراجع وإحالة. فرق المخزون إجمالي ولا يحدد وحده حركة بعينها. لا دورة كاملة لاقتراح الإصلاح واعتماده وحفظ نتائج كل فحص وإصلاح.|مطابقة 1104 قبل بيع وبعد مرتجع مرتبط وحر وعكسهما، ثم مراجعة أثر التصحيح من جهاز ثانٍ.|
|113 الموافقات|جزئي · ApprovalCenter|طلبات الأجهزة وإحالة الفروق والإقفال موجودة. لا تفويض موحّد للبيع تحت التكلفة وتجاوز الخصم والائتمان وإلغاء المرحّل وتسوية المخزون واعتماد العجز والتعديل الحساس. المنع وحده لا ينشئ طلبًا.|ربط كل قرار بمعرف ونسخة ومبلغ وانتهاء. رفض إعادة الاستخدام بعد تغيير السعر أو قرار مخوّل آخر.|
|114 المزامنة والجلسات|جزئي · SyncCenter|شاشة وآخر محاولة ونجاح ومعلقات وإعادة محاولة وخروج بعد المزامنة. ينقص سجل فشل لكل مستند وجهاز وسبب الفشل وحل التعارض وإعادة رفع مستند منفرد. إزالة الاقتران بموافقة مشتركة لا تغطي سجل الدخول والنشاط والجلسات الحية.|تعديل متعارض على جهازين ثم إعادة المحاولة مرتين والتحقق من قيد واحد وإغلاق الطلب عند الجميع.|
|115 الموظفون|جزئي · CommissionReview|مسير واستحقاق وصرف وسلف وعجز وحاسبة مع المرتجعات وتصفية سجل الرقابة. الإعدادات الدائمة ونسب العمولة حسب الموظف والتحصيل والصنف والربط التلقائي بالمسير غير مكتملة. المقارنة تعتمد على وجود القيمتين في الحدث.|مطابقة عمولة بائع بعد تحصيل جزئي ومرتجع مع المسير وفحص القيمتين وسبب التعديل والموافق.|
|116 البحث|متاح محليًا · CatalogSearch|الأطراف والأصناف والباركود والفواتير والسندات والحسابات والقيود ضمن البيانات المتزامنة. لا يثبت ذلك اكتمال النتائج عند تأخر الرفع.|اختبار البحث بالهاتف والمبلغ ومعرف المستند بحساب محدود الصلاحيات.|
|117 التسعير|جزئي · مراجعة الأسعار في الفاتورة|الجملة الافتراضية ومصدر السعر وتقديم القائمة على آخر سعر للعميل متاحة. لا محرر لقوائم مستقلة أو سعر تعاقدي أو ترتيب حر لكل المصادر. البند 7 مستبعد بقرار المالك.|تعارض عقد وقائمة وآخر بيع لنفس الوحدة مع تبديل العميل.|
|118 التشغيلات والتسلسل|جزئي للتشغيلة، غائب للضمان|سطر الشراء يحفظ التشغيلة والصلاحية. لا سجل متبقٍ لكل دفعة يضمن FEFO وعكس الصرف. لا سلسلة ملكية IMEI تربط الشراء والبيع والضمان والمرتجع.|بيع من دفعتين ثم إرجاع رقم واحد ومنع بيعه مرتين مع ثبات طريقة التكلفة.|
|119 الشراء والجرد|جزئي · ReorderReport وStockCountReport|اقتراح 30 يومًا وطلب قابل للمشاركة وجرد حسب المجموعة والمخزن وPDF. السلة لا تتابع طلبًا دائمًا بمورد وكميات معلقة وتحويل إلى فاتورة. لا جلسة عد مشتركة تعزل الحركات المتزامنة.|استلام جزئي ثم إعادة الحساب، وعد متزامن للصنف نفسه من هاتفين.|
|120 التحصيل|جزئي · DebtAging وCashForecast|تسوية المرتبط ثم الأقدم، وجدول أقساط ومتابعة المتبقي والمتأخر. لا اختيار يدوي كامل لتوزيع سند واحد أو تنبيه مجدول لكل استحقاق. المخاطر تعتمد على التعرض والتأخر والحد دون تاريخ انتظام ومتوسط تحصيل كاملين.|توزيع جزئي على فاتورتين ثم عكس السند والتحقق من الأعمار والأقساط والتنبيه.|
|121 البنك والتكرار|جزئي للبنك، غائب للتكرار · BankReport|معاينة CSV مقابل 1102. لا اعتماد نهائي للتسوية أو Excel أو دورة لترحيل الفروق. لا جدول توليد مسودات متكررة بمفتاح فريد لكل استحقاق.|تكرار استيراد الكشف وإعادة تشغيل المجدول بعد انقطاع دون تكرار الأثر المالي.|
|122 الفترات|جزئي · PeriodReview وperiods.js|إقفال شهري ومراجعة فتح وأساس سنوي. يلزم إقفال يومي اختياري وتقرير نتيجة موحد ومطابقة الافتتاحيات بعد إعادة الفتح.|رفض عملية بتاريخ مغلق ثم إعادة فتح بسبب مسجل وإعادة الإقفال والمطابقة.|
|122 المراكز|جزئي · CenterReport وcostCenters.js|توزيع القيد وتكلفة الفاتورة وسجل التعديل. لا اختيار موحد عند إنشاء الفاتورة والمصروف والقيد أو افتراضيات وميزانيات ومقارنة مراكز شاملة.|توزيع مصروف مشترك ومقارنة الفعلي بالموازنة وعكسه.|
|122 الأصول|جزئي · AssetReport وfixedAssets.js|تسجيل قائم وإهلاك شهري. لا دورة متكاملة لقيد شراء وبيع وربح أو خسارة واستبعاد وتصحيح وعكس الإهلاك وتقرير حركة وقيمة تاريخي.|شراء وإهلاك ثم بيع ومطابقة المجمع والقيمة الدفترية والأستاذ.|
|123 الاستيراد|جزئي · قوالب Hosting وملفات assets|أصناف وأطراف وأرصدة أطراف ومعاينة وقوالب بلغتين. تنقص كميات المخازن الافتتاحية ودليل الحسابات وقوائم الأسعار المستقلة لأن مساري الاستيراد الحاليين لا ينشئان هذه العلاقات.|ترقية منشأة قائمة وإعادة الملف بعد فشل رفع ومراجعة التكرار والاتزان.|
|124 التحليل|جزئي · ProfitComparison وPerformanceMetrics|أثر الحسابات والسيولة الجارية ورأس المال العامل ودوران المخزون متاحة. فصل أثر السعر والكمية والتكلفة والخصم يتطلب تحليل السطور. ينقص متوسط التحصيل ونقطة التعادل وربحية كل عميل والتتبع من كل تقرير. التوقع لا يضم الرواتب والإيجارات غير المسجلة. IdleReport يعطي إرشادات تصفية.|مطابقة مجموع الآثار مع فرق الربح، وفصل المتوقع عن المؤكد ومراجعة المرتجعات.|
|125 النشاط|جزئي · تخصيص الرئيسية|ثمانية ترتيبات للبطاقات فقط. لا يفعّل الاختيار وحدات متخصصة أثناء إنشاء المنشأة.|تبديل النشاط دون فقد بيانات أو منح صلاحية.|
|126 الفروع|غائب كدورة متكاملة|وجود معرف فرع لا يضمن عزل الصناديق والمخازن والموظفين والتحويلات والتقارير. يلزم إسناد آمن للسجلات القديمة وقواعد سحابية مماثلة.|منع قراءة فرع آخر، ثم مطابقة مجموع الفروع مع الموحد بعد التحويلات.|
|127 المساعد والقراءة|متاح محليًا للأسئلة الستة · LocalAssistant. القراءة غائبة|إجابات مرتبطة بالتقارير ومقيدة بالصلاحيات. لا معالجة لنص حر. لا مسار تصوير واستخراج ومطابقة أصناف ومسودة OCR، ولم تُقَس دقة العربية والتكلفة.|مطابقة الإجابات بالمصادر واختبار عينات فواتير منزوعة الهوية قبل اعتماد أي خدمة.|
|128 ويب المالك|غائب|صفحات التعليم لا توفر دخول المالك أو استعلامات معزولة للمنشأة والفروع. يلزم فصلها عن صلاحيات إدارة المطور.|حسابا منشأتين واختبار منع الوصول المتبادل وتاريخ آخر مزامنة.|
|129 التعليم|جزئي · ScreenHelpBottomSheet وpublic/help|سبع جولات من 66 خطوة بنصوص عربية وإنجليزية فوق لقطات عربية. تدريبات باللغتين للأطراف والمرتجعات ومنها الحر والحسابات والسندات والمستخدمين والورديات والجرد والمالية والطباعة والتهيئة والرواتب والأصول والمراكز. التدريبات أسئلة وليست محاكاة مصورة لكل شاشة.|مراجعة مواضع المؤشرات مع تسجيلات حديثة باللغتين وفتح الروابط من التطبيق.|
|130 الإصدار|جزئي|فحوص آلية أدناه. لا محاكاة كاملة على جهازين أو اعتماد نسخة إنتاج موقعة.|اجتياز سيناريوهات الجدول على منشأة اختبار ثم اختبار التحديث والطباعة.|

## الواجهة والحماية

- **الهاتف والتابلت والخطوط** جزئي. فحص الموارد وتخطيطات الصفوف لا يكشف كل حالات القص. يلزم تشغيل العربية والإنجليزية عند تكبير الخط والأرقام في الاتجاهين على هاتف وتابلت.
- **الشيتات والنماذج** جزئي. فُحصت موارد الخلفيات النهارية والليلية. لم تُختبر كل النماذج مع لوحة المفاتيح. يحتاج كل حوار متبقٍ تصنيفًا قبل التحويل، مع إبقاء التحذيرات والأخطاء.
- **تكرار النقر** عولج فتح عرض السعر في التسليم 111. لا يوجد إثبات عام لمنع تكرار كل طلب سحابي. يلزم نقر متتالٍ وانقطاع بين الحفظ والاستجابة ثم التحقق من العدد على الخادم.
- **التقارير والطباعة** جزئي. توجد شاشات تفصيلية ورسوم وتصدير حسب التقرير. لا دليل على تماثل كل رؤوس وتذييلات PDF وExcel وحراري 80 مم. يلزم اختبار قائمة طويلة ورقم فاتورة نهائي وطابعة حقيقية.
- **الاستبعادات** شاشة كاشير مستقلة والعروض والكوبونات والهدايا والنسخ المحلي واليدوي خارج النطاق. النسخ السحابي المجدول والاستعادة مشروطان بالاعتماد ولم تُختبر استعادة معزولة.
- **الأرصدة القديمة** الإجراء الاستثنائي يخص المنشآت المنشأة قبل 1 يناير 2027 فقط وينتهي بنهاية 31 يناير بتوقيت عدن. اختبر حدّي تاريخ الإنشاء والانتهاء ومنع قيد افتتاحي ثانٍ. لم تغيّر المراحل 130–132 مخطط البيانات.

## نتائج التحقق

| النطاق | النتيجة | حدود الدليل |
|---|---|---|
|Android 290b819|نجح assembleDebug و100 اختبار وحدة دون تخطٍّ، وتحقق توقيع APK بمفتاح التجربة نفسه للنسخة 129|لا يثبت الترقية الفعلية على هاتف أو صلاحية إصدار المتجر|
|SQL والموارد|نجحت ledger_reports وupgrade_sql وprice_history وreport_surfaces|لا تثبت تطابق أرصدة منشأة حقيقية|
|Firebase|أربع مجموعات قواعد بالمحاكي و14 اختبار دوال ناجحة|لا تثبت استلام الإشعار على هاتف أو تنفيذ عمليات الإنتاج|
|Hosting af9dd48|نجحت اختبارات المتصفح للجولات الإنجليزية وللتدريبات باللغتين. نجح [نشر الاستضافة](https://github.com/salah22ad/safi-firebase/actions/runs/52805152713) وطابق practice.js المنشور الملف المحلي|لم تُنشر دوال أو قواعد ضمن تحديث الأدلة|

## تغطية البنود الأصلية

الحالة أدناه تخص النطاق في مرجع التشغيل. عند وجود طلب توسعة في المرفق يحكمه جدول الفجوات أعلاه.

1. [موجز اليوم — متاح.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L25)
2. [تخصيص البطاقات — متاح.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L26)
3. [السهل والمتقدم — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L27)
4. [شاشة الكاشير المستقلة — مستبعدة.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L36)
5. [عرض السعر — متاح.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L37)
6. [مستويات السعر — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L38)
7. [الترويج والكوبونات والهدايا — مستبعدة.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L39)
8. [الربح المتوقع — متاح للمخوّل.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L40)
9. [مركز سلامة الحسابات — متاح للفحص والإحالة.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L51)
10. [الفترات — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L52)
11. [مراكز التكلفة — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L53)
12. [الأصول الثابتة — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L54)
13. [التسوية البنكية — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L55)
14. [المصروفات والقيود المتكررة — مخطط.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L56)
15. [أعمار الديون — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L65)
16. [الأقساط — متاح للجدول الشهري.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L66)
17. [مخاطر العميل — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L67)
18. [التشغيلات — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L76)
19. [اقتراح الشراء — متاح للاقتراح والطلب.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L77)
20. [الركود — متاح.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L78)
21. [الأرقام التسلسلية والضمان — مخطط.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L79)
22. [الجرد — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L80)
23. [مركز الموافقات — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L89)
24. [الرواتب والسلف — متاح للمسير الشهري.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L90)
25. [العمولات — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L91)
26. [السجل الرقابي — متاح بحسب البيانات المسجلة.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L92)
27. [مركز المزامنة — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L101)
28. [النسخ والاستعادة — مستبعد محليًا ويدويًا.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L102)
29. [الأجهزة والجلسات — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L103)
30. [أسباب تغيّر الربح — متاح.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L112)
31. [توقع السيولة — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L113)
32. [مؤشرات الأداء — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L114)
33. [التتبع إلى الأصل — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L115)
34. [البحث الشامل — متاح محليًا.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L124)
35. [قراءة فواتير الشراء بالكاميرا — مخطط.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L125)
36. [المساعد المحاسبي — متاح بأسئلة محددة.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L126)
37. [Excel — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L127)
38. [النشاط التجاري — جزئي.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L173)
39. [الفروع — مخطط.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L174)
40. [لوحة ويب للمالك — مخطط.](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/SAFI_PRO_PLAN.md#L175)

## فهرس تسليم المستودعين

كل سطر يحيل إلى مدخل مسجل تاريخيًا. قد يحل تعديل لاحق محل سابقه. هذا الفهرس يثبت التوثيق ولا يعني إعادة اختبار كل إصدار قديم.

- [المرحلة A (إعادة البناء وفق Sheet-First + Android 17 M3 Expressive)](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L79)
- [المرحلة B — الدورة المالية اليومية](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L96)
- [المرحلة C — الرقابة والجرد وتحصيل الديون](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L104)
- [المرحلة U — الوحدات المتعددة (`Multi-UoM 1..N`)](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L108)
- [المرحلة S — المستخدمون والأجهزة والصور والمزامنة](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L117)
- [المرحلة F — حوكمة SAP والهيكلة النهائية](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L124)
- [المرحلة G.1 — الدفعات المدوّنة مسبقاً (حتى آخر كوميت مسجل `fca55f8`)](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L132)

|التسليم|مرجع التنفيذ|
|---|---|
|1|[smart-accountant · Stabilize seeded drawer and currency IDs](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L273)|
|2|[smart-accountant · Provision a dedicated cashier account and drawer](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L279)|
|3|[smart-accountant · Scope drawer selection and sync to assigned cashiers](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L285) · [safi-firebase · Restrict cashier drawer reads and reference writes](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L15)|
|4|[smart-accountant · Require a shift and count opening cash by currency](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L291)|
|5|[smart-accountant · Keep split payments and lock cashier FX rates](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L297)|
|6|[smart-accountant · Persist shift references on financial and stock postings](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L303)|
|7|[smart-accountant · Settle open shifts through cash or transit with atomic guards](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L309)|
|8|[smart-accountant · Show role-specific home actions and hide company-wide panels](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L315)|
|9|[smart-accountant · Add cashier daily and open-shift movement reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L321)|
|10|[smart-accountant · Add warehouse operator movement by item and direction](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L327)|
|11|[smart-accountant · Add representative sales and collections per customer](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L333)|
|12|[smart-accountant · Monitor shifts and reserve handovers before approval](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L339) · [safi-firebase · Scope shift snapshots and handover transitions](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L21)|
|13|[smart-accountant · Validate shift flows and reconcile approval and role reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L345) · [safi-firebase · Verify drawer isolation and handover claims in emulators](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L27)|
|14|[smart-accountant · Seed reference data only when creating a company](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L351)|
|15|[smart-accountant · Make employee aggregates compatible with Android SQLite](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L357)|
|16|[smart-accountant · Assign unique employee codes and confirm cloud registration](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L363) · [safi-firebase · Reproduce employee code collisions across three roles](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L33)|
|17|[smart-accountant · Restore dashboard charts with personal activity by role](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L369)|
|18|[smart-accountant · Route staff through the standard reports catalog](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L375)|
|19|[smart-accountant · Record confirmed opening floats and reconcile restricted drawers](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L381)|
|20|[smart-accountant · Reset personal charts with open shift changes](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L387)|
|21|[smart-accountant · Reconcile the chart of accounts from balanced journal lines](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L393)|
|22|[smart-accountant · Open read-only journal details for the active shift](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L399)|
|23|[smart-accountant · Open recent activities in a dedicated searchable history](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L405)|
|24|[smart-accountant · Filter all activities by document kind](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L411)|
|25|[smart-accountant · Show staff operations and management reports in the executive viewer](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L417)|
|26|[smart-accountant · Restore personal shift history and scoped journal lines](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L423) · [safi-firebase · Index employee shift history and journal queries](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L39)|
|27|[smart-accountant · Preserve scoped operations when printing and sharing](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L429)|
|28|[smart-accountant · Display shortage quantities in each configured alert unit](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L435)|
|29|[smart-accountant · Test activity categories and respect hidden amounts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L441)|
|30|[smart-accountant · Align staff reports, numeric search and shift validation](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L447)|
|31|[smart-accountant · Use environment signing and align the Android Firebase mirrors](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L453)|
|32|[smart-accountant · Isolate invalid journals and align personal sync scope](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L459)|
|33|[smart-accountant · Guard atomic vouchers, seed document numbers and correct stock costs](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L465)|
|34|[smart-accountant · Derive reversal status from immutable journals and batch cash replay](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L471)|
|35|[smart-accountant · Count shift currencies at closing and preserve the converted total](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L477)|
|36|[smart-accountant · Index shift joins and validate supported Room upgrades](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L483)|
|37|[smart-accountant · Repair JVM test fixtures and restrict general-account vouchers to leaf level four](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L489)|
|38|[smart-accountant · Keep local guests offline until Firebase anonymous authentication](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L495) · [safi-firebase · Remove redundant employee index hashes and isolate guest documents](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L45)|
|39|[smart-accountant · Scope staff navigation and dashboard to role and shift](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L501)|
|40|[smart-accountant · Localize activity badges and show stock document context](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L507)|
|41|[smart-accountant · Refresh shifts and expose unmatched journals separately](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L513)|
|42|[smart-accountant · Charge till shortages to employee and review by counter-entry](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L519) · [safi-firebase · Return linked employee ledger ID without payroll data](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L51)|
|43|[smart-accountant · Persist staff ledger links and align statement status filters](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L525) · [safi-firebase · Publish ledger link and signal membership changes](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L57)|
|44|[smart-accountant · Show ledger turnover and distinguish settled accounts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L531)|
|45|[smart-accountant · Close voucher host, label audit actions and run SQL checks in CI](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L537)|
|46|[smart-accountant · Record audit outcomes, test scope and field verification](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L543)|
|47|[smart-accountant · Post optional main cash opening during first setup](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L549)|
|48|[smart-accountant · Show box cards first and lock completed opening balances](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L555)|
|49|[smart-accountant · Subtract sales returns in financial statements and test three roles](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L561)|
|50|[smart-accountant · Require unused cash or bank account with zero balance, without age limits](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L567)|
|51|[smart-accountant · Document manager, cashier and accountant acceptance tests](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L573)|
|52|[smart-accountant · Reset Android local storage on confirmed logout and block stale Room sessions](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L579)|
|53|[smart-accountant · Add edge-to-edge welcome and cover login initialization](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L585)|
|54|[smart-accountant · Render Arabic receipts as ESC POS raster and align print settings](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L591)|
|55|[smart-accountant · Discover and remember Bluetooth Wi-Fi and USB thermal printers](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L597)|
|56|[smart-accountant · Update launch copy, purchase glow and scrollable keyboard layouts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L603)|
|57|[smart-accountant · Reopen thermal picker on connection failure before sending](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L609)|
|58|[smart-accountant · Prefer posted customer and product prices in sales](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L615)|
|59|[smart-accountant · Fit invoice payment amounts at larger font scales](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L621)|
|60|[smart-accountant · Preview thermal raster before selecting or sending to a printer](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L627)|
|61|[smart-accountant · Adopt emerald ledger launcher and transparent notification glyph](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L633)|
|62|[smart-accountant · واجهة التقارير والحسابات](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L640)|
|63|[safi-firebase · الإشعارات والتعاميم](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L63)|
|64|[smart-accountant · إشعارات الشركة وأساس رسائل المطور](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L644)|
|65|[safi-firebase · ترجمة رسائل المطور العامة](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L66)|
|66|[smart-accountant · Fix sheet resizing, thermal receipt layout and busy actions](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L648)|
|67|[smart-accountant · Lighten launcher emerald to match the liquidity card](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L657)|
|68|[smart-accountant · Narrow R8 retention and verify release mapping](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L660)|
|69|[smart-accountant · Remove unused resources and obsolete product search adapter](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L664)|
|70|[safi-firebase · Diagnose Eventarc identity and retry only Firestore triggers](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L69)|
|71|[smart-accountant · Move invoice tab action and separate thermal receipts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L668)|
|72|[smart-accountant · Adopt invoice launcher and receipt notification vectors](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L672)|
|73|[smart-accountant · Refine cart grid and shrink dollar on invoice icon](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L675)|
|74|[smart-accountant · Adapt merchant reports and review ledger and inbox delivery](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L678) · [safi-firebase · Deliver announcements atomically and verify inbox membership](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L72)|
|75|[smart-accountant · Harden returns and add debt aging and monthly review](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L681) · [safi-firebase · Guard monthly posting periods and record approval decisions](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L75)|
|76|[smart-accountant · Fix employee device handoff and compact layouts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L686) · [safi-firebase · Replace employee device during verified login](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L79)|
|77|[smart-accountant · Add personal dashboard cards and ledger-based profit](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L689)|
|78|[smart-accountant · Present operational forms as sheets and distinguish feedback tones](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L692)|
|79|[smart-accountant · Verify pending uploads before optional logout and expand review](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L695)|
|80|[smart-accountant · Add warehouse and group stock count sheets with PDF export](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L698)|
|81|[smart-accountant · Browse staff history by employee, device and operation](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L701) · [safi-firebase · Record staff and device changes in server transactions](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L82)|
|82|[smart-accountant · Show estimated gross profit on authorized sales drafts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L704)|
|83|[smart-accountant · Report slow-moving inventory at current cost](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L707)|
|84|[smart-accountant · Preview monthly seller commissions with linked returns](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L710)|
|85|[smart-accountant · Review payroll accruals and pay employees from base currency boxes](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L713) · [safi-firebase · Post monthly payroll and settlement atomically](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L85)|
|86|[smart-accountant · Preview committed thermal invoices by official number](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L716)|
|87|[smart-accountant · Request employee device removal through the company inbox](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L719) · [safi-firebase · Require a shared manager decision for device removal](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L88)|
|88|[smart-accountant · Apply opaque sheet surfaces and equal summary heights](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L722)|
|89|[smart-accountant · Move high volume operational reports into searchable activities](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L725)|
|90|[smart-accountant · Explain profit changes by account and underlying entries](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L728)|
|91|[smart-accountant · Select posted advances and shortages for payroll](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L731) · [safi-firebase · Validate employee deductions against posted journal sources](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L91)|
|92|[smart-accountant · Check payroll sources before local reversal and shortage transfer](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L735) · [safi-firebase · Verify payroll claims and derive reversal lines from originals](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L94)|
|93|[safi-firebase · Block shift transfers after payroll settlement](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L97)|
|94|[smart-accountant · Suggest replenishment from net base unit demand](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L738)|
|95|[smart-accountant · Forecast partner cash flows from outstanding dues](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L741)|
|96|[smart-accountant · Run Android and Firebase regression checks together](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L744)|
|97|[smart-accountant · Connect financial indicators to ledger and invoice details](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L747)|
|98|[smart-accountant · Issue and review sales quotations before posting](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L750) · [safi-firebase · Isolate quotation snapshots and enforce one customer decision](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L100)|
|99|[smart-accountant · Browse personal sales quotations in paged reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L753)|
|100|[smart-accountant · Explain overdue debt and projected credit exposure at sale](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L756)|
|101|[smart-accountant · Schedule monthly installments against posted credit balances](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L759)|
|102|[smart-accountant · Show outstanding installments and reconcile reversed receipts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L762)|
|103|[smart-accountant · Reconcile cost centers with ledger profit](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L765) · [safi-firebase · Version and audit company cost allocations](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L103)|
|104|[smart-accountant · Inspect cost allocation changes and record reasons](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L768) · [safi-firebase · Expose paged allocation history to authorized reviewers](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L106)|
|105|[smart-accountant · Review and approve monthly depreciation from financial reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L771) · [safi-firebase · Guard monthly fixed asset depreciation in a single transaction](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L109)|
|106|[smart-accountant · Restore opaque sheet surfaces and align operational reports with financial cards](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L774)|
|107|[smart-accountant · Integrate dashboard brief, report charts and designed quotations](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L777)|
|108|[smart-accountant · Separate quotation workspace and print issued offers](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L780) · [safi-firebase · Prototype hosted quotation walkthrough and inventory help screens](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L112)|
|109|[smart-accountant · Connect screen help, localize seeded accounts and reorder navigation](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L783) · [safi-firebase · Add hosted sales, dashboard and quick expense walkthroughs](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L115)|
|110|[smart-accountant · Link recorded tutorials and explain multi-currency payment steps](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L786) · [safi-firebase · Build interactive guides from recorded Safi screens](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L118)|
|111|[smart-accountant · Prevent repeated quotation opens during server checks](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L789) · [safi-firebase · Align walkthrough hotspots with recorded controls](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L121)|
|112|[smart-accountant · Inspect ledger discrepancies in searchable operational reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L792)|
|113|[smart-accountant · Add approval center and refer ledger findings for review](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L796) · [safi-firebase · Route document reviews to independent company approvers](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L124)|
|114|[smart-accountant · Add synchronization and employee device reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L799) · [safi-firebase · Allow authorized managers to remove a specific device binding](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L127)|
|115|[smart-accountant · Estimate commissions from posted gross profit and summarize payroll](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L802)|
|116|[smart-accountant · Search local documents and reference data from the dashboard](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L805)|
|117|[smart-accountant · Apply customer wholesale pricing and show the suggested source](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L808)|
|118|[smart-accountant · Record purchase lot dates and protect existing customer data](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L811)|
|119|[smart-accountant · Review and share multi-item purchase requests](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L814)|
|120|[smart-accountant · Analyze receivables by due date and open customer statements](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L817)|
|121|[smart-accountant · Preview signed bank CSV movements against ledger accounts](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L820)|
|122|[smart-accountant · Review period history and outstanding depreciation](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L823) · [safi-firebase · Check outstanding depreciation before locking a month](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L130)|
|123|[smart-accountant · Preview and import new products from an Excel template](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L826)|
|124|[smart-accountant · Trace performance metrics to documents and current balances](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L829)|
|125|[smart-accountant · Offer eight optional dashboard orders by business activity](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L832)|
|126|[smart-accountant · Post partner opening balances from manual and invoice creation](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L835)|
|127|[smart-accountant · Import partners and opening balances from reviewed Excel batches](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L838)|
|128|[smart-accountant · Connect bilingual imports and guarded openings for existing partners](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L844) · [safi-firebase · Host bilingual product and partner import templates](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L133)|
|129|[smart-accountant · Connect bilingual imports and guarded openings for existing partners](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L844) · [safi-firebase · Check the temporary partner opening window against server time](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L136)|
|130|[smart-accountant · Add local accounting questions with source reports](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L847)|
|131|[smart-accountant · Link bilingual help and practice topics](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L850) · [safi-firebase · Add English walkthroughs and bilingual practice for thirteen topics](https://github.com/salah22ad/safi-firebase/blob/af9dd4890d4aaa63c97cb5a553f01ddad6abd762/HANDOVER.md#L142)|
|132|[smart-accountant · Measure period inventory turnover from ledger balances](https://github.com/salah22ad/smart-accountant/blob/290b8199bb2b667f43bc6cd883813a2c3c31b25d/PROJECT_HANDOVER_LOG_PHASE_2.md#L853)|

## متابعة البند 31 بعد المراحل 164–166
يحدّث هذا الملحق حالة البند في القائمة التاريخية. نُفذ الكشف اليومي والعجز المؤقت، وتقدير الالتزامات الشهرية يدويًا، ومقارنة سيناريوهات التحصيل. راجع CashForecast وForecastTotals واختبارات ForecastTotalsTest. لا يقرأ التقرير عقود الإيجار تلقائيًا ولا يرحّل رواتب، وتحتاج الواجهة إلى اختبار مرئي على هاتف. لا يغيّر هذا الملحق تقييم بقية البنود.
