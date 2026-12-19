package com.imam.muttaqeen.v9.data.local

import android.content.Context
import androidx.room.Room
import com.imam.muttaqeen.v9.core.security.PasswordHasher
import com.imam.muttaqeen.v9.data.local.entity.*
import com.imam.muttaqeen.v9.data.repository.RepositoryFactory
import java.util.UUID

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: AppDatabase = Room.databaseBuilder(
        appContext, AppDatabase::class.java, AppDatabase.DATABASE_NAME
    ).build()

    val repositories: RepositoryFactory = RepositoryFactory(database)

    suspend fun seedDefaults() {
        val userDao = database.userDao()
        // Repair only the missing administrator account. Never reset an existing
        // admin password and never gate administrator creation on the total user count.
        val adminRoleId = userDao.getRoles()
            .firstOrNull { it.name.equals("ADMIN", ignoreCase = true) }
            ?.id
            ?: userDao.insertRole(
                RoleEntity(name = "ADMIN", description = "مدير النظام", isSystem = true)
            )

        val permissionCodes = listOf(
            "dashboard.view", "patients.view", "patients.create", "patients.edit", "patients.delete",
            "visits.view", "visits.create", "diagnosis.view", "diagnosis.create",
            "dictionary.view", "dictionary.edit", "lab.view", "lab.create", "lab.review",
            "radiology.view", "radiology.create", "pharmacy.view", "pharmacy.create",
            "inventory.view", "inventory.create", "accounting.view", "accounting.create",
            "reports.view", "employees.view", "users.manage", "settings.view", "backup.manage",
            "maternity.view", "maternity.create", "vaccines.view", "nutrition.view", "sync.manage",
        )
        val existingPermissions = userDao.getPermissions().associateBy { it.code }
        permissionCodes.forEach { code ->
            val permissionId = existingPermissions[code]?.id
                ?: userDao.insertPermission(
                    PermissionEntity(code = code, nameAr = code, nameEn = code)
                )
            userDao.insertRolePermission(RolePermissionEntity(adminRoleId, permissionId))
        }

        val admin = userDao.getUserByUsername("admin")
        if (admin == null) {
            val adminUser = UserEntity(
                uuid = UUID.randomUUID().toString(),
                username = "admin",
                passwordHash = PasswordHasher.hash("Admin@123"),
                fullName = "مدير النظام",
                roleId = adminRoleId,
                isActive = true,
                mustChangePassword = true,
            )
            val userId = userDao.insertUser(adminUser)
            userDao.insertUserRole(UserRoleEntity(userId, adminRoleId))
        } else {
            // Keep the existing administrator identity and all clinical data. A one-time
            // upgrade reset repairs the advertised bootstrap credential without resetting
            // the password on every launch or overwriting a later user-selected password.
            userDao.insertUserRole(UserRoleEntity(admin.id, adminRoleId))
        }

        val authBootstrap = appContext.getSharedPreferences("v9_auth_bootstrap", Context.MODE_PRIVATE)
        if (!authBootstrap.getBoolean("admin_password_reset_v1_complete", false)) {
            val currentAdmin = userDao.getUserByUsername("admin")
                ?: error("Administrator account was not created")
            userDao.resetUserPassword(
                userId = currentAdmin.id,
                passwordHash = PasswordHasher.hash("Admin@123"),
                mustChangePassword = true,
                updatedAt = System.currentTimeMillis(),
            )
            check(authBootstrap.edit().putBoolean("admin_password_reset_v1_complete", true).commit()) {
                "Could not persist administrator credential migration marker"
            }
        }
        seedStarterMedicalDictionary()
        // Seed lab catalog during startup; the operation is idempotent by test code.
        repositories.labRepository.ensureDefaultTests()
    }

    /**
     * Adds a small offline starter glossary once, without replacing or deleting
     * existing clinical data. Entries are common terminology, not a diagnostic
     * decision-support system and not a substitute for clinician review.
     */
    private suspend fun seedStarterMedicalDictionary() {
        val dao = database.medicalDictionaryDao()
        val version = "v9-starter-1"
        // Continue checking terms even when the version log exists; a prior interrupted seed may be partial.
        val versionAlreadyRecorded = dao.getLatestDictionaryVersion() == version

        val sourceName = "قاموس المصطلحات الطبية الأساسي - V9"
        val sourceId = dao.getSources().firstOrNull { it.name == sourceName }?.id
            ?: dao.insertSource(
                MedicalDictionarySourceEntity(
                    name = sourceName,
                    version = version,
                    license = "قائمة مصطلحات تمهيدية داخل التطبيق؛ يلزم اعتمادها سريرياً قبل الاستخدام المؤسسي"
                )
            )

        val existingCategories = dao.getCategories()
        val categoryIds = mutableMapOf<String, Long>()
        val categories = listOf(
            Triple("عام", "General", "general"),
            Triple("الباطنة", "Internal Medicine", "internal"),
            Triple("الأطفال", "Pediatrics", "pediatrics"),
            Triple("الجلدية", "Dermatology", "dermatology"),
            Triple("النساء والولادة", "Obstetrics and Gynecology", "obgyn"),
        )
        categories.forEach { (ar, en, key) ->
            val existing = existingCategories.firstOrNull { it.nameAr == ar }
            categoryIds[key] = existing?.id ?: dao.insertCategory(
                MedicalTermCategoryEntity(nameAr = ar, nameEn = en)
            )
        }

        val terms = listOf(
            Triple("فقر الدم", "Anemia", "general"),
            Triple("فقر الدم بعوز الحديد", "Iron deficiency anemia", "general"),
            Triple("ارتفاع ضغط الدم", "Hypertension", "internal"),
            Triple("انخفاض ضغط الدم", "Hypotension", "internal"),
            Triple("داء السكري", "Diabetes mellitus", "internal"),
            Triple("الربو", "Asthma", "internal"),
            Triple("الالتهاب الرئوي", "Pneumonia", "internal"),
            Triple("التهاب المعدة والأمعاء الحاد", "Acute gastroenteritis", "internal"),
            Triple("الإسهال", "Diarrhea", "general"),
            Triple("الإمساك", "Constipation", "general"),
            Triple("الحمى", "Fever", "general"),
            Triple("الصداع", "Headache", "general"),
            Triple("الشقيقة", "Migraine", "internal"),
            Triple("التهاب المسالك البولية", "Urinary tract infection", "internal"),
            Triple("عدوى الجهاز التنفسي العلوي", "Upper respiratory tract infection", "internal"),
            Triple("التهاب اللوزتين", "Tonsillitis", "internal"),
            Triple("التهاب البلعوم", "Pharyngitis", "internal"),
            Triple("التهاب الأذن الوسطى", "Otitis media", "pediatrics"),
            Triple("التهاب القصيبات", "Bronchiolitis", "pediatrics"),
            Triple("يرقان حديثي الولادة", "Neonatal jaundice", "pediatrics"),
            Triple("الجفاف", "Dehydration", "general"),
            Triple("سوء التغذية", "Malnutrition", "pediatrics"),
            Triple("السمنة", "Obesity", "general"),
            Triple("التهاب الجلد", "Dermatitis", "dermatology"),
            Triple("الإكزيما", "Eczema", "dermatology"),
            Triple("التهاب الأنف التحسسي", "Allergic rhinitis", "general"),
            Triple("عسر الهضم", "Dyspepsia", "internal"),
            Triple("القرحة الهضمية", "Peptic ulcer disease", "internal"),
            Triple("مرض الارتجاع المعدي المريئي", "Gastroesophageal reflux disease", "internal"),
            Triple("قصور الغدة الدرقية", "Hypothyroidism", "internal"),
            Triple("فرط نشاط الغدة الدرقية", "Hyperthyroidism", "internal"),
            Triple("الحمل", "Pregnancy", "obgyn"),
            Triple("فقر الدم أثناء الحمل", "Anemia in pregnancy", "obgyn"),
            Triple("التهاب المهبل", "Vaginitis", "obgyn"),
            Triple("التهاب عنق الرحم", "Cervicitis", "obgyn"),
            Triple("التهاب الحوض", "Pelvic inflammatory disease", "obgyn"),
            Triple("آلام أسفل الظهر", "Low back pain", "general"),
            Triple("الفصال العظمي", "Osteoarthritis", "general"),
            Triple("التهاب المفاصل الروماتويدي", "Rheumatoid arthritis", "internal"),
            Triple("التهاب الزائدة الدودية الحاد", "Acute appendicitis", "internal"),
            Triple("حصى المرارة", "Cholelithiasis", "internal"),
            Triple("احتباس البول", "Urinary retention", "internal"),
            Triple("التهاب الأذن الخارجية", "Otitis externa", "general"),
            Triple("التهاب الملتحمة", "Conjunctivitis", "general"),
            Triple("القلق", "Anxiety", "general"),
            Triple("الاكتئاب", "Depression", "general"),
        )

        var added = 0
        terms.forEach { (ar, en, categoryKey) ->
            if (dao.findExactTerm(ar).isEmpty() && dao.findExactTerm(en).isEmpty()) {
                dao.insertTerm(
                    MedicalTermEntity(
                        termAr = ar,
                        termEn = en,
                        categoryId = categoryIds[categoryKey],
                        sourceId = sourceId,
                        isApproved = true,
                        dictionaryVersion = version,
                    )
                )
                added++
            }
        }
        if (added > 0 || !versionAlreadyRecorded) {
            dao.insertUpdateLog(
                DictionaryUpdateLogEntity(
                    version = version,
                    sourceId = sourceId,
                    termsAdded = added,
                )
            )
        }
    }
}
