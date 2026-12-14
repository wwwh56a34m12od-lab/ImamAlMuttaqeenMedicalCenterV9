package com.imam.muttaqeen.v9.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.imam.muttaqeen.v9.data.local.dao.*
import com.imam.muttaqeen.v9.data.local.entity.*

@Database(
    entities = [
        UserEntity::class, RoleEntity::class, PermissionEntity::class,
        RolePermissionEntity::class, UserRoleEntity::class, UserSessionEntity::class, AuditLogEntity::class,
        PatientEntity::class, PatientContactEntity::class, PatientAddressEntity::class,
        PatientAttachmentEntity::class, PatientTagEntity::class,
        VisitEntity::class, VisitVitalsEntity::class, VisitNoteEntity::class, DiagnosisEntity::class,
        PatientAllergyEntity::class, MedicalHistoryEntity::class, TreatmentPlanEntity::class,
        MedicalTermEntity::class, MedicalTermTranslationEntity::class, MedicalTermSynonymEntity::class,
        MedicalTermCategoryEntity::class, DiagnosisEntryEntity::class, MedicalDictionarySourceEntity::class,
        DictionaryUpdateLogEntity::class,
        DepartmentEntity::class, DepartmentVisitEntity::class, ClinicalRecordEntity::class,
        ClinicalObservationEntity::class,
        MaternityRecordEntity::class, PregnancyEntity::class, PregnancyVisitEntity::class,
        DeliveryRecordEntity::class, NewbornRecordEntity::class, DeliveryComplicationEntity::class,
        MaternalFollowupEntity::class,
        LabOrderEntity::class, LabOrderItemEntity::class, LabTestEntity::class, LabResultEntity::class,
        LabReferenceRangeEntity::class, LabResultAttachmentEntity::class,
        LabResultParameterEntity::class, LabResultVerificationEntity::class, ClinicalWorkflowEventEntity::class,
        RadiologyOrderEntity::class, RadiologyExaminationEntity::class, RadiologyReportEntity::class,
        RadiologyImageEntity::class,
        MedicineCategoryEntity::class, MedicineEntity::class, MedicineBatchEntity::class, SupplierEntity::class,
        PrescriptionEntity::class, PrescriptionItemEntity::class, DispensingRecordEntity::class,
        MedicineMovementEntity::class,
        VaccineCatalogEntity::class, VaccineDoseEntity::class, PatientVaccinationEntity::class,
        ChildGrowthRecordEntity::class, ChildHealthRecordEntity::class,
        NutritionAssessmentEntity::class, NutritionPlanEntity::class, CounselingRecordEntity::class,
        HealthEducationRecordEntity::class,
        PurchaseEntity::class, PurchaseItemEntity::class, InventoryEntity::class,
        InventoryMovementEntity::class, StockAdjustmentEntity::class, StockLocationEntity::class,
        SaleEntity::class, SaleItemEntity::class, PatientInvoiceEntity::class, InvoiceItemEntity::class,
        PaymentEntity::class, PaymentAllocationEntity::class, CashAccountEntity::class,
        AccountTransactionEntity::class, ExpenseEntity::class, FinancialPartyEntity::class,
        CreditorEntity::class, DebtorEntity::class, FinancialTransactionEntity::class,
        EmployeeEntity::class, EmployeeAttendanceEntity::class, EmployeePaymentEntity::class,
        EmployeeDocumentEntity::class,
        PrintTemplateEntity::class, PrintJobEntity::class, ReportDefinitionEntity::class, SavedReportEntity::class,
        SyncDeviceEntity::class, SyncBatchEntity::class, SyncRecordEntity::class, SyncConflictEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun patientDao(): PatientDao
    abstract fun visitDao(): VisitDao
    abstract fun medicalDictionaryDao(): MedicalDictionaryDao
    abstract fun departmentDao(): DepartmentDao
    abstract fun maternityDao(): MaternityDao
    abstract fun labDao(): LabDao
    abstract fun clinicalWorkflowDao(): ClinicalWorkflowDao
    abstract fun radiologyDao(): RadiologyDao
    abstract fun pharmacyDao(): PharmacyDao
    abstract fun vaccineDao(): VaccineDao
    abstract fun nutritionDao(): NutritionDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun accountingDao(): AccountingDao
    abstract fun employeeDao(): EmployeeDao
    abstract fun printDao(): PrintDao
    abstract fun reportDao(): ReportDao
    abstract fun syncDao(): SyncDao

    companion object {
        const val DATABASE_NAME = "imam_v9.db"
    }
}
