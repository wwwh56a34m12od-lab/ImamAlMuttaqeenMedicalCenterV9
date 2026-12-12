package com.imam.muttaqeen.v9.feature.nutrition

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
fun NutritionScreen(patientId:Long,onBack:()->Unit){
 val repo=ServiceLocator.repositories.nutritionRepository
 val assessments by repo.observeAssessments(patientId).collectAsState(initial=emptyList())
 val scope= rememberCoroutineScope()
 var weight by remember{mutableStateOf("")};var height by remember{mutableStateOf("")};var muac by remember{mutableStateOf("")}
 var findings by remember{mutableStateOf("")};var classification by remember{mutableStateOf("")};var plan by remember{mutableStateOf("")}
 var topic by remember{mutableStateOf("")};var summary by remember{mutableStateOf("")};var message by remember{mutableStateOf<String?>(null)};var busy by remember{mutableStateOf(false)}
 MedicalScaffold(title="التغذية والتثقيف والإرشاد",onBack=onBack){
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Text("التقييم التغذوي",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(weight,{weight=it},label={Text("الوزن كجم")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(height,{height=it},label={Text("الطول سم")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(muac,{muac=it},label={Text("محيط منتصف العضد MUAC سم")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(findings,{findings=it},label={Text("نتائج الفحص")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(classification,{classification=it},label={Text("التصنيف المعتمد من المختص")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy&&listOf(weight,height,muac).any{it.toDoubleOrNull()!=null},onClick={scope.launch{busy=true;runCatching{val w=weight.toDoubleOrNull();val h=height.toDoubleOrNull();val bmi=if(w!=null&&h!=null&&h>0)w/((h/100)*(h/100))else null;repo.addAssessment(NutritionAssessmentEntity(patientId=patientId,assessmentDate=System.currentTimeMillis(),weightKg=w,heightCm=h,bmi=bmi,muacCm=muac.toDoubleOrNull(),findings=findings.ifBlank{null},classification=classification.ifBlank{null}))}.onSuccess{message="تم حفظ التقييم التغذوي.";weight="";height="";muac="";findings="";classification=""}.onFailure{message="تعذر الحفظ: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ التقييم")}
   Text("الخطة التغذوية",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(plan,{plan=it},label={Text("الخطة والمتابعة")},modifier=Modifier.fillMaxWidth(),minLines=3)
   Button(enabled=!busy&&plan.isNotBlank(),onClick={scope.launch{busy=true;runCatching{repo.addPlan(NutritionPlanEntity(patientId=patientId,startDate=System.currentTimeMillis(),plan=plan.trim()))}.onSuccess{message="تم حفظ الخطة رقم $it";plan=""}.onFailure{message="تعذر حفظ الخطة: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ الخطة")}
   Text("جلسة إرشاد",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(topic,{topic=it},label={Text("موضوع الجلسة")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(summary,{summary=it},label={Text("ملخص الجلسة")},modifier=Modifier.fillMaxWidth(),minLines=2)
   Button(enabled=!busy&&topic.isNotBlank(),onClick={scope.launch{busy=true;runCatching{repo.addCounseling(CounselingRecordEntity(patientId=patientId,sessionDate=System.currentTimeMillis(),topic=topic.trim(),summary=summary.ifBlank{null}))}.onSuccess{message="تم حفظ جلسة الإرشاد.";topic="";summary=""}.onFailure{message="تعذر حفظ الجلسة: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ جلسة الإرشاد")}
   Text("سجل التقييمات",style=MaterialTheme.typography.titleLarge)
   assessments.forEach{a->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(a.assessmentDate)));Text("الوزن ${a.weightKg?: "—"} كجم | الطول ${a.heightCm?: "—"} سم | BMI ${a.bmi?.let{String.format(Locale.US,"%.1f",it)}?: "—"} | MUAC ${a.muacCm?: "—"} سم");a.classification?.let{Text("التصنيف: $it")};a.findings?.let{Text(it)}}}}
   message?.let{Text(it,color=MaterialTheme.colorScheme.primary)}
   Text("BMI حساب مساعد فقط ولا يصنف سوء التغذية تلقائياً؛ يعتمد التصنيف والخطة على العمر والجنس والمعايير السريرية المعتمدة وتقييم المختص.",style=MaterialTheme.typography.bodySmall)
  }
 }
}