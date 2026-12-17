#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:?Gradle project path required}"
SRC="$PROJECT/app/src/main/java/com/imam/muttaqeen/v9"
SCREEN="$SRC/feature/laboratory/LabManagementScreen.kt"
PRINT="$SRC/core/printing/LabReportPrinter.kt"
test -s "$SCREEN"
cat > "$PRINT" <<'KOTLIN'
package com.imam.muttaqeen.v9.core.printing

import android.content.Context
import java.util.Locale

data class LabReportLine(
    val testName: String,
    val value: String,
    val unit: String,
    val referenceRange: String,
    val status: String,
    val reviewed: Boolean,
    val reviewerId: Long?,
)

object LabReportPrinter {
    fun print(
        context: Context,
        centerPhone: String,
        patientName: String,
        fileNumber: String,
        patientId: Long,
        orderNumber: String,
        lines: List<LabReportLine>,
    ) {
        require(patientId > 0L && orderNumber.isNotBlank()) { "بيانات المريض أو الطلب غير مكتملة" }
        require(lines.isNotEmpty()) { "لا توجد نتائج لطباعتها" }
        fun esc(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
        val rows = lines.joinToString("") { line ->
            """<tr><td>${esc(line.testName)}</td><td>${esc(line.value)}</td><td>${esc(line.unit)}</td><td>${esc(line.referenceRange)}</td><td>${esc(line.status)}</td><td>${if (line.reviewed) "معتمدة" else "غير معتمدة"}</td><td>${line.reviewerId?.toString() ?: "—"}</td></tr>"""
        }
        val body = """
          <h2 style="text-align:center">تقرير نتائج المختبر</h2>
          <table><tbody>
            <tr><th>اسم المريض</th><td>${esc(patientName)}</td><th>رقم الملف</th><td>${esc(fileNumber)}</td></tr>
            <tr><th>رقم المريض</th><td>$patientId</td><th>رقم الطلب</th><td>${esc(orderNumber)}</td></tr>
          </tbody></table>
          <h3 class="section-title">النتائج</h3>
          <table><thead><tr><th>الفحص</th><th>النتيجة</th><th>الوحدة</th><th>المدى المرجعي</th><th>الحالة</th><th>الاعتماد</th><th>رقم المراجع</th></tr></thead><tbody>$rows</tbody></table>
          <p class="small">تم إنشاء التقرير من سجل المختبر في نظام مركز إمام المتقين الطبي.</p>
        """.trimIndent()
        PrintHelper.printHtml(context, "تقرير مختبر - $orderNumber", PrintHelper.letterheadHtml(centerPhone, body))
    }
}
KOTLIN
python3 - "$SCREEN" <<'PY'
import sys
p=sys.argv[1]
s=open(p,encoding="utf-8").read()
imp="import com.imam.muttaqeen.v9.core.printing.LabReportLine\nimport com.imam.muttaqeen.v9.core.printing.LabReportPrinter\nimport androidx.compose.ui.platform.LocalContext\n"
if "import com.imam.muttaqeen.v9.core.printing.LabReportPrinter" not in s:
    marker="import com.imam.muttaqeen.v9.ServiceLocator\n"
    assert marker in s
    s=s.replace(marker, marker+imp)
if "val context = LocalContext.current" not in s:
    marker="    val sessionManager = remember { SessionManager(ServiceLocator.app) }\n"
    assert marker in s
    s=s.replace(marker, marker+"    val context = LocalContext.current\n")
marker='''                if (selectedOrder != null) {
                    item { Text("عناصر الطلب وإدخال النتائج", style = MaterialTheme.typography.titleMedium) }'''
insert='''                if (selectedOrder != null) {
                    item {
                        PrimaryButton("طباعة تقرير المختبر", onClick = {
                            scope.launch {
                                runCatching {
                                    val orderId = selectedOrder ?: error("اختر طلباً أولاً")
                                    val order = requireNotNull(repository.getOrderById(orderId))
                                    val patient = requireNotNull(ServiceLocator.repositories.patientRepository.getPatientById(order.patientId))
                                    val reportRows = workItems.flatMap { work ->
                                        repository.getResultsForOrderItem(work.item.id).map { result ->
                                            val snapshot = com.imam.muttaqeen.v9.core.workflow.LabReferenceEvaluator.decodeSnapshot(result.notes)
                                            LabReportLine(
                                                testName = work.test.nameAr + " / " + work.test.nameEn,
                                                value = result.numericValue?.toString() ?: result.textValue ?: result.qualitativeValue.orEmpty(),
                                                unit = snapshot?.unit ?: result.unit.orEmpty(),
                                                referenceRange = if (snapshot == null || (snapshot.min == null && snapshot.max == null)) "غير محدد" else "${snapshot.min ?: "—"} – ${snapshot.max ?: "—"}",
                                                status = work.item.status,
                                                reviewed = result.isReviewed,
                                                reviewerId = result.reviewedBy
                                            )
                                        }
                                    }
                                    LabReportPrinter.print(context, "", patient.fullName, patient.fileNumber, patient.id, order.orderNumber, reportRows)
                                }.onFailure { message = "تعذر إنشاء التقرير: ${it.message}" }
                            }
                        }, enabled = results.isNotEmpty())
                    }
                    item { Text("عناصر الطلب وإدخال النتائج", style = MaterialTheme.typography.titleMedium) }'''
assert marker in s
s=s.replace(marker,insert)
open(p,'w',encoding='utf-8').write(s)
PY
grep -q 'LabReportPrinter.print(context' "$SCREEN"
grep -q 'PrintHelper.letterheadHtml' "$PRINT"
grep -q '<html dir="rtl" lang="ar">' "$SRC/core/printing/PrintHelper.kt"
grep -q 'ic_center_logo.jpg' "$SRC/core/printing/PrintHelper.kt"
echo "LAB_REPORT_PRINT_PIPELINE=PASS"
