package com.caelis.app.agent

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.caelis.app.MainActivity
import com.caelis.app.R
import com.caelis.app.data.Store
import java.util.Calendar
import java.util.concurrent.TimeUnit

object Notify {
    const val CH_BRIEF = "brief"
    const val CH_CHECKIN = "checkin"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_BRIEF, "Morning brief", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_CHECKIN, "Reminders & check-ins", NotificationManager.IMPORTANCE_HIGH))
    }

    fun post(ctx: Context, channel: String, id: Int, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFE2B857.toInt())
            .setContentTitle(title)
            .setContentText(text.lineSequence().firstOrNull { it.isNotBlank() } ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.replace("**", "")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }
}

class BriefWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val agent = Agent.get(applicationContext)
        if (agent.store.settings.value.briefEnabled) {
            agent.morningBrief()?.let { Notify.post(applicationContext, Notify.CH_BRIEF, 1, "Your morning brief", it) }
        }
        Scheduler.scheduleBrief(applicationContext)
        return Result.success()
    }
}

class CheckInWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val agent = Agent.get(applicationContext)
        if (agent.store.settings.value.checkInsEnabled) {
            agent.dueReminders()?.let { Notify.post(applicationContext, Notify.CH_CHECKIN, 2, "Caelis", it) }
        }
        return Result.success()
    }
}

object Scheduler {
    private const val BRIEF = "caelis_brief"
    private const val CHECKIN = "caelis_checkin"

    fun scheduleAll(ctx: Context) { scheduleBrief(ctx); scheduleCheckIns(ctx) }

    fun scheduleBrief(ctx: Context) {
        val s = Store.get(ctx).settings.value
        val wm = WorkManager.getInstance(ctx)
        if (!s.briefEnabled) { wm.cancelUniqueWork(BRIEF); return }
        val now = Calendar.getInstance()
        val next = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, s.briefHour); set(Calendar.MINUTE, s.briefMinute); set(Calendar.SECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val req = OneTimeWorkRequestBuilder<BriefWorker>()
            .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().build())
            .build()
        wm.enqueueUniqueWork(BRIEF, ExistingWorkPolicy.REPLACE, req)
    }

    fun scheduleCheckIns(ctx: Context) {
        val s = Store.get(ctx).settings.value
        val wm = WorkManager.getInstance(ctx)
        if (!s.checkInsEnabled) { wm.cancelUniqueWork(CHECKIN); return }

        val req = PeriodicWorkRequestBuilder<CheckInWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(CHECKIN, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun briefNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueue(OneTimeWorkRequestBuilder<BriefWorker>().build())
    }
}
