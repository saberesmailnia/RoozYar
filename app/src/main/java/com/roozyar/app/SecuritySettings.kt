package com.roozyar.app

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import android.util.Base64
import java.security.SecureRandom
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object AppSecurity {
    private fun prefs(c: Context) = c.getSharedPreferences("roozyar_security", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).contains("hash")
    fun autoLock(c: Context) = prefs(c).getBoolean("autoLock", true)
    fun setAutoLock(c: Context, value:Boolean) { prefs(c).edit().putBoolean("autoLock",value).apply() }
    private fun derive(pass:String, salt:ByteArray):ByteArray {
        val spec = PBEKeySpec(pass.toCharArray(),salt,210000,256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    fun verify(c:Context, pass:String):Boolean {
        val p=prefs(c)
        if (!enabled(c)) return true
        return runCatching { MessageDigest.isEqual(derive(pass,Base64.decode(p.getString("salt",""),Base64.DEFAULT)), Base64.decode(p.getString("hash",""),Base64.DEFAULT)) }.getOrDefault(false)
    }
    fun set(c:Context, pass:String) {
        val salt=ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(c).edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("hash",Base64.encodeToString(derive(pass,salt),Base64.NO_WRAP)).remove("attempts").remove("until").apply()
    }
    fun remove(c:Context) { prefs(c).edit().clear().apply() }
    fun remaining(c:Context)=((prefs(c).getLong("until",0)-System.currentTimeMillis()).coerceAtLeast(0)+999)/1000
    fun attempt(c:Context,pass:String):Boolean {
        if(remaining(c)>0)return false
        val p=prefs(c)
        if(verify(c,pass)){p.edit().remove("attempts").remove("until").apply();return true}
        val n=p.getInt("attempts",0)+1
        if(n>=5)p.edit().putInt("attempts",0).putLong("until",System.currentTimeMillis()+30000).apply()
        else p.edit().putInt("attempts",n).apply()
        return false
    }
}
private object SessionLock { var locked by mutableStateOf(false) }

@Composable
fun PasswordGate(content:@Composable ()->Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    var startup by remember { mutableStateOf(AppSecurity.enabled(context)) }
    DisposableEffect(owner,context) {
        var stopped=false
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP) stopped=true
            if(event==Lifecycle.Event.ON_START && stopped) {
                stopped=false
                if(AppSecurity.enabled(context)&&AppSecurity.autoLock(context)) SessionLock.locked=true
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if(startup) {
        UnlockScreen { startup=false;SessionLock.locked=false }
    } else {
        content()
        if(SessionLock.locked) Dialog(onDismissRequest={},properties=DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false,usePlatformDefaultWidth=false)) {
            Surface(modifier=Modifier.fillMaxSize()) { UnlockScreen { SessionLock.locked=false } }
        }
    }
}

@Composable
private fun UnlockScreen(onUnlock:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        Text("ورود به روزیار",style=MaterialTheme.typography.headlineSmall)
        OutlinedTextField(pass,{pass=it;error=""},label={Text("رمز عبور")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        Button(enabled=pass.isNotEmpty()&&!busy,onClick={
            busy=true
            scope.launch {
                val ok=withContext(Dispatchers.Default){AppSecurity.attempt(context,pass)}
                busy=false
                if(ok)onUnlock()
                else {pass=""; val seconds=AppSecurity.remaining(context); error=if(seconds>0) "پس از "+seconds+" ثانیه دوباره امتحان کنید." else "رمز نادرست است."}
            }
        },modifier=Modifier.fillMaxWidth()){Text("ورود")}
    }
}

@Composable
fun SettingsScreen(onBack:()->Unit) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefs=Reminders.prefs(c)
    var volume by remember { mutableFloatStateOf(prefs.getFloat("volume",0.8f)) }
    var sound by remember { mutableStateOf(prefs.getString("soundName","صدای پیش‌فرض") ?: "صدای پیش‌فرض") }
    var enabled by remember { mutableStateOf(AppSecurity.enabled(c)) }
    var autoLock by remember { mutableStateOf(AppSecurity.autoLock(c)) }
    var action by remember { mutableStateOf("") }
    val audio=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { Reminders.copySound(c,uri) } }.onSuccess { sound=it }.onFailure { Toast.makeText(c,"انتخاب آهنگ ناموفق بود",Toast.LENGTH_LONG).show() }
        }
    }
    val notifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick=onBack){Text("بازگشت")}; Text("تنظیمات روزیار",style=MaterialTheme.typography.titleLarge)}
        Text("آلارم و یادآوری",style=MaterialTheme.typography.titleMedium)
        Text("آهنگ انتخابی: "+sound)
        Button(onClick={audio.launch(arrayOf("audio/*"))},modifier=Modifier.fillMaxWidth()){Text("انتخاب آهنگ از تلفن همراه")}
        OutlinedButton(onClick={Reminders.resetSound(c);sound="صدای پیش‌فرض"},modifier=Modifier.fillMaxWidth()){Text("بازگشت به صدای پیش‌فرض")}
        Text("میزان صدای آلارم: "+(volume*100).toInt()+"٪")
        Slider(value=volume,onValueChange={volume=it;prefs.edit().putFloat("volume",it).apply()})
        OutlinedButton(onClick={Reminders.preview(c)},modifier=Modifier.fillMaxWidth()){Text("آزمایش صدای آلارم")}
        if(Build.VERSION.SDK_INT>=33) OutlinedButton(onClick={notifications.launch(Manifest.permission.POST_NOTIFICATIONS)},modifier=Modifier.fillMaxWidth()){Text("فعال‌کردن اعلان‌ها")}
        if(Build.VERSION.SDK_INT>=31) OutlinedButton(onClick={
            val am=c.getSystemService(AlarmManager::class.java)
            if(!am.canScheduleExactAlarms()) runCatching { c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName))) }
            else Toast.makeText(c,"مجوز آلارم دقیق فعال است",Toast.LENGTH_SHORT).show()
        },modifier=Modifier.fillMaxWidth()){Text("مجوز آلارم دقیق")}
        Text("برای یادآوری دقیق، مجوز آلارم و اعلان‌ها را فعال کنید. در بعضی گوشی‌ها محدودیت باتری نیز باید برداشته شود.",style=MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("رمز عبور",style=MaterialTheme.typography.titleMedium)
        Text(if(enabled) "رمز عبور فعال است" else "رمز عبور غیرفعال است")
        Button(onClick={action=if(enabled)"change" else "enable"},modifier=Modifier.fillMaxWidth()){Text(if(enabled)"تغییر رمز عبور" else "فعال‌کردن رمز عبور")}
        if(enabled){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){ Text("قفل خودکار پس از خروج"); Switch(checked=autoLock,onCheckedChange={autoLock=it;AppSecurity.setAutoLock(c,it)}) }
            OutlinedButton(onClick={action="remove"},modifier=Modifier.fillMaxWidth()){Text("غیرفعال‌کردن رمز عبور")}
            OutlinedButton(onClick={SessionLock.locked=true},modifier=Modifier.fillMaxWidth()){Text("قفل کردن برنامه")}
        }
        Text("رمز در آغاز مجدد برنامه و در صورت فعال بودن قفل خودکار، پس از خروج از برنامه درخواست می‌شود. در صورت فراموشی رمز، بازیابی خودکار وجود ندارد. فایل پشتیبان را در محل امن نگه دارید.",style=MaterialTheme.typography.bodySmall)
    }
    if(action.isNotEmpty()){
        var old by remember(action){mutableStateOf("")}
        var pass by remember(action){mutableStateOf("")}
        var again by remember(action){mutableStateOf("")}
        var error by remember(action){mutableStateOf("")}
        var busy by remember(action){mutableStateOf(false)}
        AlertDialog(onDismissRequest={if(!busy)action=""},title={Text("تنظیم رمز عبور")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(enabled) OutlinedTextField(old,{old=it},label={Text("رمز فعلی")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                if(action!="remove"){
                    OutlinedTextField(pass,{pass=it},label={Text("رمز جدید (حداقل ۶ نویسه)")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                    OutlinedTextField(again,{again=it},label={Text("تکرار رمز جدید")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                }
                if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={TextButton(enabled=!busy,onClick={
            if(action!="remove"&&(pass.length<6||pass!=again)){error="رمز باید حداقل ۶ نویسه باشد و تکرار آن یکسان باشد.";return@TextButton}
            busy=true
            val remove=action=="remove"
            scope.launch {
                val ok=withContext(Dispatchers.Default){
                    if(enabled&&!AppSecurity.attempt(c,old)) false
                    else {if(remove) AppSecurity.remove(c) else AppSecurity.set(c,pass);true}
                }
                busy=false
                if(ok){enabled=AppSecurity.enabled(c);action=""}else error="رمز فعلی نادرست است یا ورود موقتاً محدود شده است."
            }
        }){Text("ذخیره")}},dismissButton={TextButton(enabled=!busy,onClick={action=""}){Text("انصراف")}})
    }
}
