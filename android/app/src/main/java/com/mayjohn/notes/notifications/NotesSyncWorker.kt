package com.mayjohn.notes.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.mayjohn.notes.BuildConfig
import kotlinx.coroutines.tasks.await

/**
 * Worker nativo periódico (a cada ~15 min, 100% gratuito e sem servidor externo).
 * Verifica notas com sininho (notify == true) atualizadas pela outra pessoa no Firestore
 * e dispara notificações nativas na bandeja do Android.
 */
class NotesSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @Suppress("UNCHECKED_CAST")
    override suspend fun doWork(): Result {
        if (!BuildConfig.HAS_GOOGLE_SERVICES) return Result.success()
        if (!NotificationHelper.hasPermission(applicationContext)) return Result.success()

        return try {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            val user = FirebaseAuth.getInstance().currentUser ?: return Result.success()
            if (user.uid.isBlank()) return Result.success()

            val myPersona = applicationContext
                .getSharedPreferences("mj_prefs", Context.MODE_PRIVATE)
                .getString("persona", "") ?: ""
            if (myPersona.isBlank()) return Result.success()

            val lastChecked = NotificationHelper.getLastChecked(applicationContext)
            // Janela com pequena sobreposição de 2 min para tolerar variação de relógio
            val since = (lastChecked - 2 * 60_000L).coerceAtLeast(0L)

            val snap = FirebaseFirestore.getInstance()
                .collection("notes")
                .whereGreaterThan("updatedAt", since)
                .get(Source.SERVER)
                .await()

            for (doc in snap.documents) {
                val notify = doc.getBoolean("notify") ?: false
                if (!notify) continue

                val updatedBy = doc.getString("updatedBy") ?: continue
                if (updatedBy == myPersona) continue

                val lastChange = doc.get("lastChange") as? Map<String, Any?>
                val changeId = (lastChange?.get("id") as? String)
                    ?: "${doc.id}_${doc.getLong("updatedAt") ?: 0L}"
                if (NotificationHelper.hasSeenChange(applicationContext, changeId)) continue

                val title = doc.getString("title")?.takeIf { it.isNotBlank() } ?: "May & John"
                val body = (lastChange?.get("text") as? String)?.takeIf { it.isNotBlank() }
                    ?: "$updatedBy atualizou \"$title\""

                NotificationHelper.showNoteNotification(
                    context = applicationContext,
                    noteId = doc.id,
                    title = "May & John",
                    body = body
                )
                NotificationHelper.markSeenChange(applicationContext, changeId)
            }

            NotificationHelper.markCheckedNow(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
