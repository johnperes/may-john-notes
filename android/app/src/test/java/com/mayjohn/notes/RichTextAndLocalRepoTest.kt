package com.mayjohn.notes

import com.mayjohn.notes.data.LocalNotesRepository
import com.mayjohn.notes.data.RichTextConverter
import com.mayjohn.notes.data.model.ChecklistItem
import com.mayjohn.notes.data.model.Note
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextAndLocalRepoTest {

    @Test
    fun sanitizeHtml_removesScriptsAndAttributes() {
        val raw = """<div onclick="x()">oi<script>alert(1)</script><b style="color:red">a</b><img src=x></div>"""
        assertEquals("<div>oi<b>a</b></div>", RichTextConverter.sanitizeHtml(raw))
    }

    @Test
    fun htmlToWhatsApp_convertsFormattingAndSpaces() {
        val html = "<div>oi <b>negrito </b> <i>it</i> <s>tx</s></div>"
        assertEquals("oi *negrito*  _it_ ~tx~", RichTextConverter.htmlToWhatsApp(html))
    }

    @Test
    fun markupToHtml_roundTripsWithWhatsAppAndPlainText() {
        val markup = "Ver *hotel* e _passagem_\n• Café\n• *Pão*\n1. Primeiro\n2. Segundo"
        val html = RichTextConverter.markupToHtml(markup)
        assertEquals(
            "Ver *hotel* e _passagem_\n• Café\n• *Pão*\n1. Primeiro\n2. Segundo",
            RichTextConverter.htmlToWhatsApp(html)
        )
        assertEquals(
            "Ver hotel e passagem\n• Café\n• Pão\n1. Primeiro\n2. Segundo",
            RichTextConverter.htmlToPlainText(html)
        )
    }

    @Test
    fun buildShareText_formatsChecklistWithCheckboxes() {
        val note = Note(
            type = Note.TYPE_CHECKLIST,
            title = "Compras",
            items = listOf(
                ChecklistItem("1", "Café", true, "John"),
                ChecklistItem("2", "Pão", false, null)
            ),
            content = "Olhar validade"
        )
        assertEquals(
            "*Compras*\n\n☑ Café\n☐ Pão\n\nOlhar validade",
            RichTextConverter.buildShareText(note)
        )
    }

    @Test
    fun localNotesRepository_savesTogglesAndDeletes() = runBlocking {
        val repo = LocalNotesRepository(context = null)
        repo.start()
        assertTrue(repo.notes.value.size >= 2)

        val saved = repo.saveNote(
            Note(
                type = Note.TYPE_CHECKLIST,
                title = "Mala",
                items = listOf(ChecklistItem("i1", "Passaporte", false, null))
            ),
            persona = "May"
        )
        assertTrue(saved.id.isNotBlank())
        assertEquals("May", saved.createdBy)

        repo.toggleChecklistItem(saved, "i1", true, "John")
        val updated = repo.notes.value.first { it.id == saved.id }
        assertTrue(updated.items.first().done)
        assertEquals("John", updated.items.first().checkedBy)

        repo.deleteNote(saved.id)
        assertTrue(repo.notes.value.none { it.id == saved.id })
    }
}
