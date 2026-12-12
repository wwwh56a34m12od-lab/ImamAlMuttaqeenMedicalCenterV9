package com.imam.muttaqeen.v9.feature.maternity

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaternityScreen(patientId: Long, onBack: () -> Unit) {
 val repo=ServiceLocator.repositories.maternityRepository
 val pregnancies by repo.observePregnancies(patientId).collectAsState(initial=emptyList())
 val deliveries by repo.observeDeliveries(patientId).collectAsState(initial=emptyList())
 val scope= rememberCoroutineScope()
 var gravida by remember{mutableStateOf("")}; var para by remember{mutableStateOf("")}; var abortus by remember{mutableStateOf("")}
 var blood by remember{mutableStateOf("")}; var rh by remember{mutableStateOf("")}; var notes by remember{mutableStateOf("")}
 var pregnancyNotes by remember{mutableStateOf("")}; var deliveryType by remember{mutableStateOf("normal")}
 var place by remember{mutableStateOf("")}; var deliveryNotes by remember{mutableStateOf("")}
 var message by remember{mutableStateOf<String?>(null)}; var busy by remember{mutableStateOf(false)}
 MedicalScaffold(title="الأمومة والحمل والولادة",onBack=onBack) {
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
   Text("التاريخ التوليدي",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(gravida,{gravida=it},label={Text("عدد مرات الحمل")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(para,{para=it},label={Text("عدد الولادات")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(abortus,{abortus=it},label={Text("عدد الإجهاضات")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(blood,{blood=it},label={Text("فصيلة الدم")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(rh,{rh=it},label={Text("عامل Rh")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(notes,{notes=it},label={Text("ملاحظات")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy,onClick={scope.launch{busy=true;runCatching{repo.saveMaternityRecord(MaternityRecordEntity(patientId=patientId,gravida=gravida.toIntOrNull(),para=para.toIntOrNull(),abortus=abortus.toIntOrNull(),bloodGroup=blood.ifBlank{null},rhFactor=rh.ifBlank{null},notes=notes.ifBlank{null}))}.onSuccess{message="تم حفظ التاريخ التوليدي."}.onFailure{message="تعذر الحفظ: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ التاريخ التوليدي")}
   HorizontalDivider(); Text("سجل حمل جديد",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(pregnancyNotes,{pregnancyNotes=it},label={Text("ملاحظات الحمل")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy,onClick={scope.launch{busy=true;runCatching{repo.addPregnancy(PregnancyEntity(patientId=patientId,startDate=System.currentTimeMillis(),notes=pregnancyNotes.ifBlank{null}))}.onSuccess{message="تم تسجيل الحمل رقم $it";pregnancyNotes=""}.onFailure{message="تعذر التسجيل: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("بدء سجل حمل بتاريخ اليوم")}
   pregnancies.forEach{p->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text("حمل #${p.id} — ${p.status}");Text(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(p.startDate)));p.notes?.let{Text(it)}}}}
   HorizontalDivider(); Text("تسجيل الولادة",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(deliveryType,{deliveryType=it},label={Text("نوع الولادة: normal / c_section / assisted")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(place,{place=it},label={Text("مكان الولادة")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(deliveryNotes,{deliveryNotes=it},label={Text("ملاحظات")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy&&deliveryType.isNotBlank(),onClick={scope.launch{busy=true;runCatching{repo.addDelivery(DeliveryRecordEntity(patientId=patientId,deliveryDate=System.currentTimeMillis(),deliveryType=deliveryType.trim(),place=place.ifBlank{null},notes=deliveryNotes.ifBlank{null}))}.onSuccess{message="تم حفظ سجل الولادة رقم $it";deliveryNotes=""}.onFailure{message="تعذر حفظ الولادة: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ الولادة")}
   deliveries.forEach{d->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text("ولادة #${d.id} — ${d.deliveryType}");Text(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(d.deliveryDate)));d.place?.let{Text(it)};d.notes?.let{Text(it)}}}}
   message?.let{Text(it,color=MaterialTheme.colorScheme.primary)}
   Text("يُسجل هذا النموذج البيانات المدخلة ولا يستنتج تشخيصاً أو عمر حمل طبياً. استكمل فحوص الحمل والمتابعات وربط الولادة بالحمل في خطوات سريرية موثقة.",style=MaterialTheme.typography.bodySmall)
  }
 }
}