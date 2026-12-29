package com.mayjohn.notes.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mayjohn.notes.MainActivity
import com.mayjohn.notes.R
import java.util.concurrent.TimeUnit

object NotificationHelper {
    const val CHANNEL_ID = "notes_updates"
    private const val WORK_NAME = "may_john_notes_periodic_sync"
    private const val PREFS = "mj_notif_prefs"
    private const val KEY_LAST_CHECKED = "last_checked_at"
    private const val KEY_SEEN_IDS = "seen_change_ids"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Atualizações de Notas",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisa quando May ou John alterar uma nota ou lista com sininho ligado"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun markCheckedNow(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECKED, System.currentTimeMillis())
            .apply()
    }

    fun getLastChecked(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getLong(KEY_LAST_CHECKED, 0L)
        if (saved == 0L) {
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_CHECKED, now).apply()
            return now
        }
        return saved
    }

    fun hasSeenChange(context: Context, changeId: String): Boolean {
        if (changeId.isBlank()) return false
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SEEN_IDS, "") ?: ""
        return raw.split(",").contains(changeId)
    }

    fun markSeenChange(context: Context, changeId: String) {
        if (changeId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = (prefs.getString(KEY_SEEN_IDS, "") ?: "")
            .split(",")
            .filter { it.isNotBlank() }
            .toMutableList()
        if (changeId !in list) {
            list.add(changeId)
            val trimmed = list.takeLast(60).joinToString(",")
            prefs.edit().putString(KEY_SEEN_IDS, trimmed).apply()
        }
    }

    fun schedulePeriodicSync(context: Context) {
        ensureChannel(context)
        // Inicializa o marcador se for a primeira vez para não disparar histórico antigo
        getLastChecked(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<NotesSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPeriodicSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun showNoteNotification(context: Context, noteId: String, title: String, body: String) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_NOTE_ID, noteId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            noteId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(noteId.hashCode(), notification)
        }
    }
}
