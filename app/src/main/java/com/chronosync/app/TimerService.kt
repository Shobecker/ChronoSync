package com.chronosync.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TimerService : Service() {

    private lateinit var prefs: SharedPreferences
    private lateinit var alarmManager: AlarmManager
    private var vibrator: Vibrator? = null

    companion object {
        const val CHANNEL_ID = "ChronoSync_Timer_Channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.chronosync.app.ACTION_START"
        const val ACTION_STOP = "com.chronosync.app.ACTION_STOP"
        const val ACTION_TRIGGER = "com.chronosync.app.ACTION_TRIGGER"

        const val PREFS_NAME = "ChronoSyncPrefs"
        const val KEY_INTERVAL = "interval_minutes"
        const val KEY_OFFSET_SECONDS = "offset_seconds"
        const val KEY_IS_RUNNING = "is_running"
        const val KEY_NEXT_TRIGGER = "next_trigger_time"
        const val KEY_START_TIME = "session_start_time"

        // Lifecycle memory tracker to prevent UI locks on crash
        @Volatile
        var isServiceRunning = false
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        when (action) {
            ACTION_START -> {
                val interval = intent.getIntExtra(KEY_INTERVAL, 15)
                val offset = intent.getIntExtra(KEY_OFFSET_SECONDS, -10)
                
                prefs.edit()
                    .putInt(KEY_INTERVAL, interval)
                    .putInt(KEY_OFFSET_SECONDS, offset)
                    .putBoolean(KEY_IS_RUNNING, true)
                    .putLong(KEY_START_TIME, System.currentTimeMillis())
                    .apply()

                startForegroundServiceCompat("Timer initialized. Scheduling first interval...")
                scheduleNextInterval()
            }
            ACTION_STOP -> {
                stopTimer()
            }
            ACTION_TRIGGER -> {
                handleIntervalTrigger()
            }
        }

        return START_STICKY
    }

    private fun handleIntervalTrigger() {
        // 1. Vibrate the phone
        triggerVibration()

        // 2. Play notification sound/alert update
        val nextTriggerTime = prefs.getLong(KEY_NEXT_TRIGGER, 0L)
        val timeString = if (nextTriggerTime > 0) {
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nextTriggerTime))
        } else {
            "just now"
        }
        
        updateNotification("Interval triggered at $timeString! Next interval scheduling...")

        // 3. Schedule next alarm
        scheduleNextInterval()
    }

    private fun scheduleNextInterval() {
        val interval = prefs.getInt(KEY_INTERVAL, 15)
        val offset = prefs.getInt(KEY_OFFSET_SECONDS, -10)
        val now = System.currentTimeMillis()

        val nextTrigger = IntervalCalculator.getNextAlarmTime(now, interval, offset)
        
        prefs.edit()
            .putLong(KEY_NEXT_TRIGGER, nextTrigger)
            .apply()

        // Create Alarm Intent
        val alarmIntent = Intent(this, TimerReceiver::class.java).apply {
            action = TimerReceiver.ACTION_ALARM_TRIGGER
        }

        val pendingIntent = PendingIntent.getBroadcast(
            this,
            0,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Check exact alarm permissions (especially relevant on Android 13/14)
        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            try {
                val alarmClockInfo = AlarmManager.AlarmClockInfo(nextTrigger, pendingIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            } catch (e: SecurityException) {
                scheduleInexactAlarm(nextTrigger, pendingIntent)
            }
        } else {
            scheduleInexactAlarm(nextTrigger, pendingIntent)
        }

        val nextTimeString = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nextTrigger))
        updateNotification("Timer Active. Next interval: $nextTimeString")
    }

    private fun scheduleInexactAlarm(triggerTime: Long, pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        } else {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }

    private fun triggerVibration() {
        val pattern = longArrayOf(0, 400, 200, 400, 200, 400) // Vibrate 400ms, pause 200ms (x3)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, -1)
        }
    }

    private fun stopTimer() {
        // Cancel alarm
        val alarmIntent = Intent(this, TimerReceiver::class.java).apply {
            action = TimerReceiver.ACTION_ALARM_TRIGGER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            0,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)

        // Update prefs
        prefs.edit()
            .putBoolean(KEY_IS_RUNNING, false)
            .putLong(KEY_NEXT_TRIGGER, 0L)
            .apply()

        // Stop foreground and service
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundServiceCompat(statusText: String) {
        val notification = createNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID, 
                notification, 
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(statusText: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, createNotification(statusText))
    }

    private fun createNotification(contentText: String): Notification {
        val stopIntent = Intent(this, TimerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mainActivityIntent = Intent(this, MainActivity::class.java)
        val mainActivityPendingIntent = PendingIntent.getActivity(
            this,
            2,
            mainActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ChronoSync Interval Timer")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(mainActivityPendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Timer", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "ChronoSync Background Service"
            val descriptionText = "Monitors and alerts for offset-anchored interval timer events."
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 400)
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        // Emergency cleanup if service is stopped
        prefs.edit()
            .putBoolean(KEY_IS_RUNNING, false)
            .putLong(KEY_NEXT_TRIGGER, 0L)
            .apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
