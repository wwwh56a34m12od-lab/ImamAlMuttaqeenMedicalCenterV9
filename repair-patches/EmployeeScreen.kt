package com.imam.muttaqeen.v9.feature.employees

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.data.local.entity.EmployeeAttendanceEntity
import com.imam.muttaqeen.v9.data.local.entity.EmployeeEntity
import com.imam.muttaqeen.v9.data.local.entity.EmployeePaymentEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EmployeeScreen(onBack:()->Unit){
 val repo=ServiceLocator.repositories.employeeRepository
 val employees by repo.observeEmployees().collectAsState(initial=emptyList())
 val scope= rememberCoroutineScope()
 var code by remember{mutableStateOf("")};var name by remember{mutableStateOf("")};var job by remember{mutableStateOf("")}
 var phone by remember{mutableStateOf("")};var salary by remember{mutableStateOf("")};var notes by remember{mutableStateOf("")}
 var selected by remember{mutableStateOf<Long?>(null)};var payment by remember{mutableStateOf("")};var paymentType by remember{mutableStateOf("salary")}
 var attendanceStatus by remember{mutableStateOf("present")};var message by remember{mutableStateOf<String?>(null)};var busy by remember{mutableStateOf(false)}
 MedicalScaffold(title="إدارة الموظفين",onBack=onBack){
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Text("إضافة موظف",style=MaterialTheme.typography.titleLarge)
   OutlinedTextField(code,{code=it},label={Text("الرقم الوظيفي")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(name,{name=it},label={Text("اسم الموظف")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(job,{job=it},label={Text("المسمى الوظيفي")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(phone,{phone=it},label={Text("رقم الهاتف")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(salary,{salary=it},label={Text("الراتب الأساسي")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(notes,{notes=it},label={Text("ملاحظات")},modifier=Modifier.fillMaxWidth())
   Button(enabled=!busy&&code.isNotBlank()&&name.isNotBlank(),onClick={scope.launch{busy=true;runCatching{repo.addEmployee(EmployeeEntity(employeeCode=code.trim(),fullName=name.trim(),jobTitle=job.ifBlank{null},phone=phone.ifBlank{null},salary=salary.toDoubleOrNull(),notes=notes.ifBlank{null}))}.onSuccess{message="تم تسجيل الموظف رقم $it";code="";name="";job="";phone="";salary="";notes=""}.onFailure{message="تعذر الحفظ؛ تحقق من عدم تكرار الرقم الوظيفي. ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ الموظف")}
   HorizontalDivider();Text("سجل الموظفين",style=MaterialTheme.typography.titleLarge)
   employees.forEach{e->Card(onClick={selected=e.id}, modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){Text("${e.fullName}${if(selected==e.id)" • محدد" else ""}",style=MaterialTheme.typography.titleMedium);Text("الرقم: ${e.employeeCode} — ${e.jobTitle.orEmpty()}");Text("الهاتف: ${e.phone.orEmpty()} — الراتب الأساسي: ${e.salary?: "غير محدد"}")}}}
   selected?.let{id->
    HorizontalDivider();Text("عمليات الموظف #$id",style=MaterialTheme.typography.titleLarge)
    OutlinedTextField(payment,{payment=it},label={Text("مبلغ المستحق / المدفوع")},modifier=Modifier.fillMaxWidth())
    OutlinedTextField(paymentType,{paymentType=it},label={Text("النوع: salary / bonus / advance / deduction")},modifier=Modifier.fillMaxWidth())
    Button(enabled=!busy&&(payment.toDoubleOrNull()?:0.0)>0,onClick={scope.launch{busy=true;runCatching{repo.addPayment(EmployeePaymentEntity(employeeId=id,paymentDate=System.currentTimeMillis(),amount=payment.toDouble(),type=paymentType.trim()))}.onSuccess{message="تم تسجيل حركة الموظف المالية." ;payment=""}.onFailure{message="تعذر التسجيل: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("حفظ الحركة المالية")}
    OutlinedTextField(attendanceStatus,{attendanceStatus=it},label={Text("الحضور: present / absent / late / leave")},modifier=Modifier.fillMaxWidth())
    Button(enabled=!busy,onClick={scope.launch{busy=true;runCatching{repo.addAttendance(EmployeeAttendanceEntity(employeeId=id,date=System.currentTimeMillis(),checkIn=System.currentTimeMillis(),status=attendanceStatus.trim()))}.onSuccess{message="تم تسجيل الحضور."}.onFailure{message="تعذر تسجيل الحضور: ${it.message}"};busy=false}},modifier=Modifier.fillMaxWidth()){Text("تسجيل حضور اليوم")}
    var attendance by remember(id){mutableStateOf(emptyList<EmployeeAttendanceEntity>())}
    var payments by remember(id){mutableStateOf(emptyList<EmployeePaymentEntity>())}
    LaunchedEffect(id){attendance=repo.getAttendance(id);payments=repo.getPayments(id)}
    Text("الحضور والانصراف",style=MaterialTheme.typography.titleMedium)
    attendance.forEach{a->Text("${SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(a.date))} — ${a.status}")}
    Text("المدفوعات",style=MaterialTheme.typography.titleMedium)
    payments.forEach{p->Text("${SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(p.paymentDate))} — ${p.type}: ${p.amount}")}
   }
   message?.let{Text(it,color=MaterialTheme.colorScheme.primary)}
   Text("هذه شاشة سجلات الموظفين والحضور والحركات المالية؛ لا تنفذ مسيرات رواتب أو خصومات تلقائية ولا تربط الحسابات البنكية قبل تفعيل صلاحيات ومراجعة مالية.",style=MaterialTheme.typography.bodySmall)
  }
 }
}