# Privacy policy — Mi5G TV

Mi5G TV (the Android app, package `com.midroid.mi5gtv`) is published as open source by
@midroid5G at [github.com/al3nkboot/mi5g-tv](https://github.com/al3nkboot/mi5g-tv). It is
based on the upstream [Clean Your TV](https://github.com/Gathin23/cleanyourtv) project and
its community phone app; that project is credited as the source, and this policy describes
Mi5G TV itself.

Effective date: 2026-12-17.

## The short version

- The app does not collect your data. It has no accounts, no analytics, no advertising and no
  crash reporting service.
- Nothing about you, your phone or your TV is sent to us. We run no server for this app, so
  we could not receive it if it were.
- Everything the app learns about your TV stays on your phone, except the connections listed
  below, which happen only when you use the feature that needs them.

## What the app talks to

**Your TV, on your home network.** To clean your TV the app connects to the TV you pick, over
your Wi-Fi, using Android's debugging connection (ADB, port 5555), and it listens for TVs
announcing themselves on the network (mDNS) so it can find yours. This traffic stays inside
your home network. The app reads the list of apps and the model of your TV, and it changes
settings and apps on the TV when you tell it to.

**GitHub, only in the full (GitHub/F-Droid) version, and only when you ask.** That version
contacts GitHub only when you use a feature that needs it: "Check for updates" makes one
request for the latest Mi5G TV release, opening Cards and modules fetches the signed list of
add-ons, and an optional add-on downloads from its GitHub release when you add it. Tapping
Install for Open Shelf (an external optional app) makes the phone download that APK from
github.com. GitHub sees the usual details of any web request (your IP address, for example)
under [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
The app sends no identifier of its own. A normal clean-up makes no internet request at all.

**The Google Play version makes no internet requests to GitHub.** It has no update check and
no add-on downloads, because Google Play updates the app. A normal clean-up needs the
internet for nothing.

The app has no other internet connections: no advertising networks, analytics or tracking
services.

## What stays on your phone

- **The key your TV trusts.** The first time you connect, the app makes a key that the TV
  remembers as "this phone". It lives in the Android Keystore on your phone and never leaves it.
- **Restore points.** Before the first change the app saves a note of what your TV looked like,
  so everything can be put back. It stays on your phone. It leaves your phone only if you
  choose "Save a copy" and send the file somewhere yourself.
- **Your choices**, such as the dock and the look you picked, and the TVs you have set up.
- **The app's diagnostics log.** A plain text record of what the app did (connecting, reading
  the TV, each step and how it went), with network addresses, serial numbers, keys and pairing
  codes removed. It stays on your phone. "Delete everything" in the app's Settings deletes it,
  and so does clearing the app's storage. It leaves your phone only if you share a report.

You can delete all of this at any time from the app's Settings, or by clearing the app's
storage or uninstalling it in Android's settings.

## Reports you choose to share

"Report a problem" and "Help add this TV" are off until you use them, and the app sends
nothing by itself. Each one shows you the whole report first, as plain text, and then does
only what you tap:

- **Share** opens Android's share sheet and you pick where it goes (a message, an email, a note).
- **Open GitHub** (or **Copy and open GitHub**) copies the report to your phone's clipboard and
  opens the GitHub form for it in your browser, at
  [github.com/al3nkboot/mi5g-tv/issues](https://github.com/al3nkboot/mi5g-tv/issues). When the
  report is short enough, it is also part of the form's link, so the form opens with it filled
  in; your browser sends that link to GitHub when it opens the page, and may keep it in its
  history. The app makes no request itself, and nothing is posted until you post the form. A
  GitHub issue is public.

Or you close the screen and nothing happens. "Report a problem" holds the app's own log with
network addresses, serial numbers, keys and pairing codes removed, and a short summary of the
TV. The log can name the apps the app switched off or tried to switch off or back on, which
can include an app you picked yourself in Customise. "Help add this TV" holds the TV's brand,
model, Android version and build, how the app matched it, and the apps the TV came with. In
that report and in the summary, apps you installed yourself are only counted, never named, and
that includes a home screen app you installed. Both name the app version and your phone's
model and Android version. Neither has the TV's serial number, its name or room, your network
addresses or your Wi-Fi name. This is the same in the Google Play version.

## Permissions

The app asks Android for: internet and network state (to reach the TV and, in the full
version, GitHub), Wi-Fi multicast (to find the TV), a foreground service while it works on
the TV, notifications (to tell you when it is done), and your screen lock (confirmed once
before the first change, so a stranger holding your unlocked phone cannot change your TV). It
does not ask for location, contacts, camera, microphone, photos or storage.

## Children

The app is made for adults who set up their own or their family's TV. It does not knowingly
collect anything from anyone, children included.

## Changes to this policy

If the app ever starts to collect or send data, this page changes first and the change is
noted in the [changelog](CHANGELOG.md). The history of this file is public in the repository.

## Contact

Questions or concerns: [open an issue](https://github.com/al3nkboot/mi5g-tv/issues) on
GitHub. For a security problem, please follow [SECURITY.md](SECURITY.md) instead.

---

<div dir="rtl">

# سياسة الخصوصية

تطبيق Mi5G TV منشور كمصدر مفتوح من الناشر @midroid5G، وهو مبني على مشروع Clean Your TV الأصلي وتطبيق هاتفه المجتمعي، ويُذكر ذلك المشروع هنا كإشارة للمصدر فقط، وهذه السياسة تصف تطبيق Mi5G TV نفسه.

تاريخ السريان: 2026-12-17.

## باختصار

- التطبيق لا يجمع بياناتك، فلا حسابات ولا تحليلات ولا إعلانات ولا خدمة تقارير أعطال.
- لا يُرسل إلينا أي شيء عنك أو عن هاتفك أو تلفازك، فلا نشغّل أي خادم لهذا التطبيق.
- كل ما يعرفه التطبيق عن تلفازك يبقى على هاتفك، عدا الاتصالات المذكورة أدناه، وهي لا تحدث إلا عند استخدامك الميزة التي تحتاجها.

## بماذا يتصل التطبيق

**تلفازك على شبكة منزلك.** لتنظيف التلفاز يتصل التطبيق بالتلفاز الذي تختاره عبر شبكتك اللاسلكية باستخدام اتصال تصحيح أندرويد، ويستمع لإعلانات التلفزيونات على الشبكة ليجد تلفازك. هذه الحركة تبقى داخل شبكة منزلك. يقرأ التطبيق قائمة تطبيقات التلفاز وطرازه، ويغيّر الإعدادات والتطبيقات على التلفاز عندما تطلب منه ذلك.

**GitHub في النسخة الكاملة فقط وعند طلبك فقط.** تتصل تلك النسخة بـ GitHub فقط عند استخدام ميزة تحتاجه: التحقق من التحديثات يطلب أحدث إصدار مرة واحدة، وفتح البطاقات والإضافات يجلب قائمة الإضافات الموقعة، والإضافة الاختيارية تُنزَّل من إصدارها عند إضافتها. والضغط على تثبيت Open Shelf، وهو تطبيق خارجي اختياري، يجعل الهاتف ينزّل ملفه من github.com. ويرى GitHub التفاصيل المعتادة لأي طلب ويب، مثل عنوان IP الخاص بك، وفق سياسة خصوصيته. ولا يرسل التطبيق أي معرّف خاص به. والتنظيف العادي لا يرسل أي طلب إنترنت أصلًا.

**نسخة Google Play لا ترسل أي طلبات إلى GitHub.** فلا تحقق من تحديثات ولا تنزيل إضافات، لأن Google Play يحدّث التطبيق. والتنظيف العادي لا يحتاج الإنترنت لشيء.

وليس للتطبيق أي اتصالات إنترنت أخرى: لا شبكات إعلانات ولا تحليلات ولا خدمات تتبع.

## ما يبقى على هاتفك

- **المفتاح الذي يثق به تلفازك.** عند أول اتصال يصنع التطبيق مفتاحًا يتذكره التلفاز بوصفه هذا الهاتف، ويعيش في مخزن مفاتيح أندرويد على هاتفك ولا يغادره أبدًا.
- **نقاط الاستعادة.** قبل أول تغيير يحفظ التطبيق وصفًا لحالة تلفازك حتى يمكن إرجاع كل شيء، ويبقى على هاتفك، ولا يغادره إلا إذا اخترت حفظ نسخة وأرسلت الملف بنفسك.
- **اختياراتك** مثل الشريط والمظهر الذي اخترته والتلفزيونات التي أعددتها.
- **سجل تشخيص التطبيق.** سجل نصي لما فعله التطبيق، بعد حذف عناوين الشبكة والأرقام التسلسلية والمفاتيح ورموز الاقتران. يبقى على هاتفك، ويحذفه خيار حذف كل شيء في إعدادات التطبيق أو مسح تخزينه، ولا يغادر هاتفك إلا إذا شاركت تقريرًا.

ويمكنك حذف كل ذلك في أي وقت من إعدادات التطبيق أو بمسح تخزينه أو إلغاء تثبيته من إعدادات أندرويد.

## التقارير التي تختار مشاركتها

خيارا الإبلاغ عن مشكلة والمساعدة في إضافة هذا التلفاز متوقفان حتى تستخدمهما، والتطبيق لا يرسل شيئًا من نفسه. كل منهما يعرض التقرير كاملًا أولًا كنص عادي، ثم يفعل فقط ما تضغطه:

- **مشاركة** تفتح قائمة مشاركة أندرويد وتختار أنت وجهته.
- **فتح GitHub** ينسخ التقرير إلى حافظة هاتفك ويفتح نموذجه في متصفحك على صفحة بلاغات المستودع. وإذا كان التقرير قصيرًا بما يكفي صار جزءًا من رابط النموذج فيفتح معبأً، ومتصفحك يرسل ذلك الرابط إلى GitHub عند فتح الصفحة وقد يحتفظ به في سجله. والتطبيق نفسه لا يرسل أي طلب، ولا يُنشر شيء حتى تنشر النموذج بنفسك، وبلاغ GitHub علني.

أو تغلق الشاشة فلا يحدث شيء. تقرير المشكلة يحمل سجل التطبيق بعد حذف عناوين الشبكة والأرقام التسلسلية والمفاتيح ورموز الاقتران، وملخصًا قصيرًا للتلفاز، وقد يسمي التطبيقات التي عطّلها التطبيق أو حاول تعطيلها أو إعادة تفعيلها. وتقرير إضافة التلفاز يحمل علامة التلفاز وطرازه وإصدار أندرويد ورقم البناء وكيف طابقه التطبيق والتطبيقات التي جاء بها. والتطبيقات التي ثبّتها بنفسك تُعدّ فقط ولا تُسمى أبدًا. وكلا التقريرين يذكر إصدار التطبيق وطراز هاتفك وإصدار أندرويد عليه، ولا يحمل أي منهما الرقم التسلسلي للتلفاز أو اسمه أو غرفته أو عناوين شبكتك أو اسم شبكتك اللاسلكية. وهذا نفسه في نسخة Google Play.

## الأذونات

يطلب التطبيق من أندرويد: الإنترنت وحالة الشبكة للوصول إلى التلفاز وإلى GitHub في النسخة الكاملة، والبث المتعدد عبر الشبكة اللاسلكية لإيجاد التلفاز، وخدمة أمامية أثناء عمله على التلفاز، والإشعارات لإخبارك عند الانتهاء، وقفل شاشتك مرة واحدة قبل أول تغيير حتى لا يغيّر غريب يمسك هاتفك المفتوح تلفازك. ولا يطلب الموقع أو جهات الاتصال أو الكاميرا أو الميكروفون أو الصور أو التخزين.

## الأطفال

التطبيق مصنوع للبالغين الذين يعدّون تلفازهم أو تلفاز عائلتهم، ولا يجمع عن قصد أي شيء من أي أحد، بمن فيهم الأطفال.

## تغييرات هذه السياسة

إذا بدأ التطبيق يومًا يجمع أو يرسل بيانات، تتغير هذه الصفحة أولًا ويُذكر التغيير في سجل التغييرات، وسجل هذا الملف علني في المستودع.

## التواصل

للأسئلة أو الملاحظات افتح بلاغًا في مستودع المشروع على GitHub، ولمشكلة أمنية اتبع ملف SECURITY.md بدلًا من ذلك.

</div>
