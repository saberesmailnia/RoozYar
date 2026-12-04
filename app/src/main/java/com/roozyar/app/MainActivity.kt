package com.roozyar.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import com.roozyar.app.data.BackupManager
import com.roozyar.app.data.DailyTaskEntity
import com.roozyar.app.data.ExerciseEntryEntity
import com.roozyar.app.data.RoozYarDatabase
import com.roozyar.app.data.StudyEntryEntity
import com.roozyar.app.report.PdfReport
import com.roozyar.app.report.ReportBuilder
import com.roozyar.app.report.ReportRequest
import com.roozyar.app.report.categoryLabel
import com.roozyar.app.report.exerciseLabel
import com.roozyar.app.report.moduleLabel
import com.roozyar.app.report.periodLabel
import com.roozyar.app.report.priorityLabel
import com.roozyar.app.report.statusLabel
import com.roozyar.app.report.studyKindLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val Green = Color(0xFF087B4B)
private val PaleGreen = Color(0xFFEAF5EE)
private val PageBg = Color(0xFFF5F8F5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = com.roozyar.app.data.DatabaseProvider.get(applicationContext)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Green,
                    secondary = Color(0xFF79B84A),
                    background = PageBg,
                    surface = Color.White
                )
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { PasswordGate { RoozYarApp(database) } }
            }
        }
    }
}

@Composable
private fun RoozYarApp(database: RoozYarDatabase) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = database.dao()

    var route by remember { mutableStateOf("home") }
    var selectedStatus by remember { mutableStateOf("PLANNED") }
    var selectedCategory by remember { mutableStateOf("WORK") }
    var selectedStudyKind by remember { mutableStateOf("BOOK") }
    var selectedExerciseType by remember { mutableStateOf("WALKING") }
    var selectedDate by remember { mutableStateOf(Jalali.today()) }
    var pendingReport by remember { mutableStateOf<ReportRequest?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    val dailyRows by remember(selectedDate) { dao.dailyByDate(Jalali.parse(selectedDate)?.toString() ?: "") }
        .collectAsState(initial = emptyList())
    val studyRows by remember(selectedStudyKind) { dao.studyByKind(selectedStudyKind) }
        .collectAsState(initial = emptyList())
    val exerciseRows by remember(selectedExerciseType) { dao.exerciseByType(selectedExerciseType) }
        .collectAsState(initial = emptyList())

    val allDaily by remember { dao.observeDaily() }.collectAsState(initial = emptyList())
    val allStudy by remember { dao.observeStudy() }.collectAsState(initial = emptyList())
    val allExercise by remember { dao.observeExercise() }.collectAsState(initial = emptyList())

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val request = pendingReport
        if (uri != null && request != null) {
            scope.launch {
                runCatching {
                    val lines = ReportBuilder.lines(database, request)
                    withContext(Dispatchers.IO) {
                        PdfReport.write(context, uri, request.title, lines)
                    }
                }.onSuccess {
                    Toast.makeText(context, "گزارش PDF ذخیره شد.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "خطا در ساخت گزارش: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { BackupManager.export(context, uri, database) }
                }.onSuccess {
                    Toast.makeText(context, "نسخه پشتیبان با موفقیت ذخیره شد.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "خطا در پشتیبان‌گیری: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { Reminders.restoreBackup(context, uri, database) }
                }.onSuccess {
                    Toast.makeText(context, "بازیابی اطلاعات با موفقیت انجام شد.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "بازیابی انجام نشد: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = PageBg) {
        when (route) {
            "home" -> HomeScreen(
                daily = allDaily, study = allStudy, exercise = allExercise,
                onDaily = { route = "daily-status" },
                onStudy = { route = "study-hub" },
                onExercise = { route = "exercise-hub" },
                onReports = { route = "reports" },
                onBackup = { route = "backup" },
                onSettings = { route = "settings" }
            )
            "daily-status" -> DailyStatusScreen(
                onBack = { route = "home" },
                onSelect = { selectedStatus = it; route = "daily-category" }
            )
            "daily-category" -> CategoryScreen(
                title = statusLabel(selectedStatus),
                onBack = { route = "daily-status" },
                onSelect = { selectedCategory = it; route = "daily-list" }
            )
            "daily-list" -> DailyListScreen(
                date = selectedDate,
                onDateChange = { selectedDate = it },
                status = selectedStatus,
                category = selectedCategory,
                items = dailyRows.filter { it.status == selectedStatus && it.category == selectedCategory },
                onBack = { route = "daily-category" },
                onSave = { item -> scope.launch { val id = dao.saveDaily(item); Reminders.schedule(context, "daily", id, item.alarmAt, item.title) } },
                onDelete = { item -> scope.launch { dao.deleteDaily(item); Reminders.cancel(context, "daily", item.id) } }
            )
            "study-hub" -> StudyHubScreen(
                onBack = { route = "home" },
                onSelect = { selectedStudyKind = it; route = "study-list" }
            )
            "study-list" -> StudyListScreen(
                kind = selectedStudyKind,
                items = studyRows,
                onBack = { route = "study-hub" },
                onSave = { item -> scope.launch { val id = dao.saveStudy(item); Reminders.schedule(context, "study", id, item.alarmAt, item.topic) } },
                onDelete = { item -> scope.launch { dao.deleteStudy(item); Reminders.cancel(context, "study", item.id) } }
            )
            "exercise-hub" -> ExerciseHubScreen(
                onBack = { route = "home" },
                onSelect = { selectedExerciseType = it; route = "exercise-list" }
            )
            "exercise-list" -> ExerciseListScreen(
                type = selectedExerciseType,
                items = exerciseRows,
                onBack = { route = "exercise-hub" },
                onSave = { item -> scope.launch { val id = dao.saveExercise(item); Reminders.schedule(context, "exercise", id, item.alarmAt, exerciseLabel(item.type)) } },
                onDelete = { item -> scope.launch { dao.deleteExercise(item); Reminders.cancel(context, "exercise", item.id) } }
            )
            "reports" -> ReportsScreen(
                onBack = { route = "home" },
                onExport = { request ->
                    pendingReport = request
                    pdfLauncher.launch("RoozYar_${request.module}_${request.period}_${request.anchor}.pdf")
                }
            )
            "settings" -> SettingsScreen(onBack = { route = "home" })
            "backup" -> BackupScreen(
                onBack = { route = "home" },
                onBackup = {
                    backupLauncher.launch("RoozYar_Backup_${LocalDate.now()}.json")
                },
                onRestore = { confirmRestore = true }
            )
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("بازیابی نسخه پشتیبان") },
            text = {
                Text("با بازیابی، اطلاعات فعلی برنامه با اطلاعات فایل پشتیبان جایگزین می‌شود. قبل از ادامه، از اطلاعات فعلی نسخه پشتیبان بگیرید. آیا ادامه می‌دهید؟")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    restoreLauncher.launch(arrayOf("application/json", "text/json", "*/*"))
                }) { Text("انتخاب فایل و ادامه") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("انصراف") }
            }
        )
    }
}

private data class HomeRecord(val date: String, val key: String, val group: String, val title: String, val detail: String)

@Composable
private fun HomeScreen(
    daily: List<DailyTaskEntity>,
    study: List<StudyEntryEntity>,
    exercise: List<ExerciseEntryEntity>,
    onDaily: () -> Unit,
    onStudy: () -> Unit,
    onExercise: () -> Unit,
    onReports: () -> Unit,
    onBackup: () -> Unit,
    onSettings: () -> Unit
) {
    var filter by remember { mutableStateOf("همه") }
    val records = remember(daily, study, exercise) {
        (daily.map { HomeRecord(it.date, "d"+it.id, "روزانه", it.title,
            listOf(categoryLabel(it.category)+" | "+statusLabel(it.status)+" | اولویت "+priorityLabel(it.priority), it.bulletNotes, it.summary).filter { s -> s.isNotBlank() }.joinToString("\n")) } +
        study.map { HomeRecord(it.readDate, "s"+it.id, "مطالعه", it.topic,
            listOf(studyKindLabel(it.kind), "نکات مهم: "+it.keyPoints, "سرفصل‌ها: "+it.headings, "خلاصه: "+it.summary).joinToString("\n")) } +
        exercise.map { HomeRecord(it.exerciseDate, "e"+it.id, "ورزش", exerciseLabel(it.type),
            "زمان: "+it.durationMinutes+" دقیقه | تعداد: "+it.count+"\n"+it.note) })
            .sortedByDescending { it.date }
    }
    val visible = records.filter { filter == "همه" || it.group == filter }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(painterResource(R.mipmap.ic_launcher), contentDescription = "آیکون روزیار", modifier = Modifier.size(60.dp))
                Column {
                    Text("روزیار", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Green)
                    Text(Jalali.today(), color = Green, fontSize = 15.sp)
                }
            }
        }
        item { HomeCard("⚙️", "تنظیمات", "آلارم، صدا و رمز عبور", onSettings) }
        item { HomeCard("📅", "فعالیت روزانه", "اقدامات قابل انجام، انجام‌شده و انجام‌نشده", onDaily) }
        item { HomeCard("📚", "فعالیت مطالعاتی", "کتاب، مقاله، جزوه و صوت", onStudy) }
        item { HomeCard("🏃", "فعالیت‌های ورزشی", "ثبت زمان و تعداد شش فعالیت ورزشی", onExercise) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallHomeCard("📊", "گزارش‌گیری PDF", onReports, Modifier.weight(1f))
                SmallHomeCard("💾", "پشتیبان‌گیری", onBackup, Modifier.weight(1f))
            }
        }
        item {
            Text("تمام گزارش‌ها و فعالیت‌های ثبت‌شده", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Green)
            Text("روزانه: "+daily.size+"  |  مطالعه: "+study.size+"  |  ورزش: "+exercise.size, color = Color.DarkGray, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("همه", "روزانه", "مطالعه", "ورزش").forEach { label ->
                    FilterChip(selected = filter == label, onClick = { filter = label }, label = { Text(label, fontSize = 11.sp) })
                }
            }
        }
        if (visible.isEmpty()) item { Text("هنوز فعالیتی در این بخش ثبت نشده است.", color = Color.Gray) }
        items(visible, key = { it.key }) { record ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(record.group+" | "+Jalali.display(record.date), color = Green, fontSize = 12.sp)
                    Text(record.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(record.detail, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun HomeCard(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(icon, fontSize = 32.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(subtitle, color = Color.Gray, fontSize = 12.sp)
            }
            Text("‹", fontSize = 28.sp, color = Green)
        }
    }
}

@Composable
private fun SmallHomeCard(icon: String, title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.height(100.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PaleGreen)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(icon, fontSize = 25.sp)
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت", tint = Green)
        }
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Green)
    }
}

@Composable
private fun DailyStatusScreen(onBack: () -> Unit, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageHeader("فعالیت روزانه", onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("اقدامات را بر اساس وضعیت آن‌ها انتخاب کن.", color = Color.Gray)
            HomeCard("📝", "اقدامات قابل انجام در روز", "فهرست کارهایی که برای امروز برنامه‌ریزی شده‌اند", { onSelect("PLANNED") })
            HomeCard("✅", "اقدامات انجام‌شده در روز", "ثبت و مرور کارهای به پایان رسیده", { onSelect("DONE") })
            HomeCard("⏳", "اقدامات انجام‌نشده در روز", "کارهایی که در روز موردنظر انجام نشده‌اند", { onSelect("MISSED") })
        }
    }
}

@Composable
private fun CategoryScreen(title: String, onBack: () -> Unit, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageHeader(title, onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("نوع اقدام را مشخص کن.")
            HomeCard("💼", "اقدامات کاری", "فعالیت‌های مربوط به کار و مسئولیت‌ها", { onSelect("WORK") })
            HomeCard("👤", "اقدامات شخصی", "فعالیت‌های فردی و امور شخصی", { onSelect("PERSONAL") })
        }
    }
}

@Composable
private fun DailyListScreen(
    date: String,
    onDateChange: (String) -> Unit,
    status: String,
    category: String,
    items: List<DailyTaskEntity>,
    onBack: () -> Unit,
    onSave: (DailyTaskEntity) -> Unit,
    onDelete: (DailyTaskEntity) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DailyTaskEntity?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader("${categoryLabel(category)} - ${statusLabel(status)}", onBack)
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
            OutlinedTextField(
                value = date,
                onValueChange = onDateChange,
                label = { Text("تاریخ شمسی (۱۴۰۵/۰۹/۱۳)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { editing = null; showDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("ثبت اقدام جدید", modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.height(8.dp))
            if (items.isEmpty()) {
                Text("برای این تاریخ هنوز اقدامی ثبت نشده است.", color = Color.Gray, modifier = Modifier.padding(12.dp))
            } else {
                Row(Modifier.fillMaxWidth().background(PaleGreen).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("موضوع", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("تاریخ", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("اولویت", modifier = Modifier.padding(start = 10.dp), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(" ", modifier = Modifier.padding(horizontal = 22.dp))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(items, key = { it.id }) { item ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                    Text(Jalali.display(item.date), fontSize = 11.sp, color = Color.DarkGray)
                                    Text(priorityLabel(item.priority), modifier = Modifier.padding(start = 10.dp), color = Green, fontSize = 11.sp)
                                    IconButton(onClick = { editing = item; showDialog = true }) { Text("✏️") }
                                    IconButton(onClick = { onDelete(item) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFB54444))
                                    }
                                }
                                if (item.bulletNotes.isNotBlank()) Text("توضیحات تیتروار: ${item.bulletNotes}", fontSize = 12.sp)
                                if (item.summary.isNotBlank()) Text("بیان خلاصه: ${item.summary}", color = Color.DarkGray, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
    if (showDialog) {
        DailyTaskDialog(
            item = editing,
            initialDate = date,
            status = status,
            category = category,
            onDismiss = { showDialog = false },
            onSave = { onSave(it); showDialog = false }
        )
    }
}

@Composable
private fun DailyTaskDialog(
    item: DailyTaskEntity?,
    initialDate: String,
    status: String,
    category: String,
    onDismiss: () -> Unit,
    onSave: (DailyTaskEntity) -> Unit
) {
    var title by remember(item?.id) { mutableStateOf(item?.title.orEmpty()) }
    var notes by remember(item?.id) { mutableStateOf(item?.bulletNotes.orEmpty()) }
    var summary by remember(item?.id) { mutableStateOf(item?.summary.orEmpty()) }
    var date by remember(item?.id) { mutableStateOf(item?.date?.let { Jalali.display(it) } ?: initialDate) }
    var priority by remember(item?.id) { mutableIntStateOf(item?.priority ?: 2) }
    var selectedStatus by remember(item?.id) { mutableStateOf(item?.status ?: status) }
    val alarm = remember(item?.id) { AlarmFormState(item?.alarmAt ?: 0L) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "ثبت اقدام" else "ویرایش اقدام") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("موضوع") }, singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("توضیحات تیتروار") }, minLines = 2)
                OutlinedTextField(summary, { summary = it }, label = { Text("بیان خلاصه") }, minLines = 2)
                OutlinedTextField(date, { date = it }, label = { Text("تاریخ شمسی (سال/ماه/روز)") }, singleLine = true)
                Text("اولویت")
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(1, 2, 3).forEach { value ->
                        FilterChip(selected = priority == value, onClick = { priority = value }, label = { Text(priorityLabel(value)) })
                    }
                }
                Text("وضعیت اقدام")
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf("PLANNED", "DONE", "MISSED").forEach { value ->
                        FilterChip(
                            selected = selectedStatus == value,
                            onClick = { selectedStatus = value },
                            label = { Text(statusLabel(value)) }
                        )
                    }
                }
                AlarmFields(alarm)
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && Jalali.parse(date) != null && alarm.valid(),
                onClick = {
                    onSave(DailyTaskEntity(
                        id = item?.id ?: 0,
                        title = title.trim(),
                        bulletNotes = notes.trim(),
                        summary = summary.trim(),
                        date = Jalali.parse(date)!!.toString(),
                        category = category,
                        status = selectedStatus,
                        priority = priority,
                        alarmAt = alarm.timestamp()
                    ))
                }
            ) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun StudyHubScreen(onBack: () -> Unit, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageHeader("فعالیت مطالعاتی", onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("نوع منبع مطالعاتی را انتخاب کن.")
            HomeCard("📖", "کتاب‌های خوانده‌شده", "ثبت موضوع، تاریخ، نکات مهم و خلاصه", { onSelect("BOOK") })
            HomeCard("📰", "مقالات خوانده‌شده", "ثبت اطلاعات و نکات مقالات", { onSelect("ARTICLE") })
            HomeCard("📒", "جزوات خوانده‌شده", "ثبت سرفصل‌ها و نکات جزوه", { onSelect("NOTES") })
            HomeCard("🎧", "صوت‌های شنیده‌شده", "ثبت نکات و خلاصه فایل‌های صوتی", { onSelect("AUDIO") })
        }
    }
}

@Composable
private fun StudyListScreen(
    kind: String,
    items: List<StudyEntryEntity>,
    onBack: () -> Unit,
    onSave: (StudyEntryEntity) -> Unit,
    onDelete: (StudyEntryEntity) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StudyEntryEntity?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(studyKindLabel(kind), onBack)
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Button(onClick = { editing = null; showDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("ثبت منبع مطالعاتی", modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            if (items.isEmpty()) {
                Text("هنوز موردی ثبت نشده است.", color = Color.Gray)
            } else {
                Row(Modifier.fillMaxWidth().background(PaleGreen).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("موضوع", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("تاریخ قرائت", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(" ", modifier = Modifier.padding(horizontal = 22.dp))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(items, key = { it.id }) { item ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.topic, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                    Text(Jalali.display(item.readDate), color = Green, fontSize = 11.sp)
                                    IconButton(onClick = { editing = item; showDialog = true }) { Text("✏️") }
                                    IconButton(onClick = { onDelete(item) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFB54444))
                                    }
                                }
                                if (item.keyPoints.isNotBlank()) Text("نکات مهم: ${item.keyPoints}", fontSize = 12.sp)
                                if (item.headings.isNotBlank()) Text("سرفصل‌ها: ${item.headings}", fontSize = 12.sp)
                                if (item.summary.isNotBlank()) Text("خلاصه: ${item.summary}", fontSize = 12.sp, color = Color.DarkGray)
                            }
                        }
                    }
                }
            }
        }
    }
    if (showDialog) {
        StudyDialog(
            kind = kind,
            item = editing,
            onDismiss = { showDialog = false },
            onSave = { onSave(it); showDialog = false }
        )
    }
}

@Composable
private fun StudyDialog(
    kind: String,
    item: StudyEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (StudyEntryEntity) -> Unit
) {
    var topic by remember(item?.id) { mutableStateOf(item?.topic.orEmpty()) }
    var date by remember(item?.id) { mutableStateOf(item?.readDate?.let { Jalali.display(it) } ?: Jalali.today()) }
    var keyPoints by remember(item?.id) { mutableStateOf(item?.keyPoints.orEmpty()) }
    var headings by remember(item?.id) { mutableStateOf(item?.headings.orEmpty()) }
    var summary by remember(item?.id) { mutableStateOf(item?.summary.orEmpty()) }
    val alarm = remember(item?.id) { AlarmFormState(item?.alarmAt ?: 0L) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "ثبت ${studyKindLabel(kind)}" else "ویرایش منبع") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(topic, { topic = it }, label = { Text("موضوع") }, singleLine = true)
                OutlinedTextField(date, { date = it }, label = { Text("تاریخ قرائت شمسی") }, singleLine = true)
                OutlinedTextField(keyPoints, { keyPoints = it }, label = { Text("نکات مهم") }, minLines = 2)
                OutlinedTextField(headings, { headings = it }, label = { Text("سرفصل‌ها") }, minLines = 2)
                OutlinedTextField(summary, { summary = it }, label = { Text("خلاصه مطلب") }, minLines = 2)
                AlarmFields(alarm)
            }
        },
        confirmButton = {
            TextButton(enabled = topic.isNotBlank() && Jalali.parse(date) != null && alarm.valid(), onClick = {
                onSave(StudyEntryEntity(
                    id = item?.id ?: 0,
                    kind = kind,
                    topic = topic.trim(),
                    readDate = Jalali.parse(date)!!.toString(),
                    keyPoints = keyPoints.trim(),
                    headings = headings.trim(),
                    summary = summary.trim(),
                        alarmAt = alarm.timestamp()
                ))
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun ExerciseHubScreen(onBack: () -> Unit, onSelect: (String) -> Unit) {
    val exercises = listOf(
        Triple("🚶", "پیاده‌روی", "WALKING"),
        Triple("🏃", "دو", "RUNNING"),
        Triple("🤸", "شنای روی دست", "HANDSTAND_PUSHUP"),
        Triple("💪", "درازونشست", "SIT_UP"),
        Triple("🧗", "بارفیکس", "PULL_UP"),
        Triple("⏱️", "پلانک", "PLANK")
    )
    Column(Modifier.fillMaxSize()) {
        PageHeader("فعالیت‌های ورزشی", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(exercises) { entry ->
                HomeCard(entry.first, entry.second, "ثبت زمان و تعداد و مشاهده سوابق", { onSelect(entry.third) })
            }
        }
    }
}

@Composable
private fun ExerciseListScreen(
    type: String,
    items: List<ExerciseEntryEntity>,
    onBack: () -> Unit,
    onSave: (ExerciseEntryEntity) -> Unit,
    onDelete: (ExerciseEntryEntity) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ExerciseEntryEntity?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(exerciseLabel(type), onBack)
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Button(onClick = { editing = null; showDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("ثبت فعالیت ورزشی", modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().background(PaleGreen).padding(10.dp)) {
                Text("تاریخ", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text("زمان (دقیقه)", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text("تعداد", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(items, key = { it.id }) { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(Jalali.display(item.exerciseDate), modifier = Modifier.weight(1f), fontSize = 12.sp)
                            Text(item.durationMinutes.toString(), modifier = Modifier.weight(1f), fontSize = 13.sp)
                            Text(item.count.toString(), modifier = Modifier.weight(1f), fontSize = 13.sp)
                            IconButton(onClick = { editing = item; showDialog = true }) { Text("✏️") }
                            IconButton(onClick = { onDelete(item) }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFB54444))
                            }
                        }
                        if (item.note.isNotBlank()) Text(item.note, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
            if (items.isEmpty()) Text("برای این فعالیت هنوز گزارشی ثبت نشده است.", color = Color.Gray)
        }
    }
    if (showDialog) {
        ExerciseDialog(
            type = type,
            item = editing,
            onDismiss = { showDialog = false },
            onSave = { onSave(it); showDialog = false }
        )
    }
}

@Composable
private fun ExerciseDialog(
    type: String,
    item: ExerciseEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (ExerciseEntryEntity) -> Unit
) {
    var date by remember(item?.id) { mutableStateOf(item?.exerciseDate?.let { Jalali.display(it) } ?: Jalali.today()) }
    var duration by remember(item?.id) { mutableStateOf(item?.durationMinutes?.takeIf { it > 0 }?.toString().orEmpty()) }
    var count by remember(item?.id) { mutableStateOf(item?.count?.takeIf { it > 0 }?.toString().orEmpty()) }
    var note by remember(item?.id) { mutableStateOf(item?.note.orEmpty()) }
    val alarm = remember(item?.id) { AlarmFormState(item?.alarmAt ?: 0L) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ثبت ${exerciseLabel(type)}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(date, { date = it }, label = { Text("تاریخ شمسی (سال/ماه/روز)") }, singleLine = true)
                OutlinedTextField(duration, { duration = it }, label = { Text("زمان (دقیقه)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(count, { count = it }, label = { Text("تعداد") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text("یادداشت (اختیاری)") }, minLines = 2)
                AlarmFields(alarm)
            }
        },
        confirmButton = {
            TextButton(enabled = Jalali.parse(date) != null && alarm.valid(), onClick = {
                onSave(ExerciseEntryEntity(
                    id = item?.id ?: 0,
                    type = type,
                    exerciseDate = Jalali.parse(date)!!.toString(),
                    durationMinutes = duration.toIntOrNull() ?: 0,
                    count = count.toIntOrNull() ?: 0,
                    note = note.trim(),
                        alarmAt = alarm.timestamp()
                ))
            }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun ReportsScreen(onBack: () -> Unit, onExport: (ReportRequest) -> Unit) {
    var module by remember { mutableStateOf("ALL") }
    var period by remember { mutableStateOf("DAY") }
    var anchor by remember { mutableStateOf(Jalali.today()) }
    var status by remember { mutableStateOf("ALL") }
    var category by remember { mutableStateOf("ALL") }
    var kind by remember { mutableStateOf("ALL") }
    Column(Modifier.fillMaxSize()) {
        PageHeader("گزارش‌گیری PDF", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ReportChoice("شاخه", module, listOf("ALL" to "تمام فعالیت‌ها", "DAILY" to moduleLabel("DAILY"), "STUDY" to moduleLabel("STUDY"), "EXERCISE" to moduleLabel("EXERCISE"))) { module = it; status = "ALL"; category = "ALL"; kind = "ALL" }
            if (module == "DAILY") {
                ReportChoice("وضعیت اقدام", status, listOf("ALL" to "همه وضعیت‌ها") + listOf("PLANNED","DONE","MISSED").map { it to statusLabel(it) }) { status = it }
                ReportChoice("نوع اقدام", category, listOf("ALL" to "همه اقدامات", "WORK" to "کاری", "PERSONAL" to "شخصی")) { category = it }
            }
            if (module == "STUDY") ReportChoice("منبع مطالعه", kind, listOf("ALL" to "همه منابع") + listOf("BOOK","ARTICLE","NOTES","AUDIO").map { it to studyKindLabel(it) }) { kind = it }
            if (module == "EXERCISE") ReportChoice("نوع ورزش", kind, listOf("ALL" to "همه ورزش‌ها") + listOf("WALKING","RUNNING","HANDSTAND_PUSHUP","SIT_UP","PULL_UP","PLANK").map { it to exerciseLabel(it) }) { kind = it }
            ReportChoice("بازه گزارش", period, listOf("DAY","WEEK","MONTH").map { it to periodLabel(it) }) { period = it }
            OutlinedTextField(anchor, { anchor = it }, label = { Text("تاریخ مرجع شمسی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { onExport(ReportRequest(module, period, Jalali.parse(anchor)!!.toString(), status, category, kind)) }, enabled = Jalali.parse(anchor) != null, modifier = Modifier.fillMaxWidth()) { Text("ساخت و ذخیره گزارش PDF جدولی") }
        }
    }
}

@Composable
private fun ReportChoice(label: String, value: String, options: List<Pair<String,String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(label + ": " + (options.firstOrNull { it.first == value }?.second ?: "")) }
        androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(option.second) }, onClick = { onSelect(option.first); expanded = false })
            }
        }
    }
}

@Composable
private fun BackupScreen(onBack: () -> Unit, onBackup: () -> Unit, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageHeader("پشتیبان‌گیری و بازیابی", onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("از اطلاعات روزانه، مطالعاتی و ورزشی یک فایل پشتیبان تهیه کن یا اطلاعات قبلی را بازیابی کن.")
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("💾 تهیه نسخه پشتیبان", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("تمام اطلاعات برنامه در یک فایل JSON ذخیره می‌شود. فایل را می‌توانی در حافظه گوشی یا فضای ابری نگهداری کنی.", color = Color.Gray, fontSize = 13.sp)
                    Button(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Text("ذخیره نسخه پشتیبان") }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("♻️ بازیابی نسخه پشتیبان", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("با انتخاب فایل پشتیبان روزیار، اطلاعات آن جایگزین اطلاعات فعلی می‌شود. پیش از بازیابی، نسخه فعلی را ذخیره کن.", color = Color.Gray, fontSize = 13.sp)
                    OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text("انتخاب فایل و بازیابی") }
                }
            }
            Text("نکته: فایل پشتیبان فقط روی دستگاه یا محلی که خودت انتخاب می‌کنی ذخیره می‌شود؛ برنامه به اینترنت یا حساب کاربری نیاز ندارد.", color = Color.Gray, fontSize = 12.sp)
        }
    }
}
