package com.mayjohn.notes.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mayjohn.notes.MainActivity
import com.mayjohn.notes.data.LocalNotesRepository
import com.mayjohn.notes.data.model.Note

object WidgetStateHelper {
    private const val PREFS = "mj_widget_cache"
    private const val KEY_TOP_NOTE = "top_note_json"

    suspend fun updateWidgetCache(context: Context, notes: List<Note>) {
        val top = notes.firstOrNull { it.pinned } ?: notes.firstOrNull()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (top != null) {
            prefs.edit().putString(KEY_TOP_NOTE, LocalNotesRepository.encodeNotes(listOf(top))).apply()
        } else {
            prefs.edit().remove(KEY_TOP_NOTE).apply()
        }
        runCatching { MayJohnWidget().updateAll(context) }
    }

    fun readTopNote(context: Context): Note? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TOP_NOTE, null) ?: return null
        return runCatching { LocalNotesRepository.decodeNotes(raw).firstOrNull() }.getOrNull()
    }
}

class MayJohnWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val note = WidgetStateHelper.readTopNote(context)
        provideContent {
            MayJohnWidgetContent(context = context, note = note)
        }
    }
}

class MayJohnWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MayJohnWidget()
}

@Composable
private fun MayJohnWidgetContent(context: Context, note: Note?) {
    val ivory = ColorProvider(Color(0xFFF3F0E9))
    val emerald = ColorProvider(Color(0xFF00544A))
    val terracotta = ColorProvider(Color(0xFFA63803))
    val darkText = ColorProvider(Color(0xFF1F2422))
    val mutedText = ColorProvider(Color(0xFF665C52))
    val white = ColorProvider(Color.White)

    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (note != null) putExtra(MainActivity.EXTRA_NOTE_ID, note.id)
    }
    val newListIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_CREATE_TYPE, Note.TYPE_CHECKLIST)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(ivory)
            .clickable(actionStartActivity(openIntent))
    ) {
        // Cabeçalho Esmeralda
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(emerald)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "May & John",
                style = TextStyle(
                    color = white,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "+ Lista",
                style = TextStyle(
                    color = white,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier
                    .cornerRadius(12.dp)
                    .background(terracotta)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
                    .clickable(actionStartActivity(newListIntent))
            )
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            if (note == null) {
                Text(
                    text = "Toque para abrir suas notas",
                    style = TextStyle(color = mutedText, fontSize = 13.sp)
                )
            } else {
                val titleText = buildString {
                    if (note.pinned) append("📌 ")
                    append(note.title.ifBlank { "Nota sem título" })
                }
                Text(
                    text = titleText,
                    style = TextStyle(
                        color = darkText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )

                Spacer(GlanceModifier.height(6.dp))

                if (note.isChecklist && note.items.isNotEmpty()) {
                    val done = note.items.count { it.done }
                    Text(
                        text = "$done/${note.items.size} concluído(s)",
                        style = TextStyle(color = terracotta, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    note.sortedItems.take(4).forEach { item ->
                        Text(
                            text = "${if (item.done) "☑" else "☐"} ${item.text}",
                            style = TextStyle(
                                color = if (item.done) mutedText else darkText,
                                fontSize = 13.sp
                            ),
                            maxLines = 1
                        )
                    }
                    if (note.items.size > 4) {
                        Text(
                            text = "+ ${note.items.size - 4} item(ns)...",
                            style = TextStyle(color = mutedText, fontSize = 11.sp)
                        )
                    }
                } else {
                    Text(
                        text = note.content.ifBlank { "Toque para editar" },
                        style = TextStyle(color = mutedText, fontSize = 13.sp),
                        maxLines = 4
                    )
                }
            }
        }
    }
}
