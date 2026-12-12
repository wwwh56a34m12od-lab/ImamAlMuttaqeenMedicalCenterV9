package com.imam.muttaqeen.v9.feature.vaccines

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
fun VaccinesScreen(patientId:Long,onBack:()->Unit){
 val repo=ServiceLocator.repositories.vaccineRepository
 val vaccines by repo.observeVaccines().collectAsState(initial=emptyList())
 val given by repo.observeVaccinations(patientId).collectAsState(initial=emptyList())
 val growth by repo.observeGrowthRecords(patientId).collectAsState(initial=emptyList())
 val scope= rememberCoroutineScope()
 var code by remember{mutableStateOf("")};var ar by remember{mutableStateOf("")};var en by remember{mutableStateOf("")}
 var doseNo by remember{mutableStateOf("1")};var age by remember{mutableStateOf("")};var selectedVaccine by remember{mutableStateOf<Long?>(null)}
 var doses by remember{mutableStateOf(emptyList<VaccineDoseEntity>())};var selectedDose by remember{mutableStateOf<Long?>(null)}
 var batch by remember{mutableStateOf("")};var weight by remember{mutableStateOf("")};var height by remember{mutableStateOf("")};var head by remember{mutableStateOf("")}
 var message by remember{mutableStateOf<String?>(null)};var busy by remember{mutableStateOf(false)}
 LaunchedEffect(selectedVaccine){doses=selectedVaccine?.let{repo.getDoses(it)}.orEmpty();selectedDose=null}
 MedicalScaffold(title="التطعيمات ونمو الطفل",onBack=onBack){
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Text("دليل اللقاحات",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(code,{code=it},label={Text("رمز اللقاح")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(ar,{ar=it},label={Text("اسم اللقاح بالعربية")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(en,{en=it},label={Text("Vaccine name in English")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy&&code.isNotBlank()&&ar.isNotBlank()&&en.isNotBlank(),onClick={scope.launch{busy=true;runCatching{repo.addVaccine(VaccineCatalogEntity(code=code.trim(),nameAr=ar.trim(),nameEn=en.trim()))}.onSuccess{message="تمت إضافة اللقاح.";code="";ar="";en=""}.onFailure{message="تعذر الإضافة؛ تحقق من عدم تكرار الرمز: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("إضافة لقاح للدليل")}
   vaccines.forEach{v->Card(onClick={selectedVaccine=v.id}, modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text("${v.nameAr} — ${v.nameEn}");Text("الرمز: ${v.code}${if(selectedVaccine==v.id)" • محدد" else ""}")}}}
   selectedVaccine?.let{id->
    Text("جرعات اللقاح المحدد",style=MaterialTheme.typography.titleMedium)
    OutlinedTextField(doseNo,{doseNo=it},label={Text("رقم الجرعة")},modifier=Modifier.fillMaxWidth())
    OutlinedTextField(age,{age=it},label={Text("العمر الموصى به بالأشهر")},modifier=Modifier.fillMaxWidth())
    Button(enabled=!busy&&(doseNo.toIntOrNull()?:0)>0,onClick={scope.launch{busy=true;runCatching{repo.addDose(VaccineDoseEntity(vaccineId=id,doseNumber=doseNo.toInt(),recommendedAgeMonths=age.toIntOrNull()))}.onSuccess{doses=repo.getDoses(id);message="تمت إضافة الجرعة."}.onFailure{message="تعذر إضافة الجرعة: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ الجرعة")}
    doses.forEach{d->Card(onClick={selectedDose=d.id}, modifier=Modifier.fillMaxWidth()){Text("الجرعة ${d.doseNumber}${d.recommendedAgeMonths?.let{" — العمر الموصى $it شهر"}.orEmpty()}${if(selectedDose==d.id)" • محددة" else ""}",Modifier.padding(12.dp))}}
    OutlinedTextField(batch,{batch=it},label={Text("رقم التشغيلة")},modifier=Modifier.fillMaxWidth())
    Button(enabled=!busy&&selectedDose!=null,onClick={scope.launch{busy=true;runCatching{repo.addVaccination(PatientVaccinationEntity(patientId=patientId,doseId=selectedDose!!,administeredAt=System.currentTimeMillis(),batchNumber=batch.ifBlank{null}))}.onSuccess{message="تم تسجيل إعطاء الجرعة للمريض.";batch=""}.onFailure{message="تعذر تسجيل التطعيم: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("تسجيل إعطاء الجرعة")}
   }
   HorizontalDivider();Text("قياسات النمو",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(weight,{weight=it},label={Text("الوزن كجم")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(height,{height=it},label={Text("الطول سم")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(head,{head=it},label={Text("محيط الرأس سم")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy&&listOf(weight,height,head).any{it.toDoubleOrNull()!=null},onClick={scope.launch{busy=true;runCatching{repo.addGrowthRecord(ChildGrowthRecordEntity(patientId=patientId,recordDate=System.currentTimeMillis(),weightKg=weight.toDoubleOrNull(),heightCm=height.toDoubleOrNull(),headCircumferenceCm=head.toDoubleOrNull()))}.onSuccess{message="تم حفظ قياسات النمو.";weight="";height="";head=""}.onFailure{message="تعذر حفظ القياسات: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ قياسات النمو")}
   Text("سجل التطعيمات",style=MaterialTheme.typography.titleLarge)
   given.forEach{v->Text("جرعة #${v.doseId} — ${SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(v.administeredAt))} — تشغيلة: ${v.batchNumber.orEmpty()}")}
   Text("سجل النمو",style=MaterialTheme.typography.titleLarge)
   growth.forEach{g->Text("${SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(g.recordDate))}: وزن ${g.weightKg?: "—"} كجم، طول ${g.heightCm?: "—"} سم، محيط الرأس ${g.headCircumferenceCm?: "—"} سم")}
   message?.let{Text(it,color=MaterialTheme.colorScheme.primary)}
   Text("لا يفترض التطبيق جدولاً وطنياً للقاحات. أدخل الجدول المعتمد محلياً وتحقق من بطاقة الطفل وموانع التطعيم قبل إعطاء أي جرعة.",style=MaterialTheme.typography.bodySmall)
  }
 }
}