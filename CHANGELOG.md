# Changelog

All notable changes to the app. Versions follow [semantic versioning](https://semver.org/).

## 3.0.0 (2026-12-22)

<div dir="rtl">

### الشاشة الرئيسية
- أزرار ريموت قابلة للتخصيص لكل تطبيق، ولوحة سريعة، واختصارات مركبة حتى أربعة إجراءات.
- حزم أيقونات وصفوف فئات بأسماء ومرشحات، واختيار ما يُفتح عند إقلاع التلفاز.
- أوضاع عرض ومطابقة معدل إطارات وطبقة ليلية وإعدادات راحة أوضح.
- صفوف محتوى جديدة: معاينة ومتابعة مشاهدة ووسائط محلية ومن وحدات التخزين الخارجية.

### الأمان والحماية
- مستويات أمان للحزم تظهر قبل أي إيقاف، والحزم غير الآمنة مقفلة افتراضيًا ولا تُفتح إلا من الإعداد.
- حماية أوسع لشاشات فيستل ذات لوحة طوكيو حتى لا تُعطَّل حزم الريسيفر والمداخل ومشغّل المصنع.

### إضافات سابقة لم تُنشر
- إدخال نص عربي عبر حافظة التلفاز، واختصار وودجت للريموت، وإجراءات جماعية للتطبيقات.
- وضع فأرة للريموت ورقابة أبوية من الهاتف، وإصلاحا ملف الأجهزة الآمن ومداخل هاي دي بي تي.

### التحقق
- لم تُختبر الميزات الجديدة على تلفاز حقيقي بعد، ونسخة التجربة تصل قبل النشر.

</div>

New in 3.0.0: customizable per-app remote buttons with a quick panel and compound shortcuts, icon packs, named category rows and boot target, display modes with frame-rate matching and a night layer, new home content rows, package safety tiers with unsafe packages locked by default, wider Vestel tokyo protection, plus the previously unreleased Arabic clipboard input, remote shortcut and widget, batch app actions, remote mouse mode, phone parental controls and the #60 fixes. Not tested on a real TV yet; a trial build comes before publishing.

## 2.9.0 (2026-12-17)

<div dir="rtl">

### قوائم الأجهزة والمشغّل
- مزامنة قوائم المنبع الجديدة: عشرة أجهزة جديدة، تسعة منها ملفات تعريف جديدة كل مجموعاتها اختيارية أولاً حتى يؤكدها تقرير ميداني، ليصبح العدد ثلاثمائة وخمسة وثلاثين ملفاً.
- جهاز واحد متوقف مؤقتاً لعدم وجود مفتاح يميزه عن ملف موجود.
- خمس عشرة لغة جديدة في المشغّل، دون تغيير العربية أو الإنجليزية، ليصبح مجموع لغاته ستاً وثلاثين لغة.
- أداة مزامنة شبه آلية موثقة تجعل المزامنة القادمة خطوة واحدة مع بوابات أمان.
- الشاشة الرئيسية المضمّنة محدّثة وموقّعة بمفتاح التطبيق نفسه.

### الإعدادات والرقابة الأبوية
- تصدير إعدادات المشغّل والخطة إلى ملف واحد، واستيرادها مع مراجعة واضحة قبل أي تطبيق، ورفض الملف التالف أو الغريب دون تغيير شيء.
- رقابة أبوية برقم سري وجدولة أوقات مسموحة، لقفل تطبيقات مختارة أو المشغّل كله، وهي مطفأة افتراضياً ولا تعمل قبل ضبط الرقم على التلفاز.

### ما بعد تحديث النظام والخصوصية
- فحص يعرض ما أعاده تحديث النظام إلى العمل، ولا يعيد إيقاف شيء إلا بطلبك الصريح وبعد نقطة استعادة.
- تدقيق خصوصية يعرض حزم التتبع والميكروفون والكاميرا والموقع وحالتها، والإيقاف بضغطة صريحة منك لكل حزمة.
- سياسة الخصوصية صارت بهوية التطبيق نفسه وتصف سلوكه الفعلي بالعربية والإنجليزية.

### التحقق
- لم تُختبر الميزات الجديدة على تلفاز حقيقي بعد.

</div>

New in 2.9.0: upstream sync (335 profiles, 36 launcher languages), settings export/import with a review sheet, parental-control PIN and schedule (off by default), a post-system-update check with explicit re-apply, an in-app privacy audit, and a privacy policy rewritten for Mi5G TV. Not tested on a real TV yet.

## 2.8.1 (2026-12-15)

<div dir="rtl">

### المشغّل
- إصلاح مشكلة عودة الشاشة الرئيسية إلى مشغّل الشركة بعد إعادة تشغيل التلفاز في أجهزة
  هاي دي بي تي ذات واجهة
  سي في تي إي.
  المشغّل الأصلي يبقى مفعّلاً دون إيقافه، والشاشة الرئيسية المضمّنة صارت تدعم الإقلاع قبل فتح قفل المستخدم وتستجيب لزر الرئيسية في هذه الأجهزة.
- الشاشة الرئيسية المضمّنة محدّثة إلى الإصدار ٢٫١٥ وموقّعة بمفتاح التطبيق نفسه.

### التحقق
- لم يُختبر على تلفاز حقيقي بعد.

</div>

## 2.8.0 (2026-12-14)

<div dir="rtl">

### قوائم الأجهزة
- مزامنة قوائم المنبع الجديدة: ثمانية وثلاثون جهازاً جديداً، ستة وثلاثون منها ملفات تعريف جديدة كل مجموعاتها اختيارية أولاً حتى يؤكدها تقرير ميداني، ليصبح العدد ثلاثمائة وستة وعشرين ملفاً.
- جهازان متوقفان مؤقتاً لعدم وجود مفتاح يميزهما عن ملف موجود.
- قائمة هايسنس الجديدة لم تعد تستولي على أجهزة فيدا وهايسنس المشمولة أصلاً بقائمة مُراجَعة.

### المشغّل والسلامة
- إصلاح تعليق بدء التشغيل مع قرص خارجي للقراءة فقط، وعودة بلاطات التطبيقات على التخزين الخارجي بعد تركيبه.
- حماية الشاشة الرئيسية الأصلية في أجهزة كوكا وأملوجيك من الإيقاف.
- الشاشة الرئيسية المضمّنة محدّثة إلى الإصدار ٢٫١٤ وموقّعة بمفتاح التطبيق نفسه.

### الفحص الآلي
- بوابة حجم واقعية لحزمة الهاتف، ومنع استبدال أصول الإصدار الموقعة عند إعادة التشغيل.

### التحقق
- لم يُختبر على تلفاز حقيقي بعد.

</div>

## 2.7.3 (2026-12-12)

<div dir="rtl">

### إصلاح البلاغ #٥٧
- زر الرئيسية في تلفازات HiDPT يبقى على المشغّل المختار بعد إعادة التشغيل، بعد تسمية مشغّل الشركة المصنّعة CVTE في ملف التعريف.

### قوائم الأجهزة
- ملف تعريف جديد للتعريف فقط لـ Nokia Streaming Box 8000 (البلاغ #٤)، وكل مجموعة فيه تُسأل أولاً، ليصبح العدد ٢٩٠ ملفاً.

### الفحص الآلي
- فحص CI يسمّي الاختبارات الفاشلة كتعليقات توضيحية.

### التحقق
- لم يُختبر على تلفاز حقيقي بعد.

</div>

## 2.7.2 (2026-12-11)

<div dir="rtl">

### الحزم المؤجّلة
- الستار المضمّن صار ٠٫٢ (versionCode 2) بالعربية، ومواقيتي ٢٫٣٫٠ (versionCode 8) بلوحة المسجد والأذكار، والنتائج ٢٫٢٫٠ (versionCode 5) بالتشكيلات وصفحات اللاعبين: الحزم التي تأجّلت من ٢٫٧٫١ تُبنى وتُوقَّع وتدخل فهرس الوحدات (sequence 12).

### المشغّل
- صف «المفتوحة مؤخرًا» صار قابلاً للإخفاء من الإعدادات.
- بطاقات «تابع المشاهدة» تفتح العنوان نفسه عند الضغط عليها، لا التطبيق فقط.
- رف الاسم الكبير يظهر فوق الصفين دون أن يزحمهما.

### قوائم الأجهزة
- دفعة جديدة من ملفات تعريف الأجهزة من تقارير الميدان المفتوحة.

### الفحص الآلي
- فحص CI عاد أخضر بعد إصلاح سببه القديم.

### التحقق
- لم يُختبر على تلفاز حقيقي بعد.

</div>

## 2.7.1 (2026-12-11)

<div dir="rtl">

### إصلاح البلاغ #٥٢
- صف «المفتوحة مؤخرًا» على شاشة التلفاز صار بلاطات بحجم بلاطات المشغّل وبأسمائها، بدل بلاطة صغيرة وسط الشاشة.
- بطاقات «تابع المشاهدة» تعرض ملصق العنوان من مزوّد التلفاز، وصلاحية قراءة دليل البرامج، وسبباً مسمّى حين يرفض المزوّد.
- رف الاسم الكبير يختفي حين يزدحم الصفان.

### الحزمة المضمّنة
- المشغّل المضمّن صار ٢٫١٢ (versionCode 14) موقّعاً بمفتاح الإصدار نفسه، وبصمته في الفهرس مطابقة.
- الستار ومواقيتي والنتائج ما زالت بالحزم السابقة في هذا الإصدار: بناء حزمها يلزمه توقيع فهرس الوحدات، ويُنشر في ٢٫٧٫٢.

### التحقق
- ٥١ اختباراً في core:trust و٥٢ اختبار سكربت ناجحة، وبناء الإصدارين (GitHub وPlay) موقّعان بالمفتاح c1f3179.
- لم يُختبر على تلفاز حقيقي بعد.

</div>

## 2.7.0 (2026-12-07)

<div dir="rtl">

### الإقران من الجوال
- صار الهاتف يقرن نفسه بالتلفاز من رمز الإقران اللاسلكي، بلا حاجة إلى حاسوب.
- ثلاث رسائل خطأ واضحة: رمز خاطئ، منفذ مغلق، وإقران لم يكتمل.

### قوائم الأجهزة
- سبعة ملفات تعريف جديدة من تقارير الميدان، منها شاومي ومي بوكس ونوكيا وميكول، ليصبح العدد مئتين وثلاثة وثمانين ملفاً ومئة وأربع ماركات.

### شاشة شاومي
- انقلاب الشاشة العمودي صار خياراً للمستخدم في هذا الموديل، لا إطفاءً صامتاً.
- الاستعادة لم تعد ترفض كل الخطة إذا تعذّر عليها إرجاع الشاشة الأولى وحدها: تُرجع ما عداها وتُبقي المشغّل الحالي في قائمة ما نُبقيه.
- ترتيب معالج الإعداد صار يسبق المشغّل الأصلي في الأجهزة التي يخطف فيها المعالج الشاشة الأولى ويُعيد التشغيل، فلا تدور في حلقة انقطاع.

### نصوص الإقران
- نصوص شاشة الإقران في الهاتف أُعيدت كتابتها لتشرح الإقران من الجوال ورسائل أخطائه.

### التوثيق والموقع
- SECURITY.md صار يشير إلى مستودع هذا المشروع.
- الموقع والـ README يعرضان التغطية الحقيقية: مئتين وثلاثة وثمانين ملف تعريف من مئة وأربع ماركات، والإقران من الجوال.

### الفحص الآلي
- فحص تلقائي على كل طلب دمج، وبناء عند كل وسم إصدار، مع التحقق أن الوسم يطابق رقم الإصدار.

</div>

## 2.6.1 (2026-12-02)

<div dir="rtl">

### حقوق صور الثيمات
- شاشة جديدة داخل إعدادات التطبيق تعرض النص الذي كتبه صاحب كل صورة عن عمله ورخصته، منقولاً كما هو بلا تغيير.
- تغطي تسعة عشر ثيماً فيها صور ليست من صنع كاتب البرنامج، أما الثيمان المرسومان برمجياً فلا يحتاجان ذكراً.
- النص يُقرأ من ملفات المصدر نفسها المضمّنة في التطبيق، فلا نسخة ثانية قد تتخلّف عن الأصل.
- اختبارات تحرس النص: ثيم فيه صور مستعارة بلا ملف حقوق يفشل البناء، وكذلك أي حذف لاسم المصدر أو الرابط.

</div>

## 2.6.0 (2026-12-02)

<div dir="rtl">

### تغطية الأجهزة
- تحديث القوائم إلى نسخة المشروع الأصلي الأخيرة، من مئة وثمانية وسبعين جهازاً إلى خمس مئة وأربعة، ومن خمسين ماركة إلى تسع وتسعين.
- ملفات التعريف من مئة واثنين وخمسين إلى مئتين وخمسة وسبعين، تغطي تسعاً وتسعين ماركة.
- سبع قوائم حذفها المشروع الأصلي في نسخته الأخيرة أُبقيت كما هي، لأن مستخدمين ما زالوا على تلك الأجهزة، وتُعلَّم في مصدرها.
- بوابات في المولّد: ملف تعريف واحد لكل جهاز، ولا يُوقف أي ملف شاشة رئيسية أو بثاً تلفزيونياً أو حزمة وصول أو ريموت. كل ما يُحتجز يُكتب سببه في سطر واحد.
- البث التلفزيوني في أجهزة تي سي إل يبقى اختيارياً للمستخدم، لا إيقافاً افتراضياً.
- مئتان وثمانية وثلاثون مجلداً لم يُحوَّل، كل واحد بسببه مكتوباً للمراجعة.

### أوصاف الحزم
- أربع مئة واثنتان وثلاثون حزمة صار لكل واحدة وصف حقيقي مأخوذ من تعليق كاتب القائمة الأصلية، لا وصفاً مولّداً.
- ستة وثمانون اسماً صُحّح من الدليل نفسه، ومئتان وخمسون تصنيفاً صُحّح. ما لا دليل عليه صار غير مصنّف بدل تخمينه.

### الثيمات
- من اثني عشر ثيماً إلى ثلاثة وثلاثين، منها واحد وعشرون مجموعة صور تتناوب تلقائياً.
- المنتقي يقرأ فهرساً صغيراً فيه بصمة كل صورة وحجمها، فلا يفتح الصور كلها ليعرض القائمة.
- ألوان المعاينة مستخرجة من أول صورة في كل ثيم.
- دفع الثيم يزيل صور الثيم السابق من الشاشة أولاً، فلا تبقى صورة عالقة.
- حجم التطبيق قابل للضبط عند البناء، بصورة واحدة لكل ثيم أو بعدد تختاره.

### التلفاز غير المعروف
- شاشة الجهاز غير المعروف تعرض الآن العلامة والطراز وإصدار أندرويد كما قرأها التطبيق من التلفاز، فيعرف المستخدم أي جهاز عنده ويبلّغ بدقة.

</div>

## 2.5.0 (2026-11-29)

<div dir="rtl">

### الجديد منذ الإصدار 2.4.0
- تحديث قوائم أجهزة شاومي وMediaTek وRedmi من Clean Your TV 3.6 (Mi Box S الجيل الثالث / MiTV-AFMU0، مع ملاحظة إعادة تثبيت PatchWall).
- إصلاحات في الشاشة الرئيسية: إعادة الفحص بعد إعادة تشغيل الشاشة الأصلية، تحرير الذاكرة عندما تكون الشاشة الرئيسية في الخلفية، تخطي نشاط البائع المفقود في الإعداد، إعدادات TCL.
- صف جديد «تابع المشاهدة» في الشاشة الرئيسية للتطبيقات المستخدمة مؤخراً.
- صفحة أمان بدل شاشة سوداء بعد توقفات متكررة.
- التنظيف لا يعطّل أبداً إعدادات التلفاز ولا البث التلفزيوني (Live TV) ولا إعداد المدخلات (فشل مغلق).
- لافتة «تحديث الشاشة الرئيسية» (عنوان «إعادة تثبيت الشاشة الرئيسية») عندما تكون شاشة منزل التلفاز أقدم من المرفقة.
- «Open Shelf – متجر تطبيقات مفتوحة المصدر» اختياري (خارجي، يُنزّل فقط عند النقر).

### ميزات Mi5G
- عدّاد المناسبات (رمضان والعيد وعرفة) مُطفأ افتراضياً ويُفعَّل من إعدادات الشاشة الرئيسية.

</div>

## 2.4.0 (2026-11-20)

<div dir="rtl">

### الجديد منذ الإصدار 2.3.0
- زر البدء والأزرار غير الخطرة في الإعداد تعمل حتى مع تطبيق يرسم فوق الشاشة (مثل تلفاز سوني)، وتبقى خطوات الحذف والإيقاف محمية، مع ذكر التطبيقات المعتادة التي تسبب ذلك.
- حماية تطبيقات النظام الأساسية من الإيقاف والحذف: البث المدمج، المساعد الصوتي، مثبّت الحزم، إعدادات التلفاز وواجهة النظام.
- سحب صلاحية الإعدادات الآمنة من الشاشة الرئيسية عند الرجوع للشاشة الأصلية للتلفاز.
- شرح واضح لسبب فشل التثبيت على التلفاز (المساحة، المستخدم، التحقق) مع الرمز الأصلي بخط صغير.
- رسالة واضحة عندما يتعذر الوصول للتلفاز في الاتصال والوحدات والريموت والأدوات.
- دليل البدء السريع في أول شاشة: أربع خطوات قصيرة ورابط لمقطع الشرح.
- إضافة الوحدات تقول دائماً لماذا توقفت.
- خيار «إبقاء الشاشة الرئيسية» لأجهزة شاومي (مفعّل افتراضياً عليها): بعد التشغيل والاستيقاظ والتحديث يعيد مساعد زر الرئيسية، وزر «إعادة تثبيت الشاشة الرئيسية» في الهاتف، مع بقاء الرجوع الآمن للشاشة الأصلية.
- قفل الشاشة الرئيسية يمنع الآن تعديل الشريط والنقل والإزالة والإخفاء والترتيب من الهاتف، ويظهر تنبيه قصير، وفتح التطبيقات يبقى متاحاً.
- خيار «إبقاء الشاشة مستيقظة» في الشاشة الرئيسية ومركز التحكم: ساعة أو ساعتان أو أربع ساعات أو حتى الإيقاف، ويتوقف بعد إعادة التشغيل.
- إصلاح تسرب ذاكرة في الشاشة الرئيسية عند إغلاقها أو إعادة بنائها.
- الوضع الآمن للشاشة الرئيسية: إذا توقفت مرتين خلال خمس دقائق تبدأ بدون الإضافات، وبعد ثلاث مرات يفتح زر الرئيسية الشاشة الأصلية للتلفاز حتى تمر خمس دقائق بدون توقف، ويمكن إيقافه من إعداداتها.
- أسماء عربية للتطبيقات المعروفة عندما تكون لغة التلفاز عربية، ويمكن إيقافها.
- الوضع البسيط: يخفي البطاقات والتحية والإحصاءات والسماء المتحركة.
- إخفاء تطبيق من الشاشة الرئيسية والشريط وكل التطبيقات بدون إيقافه، وإظهاره من «التطبيقات المخفية»، والإعدادات ومتجر بلاي لا يُخفيان أبداً.
- زر «متجر بلاي» في ريموت الهاتف وفي مركز التحكم، ومتجر بلاي دائماً في الشاشة الرئيسية حتى على تلفاز جوجل.
- بعد تحديث نظام التلفاز (فيليبس وغيرها) تعود الشاشة الرئيسية تلقائياً، و«إبقاء الشاشة الرئيسية» مفعّل افتراضياً على فيليبس أيضاً.
- الشريط السفلي من صف إلى ثلاثة صفوف، مع التنقل بين الصفوف وظهور اسم التطبيق عند الوقوف عليه.
- شاشة «كل التطبيقات» بشبكة وبحث يفهم أشكال الحروف العربية.
- أصوات اختيارية للتنقل والنقر من صنعنا، متوقفة افتراضياً.
- إيقاف عمل متجر بلاي في الخلفية من أدوات التلفاز في الهاتف، مع زر للسماح به مجدداً، بدون تعطيل المتجر.
- خيار «استخدمه كريموت بس» في شاشات الاتصال: بعد الاقتران يفتح الريموت مباشرة بدون التنظيف وإعداد الشاشة الرئيسية، ويبقى الإعداد الكامل في صفحة التلفاز.
- ربط الجوال بالتلفاز برمز سريع: خيار «اربط جوالاً» في إعدادات الشاشة الرئيسية يعرض رمزاً تمسحه كاميرا الجوال فيفتح التطبيق على عنوان التلفاز، ويسألك التطبيق قبل الاتصال.
- التبديل بين أجهزة التلفاز المحفوظة من أعلى الريموت مباشرة.
- زر «كل تطبيقات التلفاز» في الريموت وزر البحث في ريموت التلفاز يفتحان شبكة كل التطبيقات مع مربع البحث.
- المتجر المصغّر في أدوات التلفاز: تطبيقات معروفة ومرخّصة تُفتح صفحتها في متجر بلاي على التلفاز للتثبيت من هناك.
- رسالة أو رسمة بالإصبع من الجوال تظهر على التلفاز فوراً فوق أي تطبيق، مع زر لإزالتها، وتُغلق وحدها بعد عشر دقائق.
- إرسال حتى عشرين صورة أو فيديو دفعة واحدة كخلفية، مع تأكيد «تم الحفظ على التلفاز» لكل ملف بعد أن يتحقق التلفاز من حفظه.
- عدّ تنازلي اختياري في الشاشة الرئيسية لرمضان وعيد الفطر ويوم عرفة وعيد الأضحى، ولليوم الوطني لدولتك الخليجية (عُمان 20 نوفمبر)، والتواريخ الهجرية تقريبية حسب تقويم أم القرى.
- سطر اختياري للتقويم الهجري على شاشة التوقف: اليوم من رمضان والأيام البيض أو أقرب مناسبة، متوقف افتراضياً.
- تذكيرات بمواعيد تكتبها من صفحة الترتيب على الجوال، تظهر على التلفاز في وقتها، وإن وافقت وقت الأذان تنتظر حتى ينتهي.
- جدول أسبوعي للنوم والتشغيل: رسالة لمدة دقيقة مع زر إلغاء ثم ينام التلفاز، والتشغيل محاولة حسب الجهاز.
- أدوات الشاشة الرئيسية: إظهار وإخفاء العد التنازلي والتذكير التالي ونتيجة كرة القدم وعنوان إخباري من بي بي سي عربي والإحصاءات والسباقات، والضغط المطوّل لنقل الأداة للأعلى.
- مركز التحكم: قائمة المداخل للتبديل من فوق أي تطبيق، وقائمة التطبيقات المفتوحة مؤخراً.
- إصلاح حفظ رسالة شاشة التوقف وساعات الهدوء وموقع الطقس من صفحة الترتيب، إذ كانت تُحفظ وتظهر رسالة فشل.
- مواقيتي على التلفاز ٢: من الجوال تختار لكل صلاة أذاناً أو تنبيهاً أو إيقافاً، وتقدّم وقتها أو تؤخره حتى عشر دقائق.
- صوت الأذان من تسجيل تختاره من الجوال، وأذان خاص للفجر، مع بقاء الأذان المرفق احتياطاً إن لم يعمل الملف على التلفاز.
- الإبقاء نشطاً لوحدة الصلاة: تعيد ضبط مواعيد الأذان كل ست ساعات وكلما عادت الشاشة الرئيسية بعد التشغيل أو الاستعداد، حتى لو أوقفها التلفاز.
- الأذان الإجباري باقٍ ومفعّل افتراضياً، والشروق لا يكون عليه أذان أبداً.
- تطبيق النتائج على التلفاز: تبويب «البطولات الكبرى» لكأس العالم وتصفياتها الآسيوية وكأس العالم للأندية وكأس آسيا وكأس الأمم الأفريقية وكأس أمم أوروبا وكوبا أمريكا ودوري الأمم الأوروبية ودوري الأبطال، بالجولة الحالية أو القادمة، من بيانات النتائج العامة فقط وبدون أي بث.
- تذكير قبل انطلاق المباراة بعشر دقائق يظهر في زاوية الشاشة فوق أي تطبيق، أو كإشعار إن لم يُسمح بالظهور فوق التطبيقات، ويُعاد ضبطه بعد إعادة التشغيل.
- ملاحظة على بطاقة المباراة إن وقعت صلاة أثناءها، من مواقيت وحدة الصلاة على التلفاز نفسه، والشروق لا يُحسب.
- تثبيت النتيجة المباشرة في زاوية الشاشة فوق أي تطبيق، تتحدث كل خمس وأربعين ثانية وتختفي وحدها بعد نهاية المباراة بثلاث دقائق.
- فتح تطبيق النتائج من أدوات التلفاز في الجوال يمنحه إذن الظهور فوق التطبيقات والتنبيهات في وقتها.
- مسابقة العائلة على التلفاز: أسئلة بأربعة خيارات أو صح وخطأ، يجيب عليها كل لاعب من جواله بعد مسح الرمز على نفس الشبكة، مع النقاط والترتيب. الأسئلة من إعدادنا وبدون أي محتوى ديني.
- ملف الأطفال: تعرض الشاشة الرئيسية التطبيقات المسموحة فقط ويُقفل تعديلها، وتطلب الإعدادات ومركز التحكم والترتيب من الجوال رمزاً سرياً من أربعة أرقام، مع إيقاف مؤقت بعد خمس محاولات خاطئة.
- ترتيب التطبيقات حسب وقت اليوم، متوقف افتراضياً: التطبيقات الأكثر فتحاً في الصباح أو الظهيرة أو المساء أو الليل تأتي أولاً، والمرسى يبقى مكانه، والعدّاد يبقى على التلفاز ويمكن مسحه.
- إعدادات متقدمة: قائمة بما سُمح للشاشة الرئيسية به، كل سطر يفتح شاشة التلفاز التي تغيّره، وخطوة «قبل إلغاء التثبيت» توقف مساعداتها ثم تفتح صفحة التطبيق.
- الشاشة الرئيسية المرفقة 2.10.

</div>

### What's new since v2.3.0
- Start and other non-destructive setup buttons work with a screen overlay app running (Sony Bravia); destructive steps stay guarded and the hint names the usual culprits.
- Core packages protected from disable/uninstall: Chromecast built-in, voice assistant, package installer, TV Settings, System UI.
- WRITE_SECURE_SETTINGS is revoked from the launcher on return to the stock home.
- Install failures show the real `pm` reason (storage, user restriction, verification) with the raw code in small text.
- Clear "can't reach the TV" message on connect, modules, remote and TV tools paths.
- Quick-start guide on the first screen: four short steps and a link to the video.
- Modules add always says why it stopped (re-verified).
- Keep Alive for Xiaomi TVs and Mi Box S (on by default there): after boot, standby wake and updates the launcher puts its Home-key helper back; new phone action "Re-apply home screen"; the one-tap return to the stock home is unchanged. Idea from tvOS-Launcher (Apache-2.0).
- Home lock now also refuses dock edits, move, remove, hide/unhide and arrange-from-phone edits with a short note; opening apps still works. Idea from Aerial TV (MIT).
- Keep screen awake in the launcher and Control Center: 1 h, 2 h, 4 h or until turned off; off after a reboot. Idea from tvOS-Launcher (Apache-2.0).
- Launcher Home no longer leaks after it closes or is recreated (posted callbacks, dialogs, Bing refresh, layout listener).
- Launcher safe mode: two crashes within five minutes start Home with the extras off; three hand the Home key to the TV's own home screen until five quiet minutes pass (5-minute safety switch, v1.7 item 1). Turn it off in Mi5G settings.
- Arabic names for well-known apps when the TV language is Arabic (switchable).
- Clean mode: hides the cards, greeting, stats and animated sky.
- Hide an app from Home, the dock and All apps without disabling it; show it again from Hidden apps. Settings and the Play Store can never be hidden.
- "Play Store" button in the phone remote and the launcher Control Center; the Play Store is always on Home, Google TV included.
- After a system update (Philips and others) the launcher puts itself back as Home; Keep Alive is now on by default on Philips/TP Vision too.
- Dock with 1–3 rows: Up/Down move between rows, the focused dock tile shows its name.
- All apps grid with search (Arabic letter shapes folded).
- Optional navigation/click sounds (own tones), off by default.
- TV tools: stop the Play Store running in the background (appops, not disabled), and allow it again.
- "Use as a remote only" on the connect screens: after pairing the remote opens straight away, no clean-up or home setup; the full setup stays on the TV's page.
- Connect a phone by QR: "Connect a phone" in the launcher's Mi5G settings shows a code; the phone camera opens a small page on the TV whose button opens the Mi5G TV app with that TV's address. The app asks before it connects (mi5gtv://connect, home-network addresses only). SUL idea, own code.
- Switch between saved TVs from the remote's title.
- "All apps on TV" in the phone remote, and the TV remote's Search key on Home, open the All apps grid with search.
- Mini store in TV tools: well-known legal apps open on their Play Store page on the TV.
- Live message or finger drawing from the phone, shown at once over any app by Mi5G Home, with "Take it off"; closes by itself after 10 minutes. UrTV idea, own code.
- Send up to 20 photos/videos at once as wallpapers from the arrange page; each shows "saved on TV" only after the TV read back its size (Teevy idea). Up to 20 phone uploads are kept (was 12).
- Home countdowns (off by default): Ramadan, Eid al-Fitr, the Day of Arafah (Hajj), Eid al-Adha and a chosen Gulf national day (Oman 20 November); Hijri dates are Umm al-Qura and shown as approximate. Dates and names only.
- Optional Hijri line on the city screensaver (off by default): the day of Ramadan, the white days, or the nearest occasion.
- Timed reminders typed on the phone's arrange page (up to 12, weekdays each); one that falls on an adhan (2 min before to 20 min after, from the Mi5G prayer module) waits until it has passed. UrTV idea, own code.
- Weekly sleep and wake schedule: a one-minute card with Cancel, then the TV sleeps; waking is best effort and depends on the TV. CleanYourTV 3.5 idea, own code.
- Home widgets screen: show/hide countdowns, next reminder, a football score (ESPN public scoreboard, cached 10 min), a BBC Arabic headline (RSS, credited, cached 30 min), stats and the race panel; hold OK to move one up. A movies widget is not included (no keyless legal source).
- Control Center: an Inputs panel that switches HDMI/AV over any app (names and hiding from Inputs), and Recently opened apps (tvOS-Launcher idea, Apache-2.0).
- Fixed: saving the screensaver message, quiet hours and weather place from the arrange page showed "couldn't save" even though it saved.
- Prayer module 2 (مواقيتي on the TV, module 2.2.0): from the phone, each prayer can be adhan, banner or off, with its own minute offset (±10); the TV re-checks every value.
- Adhan sound: the built-in recording or one picked on the phone (up to 12 MB), plus a separate Fajr adhan; a file the TV can't play falls back to the built-in adhan.
- Keep Alive for the prayer module: it re-arms its alarms every 6 hours and whenever Mi5G Home comes back after boot or standby (works even after a force stop). Idea from tvOS-Launcher (Apache-2.0).
- Forced adhan stays, on by default; sunrise never gets an adhan.
- Mi5G Score 2.1.0 (TV module): a Big tournaments tab (World Cup, AFC World Cup qualifiers, Club World Cup, Asian Cup, AFCON, Euro, Copa América, UEFA Nations League, Champions League, AFC Champions League Elite) with each one's current or next round; ESPN's public scoreboard only, no streams. UrTV idea, own code.
- Kick-off reminders: 10 minutes before kick-off a corner banner over any app (a notification when the overlay isn't allowed); re-armed after a reboot or update.
- Prayer-clash notes on match cards: any prayer from 10 minutes before kick-off to the end of the match, read from the Mi5G prayer module on the same TV (sunrise is skipped).
- Pin the live score in a corner over any app; it refreshes every 45 s and goes away 3 minutes after full time. talkies idea (MIT), own code.
- Opening Mi5G Score from the phone's TV tools grants it the overlay, exact alarms and notifications (best effort). Favourite clubs and leagues were already in Mi5G Score 2.0.
- Family quiz on the TV (Mi5G settings): four-choice or true-or-false rounds of 10 questions, answered from each player's phone after scanning the TV's QR (same Wi-Fi, token protected, up to 8 players), with speed points and standings. Own questions, no religious content. UrTV idea, own code.
- Kids profile: Home, the dock, All apps and the library show only the allowed apps; Home edits are locked; Mi5G settings, Control Center and arrange-from-phone ask for a 4-digit PIN (salted hash, a 1-minute lockout after 5 wrong tries). A simple Home lock, not device security.
- Order apps by time of day (off by default): apps opened most in the morning, afternoon, evening or night come first; the dock keeps its place; counts stay on the TV and can be cleared.
- Advanced settings: what Mi5G Home is allowed to do (Home app, key helper, secure settings, notification access, overlay, exact alarms), each opening the TV screen that changes it, and "Before uninstalling" that turns its helpers off and opens its app page. Ideas from tvOS-Launcher 2.2.0 (Apache-2.0), own code.
- Bundled launcher 2.10-mi5g (source; the bundled APK is rebuilt and pinned at release).

## 2.3.0 (2026-11-11)

### الجديد منذ v2.2.1
- حماية `com.tcl.usercenter` في قوائم TCL G03 وG05 و65C735 (بعض أجهزة TCL تعيد التشغيل بعد الاستعداد بدونه)، وتحويل استثناء tcl-g05 إلى «اسأل».
- لا يُعاد تشغيل معالج الإعداد (setupwraith) ما دامت الشاشة الرئيسية الأصلية (launcherx) متوقفة؛ التراجع يعيد الشاشة الأصلية أولاً.
- وصف أوضح لتكلفة إيقاف setupwraith على البث (G10) ولخدمة تحديث شاومي في MiTV-MOOR2.
- قراءة قائمة التطبيقات بطريقة بديلة عند فشل `pm list packages` (cmd package ثم المستخدم الرئيسي).
- الشاشة الرئيسية 2.9-mi5g: يعيد مساعد زر الرئيسية بعد الاستعداد حتى لو بقي مفعّلاً بالاسم والمفتاح على 0، ولا يتوقف المساعد إذا تعذّر فتح تطبيق مربوط بزر، مع «قفل ترتيب الرئيسية» و«التحويل لجهاز يُشغَّل عبر HDMI-CEC» (متوقفان افتراضياً).
- رسالة واضحة عند امتلاء تخزين التلفاز أثناء تثبيت الشاشة الرئيسية، وتسمية تطبيقات الشاشة الرئيسية الأخرى عندما يسأل أندرويد أيها يستخدم، وزر ثالث «الإبقاء على الشاشة الرئيسية الأصلية للتلفاز» بعد الرفض.
- شاشة Google TV المثبتة يدوياً على Android TV لا تجعل التلفاز Google TV.
- «ما وجدناه» يوضح وجود تطبيقات تُركت لاختيارك، وإيقاف صف «محفوظ» بلمسة واحدة.
- زر «اتصال» في الريموت يقترن ثم يرجعك للرئيسية مباشرة بدل شاشة التنظيف.

### What's new since v2.2.1
- TCL usercenter protected on G03, G05 and 65C735 lists; tcl-g05 override now asks.
- The setup wizard is never switched back on while the TV's own home (launcherx) stays off; undo puts the stock home back first.
- Clearer notes for the G10 casting cost of setupwraith and the MiTV-MOOR2 Xiaomi updater.
- App list fallback when `pm list packages` fails (cmd package, then the main user).
- Bundled launcher 2.9-mi5g: the Home helper comes back after standby also when the switch reads 0, a mapped app that can't start no longer stops the helper, plus optional Home lock and HDMI-CEC One Touch Play switch (both off by default).
- Clear card when the TV is out of space for the home screen install, the chooser card names the other Home apps, and a third button keeps the TV's own home screen after saying no.
- A Google TV home screen installed by hand on an Android TV set no longer makes it a Google TV.
- What we found says when apps are left on for you to choose; a Kept row goes off in one tap.
- The remote's Connect pairs and returns to the home screen, not the cleanup screen.

## 2.2.1 (2026-11-10)

### الجديد منذ v2.2.0
- زر «تخطّي التنظيف» في شاشة «ما وجدناه» بعد الاتصال بالتلفاز (وأثناء القراءة، وعند فشل القراءة أو الخطة): ينقلك للرئيسية وأنت متصل لتستخدم الريموت ومواقيت الصلاة والمباريات وبقية الأدوات.
- التطبيق يتذكر التخطي لكل تلفاز، فلا تُفرض شاشة التنظيف عند كل فتح أو اتصال؛ والتنظيف متاح دائماً من زر «ابدأ التنظيف الآمن» في الرئيسية.

### What's new since v2.2.0
- “Skip cleanup” on the “What we found” screen after connecting (and while reading the TV, and when the read or plan fails): opens the home screen, still connected, so the remote, prayer times, matches and other tools work without cleaning.
- The skip is remembered per TV, so the cleanup screen is not forced on every start or connect; cleaning stays one tap away on the home screen.

## 2.2.0 (2026-11-09)

### الجديد منذ v2.1.1
- خيار «تجاهل أزرار القنوات في الرئيسية» (متوقف افتراضياً) في إعدادات Mi5G على التلفاز.
- خيار «مسح مهمة الإعدادات عند زر الترس» لريموتات MediaTek/Skyworth حتى يرجع زر الرجوع للرئيسية (متوقف افتراضياً).
- سطر حالة المداخل (مثل متصل) أوضح عند التركيز.
- تحديث انتقائي لملفات إزالة البرامج الزائدة من CleanYourTV (MIT) للموديلات الشائعة في الخليج: شاومي/Mi TV، TCL، هايسنس، سوني، Google TV/Chromecast وأجهزة شائعة؛ مع الإبقاء على حماية Mi5G (مثل `com.tcl.exhibit`).
- إصلاح تثبيت Google TV للمستخدم الرئيسي (`cmd package install --user 0`) مع رسائل أوضح بالعربية والإنجليزية عند فشل «لا يوجد APK قابل للقراءة» — قد يعالج بلاغ Chromecast «مقترن لكن لا يثبّت شيئاً».

دعم التطوير: https://paypal.me/Midroid5G · X: @midroid5G

### What's new since v2.1.1
- Optional “Ignore channel keys on Home” (off by default) in Mi5G Settings on the TV.
- Optional “Clear Settings task on gear” for MediaTek/Skyworth remotes so Back returns Home (off by default).
- Inputs list status line is readable when focused.
- Selective Gulf TV debloat profile refresh from CleanYourTV (MIT) for Xiaomi/Mi TV, TCL, Hisense, Sony, Google TV/Chromecast and popular sticks/boxes; Mi5G denylist protections kept (e.g. `com.tcl.exhibit`).
- Google TV main-user install fix (`cmd package install --user 0`) with clearer Arabic/English failure messages for the “no readable apk” / wrong-user case — may address Chromecast “paired but nothing installs” reports.

Support: https://paypal.me/Midroid5G · X: @midroid5G

## 2.1.1 (2026-11-06)

Patch release for two crashes found on OnePlus 13 (Android 15) after v2.1.0.

### الجديد منذ v2.1.0
- إصلاح الشاشة السوداء عند رفض إذن الإشعارات أثناء بدء التنظيف. التطبيق يطلب الإذن أولاً، ثم يكمل سواء وافقت أو رفضت.
- إصلاح انهيار التطبيق عند فتح «تخصيص» بسبب تمرير متداخل على أندرويد 15.

دعم التطوير: https://paypal.me/Midroid5G · X: @midroid5G

### What's new since v2.1.0
- Fixed a black-screen crash when denying the notification permission as cleanup starts. The app now asks first, then continues whether you allow or deny.
- Fixed a crash when opening Customise, caused by nested scrolling on Android 15.

Support: https://paypal.me/Midroid5G · X: @midroid5G

## 2.1.0 (2026-11-06)

First public release since v1.6.0. Includes the unpublished 2.0.0 and 2.0.1 work plus 2.1.

### الجديد في الإصدار 2.1.0 (منذ v1.6.0)

#### من 2.0.0

#### الهاتف والريموت
- ريموت جديد بالكامل: حلقة اتجاهات ذهبية، أزرار الصوت والقنوات، لوحة لمس، لوحة مفاتيح، وتطبيقات مفضلة.
- إقران لاسلكي مدمج لأجهزة Android 11 إلى 14 (رمز الإقران والمنفذ) بدون كمبيوتر، مع إدخال يدوي للعنوان والمنفذ.
- رسائل أوضح: الخطوة التي فشلت عند التثبيت، وبطاقة واضحة عندما لا يمكن الوصول للتلفاز.
- حجم البطاقات والأيقونات (صغير، متوسط، كبير)، ودليل بدء سريع داخل التطبيق.
- شرح أن القفل المطلوب هو قفل الهاتف وليس كلمة مرور للتلفاز.
- حماية أقوى: لا يمكن إيقاف حزم النظام الأساسية (مثل SDK Sandbox في Android 14)، وسحب صلاحية WRITE_SECURE_SETTINGS عند إلغاء ميزة DNS.

#### الشاشة الرئيسية للتلفاز (المشغّل)
- قائمة الضغط المطوّل على البطاقة: نقل، إزالة من الرئيسية، معلومات التطبيق.
- مركز التحكم فوق أي تطبيق، شريط الوسائط العلوي، ساعة عند الرجوع، فتح تطبيق أو مدخل عند تشغيل التلفاز.
- تخصيص أزرار الريموت بضغطة واحدة أو اثنتين أو ثلاث أو ضغط مطوّل.
- قفل الشاشة الرئيسية على Mi5G لأجهزة شاومي مع رجوع آمن للمشغّل الأصلي بدون حذف.

#### مواقيتي و Mi5G Score على التلفاز
- مواقيت الصلاة على التلفاز بمحرك مواقيتي، الأذان الإجباري، تنبيه قبل الأذان، ونافذة عائمة للصلاة القادمة، مع ضبط الإعدادات من الهاتف.
- تذكير يوم الجمعة (العنوان فقط)، وإذاعات قرآن مباشرة من بث عام موجود.
- Mi5G Score: نتائج ومواعيد المباريات وجداول الدوريات وأحداث المباراة.

#### الأجهزة والصيانة والتحديثات
- مساعد شاشات سامسونج Tizen و LG webOS: ريموت عبر Wi-Fi، خطوات AdGuard DNS، وخطوات إيقاف إعلانات Home Promotion و Live Plus و Smart Hub.
- تثبيت كل تطبيقات Mi5G TV على التلفاز من الهاتف بضغطة واحدة.
- ملفات تعريف جديدة: Xiaomi TV Stick 4K (MiTV-AXSR0) و Mi Box S الجيل الثالث (MDZ-32-AA)، وفلتر «المقترح» في مدير التطبيقات.
- قسم التحديثات: الإصدار الحالي والمتاح وطريقة التحديث، وزر «حدّث الآن» يفتح ملف التحديث في المتصفح.
- إعادة الإعداد بضغطة واحدة بعد تحديث النظام، واستعادة كاملة بضغطة واحدة.
- صفحة الشكر والتراخيص: tvOS-Launcher و OmarchyTV و talkies (TechPP) و tv-vibehack (Gathin) والخطوط.

#### من 2.0.1
- ترتيب الشاشة الرئيسية من الجوال عبر رمز QR: نقل البطاقات، تغيير الاسم والأيقونة، إخفاء التطبيقات، ومجلدات.
- تثبيت مداخل HDMI في الرئيسية، وخلفيات Bing أو صور وفيديو من الجوال، وخيارات تخطيط الشبكة.
- شاشة توقف بالمدينة والساعة والتاريخ الهجري والميلادي والصلاة القادمة والطقس (أفكار Aerial TV بترخيص MIT من pengchujin، بدون فيديوهات Apple).
- إصلاح تلفزيونات GAORUI (MediaTek / SDK 28): لا تُرفض الخطة إذا كان المشغّل موقّعاً بمفتاح آخر، مع مهلات أوضح وحماية `com.ctv.android.tvboot`.
- زر واحد «التحقق من التحديثات»، وصفحة GitHub كخيار بديل فقط عند الفشل.
- إشعارات Aerial TV (MIT) و ZXing (Apache-2.0) في التراخيص.

#### من 2.1
- بطاقة «تشغّل جهاز» عند تشغيل جهاز على HDMI، مع إخفاء المنافذ غير المستخدمة وخيار عرض حالة HDMI عبر CEC فقط.
- رسالة من الجوال تظهر في سطرين على شاشة التوقف، وساعات هادئة تخفف الإضاءة ليلاً (افتراضي 23:00 إلى 07:00).
- طقس بدون إعداد من عنوان الإنترنت عند الحاجة، ومصدر احتياطي MET Norway إذا تعطلت Open-Meteo.
- وضع خفيف تلقائي للتلفزيونات البطيئة، وإخفاء تطبيقات الشركة المصنّعة المزعجة، وحماية حزم TCL الأساسية.
- رسالة واضحة إذا فشل تثبيت التحديث أو إذا رفض GitHub الطلب بسبب حد الاستعلامات.
- إعادة رسم الساعة كل دقيقة وعند إضاءة الشاشة (إصلاح توقف الساعة بعد الاستعداد على بعض أجهزة TCL).
- التحقق من اسم الحزمة قبل أوامر الصدفة، وفتح مدخل HDMI عبر Live TV عند ربط زر ريموت به.
- خيار حساب العصر حنفي أو شافعي في مواقيتي على التلفاز (الوحدة v6).
- صف «تابع المشاهدة» اختياري (يحتاج موافقة READ_TV_LISTINGS).
- مساعد اختياري يحاول إرجاع الرئيسية إلى مشغّل Mi5G، وأعمدة الشبكة من 4 إلى 6 مع حجم الأيقونات.
- نقل ملفات محدود بين الجوال والتلفاز عبر رمز QR على نفس الشبكة (بدون تثبيت تلقائي).
- حساب الذاكرة على Android 8 عبر MemAvailable.

### What's new in 2.1.0 (since v1.6.0)
#### Phone and remote
- A new remote: gold D-pad ring, volume and channel rockers, trackpad, keyboard and favorite apps.
- Built-in Wireless Debugging pairing for Android 11 to 14 (pairing code and port), no computer needed, plus manual IP/port entry.
- Clearer errors: the install step that failed, and a clear card when the TV can't be reached.
- Card and icon size (small, medium, large) and an in-app quick start.
- Explains that the lock prompt is the phone's own lock, not a TV password.
- Stronger protection: core system packages (such as the Android 14 SDK Sandbox) can't be switched off, and WRITE_SECURE_SETTINGS is revoked when DNS is turned off.

#### TV home screen (launcher)
- Hold-OK tile menu: move, remove from Home, app info.
- Control Center over any app, a media pill at the top, a clock on Back, open an app or input when the TV wakes.
- Remote button mapper with 1x, 2x, 3x and hold presses.
- Lock Home to Mi5G on Xiaomi TVs, with a safe return to the stock launcher (never uninstalls).

#### Mawaqiti and Mi5G Score on the TV
- Prayer times on the TV with the Mawaqiti engine, forced adhan, pre-adhan banner and a floating next-prayer widget, set from the phone.
- Friday reminder (title only) and live Quran radio from existing public streams.
- Mi5G Score: results, fixtures, league tables and match events.

#### Devices, maintenance and updates
- Samsung Tizen and LG webOS helper: Wi-Fi remote, AdGuard DNS steps, and steps to turn off Home Promotion, Live Plus and Smart Hub ads.
- Install every Mi5G TV app on the TV from the phone in one tap.
- New profiles: Xiaomi TV Stick 4K (MiTV-AXSR0) and Mi Box S 3rd Gen (MDZ-32-AA), and a "Suggested" filter in the App Manager.
- Updates section: current and available version, how updating works, and "Update now" opens the update APK in the browser.
- One-tap re-setup after a system update, and one-tap full restore.
- Credits and licences: tvOS-Launcher, OmarchyTV, talkies (TechPP), tv-vibehack (Gathin) and the fonts.

#### From 2.0.1
- Arrange Home from the phone via QR: move tiles, rename, change icons, hide apps, and folders.
- Pin HDMI inputs on Home, Bing or phone photo/video wallpapers, and grid layout options.
- City screensaver with the clock, Hijri and Gregorian dates, next prayer and weather (Aerial TV ideas, MIT, pengchujin; no Apple aerial videos).
- GAORUI (MediaTek / SDK 28) fix: a foreign-signed launcher no longer blocks the cleanup plan; clearer timeouts; `com.ctv.android.tvboot` is protected.
- One "Check for updates" item, with the GitHub releases page only as a fallback when the check fails.
- Aerial TV (MIT) and ZXing (Apache-2.0) notices in the licences.

#### From 2.1
- A "device is on" card when a device wakes on HDMI, plus hiding unused inputs and an optional CEC-only HDMI status.
- A two-line screensaver message from the phone, and quiet hours that dim the screensaver at night (default 23:00 to 07:00).
- Weather without setup via an IP location fallback when needed, and MET Norway if Open-Meteo fails.
- Automatic lite effects on slow TVs, hiding noisy maker extras, and protecting core TCL packages.
- Clear messages when an update cannot install, or when GitHub rate-limits the check.
- Clock redraw every minute and when the screen turns on (TCL standby clock fix).
- Strict shell package-name checks, and Live TV passthrough when a remote button opens an HDMI input.
- Standard Shafi / Hanafi Asr calculation in Mawaqiti on the TV (module v6).
- Optional Continue Watching row (asks for READ_TV_LISTINGS).
- Optional helper to return Home to the Mi5G launcher, and 4 to 6 Home columns with icon sizes.
- Bounded QR file transfer between phone and TV on the same network (no auto-install).
- Android 8 memory reading via MemAvailable.

## 1.5.0 (2026-10-26)

### الجديد في الإصدار 1.5.0
- **تنبيه الأذان الصوتي والمرئي (`مواقيت الصلاة والطقس v1.2.0`):** إضافة خيار تفعيل تنبيه الأذان والتكبير الصوتي والمرئي عند دخول وقت الصلاة مع زر تجربة الصوت مباشرة على التلفاز بدون الحاجة للإنترنت.
- **إصلاح مشكلة انقطاع الإنترنت ورسالة DNS الخاص على شاشات شاومي (`AdGuard DNS v1.2.0`):** فحص تلقائي لمنفذ 853 قبل التثبيت وإرجاع تلقائي فوري إلى الوضع الآمن عند حظر الراوتر للمنفذ، مع زر مباشر لفتح إعدادات Wi-Fi وشرح إدخال أرقام `94.140.14.14` يدويًا.
- **قسم متجر Downloader وأكواد التحميل السريع (مثل `401740`) + `SmartTube` (يوتيوب بدون إعلانات وبدون Shorts):** فتح أي كود Downloader أو تحميل وتثبيت ملفات APK مباشرة من الهاتف إلى التلفاز بضغطة زر.
- **تخصيص أزرار الريموت (Button Mapper) وإصلاح زر الإعدادات على شاومي + إجبار العرض الكامل (Force Landscape):** تفعيل زر الإعدادات فوق أي تطبيق أو مشغل فيديو، وتحويل أزرار يوتيوب ونتفلكس في الريموت لأي تطبيق، وإجبار كاميرات المراقبة `DMSS` و`واتساب` على العرض الأفقي الكامل، وتفعيل شاشة التوقف بالساعة ووضع الهدوء الليلي والتبديل السريع لمنافذ `HDMI`.
- **ترقية شاملة لمدير تطبيقات التلفاز (7 أوامر كاملة + إظهار تطبيقات النظام والمصنع):** فتح مباشر لبطاقات `Mi5G TV` على `Xiaomi TV Stick`، إيقاف إجباري، منع العمل بالخلفية، تجميد/تعطيل، فك التجميد واستعادة التطبيقات، حذف نهائي لتطبيقات المصنع المسبقة (مثل Netflix و Prime)، وسحب نسخ `APK` للجوال.
- **إدخال رمز الإقران اللاسلكي + دليل شاشات سامسونج `Tizen` و LG `webOS` والشاشات الصينية:** دعم إدخال منفذ ورمز الإقران اللاسلكي، وإضافة ملفات تعريف رسمية لشاشات **Ikon (`IK-E500FF`)** و **STC TV Box** و **Xiaomi TV Stick** و **Haier** و **Nikai** والبروجكتر **HY320**.

## 1.4.0 (2026-10-25)

### الجديد في الإصدار 1.4.0
- إضافة الوحدة الخامسة المدمجة للتلفاز **بطاقة المباريات (فرقك المفضلة)** (`com.midroid.mi5gtv.matches` / `tv-matches`) لعرض نتائج ومواعيد مباريات اليوم والغد بالتوقيت المحلي مع اختيار الفرق والدوريات العربية والأوروبية المفضلة بالريموت.

## 1.3.0 (2026-10-24)

### الجديد في الإصدار 1.3.0
- إضافة قسم تسريع التلفزيون وتنظيف الرام والكاش مع عرض مباشر لاستهلاك الذاكرة العشوائية (RAM) ومساحة التخزين وتسريع حركة القوائم (0.5x).
- إضافة ميزة الإرسال السريع للروابط والفيديوهات والصور من الهاتف إلى شاشة التلفزيون مباشرة عبر ADB.
- إضافة مدير تطبيقات التلفاز الكامل لفتح التطبيقات أو إيقافها إجباريا أو مسح بياناتها أو سحب نسخة احتياطية من ملف APK إلى الهاتف.

## 1.1.0 (2026-10-24)

### الجديد في الإصدار 1.1.0
- حماية تطبيقات البث العربية (شاهد، TOD، stc tv، STARZPLAY، OSN+، WATCH IT، Yango Play، الأولى، أوان، أنغامي، beIN CONNECT) من الإيقاف وإضافتها تلقائيا إلى شريط التطبيقات.
- إضافة شاشة أدوات التحكم بالتلفاز (ريموت التلفاز الكامل، إرسال النص عبر ADB، وتصوير شاشة التلفاز مع المشاركة الفورية).
- إضافة أداة تثبيت ملفات APK عن بعد من الهاتف إلى التلفاز عبر ADB.

## 0.3.3 (2026-10-24)

Fixes from the first public day of issues. Thank you to everyone who reported.

### Setup
- A switch-off the TV answers "yes" to but keeps on is now skipped, and the rest of the clean-up
  runs. Before, Carry on met the same step again every time (issue #10, PatchWall on a Xiaomi TV
  Box S with Android 14). Done names what wouldn't switch off.
- The app and the TV now check the same rule before anything is switched off, so the plan can no
  longer include a step the app itself would then refuse.
- A launcher you installed yourself is never switched off. If the TV's home screen was already
  changed, by another app or an earlier change, Setup leaves it as it is and does the clean-up.
  Before, such a TV got "plan refused" on every try (issue #8).
- On a TV without an exact list, the TV's own home screen now stays switched on during the new
  home screen switch when it is a protected kind of app (one the TV keeps running, its keyboard or
  its screensaver), instead of being switched off.
- When there was nothing to change, Done now says "Nothing was changed" instead of "Your TV is
  ready" (issue #15).
- On a TV the app has no list for, the setup wizard note no longer suggests re-adding the Wi-Fi,
  which would not help there.

### Manage
- Home screen on a TV without the new home screen says why Setup left the TV's own, and what
  would change it, instead of offering a dock and a look that ended in "We stopped" (issue #3).

### Reports
- Help add this TV and Report a problem now fill the GitHub form in for you: the report is part of
  the link when it fits (all the real reports so far do), and is still copied as a fallback. The
  form's report box can no longer be posted empty (issues #12, #14, #16).
- The TV report lists the apps in short groups, so it fits the form.
- Build numbers such as "V816.0.11.0" are no longer mistaken for network addresses and masked.
- Privacy policy: says that when the report is part of the form's link, your browser sends it to
  GitHub as it opens the form. Nothing is posted until you post it.

## 0.3.2 (2026-10-23)

Fixes from the first two issues people reported, and an easy way to report a problem or a new TV.

### Fire TV and undo
- Fire TV sets (and Fire TV Edition TVs from Insignia, Toshiba and others) are now recognised
  from the TV's own details, even when the app has no list for the exact model. They get the
  clean-up only: Fire OS does not let another home screen take over, so the app no longer tries.
  China-market TCL and FFalcon sets without Google services are treated the same way.
- Undo now checks the TV itself. If the TV's own home screen is back, undo finishes, even when
  the TV refuses a step whose result is already in place. Before, a Fire TV could refuse to
  "switch Amazon's home screen back on" although it was never off, and every button (Carry on,
  Undo, Stop here) ran into the same refusal again.
- If you were stuck on "The setup didn't finish" with 0.3.1, it clears the next time the app
  connects to the TV after updating.
- Stop here shows Done only once the run has really stopped, and "Forget this TV" ends an
  unfinished setup for that TV straight away. While setup is still working on a TV, Forget this
  TV and Delete everything ask you to wait or stop it first.
- A TV whose home screen the app does not recognise gets the clean-up only, instead of an error.

### Reporting
- **Help add this TV**: when the app has no list for your TV, one tap makes a short report of
  what the TV is and which apps it came with (apps you installed yourself are only counted, never
  named). You see the whole text first, then copy it into a pre-filled GitHub form or share it
  another way. The app sends nothing itself.
- **Report a problem**, in Settings and on the screens where something went wrong, does the same
  with the redacted log.
- The log is readable: plain error names, how the TV was matched, the home screen decision, and
  the step that failed with the TV's answer.
- "Share diagnostics" said it made a zip; it shares plain text, and the screens now say so.
- The TV report and the problem report never name a home screen app you installed; only the
  TV's own and the app's are named.
- Delete everything now deletes the app's diagnostics log too.
- Privacy policy: the diagnostics section is now "Reports you choose to share", and "What stays
  on your phone" lists the diagnostics log. Nothing new is collected and nothing is sent by the
  app.
- Friendlier issue forms that the app can fill in, and a "Reporting a problem or a new TV"
  section in CONTRIBUTING.

## 0.3.1 (2026-10-23)

A small update for F-Droid's inclusion rules. Nothing changes in how the app cleans a TV.

- Where add-ons are offered (Cards and modules, and Done's "Add a card"), each add-on's page now
  says, before you add it, that add-ons are downloaded from their authors' GitHub releases,
  outside any app store, and are not built or checked by F-Droid. Back leaves without
  downloading anything, as before.
- The store description names the app's internet connections: the version from GitHub and
  F-Droid contacts GitHub only when you tap "Check for updates" or choose to browse and add
  add-ons; the Google Play version makes none of its own. The short summary follows F-Droid's
  style.
- The README says how the app is made: with AI coding agents, under the maintainer's review.
- The app's page and privacy policy moved to https://cleanyour.tv/app/android and
  https://cleanyour.tv/app/android/privacy.

## 0.3.0 (2026-10-24)

A Google Play version of the app, F-Droid readiness, and a website with a privacy policy. Every
channel gets the same app, built from the same code and signed with the same key. On the GitHub
build nothing changes in use.

### Google Play
- A Google Play build of the app, for people who would rather install from the Play Store than
  download an APK (Google Play lists it once its review is done). It has the same app ID, version
  and signing key as the GitHub download.
- The Google Play build is updated by Google Play, so it has no "Check for updates". It downloads
  no add-ons (Cards and modules and Done's "Add a card" are not shown), makes no internet request
  of its own, and always keeps the TV's software updaters on: they are listed under "We keep
  these" instead of being a choice in Customise, and Switched off has no Off choice for them. One
  that an earlier GitHub build switched off is listed in Switched off, where it can be put back.
  Everything else is the same.

### F-Droid
- F-Droid can build the app from source and get exactly the APK published on GitHub, so it can
  offer the same signed APK. The home screen launcher and the TV progress screen that the app
  bundles are rebuilt from source too, and still match the versions the app checks before it
  installs them on a TV.

### Website and privacy policy
- The app has a website, https://udhaykumarbala.github.io/cleanyourtv-app/: the download, the three
  steps, the supported TVs and how to install an APK.
- The privacy policy is at https://udhaykumarbala.github.io/cleanyourtv-app/privacy/ (and in
  PRIVACY.md): the app collects no data and has no accounts, analytics, advertising or crash
  reporting; everything it learns about a TV stays on the phone.

### One app, one key
- The GitHub, F-Droid and Google Play builds share the app ID `tv.cleanyour.app`, the version and
  the signing certificate, so an install from one channel can be updated from another and keeps
  what the app saved.
- One release now builds both reproducibly: the APK for GitHub and F-Droid and the bundle for
  Google Play, each built twice and compared byte for byte, and checked for the same permissions
  and, in the Play bundle, no GitHub host and no update check.

## 0.2.0 (2026-10-21)

Launcher 2.5 and 42 more TV lists (131 in all), with stricter safety: the home screen switch is
skipped up front on TVs where it could break casting, Wi-Fi or start-up, nothing that the TV
inputs, accessibility or the remote need is switched off by default, and the app says why when a TV
keeps its own home screen or an app stays on.

### Home screen launcher
- Bundles the Clean Your TV launcher 2.5 (upstream v2.5.0), built from source and signed with this
  project's launcher key. New on the TV: edit the dock from the remote, choose the rows under the
  dock and a wallpaper in Launcher settings, and more; every new launcher option is off by default.
- A TV set up with 0.1.0 is offered "Update the home screen" in Manage. The dock, the look and the
  card answers stay.
- The Home screen page says what happens to a dock changed on the TV: the phone cannot see it, a
  new look keeps it, and saving a different dock from the phone replaces it. A new look now sends
  the saved dock as it is, even when an app in it has gone from the TV, so the TV's own dock edit
  stays; a dock of more than 12 apps saved under Six columns keeps its first 12 in a four-tile look.
- The phone reads the settings keys launcher 2.5 added exactly as the launcher does.
- Never switches off an app that asks for the TV input hardware permission (the layer under the
  HDMI, AV and tuner inputs), even when a profile lists it and also during the home screen switch,
  where a TV's own home screen that asks for it stays on. The run goes on without it, and Done and
  Manage say it was kept because it runs the TV's HDMI and tuner inputs.
- After a look change, the launcher's remote button services come back on TVs that kept them
  unbound before (accessibility is switched off and on again around the list, as upstream does).
  Stopping a run in the middle of that step finishes it first, so the TV never stays without its
  accessibility services.
- When the home screen switch fails, Setup no longer names a TV's own fallback placeholder as
  another home screen app.

### TV lists
- Matches the TV against 131 community tested profiles from 46 brands, up from 89, from
  the upstream lists of launcher v2.5.0: 42 new ones, among them the first Fire OS 8 list (Fire
  TV Stick 4K, 2023), three more Fire TV devices, six more TCL sets, the Google TV Streamer,
  XGIMI MoGo 2 and MoGo 3 Pro, Xiaomi's China sets on PatchWall and HyperOS 3, Hisense and Vidda
  VIDAA sets, the Freebox Player POP, and first lists from AIWA, BYINTEK, Cecotec, Challenger,
  Compac, EKO, FFalcon, JVC, Kogan, Motorola, MTC, Polytron, SHARP, Tele System and Verizon.
- Sets where the home screen cannot be switched safely get the clean-up and keep their own home,
  and the "What we found" page says why: TVs with a vendor home the app does not know (Xiaomi
  PatchWall, VIDAA, OQEE, Verizon); the Kalley 43G200, the Kalley R10G and the PRISM+ Q65 Ultra,
  one family whose firmware brings the setup wizard back at every boot and has left a set stuck at
  start-up, also when no list matches the TV exactly; and Google's own Chromecast with Google TV and
  Google TV Streamer, where the switch would cost casting after every reboot.
- On TVs whose home screen switch needs the setup wizard off, the switch is skipped up front when
  the wizard saved the TV's Wi-Fi or the TV cannot say who did: switching the wizard off would
  forget the Wi-Fi, and left on, it takes over the Home button and can crash the TV (upstream
  #506). Setup does the clean-up and says how to get the new home screen later. A TV without a list
  gets the clean-up only whenever its setup wizard is on, since the switch would leave the wizard on
  with the TV's own home screen off.
- TCL Live, a TV input, is a choice on every TCL list instead of off by default, and the broadcast
  tuner inputs on the Sony BRAVIA AE2 and PRISM+ Q65 Ultra lists are always kept.
- TalkBack, the phone remote service and the remote's usage logger are a choice on every list that
  names them, never off by default, and a test keeps any accessibility, remote or pairing package
  from being off by default again.
- The app has its real icon, a glass TV, in place of the placeholder outline.
- The app takes its version from the installed APK, so Settings, diagnostics and "Check for
  updates" always name the version that runs.
- Corrections from upstream: the onn 4K box keeps Google's ambient mode so the Google Photos
  screensaver works, the Philips 65PUS8102 also switches off its reboot logger, and the TCL G07 and
  Xiaomi MSSP3 lists gained notes from more units. Home screen customizers that a TV service or
  the stock home's Inputs button relies on are now a choice rather than off by default on four
  more TVs.
- When two profiles match a TV equally, the one whose firmware fingerprint is named more exactly
  wins, so lists for neighbouring firmware builds each reach their own TVs.
- Sixteen upstream lists are not shipped, each with its reason in
  `core/spec/upstream-feedback/unconverted.txt`: duplicates of a shipped list, lists with nothing
  the app can match on, and a TCL China set whose network debugging needs a computer after every
  reboot.

## 0.1.0 (2026-10-20)

The first public release.

### Setup
- Finds Android TV, Google TV and Fire TV devices on the Wi-Fi and guides you through switching on
  network debugging with the remote, with steps per TV family.
- Reads the TV and matches it against 89 community tested profiles (27 brands), with a careful
  brand fallback for models nobody has profiled yet.
- Shows what it would switch off, grouped and counted, and what it keeps, before anything runs;
  Customise changes the list, the dock and the look, and shows every command in order.
- "Make it clean": saves a restore point, disables the clutter (never uninstalls), installs the
  Clean Your TV launcher 2.4 with a dock of the apps you use, and shows a progress animation on the
  TV while it works. A watchdog on the TV puts its own launcher back if the phone does not confirm
  the new home screen within 150 seconds.
- Asks for the phone's screen lock once per session before the first change; switches network
  debugging off again at the end unless you keep it on.

### Afterwards
- Manage: put back any switched off app, check for leftovers after a TV software update, change
  the home screen, cards and modules, undo everything from the restore point.
- Save a copy of the restore point as a zip with plain restore scripts that work from any computer
  with adb.
- Optional add-on apps for the TV from a signed list, checked by size, SHA-256 and signer before
  install.
- Settings: check for updates (one request to GitHub, on demand), share redacted diagnostics after
  a preview, licences.

### Under the hood
- No accounts, no analytics; internet only to GitHub and only on your action.
- Reproducible release build: two clean container builds byte identical; CI builds the same
  unsigned APK for every tag so the signed release can be checked against it.
- Signed with the release key, certificate SHA-256
  `eaf7af3867bb29ff4bb038854842c93f42ffe4198a087e611cb18f925201cd65`.
