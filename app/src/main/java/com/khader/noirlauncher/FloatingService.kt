package com.khader.noirlauncher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.util.Calendar

class FloatingService : Service() {
    private var wm: WindowManager? = null
    private var box: LinearLayout? = null
    private var tv: TextView? = null
    private var closeBtn: TextView? = null
    private var ringtone: Ringtone? = null
    private var anim: ObjectAnimator? = null
    private var ringing = false
    private val h = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopRinging() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        startFg()
        when (intent?.action) {
            "STOP" -> { Store.put("fl_on", false); stopSelf(); return START_NOT_STICKY }
            "RING" -> {
                if (box == null) build()
                fire()
                return START_STICKY
            }
        }
        build()
        scheduleAlarm()
        return START_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("float", "الشريط العائم", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, FloatingService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "float")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("الشريط العائم يعمل")
            .addAction(0, "إيقاف", stop).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    private fun build() {
        box?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val d = resources.displayMetrics.density
        val accent = Store.int("accent", Color.parseColor("#F5C542"))
        val b = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding((16 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 40 * d
                setColor(Color.argb(235, 12, 12, 14))
                setStroke((1.5 * d).toInt(), accent)
            }
        }
        val t = TextView(this).apply {
            text = Store.str("fl_text", "").ifEmpty { "نصّك هنا" }
            setTextColor(Store.int("fl_color", Color.WHITE))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, Store.int("fl_size", 28).toFloat())
            maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
        }
        val x = TextView(this).apply {
            text = "✕"; setTextColor(Color.GRAY); textSize = 18f
            setPadding((16 * d).toInt(), 0, (6 * d).toInt(), 0)
            setOnClickListener {
                if (ringing) stopRinging() else { Store.put("fl_on", false); stopSelf() }
            }
        }
        b.addView(t); b.addView(x)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.LEFT; this.x = Store.int("fl_x", 40); this.y = Store.int("fl_y", 220) }
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        b.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - tx).toInt(); lp.y = sy + (e.rawY - ty).toInt()
                    try { wm?.updateViewLayout(b, lp) } catch (_: Exception) {}
                }
                MotionEvent.ACTION_UP -> { Store.put("fl_x", lp.x); Store.put("fl_y", lp.y) }
            }
            true
        }
        try { wm?.addView(b, lp) } catch (_: Exception) { stopSelf(); return }
        box = b; tv = t; closeBtn = x
    }

    private fun alarmPi(): PendingIntent = PendingIntent.getService(
        this, 2, Intent(this, FloatingService::class.java).setAction("RING"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun scheduleAlarm() {
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        val t = Store.str("fl_time", "")
        if (t.isEmpty() || !Store.bool("fl_alarm_on", false)) { am.cancel(alarmPi()); return }
        val p = t.split(":")
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, p[0].toInt()); set(Calendar.MINUTE, p[1].toInt())
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, alarmPi())
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, alarmPi())
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, alarmPi())
        }
    }

    private fun fire() {
        ringing = true
        tv?.text = "⏰ " + Store.str("fl_text", "").ifEmpty { "حان الموعد" }
        closeBtn?.text = "⏹"
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ringtone = RingtoneManager.getRingtone(this, uri).apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
        } catch (_: Exception) {}
        box?.let {
            anim = ObjectAnimator.ofFloat(it, "alpha", 1f, 0.3f).apply {
                duration = 450; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; start()
            }
        }
        h.removeCallbacks(autoStop); h.postDelayed(autoStop, 60000)
        if (Store.bool("fl_repeat", true)) scheduleAlarm() else Store.put("fl_alarm_on", false)
    }

    private fun stopRinging() {
        ringing = false
        try { ringtone?.stop() } catch (_: Exception) {}
        anim?.cancel(); box?.alpha = 1f
        tv?.text = Store.str("fl_text", "").ifEmpty { "نصّك هنا" }
        closeBtn?.text = "✕"
        h.removeCallbacks(autoStop)
    }

    override fun onDestroy() {
        try { ringtone?.stop() } catch (_: Exception) {}
        anim?.cancel()
        try { (getSystemService(ALARM_SERVICE) as AlarmManager).cancel(alarmPi()) } catch (_: Exception) {}
        box?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        box = null
        super.onDestroy()
    }
}
