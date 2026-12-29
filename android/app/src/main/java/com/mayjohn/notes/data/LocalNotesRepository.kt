package com.mayjohn.notes.data

import android.content.Context
import com.mayjohn.notes.data.model.Category
import com.mayjohn.notes.data.model.ChecklistItem
import com.mayjohn.notes.data.model.DEFAULT_CATEGORIES
import com.mayjohn.notes.data.model.Note
import com.mayjohn.notes.data.model.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.UUID

/**
 * Repositório local em SharedPreferences para testes e uso offline sem Firebase configurado.
 */
class LocalNotesRepository(
    context: Context? = null,
    private val onDataChanged: ((List<Note>) -> Unit)? = null
) : NotesRepository {

    private val prefs = context?.getSharedPreferences("mj_local_store", Context.MODE_PRIVATE)

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    override val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    private val _categories = MutableStateFlow<List<Category>>(DEFAULT_CATEGORIES)
    override val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.LOCAL)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private var customCategories: MutableList<Category> = mutableListOf()

    override fun start() {
        val rawNotes = prefs?.getString(KEY_NOTES, null)
        val loadedNotes = if (rawNotes != null) {
            decodeNotes(rawNotes)
        } else {
            seedNotes().also { persistNotes(it) }
        }
        _notes.value = loadedNotes.sortedByDescending { it.updatedAt }

        val rawCats = prefs?.getString(KEY_CATS, null)
        customCategories = if (rawCats != null) decodeCategories(rawCats).toMutableList() else mutableListOf()
        _categories.value = DEFAULT_CATEGORIES + customCategories
        onDataChanged?.invoke(_notes.value)
    }

    override fun stop() = Unit

    override suspend fun saveNote(note: Note, persona: String): Note {
        val now = System.currentTimeMillis()
        val id = note.id.ifBlank { "note_${now}_${UUID.randomUUID().toString().take(6)}" }
        val saved = note.copy(
            id = id,
            title = note.title.trim(),
            createdBy = note.createdBy.ifBlank { persona },
            createdAt = if (note.createdAt > 0L) note.createdAt else now,
            updatedBy = persona,
            updatedAt = now
        )
        val updated = _notes.value.filterNot { it.id == id } + saved
        val sorted = updated.sortedByDescending { it.updatedAt }
        _notes.value = sorted
        persistNotes(sorted)
        onDataChanged?.invoke(sorted)
        return saved
    }

    override suspend fun setNotify(noteId: String, enabled: Boolean) {
        val updated = _notes.value.map { if (it.id == noteId) it.copy(notify = enabled) else it }
        _notes.value = updated
        persistNotes(updated)
    }

    override suspend fun toggleChecklistItem(note: Note, itemId: String, checked: Boolean, persona: String) {
        val updatedItems = note.items.map { item ->
            if (item.id == itemId) {
                item.copy(done = checked, checkedBy = if (checked) persona else null)
            } else {
                item
            }
        }
        saveNote(note.copy(items = updatedItems), persona)
    }

    override suspend fun deleteNote(noteId: String) {
        val updated = _notes.value.filterNot { it.id == noteId }
        _notes.value = updated
        persistNotes(updated)
        onDataChanged?.invoke(updated)
    }

    override suspend fun addCategory(name: String, emoji: String, persona: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val slug = Normalizer.normalize(clean.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("[\\p{InCombiningDiacriticalMarks}]"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "pasta" }
        val cat = Category(
            id = "$slug-${System.currentTimeMillis().toString(36).takeLast(4)}",
            name = clean,
            emoji = emoji.trim().ifBlank { "📁" },
            isDefault = false,
            createdAt = System.currentTimeMillis(),
            createdBy = persona
        )
        customCategories.add(cat)
        _categories.value = DEFAULT_CATEGORIES + customCategories
        persistCategories(customCategories)
    }

    override suspend fun deleteCategory(categoryId: String) {
        customCategories.removeAll { it.id == categoryId }
        _categories.value = DEFAULT_CATEGORIES + customCategories
        persistCategories(customCategories)
    }

    private fun persistNotes(list: List<Note>) {
        prefs?.edit()?.putString(KEY_NOTES, encodeNotes(list))?.apply()
    }

    private fun persistCategories(list: List<Category>) {
        prefs?.edit()?.putString(KEY_CATS, encodeCategories(list))?.apply()
    }

    private fun seedNotes(): List<Note> {
        val now = System.currentTimeMillis()
        return listOf(
            Note(
                id = "demo-1",
                type = Note.TYPE_CHECKLIST,
                title = "Lista de Compras da Semana",
                content = "Lembrar de olhar a validade dos laticínios",
                category = "compras",
                color = "emerald",
                pinned = true,
                items = listOf(
                    ChecklistItem("i1", "Café especial em grãos", true, "John"),
                    ChecklistItem("i2", "Frutas (morango, banana e uva)", false, null),
                    ChecklistItem("i3", "Azeite extra virgem", false, null)
                ),
                createdBy = "May",
                updatedBy = "John",
                createdAt = now - 3_600_000L,
                updatedAt = now - 600_000L
            ),
            Note(
                id = "demo-2",
                type = Note.TYPE_NOTE,
                title = "Ideias para a Lua de Mel ✨",
                content = "• Pesquisar pousadas aconchegantes na serra\n• Separar documentos e reservas com antecedência\n• Montar playlist da viagem juntos!",
                contentHtml = "<ul><li>Pesquisar pousadas <b>aconchegantes</b> na serra</li><li>Separar documentos e reservas com antecedência</li><li>Montar <i>playlist</i> da viagem juntos!</li></ul>",
                category = "casamento",
                color = "burgundy",
                pinned = false,
                createdBy = "May",
                updatedBy = "May",
                createdAt = now - 7_200_000L,
                updatedAt = now - 3_600_000L
            )
        )
    }

    companion object {
        private const val KEY_NOTES = "notes_json"
        private const val KEY_CATS = "cats_json"

        fun encodeNotes(notes: List<Note>): String {
            val arr = JSONArray()
            notes.forEach { n ->
                val obj = JSONObject()
                obj.put("id", n.id)
                obj.put("type", n.type)
                obj.put("title", n.title)
                obj.put("content", n.content)
                obj.put("contentHtml", n.contentHtml)
                obj.put("category", n.category)
                obj.put("color", n.color)
                obj.put("pinned", n.pinned)
                obj.put("notify", n.notify)
                obj.put("createdBy", n.createdBy)
                obj.put("createdAt", n.createdAt)
                obj.put("updatedBy", n.updatedBy)
                obj.put("updatedAt", n.updatedAt)
                val itemsArr = JSONArray()
                n.items.forEach { item ->
                    itemsArr.put(
                        JSONObject()
                            .put("id", item.id)
                            .put("text", item.text)
                            .put("done", item.done)
                            .put("checkedBy", item.checkedBy ?: JSONObject.NULL)
                    )
                }
                obj.put("items", itemsArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeNotes(json: String): List<Note> {
            val arr = JSONArray(json)
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                    val items = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val itObj = itemsArr.getJSONObject(j)
                            add(
                                ChecklistItem(
                                    id = itObj.optString("id"),
                                    text = itObj.optString("text"),
                                    done = itObj.optBoolean("done", false),
                                    checkedBy = itObj.optString("checkedBy").takeIf { it.isNotBlank() && it != "null" }
                                )
                            )
                        }
                    }
                    add(
                        Note(
                            id = obj.optString("id"),
                            type = obj.optString("type", Note.TYPE_NOTE),
                            title = obj.optString("title"),
                            content = obj.optString("content"),
                            contentHtml = obj.optString("contentHtml"),
                            category = obj.optString("category", "ideias"),
                            color = Note.normalizeColor(obj.optString("color", "default")),
                            pinned = obj.optBoolean("pinned", false),
                            notify = obj.optBoolean("notify", false),
                            items = items,
                            createdBy = obj.optString("createdBy", "May"),
                            createdAt = obj.optLong("createdAt", 0L),
                            updatedBy = obj.optString("updatedBy", "May"),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }

        private fun encodeCategories(list: List<Category>): String {
            val arr = JSONArray()
            list.forEach { c ->
                arr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("emoji", c.emoji)
                        .put("createdAt", c.createdAt)
                        .put("createdBy", c.createdBy)
                )
            }
            return arr.toString()
        }

        private fun decodeCategories(json: String): List<Category> {
            val arr = JSONArray(json)
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        Category(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            emoji = o.optString("emoji", "📁"),
                            isDefault = false,
                            createdAt = o.optLong("createdAt", 0L),
                            createdBy = o.optString("createdBy")
                        )
                    )
                }
            }
        }
    }
}
