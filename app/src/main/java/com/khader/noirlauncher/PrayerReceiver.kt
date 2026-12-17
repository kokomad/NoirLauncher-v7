package com.khader.noirlauncher

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.core.app.NotificationCompat

fun blinkTorch(ctx: Context, cycles: Int = 8) {
    try {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return
        try {
            repeat(cycles) {
                cm.setTorchMode(id, true); Thread.sleep(450)
                cm.setTorchMode(id, false); Thread.sleep(350)
            }
        } catch (_: Exception) {
            try { cm.setTorchMode(id, false) } catch (_: Exception) {}
        }
    } catch (_: Exception) {}
}

object PrayerScheduler {
    fun schedule(ctx: Context) {
        Store.init(ctx)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val np = Net.nextPrayer()
        val i = Intent(ctx, PrayerReceiver::class.java).putExtra("name", np?.first ?: "الصلاة")
        val pi = PendingIntent.getBroadcast(ctx, 77, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (np == null || !Store.bool("adhan_on", true)) { am.cancel(pi); return }
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, np.second, pi)
            else
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, np.second, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, np.second, pi)
        }
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        Store.init(ctx)
        val name = i.getStringExtra("name") ?: "الصلاة"
        val pending = goAsync()
        Thread {
            try {
                PrayerScheduler.schedule(ctx)           // next prayer from cache first
                notifyAdhan(ctx, name)
                if (Store.bool("flash_on", true)) blinkTorch(ctx)
                Net.ensurePrayers()
                PrayerScheduler.schedule(ctx)
            } catch (_: Exception) {}
            pending.finish()
        }.start()
    }

    private fun notifyAdhan(ctx: Context, name: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ch = "adhan"
        nm.createNotificationChannel(NotificationChannel(ch, "الأذان", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🕌 حان الآن موعد أذان $name")
            .setContentText("حيّ على الصلاة")
            .setContentIntent(pi).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM).build()
        nm.notify(900, n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        PrayerScheduler.schedule(ctx)
    }
}
