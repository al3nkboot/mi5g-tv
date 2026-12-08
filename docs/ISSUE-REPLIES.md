<div dir="rtl">

# مسودات ردود على البلاغات المفتوحة — 2.7.0

هذه مسودات فقط: لا شيء منها نُشر. صاحب الحساب يراجعها ويقرر النشر، ويُنشر بعد إصدار 2.7.0 لأن الرد يذكرها.

الحالة في كل بلاغ بعد 2.7.0 مذكورة في الجدول، ثم مسودة عربية ومسودة إنجليزية قصيرة لكل واحد.
الأرقام: 28 بلاغاً مفتوحاً، أُضيفت ملفات تعريف لسبعة أجهزة، ووسّع ملف جهاز واحد ليغطي تحديثه.

| البلاغ | النوع | ما يحدث في 2.7.0 |
| --- | --- | --- |
| #1 MiTV-AYFR0 | دعم جهاز | ملف تعريف للنسخة 11، ومعرّف الجهاز صار معروفاً |
| #2 oboni AI PONT | دعم جهاز | يحتاج تقريراً من 2.7.0 |
| #3 TCL BeyondTV | مشكلة | الخطة لا تُرفض، ويظهر خيار المتابعة |
| #4 Nokia 8000 | دعم جهاز | يحتاج مسار التعطيل البديل، لم يُشحن |
| #5 MECOOL LEAP-S1 | مشكلة | ملف تعريف محافظ جديد |
| #7 DQ08 | دعم جهاز | يحتاج تقريراً من 2.7.0 |
| #8 Sony BRAVIA UR3 | دعم جهاز | يحتاج تقريراً من 2.7.0 |
| #14 Rockchip X88pro | دعم جهاز | يحتاج تقريراً من 2.7.0 |
| #15 ADT-3 | دعم جهاز | جهاز تطوير، يحتاج تقريراً |
| #16 Haier MatrixTV EE | دعم جهاز | مجموعة الماركة تعمل، يحتاج تقريراً |
| #17 Ooredoo SKW | دعم جهاز | وصل بلا بيانات، يحتاج تقريراً |
| #18 Pixel 10 Pro XL | دعم جهاز | هاتف لا تلفاز |
| #19 Haier DVB | دعم جهاز | مكرر مع #40 |
| #21 My Android TV | دعم جهاز | يحتاج تقريراً من 2.7.0 |
| #22 MediaTek AndroidTV | دعم جهاز | مكرر مع #51 |
| #23 MiTV-MOQ0 | مشكلة | قيد المعالجة في البند التالي |
| #24 HiDPT AndroidTV | دعم جهاز | يحتاج تقريراً من 2.7.0 |
| #25 waipu.tv Box | دعم جهاز | ملف تعريف محافظ جديد |
| #27 HiDPT SMART_TV | دعم جهاز | ملف تعريف محافظ جديد |
| #32 MECOOL 4K | دعم جهاز | يحتاج تقريراً، الجهاز نفسه في #33 |
| #33 Strong 4K | دعم جهاز | يحتاج تقريراً، الجهاز نفسه في #32 |
| #36 ALHAFIDH ATV R2 | دعم جهاز | ملف تعريف لشريحة النوكيا نفسها |
| #37 globe_ATV | دعم جهاز | وصل بلا بيانات، يحتاج تقريراً |
| #40 Haier DVB | دعم جهاز | مكرر مع #19 |
| #44 Xiaomi MIBOX4 | دعم جهاز | ملف تعريف لتحديث أندرويد 12 |
| #46 Amazon AFTGAZL | دعم جهاز | يحتاج قائمة فاير أو أس، لم تُشحن |
| #48 تابع المشاهدة | ميزة | مخططة، عمل كبير |
| #51 MediaTek AndroidTV | دعم جهاز | مكرر مع #22 |

</div>

## Drafts

### #1 — Xiaomi MiTV-AYFR0
AR: شكراً على التقرير. التلفاز صار معروفاً باسمه في 2.7.0، والقائمة المستخدمة هي قائمة أندرويد 11 لأن تقريرك على الإصدار 11. جرّب النسخة الجديدة وأرسل تقريراً إن ظهر أي شيء غريب.
EN: Thanks for the report. Your stick is now recognised by name in 2.7.0, using the Android 11 list because that is the firmware in your report. Please try the new build and send a report if anything looks wrong.

### #2 — oboni AI PONT
AR: شكراً. لم يصل تقرير من التلفاز نفسه بعد، فأرسل تقريراً من النسخة 2.7.0 وسنضيف ملف تعريف له.
EN: Thanks. We have no report from the set itself yet; send one from 2.7.0 and a profile will be added.

### #3 — TCL BeyondTV
AR: صار هذا مصلحاً. عندما تكون الشاشة الرئيسية قد تغيّرت، لا تُرفض الخطة كاملة: التنظيف يكمل، وتظهر ملاحظة تشرح الحالة، وخيار لتثبيت الشاشة الجديدة إن أردت. الحالة مغطّاة باختبار دائم باسم هذا البلاغ.
EN: Fixed. When the home screen has already changed, the plan is no longer refused: the clean-up runs, a note explains it, and installing the new home is your choice. A test named after this report pins it.

### #4 — Nokia Streaming Box 8000
AR: شكراً. هذا الصندوق يرفض أوامر التعطيل من النظام، فالقائمة الخاصة به تعتمد على إيقاف التطبيقات مؤقتاً، وهذا المسار ليس في التطبيق بعد. لن نضيف ملفاً يَعِد بشيء لا ينفّذه الجهاز.
EN: Thanks. This box refuses the system's disable commands, so its list suspends apps instead, and the app has no suspend path yet. No profile will be added until it can actually run there.

### #5 — MECOOL LEAP-S1
AR: شكراً على التقرير. صار للجهاز ملف تعريف في 2.7.0، لكنه يعطّل فقط تطبيقات جوجل المعروفة على كل تلفاز، لأن التقرير لم يسرد تطبيقات الجهاز. أرسل قائمة التطبيقات من النسخة الجديدة ونوسّعها.
EN: Thanks. The box now has a profile in 2.7.0, but it only switches off Google packages every Android TV carries, because the report listed no packages. Send the package list from the new build and it can grow.

### #7 — Android DQ08
AR: شكراً. نحتاج تقريراً من النسخة 2.7.0 لنعرف الطراز والشريحة وإصدار أندرويد.
EN: Thanks. We need a report from 2.7.0 to know the model, chipset and Android version.

### #8 — Sony BRAVIA 4K UR3
AR: شكراً. سوني لها قوائم موجودة لكن هذه السلسلة تحتاج تقريراً يحدد إصدار النظام والطراز بدقة.
EN: Thanks. Sony has lists already, but this range needs a report pinning the model and Android version.

### #14 — Rockchip X88pro10
AR: شكراً. أرسل تقريراً من 2.7.0 مع قائمة التطبيقات، فهذه الصناديق تختلف كثيراً بين نسخ البرنامج.
EN: Thanks. Send a report from 2.7.0 with the package list; these boxes differ a lot between firmwares.

### #15 — ADT-3
AR: شكراً. هذا جهاز تطوير من جوجل وقائمة تطبيقاته شبه فارغة، فأرسل تقريراً ونرى إن كان يستحق ملفاً.
EN: Thanks. This is Google's developer device and has almost nothing to remove; send a report and we will see.

### #16 — Haier MatrixTV EE
AR: شكراً. تلفازك يُعامل حالياً بقائمة ماركة هاير العامة. أرسل تقريراً من 2.7.0 لنبني ملفاً خاصاً بالطراز.
EN: Thanks. Your set currently uses Haier's brand-wide list. A report from 2.7.0 lets us build a model-specific profile.

### #17 — Ooredoo SKW-HP44J-OTV
AR: شكراً. وصل البلاغ بدون بيانات التلفاز. افتح التطبيق وأرسل التقرير من داخله.
EN: Thanks. The report arrived without the TV's details. Open the app and send the report from inside it.

### #18 — google Pixel 10 Pro XL
AR: شكراً. هذا هاتف لا تلفاز، والقوائم هنا لأجهزة التلفاز فقط.
EN: Thanks. This is a phone, not a TV; these lists are for TV devices only.

### #19 — Haier Android TV DVB
AR: شكراً. هذا مكرر مع البلاغ رقم 40، ونكمل النقاش هناك.
EN: Thanks. This duplicates #40, so the discussion continues there.

### #21 — My Android TV
AR: شكراً. الاسم في التقرير عام جداً، فأرسل تقريراً كاملاً من 2.7.0 لنعرف الطراز الحقيقي.
EN: Thanks. The name in the report is too generic; send a full report from 2.7.0 so we can identify the model.

### #22 — MediaTek AndroidTV
AR: شكراً. هذا مكرر مع البلاغ رقم 51.
EN: Thanks. This duplicates #51.

### #23 — Xiaomi MiTV-MOQ0
AR: شكراً على التفصيل. نعمل على مسار الاستعادة والاتجاه لهذا الطراز، وسنكتب هنا عند جهوزية نسخة للتجربة.
EN: Thanks for the detail. The restore path and the orientation are being worked on for this model; this thread gets a note when a build is ready to try.

### #24 — HiDPT AndroidTV
AR: شكراً. أضفنا ملفاً لطراز SMART_TV من بلاغ آخر؛ أرسل تقريراً لنعرف إن كان جهازك نفسه.
EN: Thanks. A profile was added for the SMART_TV model from another report; send a report so we can tell if yours is the same.

### #25 — waipu.tv Box
AR: شكراً. صار للصندوق ملف تعريف في 2.7.0 بتطبيقات جوجل المشتركة فقط. أرسل قائمة التطبيقات لنضيف الخاصة بوايبو.
EN: Thanks. The box has a profile in 2.7.0 with Google's shared packages only. Send the package list and waipu's own apps can be added.

### #27 — HiDPT SMART_TV
AR: شكراً. صار للطراز ملف تعريف في 2.7.0، وشاشتك الرئيسية الأصلية لا تُعطَّل أبداً.
EN: Thanks. The model has a profile in 2.7.0, and its own home screen is never switched off.

### #32 — MECOOL 4K Android TV Box
AR: شكراً. نفس بصمة الجهاز وردت في البلاغ 33، فأرسل تقريراً من 2.7.0 لتأكيد الطراز.
EN: Thanks. The same device codename appears in #33; a report from 2.7.0 confirms the model.

### #33 — Strong 4K Android TV Box
AR: شكراً. نفس بصمة الجهاز وردت في البلاغ 32، فأرسل تقريراً من 2.7.0.
EN: Thanks. The same device codename appears in #32; send a report from 2.7.0.

### #36 — ALHAFIDH ATV R2
AR: شكراً. جهازك يستخدم نفس لوحة وبرنامج نوكيا آر 2، فأضفنا له ملفاً في 2.7.0 بالقائمة المجرّبة على تلك اللوحة.
EN: Thanks. Your set runs the same board and firmware as the Nokia ATV R2, so 2.7.0 gives it that tested list.

### #37 — globe_ATV globe
AR: شكراً. وصل البلاغ بلا بيانات؛ أرسل التقرير من داخل التطبيق.
EN: Thanks. The report has no details; send it from inside the app.

### #40 — Haier Android TV DVB
AR: شكراً. هذا مكرر مع البلاغ 19، ونكمل هناك.
EN: Thanks. This duplicates #19; the discussion continues there.

### #44 — Xiaomi MIBOX4
AR: شكراً. كان الملف يقبل الإصدار 9 فقط. صار هناك ملف لتحديث أندرويد 12 في 2.7.0، فيُعرف الصندوق على الإصدارين.
EN: Thanks. The profile only accepted Android 9. 2.7.0 adds one for the Android 12 update, so the box is recognised on both.

### #46 — Amazon AFTGAZL
AR: شكراً. فاير أو أس يحتاج قائمة خاصة به، والتطبيق حالياً يكتفي بقائمة ماركة أمازون ولا يغيّر الشاشة الرئيسية على فاير أو أس. لم نضف قائمة لم نجرّبها على جهازك.
EN: Thanks. Fire OS needs its own list; today the app uses Amazon's brand list and never takes over Home on Fire OS. No list was added that has not been tried on your device.

### #48 — تابع المشاهدة
AR: شكراً على الاقتراح. هذه ميزة كبيرة ومخططة، وستُذكر هنا عند بدء العمل عليها.
EN: Thanks for the suggestion. This is a large feature and is planned; this thread gets a note when work starts.

### #51 — MediaTek AndroidTV
AR: شكراً. هذا مكرر مع البلاغ 22.
EN: Thanks. This duplicates #22.
