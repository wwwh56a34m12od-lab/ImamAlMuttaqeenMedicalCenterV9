# مراجعة Room V1 ومصفوفة الاختبارات — 2026-12-15

## حدود المراجعة وحماية المرجع

- مرجع V9 الثابت: `repair/v9-2026-12-13-exact-baseline` عند commit `25967ca824acc662182e43fb9547c5fb67350615`.
- بيئة العمل المؤقتة: `temp/v9-room-v1-extract-2026-12-15`، وكان HEAD عند إعداد هذه المراجعة `eb56ae83e0598d35c6ee920ecccb2021c227a81d`.
- مقارنة GitHub عند إعداد المراجعة: الفرع المؤقت متقدم 33 commit عن المرجع، دون commits خلفه؛ commits المؤقتة المعروضة في المقارنة أضافت ملفات CI/Harness فقط.
- لم تُجرَ أي تعديلات على Room entities أو مخطط قاعدة البيانات أو `imam_v9.db` أو التطبيق المثبت #154. هذا الملف توثيق فقط على الفرع المؤقت.

## 1. مصفوفة اختبارات Room V1

مصدر النتيجة: GitHub Actions run `49619637720`، artifact `v9-room-v1-instrumentation-results`، JUnit XML الفعلي.

| # | الاختبار | النتيجة | الاستنتاج المحدود |
|---:|---|---|---|
| 1 | `foreignKeysRestrictAndVisitLabCascadeAreObserved` | PASS | سلوك RESTRICT وCASCADE المختبر فعلياً يعمل في السيناريوهات المحددة. |
| 2 | `schemaAllowsDuplicateLogicalLabRowsAndReplaceDeletesChildren` | PASS | بعض التكرارات المنطقية غير ممنوعة بقيود فريدة؛ وREPLACE قد يؤدي إلى حذف سجلات تابعة وفق FK. |
| 3 | `opensNamedV1DatabaseReportsForeignKeyPragmaAndRoundTripsConverters` | PASS | فتح قاعدة V1 المسماة واختبار LocalDate round-trip نجحا. |
| 4 | `pharmacyDispensingBeyondStockIsRejectedWithoutPartialRecordsOrNegativeBalance` | PASS | تجاوز الرصيد رُفض دون خصم أو سجل صرف جزئي أو رصيد سالب. |
| 5 | `createOrderWithItemsAndCreateFullVisitRollbackOnForeignKeyFailure` | PASS | فشل FK أدى إلى rollback للمعاملتين المختبرتين. |
| 6 | `patientAndVisitReplaceOperationsExposeRestrictAndCascadeEffects` | PASS | آثار REPLACE على قيود وسجلات المريض والزيارة ظهرت كما اختبرها Harness. |
| 7 | `pharmacyDispensingFromExpiredBatchIsRejectedWithoutPartialRecords` | PASS | الدفعة المنتهية رُفض صرفها دون تغيير الرصيد أو إنشاء سجل صرف جزئي. |
| 8 | `repositoryAddResultAndAddResultIfAbsentHaveDifferentDuplicateBehavior` | PASS | `addResult` و`addResultIfAbsent` لهما سلوكان مختلفان كما هو موثق في مخرجات الاختبار. |
| 9 | `pharmacyDispensingWithinAvailableStockUpdatesBatchInventoryAndLedgers` | PASS | صرف 3 وحدات من 20 حدّث الدفعة والمخزون إلى 17 وأنشأ سجلات الصرف والحركة المتوقعة. |

**ملخص JUnit:** 9 tests، 0 failures، 0 errors، 0 skipped، الزمن 6.511 ثانية. سجل Gradle: `BUILD SUCCESSFUL`.

### مخرجات الصيدلية الفعلية

- صرف ضمن الرصيد: `accepted=true`، الدفعة 20→17، المخزون 20→17، المصروف 3، سجل صرف واحد، وحركة صرف دواء واحدة.
- تجاوز الرصيد: `accepted=false`، الدفعة 5→5، المخزون 5→5، المصروف 0، وسجلات الصرف والحركة الصادرة للصرف صفر.
- دفعة منتهية: `accepted=false`، الدفعة 6→6، المخزون 6→6، المصروف 0، وسجلات الصرف والحركة الصادرة للصرف صفر.

### ملاحظة PRAGMA

ظهر في Robolectric على اتصال SupportSQLiteDatabase نفسه: `foreign_keys before=0 after=0`، مع `roomReadVisible=true` و`invalidFkRejected=true`. لذلك لا يجوز اعتبار قيمة PRAGMA وحدها دليلاً على غياب القيود؛ اختبار رفض FK وسلوك القيود مستقل ونجح. يلزم لاحقاً إعادة التحقق في بيئة Android فعلية/اختبار instrumentation قبل استنتاج حالة إعداد الاتصال في التطبيق.

### حدود النجاح

هذا نجاح Harness معزول لا يثبت بناء التطبيق الكامل، ولا صحة كل DAOs أو كل الشاشات والوحدات، ولا سلامة قاعدة الهاتف أو التطبيق المثبت.

## 2. أخطاء مثبتة في مصدر V1 الأصلي

المراجعة هنا على ملفات المصدر الأصلية المستخرجة من الأرشيف `ImamAlMuttaqeenMedicalCenterV9_FULL.zip.zip`، وليست حكماً على كل الملفات أو كل المسارات.

| الأولوية | الملف | المشكلة المثبتة | الأثر |
|---|---|---|---|
| P0 — مانع تجميع محتمل | `data/local/dao/MaternityDao.kt` | الاستعلام الأصلي يطلب `visitDate` من `pregnancy_visits`، بينما `PregnancyVisitEntity` لا يحتوي هذا العمود؛ يحتوي `visitId` ويرتبط بجدول `visits`. | Room لا يستطيع مطابقة العمود، وقد يفشل توليد DAO/التجميع. |
| P0 — مانع تجميع محتمل | `data/local/dao/ReportDao.kt` | الاستعلام الأصلي يعدّ من جدول `deliveries`، بينما كيان الولادة اسمه الفعلي `delivery_records`. | اسم جدول غير موجود في مخطط Room. |
| P0 — تعارض converter | `data/local/TypeConverters.kt` | الدالتان `fromTimestamp(Long?): Long?` و`toTimestamp(Long?): Long?` identity converters لـLong، وLong مدعوم أصلاً من Room. | تحويل زائد/ملتبس قد يسبب تعارضاً في اختيار المحوّل؛ لا حاجة له. |
| P0 — أخطاء ربط التطبيق | `ImamMedicalApp.kt` | يستورد AppDatabase من `core.database` بينما تعريف V1 في `data.local`. كما أن `PasswordHasher` معرف كـobject ويُستدعى في المصدر الأصلي كأنه constructor. | مراجع غير صحيحة/استدعاء Kotlin غير صالح. |
| P1 — تهيئة خدمة | `ImamMedicalApp.kt` | المصدر الأصلي لا يستدعي `ServiceLocator.init(this)` في `onCreate()`. | الوصول إلى ServiceLocator قبل التهيئة قد يفشل وقت التشغيل. |
| P1 — فهارس FK | `data/local/entity/UserEntities.kt` | `role_permissions` مفتاحه المركب (roleId, permissionId)، ولا يوجد index مستقل على permissionId. و`user_roles` مفتاحه المركب (userId, roleId)، ولا يوجد index مستقل على roleId. | تحذيرات Room عن فهارس أعمدة FK غير المغطاة ببادئة المفتاح المركب؛ قد تزيد كلفة عمليات الحذف/التحديث والربط. |

### توضيح بشأن فهارس الجداول الوسيطة

المفتاح الأساسي المركب يفيد الفهرسة وفق ترتيب أعمدته: يغطي roleId في `role_permissions` وuserId في `user_roles` كبادئة، لكنه لا يغطي permissionId أو roleId كعمود منفرد في الجدولين. إضافة الفهارس قرار مخطط ويحتاج مقارنة schema/migration؛ لم تُضف هنا.

## 3. مقارنة نسخ repair-patches الموجودة في الفرع المؤقت

تمت قراءة نسخ الملفات التالية في `repair-patches/` على الفرع المؤقت، وهي تختلف عن الملفات الأصلية في الأرشيف:

- `repair-patches/MaternityDao.kt`: يستخدم JOIN بين `pregnancy_visits` و`visits` ويرتب حسب `visits.visitDate` بدلاً من طلب عمود غير موجود من جدول pregnancy_visits.
- `repair-patches/ReportDao.kt`: يستخدم `delivery_records` بدلاً من `deliveries`.
- `repair-patches/TypeConverters.kt`: يزيل identity converters لـLong ويحتفظ بتحويل LocalDate وLocalDateTime.
- `repair-patches/ImamMedicalApp.kt`: يستورد AppDatabase من `data.local`، يستدعي `ServiceLocator.init(this)`، ويعيد الوصول إلى PasswordHasher كـobject.

هذه مقارنة مصدرية فقط: وجود نسخ مصححة في مجلد repair-patches لا يعني أنها دُمجت في ملفات التطبيق الأصلية أو أن التطبيق الكامل اجتاز البناء. لم تُنسخ هذه الملفات إلى التطبيق في هذه المراجعة.

## 4. نتيجة بناء التطبيق الكامل

في محاولة build منفصلة سابقة، توقف البناء عند معالجة الموارد في `values-en.xml` قبل الوصول إلى تجميع Kotlin. لذلك لا يُعد ذلك التشغيل دليلاً على نجاح أو فشل تجميع Kotlin لهذه الأخطاء؛ لكنه يعني أن بناء التطبيق الكامل لم يكتمل في تلك المحاولة. يجب إعادة build بعد إصلاح الموارد/إعدادها، ثم معالجة أخطاء Room/Kotlin على التوالي.

## 5. ترتيب المعالجة المقترح — دون تنفيذ تغييرات الآن

1. إصلاح موارد البناء التي تمنع Gradle من الوصول إلى Kotlin، مع توثيق سبب كل فشل.
2. اعتماد/مراجعة نسخ التصحيح الأربعة أعلاه في بيئة مؤقتة ثم تشغيل Room/KSP أو KAPT حسب إعداد المشروع الأصلي، دون تعديل المخطط.
3. إعادة بناء التطبيق الكامل وفحص جميع رسائل Room compile وKotlin، لا الاكتفاء باختبارات Harness.
4. معالجة تحذيرات فهارس FK في اقتراح منفصل؛ لا تضاف فهارس ولا يتغير schema قبل مقارنة schema export وتحديد أثرها على أي قاعدة قائمة.
5. إجراء اختبار PRAGMA/FK على Android instrumentation حقيقي أو جهاز اختبار منفصل، دون استخدام التطبيق #154 أو قاعدة بياناته.
6. بعد اكتمال جرد الأخطاء والاختبارات فقط، يُرفع قرار مستقل بشأن Room V2 أو أي migration.

## 6. ما لم يُنفذ

- لم يتم تعديل أي Entity أو DAO أصلي أو AppDatabase أو schema.
- لم يتم إنشاء أو تطبيق Room V2 أو migration.
- لم يتم فتح/تعديل/استبدال `imam_v9.db`.
- لم يتم تثبيت أو تحديث أو تشغيل أي شيء على التطبيق #154.
- لم يتم تعديل الفرع المرجعي `repair/v9-2026-12-13-exact-baseline`.
