package com.roozyar.app

import android.app.*
import android.content.*
import android.net.Uri
import android.os.*
import android.media.*
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.roozyar.app.data.*
import com.roozyar.app.report.exerciseLabel
import kotlinx.coroutines.*
import java.time.*
import java.util.Locale
import java.io.File

class AlarmFormState(private val original:Long) {
    private val initial = if(original>0) Instant.ofEpochMilli(original).atZone(ZoneId.systemDefault()) else ZonedDateTime.now().plusHours(1)
    var enabled by mutableStateOf(original>0)
    var date by mutableStateOf(Jalali.display(initial.toLocalDate()))
    var hour by mutableIntStateOf(initial.hour)
    var minute by mutableIntStateOf(initial.minute)
    fun timestamp():Long = if(!enabled)0 else Jalali.parse(date)?.atTime(hour,minute)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0
    fun valid() = !enabled || timestamp()>System.currentTimeMillis() || (original>0 && timestamp()/60000==original/60000)
}
@Composable
fun AlarmFields(state:AlarmFormState){
    val c=LocalContext.current
    HorizontalDivider()
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
        Text("آلارم و یادآوری"); Switch(checked=state.enabled,onCheckedChange={state.enabled=it})
    }
    if(state.enabled){
        OutlinedTextField(state.date,{state.date=it},label={Text("تاریخ شمسی یادآوری")},singleLine=true)
        OutlinedButton(onClick={TimePickerDialog(c,{_,h,m->state.hour=h;state.minute=m},state.hour,state.minute,true).show()},modifier=Modifier.fillMaxWidth()){
            Text("ساعت یادآوری: "+String.format(Locale.US,"%02d:%02d",state.hour,state.minute))
        }
        if(!state.valid())Text("تاریخ و ساعت معتبر و آینده انتخاب کنید.",color=MaterialTheme.colorScheme.error)
    }
}
object Reminders {
    private const val CHANNEL="roozyar_alarm_playback"
    private const val FALLBACK="roozyar_alarm_notice"
    fun prefs(c:Context)=c.getSharedPreferences("roozyar_alarm_settings",Context.MODE_PRIVATE)
    private fun soundFile(c:Context)=File(c.filesDir,"alarm_audio")
    fun copySound(c:Context,uri:Uri):String {
        val name=c.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst())it.getString(0) else null } ?: "آهنگ انتخابی"
        val temp=File(c.filesDir,"alarm_audio.tmp")
        try {
            c.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { output -> input.copyTo(output) } } ?: error("No audio")
            require(temp.length()>0)
            if(!temp.renameTo(soundFile(c)))error("Cannot save")
            prefs(c).edit().putString("soundName",name).apply()
            return name
        } finally { temp.delete() }
    }
    fun resetSound(c:Context){soundFile(c).delete();prefs(c).edit().remove("soundName").apply()}
    private fun player(c:Context):MediaPlayer {
        val p=MediaPlayer()
        try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            val f=soundFile(c)
            if(f.exists())p.setDataSource(f.absolutePath) else p.setDataSource(c,RingtoneManagerUri())
            p.isLooping=true
            val volume=prefs(c).getFloat("volume",0.8f).coerceIn(0f,1f)
            p.setVolume(volume,volume);p.prepare();return p
        } catch(e:Exception){p.release();throw e}
    }
    private fun RingtoneManagerUri()=android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM) ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
    fun play(c:Context):MediaPlayer = runCatching { player(c) }.getOrElse {
        MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            setDataSource(c,RingtoneManagerUri());isLooping=true
            val v=prefs(c).getFloat("volume",0.8f);setVolume(v,v);prepare()
        }
    }
    fun preview(c:Context){
        runCatching { play(c).also { p->p.start();Handler(Looper.getMainLooper()).postDelayed({runCatching { p.release() }},5000) } }
            .onFailure { Toast.makeText(c,"پخش صدا ممکن نیست",Toast.LENGTH_SHORT).show() }
    }
    private fun pending(c:Context,group:String,id:Long,title:String):PendingIntent {
        val intent=Intent(c,AlarmReceiver::class.java).setData(Uri.parse("roozyar://alarm/"+group+"/"+id)).putExtra("title",title)
        return PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    fun cancel(c:Context,group:String,id:Long){c.getSystemService(AlarmManager::class.java).cancel(pending(c,group,id,""))}
    fun schedule(c:Context,group:String,id:Long,at:Long,title:String){
        cancel(c,group,id)
        if(at<=System.currentTimeMillis())return
        val am=c.getSystemService(AlarmManager::class.java)
        val pi=pending(c,group,id,title)
        if(Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms()) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);return } catch(_:SecurityException){}
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
    }
    suspend fun reschedule(c:Context,db:RoozYarDatabase){
        val dao=db.dao()
        dao.allDaily().forEach { schedule(c,"daily",it.id,it.alarmAt,it.title) }
        dao.allStudy().forEach { schedule(c,"study",it.id,it.alarmAt,it.topic) }
        dao.allExercise().forEach { schedule(c,"exercise",it.id,it.alarmAt,exerciseLabel(it.type)) }
    }
    suspend fun restoreBackup(c:Context,uri:Uri,db:RoozYarDatabase){
        val dao=db.dao()
        val d=dao.allDaily();val s=dao.allStudy();val e=dao.allExercise()
        BackupManager.restore(c,uri,db)
        d.forEach{cancel(c,"daily",it.id)};s.forEach{cancel(c,"study",it.id)};e.forEach{cancel(c,"exercise",it.id)}
        reschedule(c,db)
    }
    fun notification(c:Context,title:String,playing:Boolean,fallbackSound:Boolean = !playing):Notification {
        val manager=c.getSystemService(NotificationManager::class.java)
        val channel=NotificationChannel(if(playing || !fallbackSound)CHANNEL else FALLBACK,if(playing)"آلارم روزیار" else "یادآوری روزیار",NotificationManager.IMPORTANCE_HIGH)
        if(playing || !fallbackSound)channel.setSound(null,null)
        else channel.setSound(RingtoneManagerUri(),AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        manager.createNotificationChannel(channel)
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop=PendingIntent.getService(c,1,Intent(c,AlarmSoundService::class.java).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder=Notification.Builder(c,channel.id).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("یادآوری روزیار")
            .setContentText(if(AppSecurity.enabled(c))"زمان فعالیت ثبت‌شده فرا رسیده است." else title)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(!playing)
        if(playing)builder.setOngoing(true).addAction(Notification.Action.Builder(android.R.drawable.ic_media_pause,"توقف صدا",stop).build())
        return builder.build()
    }
}
class AlarmReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        val title=intent.getStringExtra("title") ?: "زمان یادآوری"
        runCatching { c.startForegroundService(Intent(c,AlarmSoundService::class.java).putExtra("title",title)) }
            .onFailure { runCatching { c.getSystemService(NotificationManager::class.java).notify((intent.data?.toString()?:"alarm").hashCode(),Reminders.notification(c,title,false)) } }
    }
}
class AlarmBootReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { Reminders.reschedule(c,DatabaseProvider.get(c)) } finally { pending.finish() } }
    }
}
class AlarmSoundService:Service(){
    private var player:MediaPlayer?=null
    private val handler=Handler(Looper.getMainLooper())
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        if(intent?.action=="STOP"){stopSelf();return START_NOT_STICKY}
        startForeground(4201,Reminders.notification(this,intent?.getStringExtra("title")?:"زمان یادآوری",true))
        handler.removeCallbacksAndMessages(null);player?.release()
        player=runCatching { Reminders.play(this).also{it.start()} }.getOrNull()
        val title=intent?.getStringExtra("title")?:"زمان یادآوری"
        handler.postDelayed({ stopForeground(STOP_FOREGROUND_REMOVE); runCatching { getSystemService(NotificationManager::class.java).notify(4202,Reminders.notification(this,title,false,false)) }; stopSelf() },60000)
        return START_NOT_STICKY
    }
    override fun onDestroy(){handler.removeCallbacksAndMessages(null);player?.release();player=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
}
