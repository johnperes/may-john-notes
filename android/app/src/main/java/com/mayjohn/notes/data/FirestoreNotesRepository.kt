package com.mayjohn.notes.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.mayjohn.notes.data.model.Category
import com.mayjohn.notes.data.model.ChecklistItem
import com.mayjohn.notes.data.model.DEFAULT_CATEGORIES
import com.mayjohn.notes.data.model.Note
import com.mayjohn.notes.data.model.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.text.Normalizer
import java.util.UUID

/**
 * Repositório Firestore 100% compatível com o schema da versão web (coleções notes e categories).
 */
class FirestoreNotesRepository(
    private val db: FirebaseFirestore,
    private val onPermissionDenied: () -> Unit,
    private val onDataChanged: ((List<Note>) -> Unit)? = null
) : NotesRepository {

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    override val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    private val _categories = MutableStateFlow<List<Category>>(DEFAULT_CATEGORIES)
    override val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.SYNCING)
    override val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private var notesListener: ListenerRegistration? = null
    private var catsListener: ListenerRegistration? = null

    override fun start() {
        stop()
        notesListener = db.collection("notes")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        onPermissionDenied()
                    } else {
                        _syncStatus.value = SyncStatus.OFFLINE
                    }
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                val list = snapshot.documents.mapNotNull { it.toNote() }
                _notes.value = list
                onDataChanged?.invoke(list)

                _syncStatus.value = when {
                    snapshot.metadata.isFromCache -> SyncStatus.OFFLINE
                    snapshot.metadata.hasPendingWrites() -> SyncStatus.SYNCING
                    else -> SyncStatus.SYNCED
                }
            }

        catsListener = db.collection("categories")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val custom = snapshot.documents.mapNotNull { doc ->
                    val name = doc.getString("name") ?: return@mapNotNull null
                    Category(
                        id = doc.id,
                        name = name,
                        emoji = doc.getString("emoji") ?: "📁",
                        isDefault = false,
                        createdAt = doc.getLong("createdAt") ?: 0L,
                        createdBy = doc.getString("createdBy") ?: ""
                    )
                }
                _categories.value = DEFAULT_CATEGORIES + custom
            }
    }

    override fun stop() {
        notesListener?.remove()
        notesListener = null
        catsListener?.remove()
        catsListener = null
    }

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

        val prev = _notes.value.find { it.id == id }
        val lastChange = RichTextConverter.computeLastChange(prev, saved, persona, now)

        val payload = hashMapOf<String, Any?>(
            "type" to saved.type,
            "title" to saved.title,
            "content" to saved.content,
            "contentHtml" to saved.contentHtml,
            "category" to saved.category,
            "color" to saved.color,
            "pinned" to saved.pinned,
            "notify" to saved.notify,
            "items" to saved.items.map { item ->
                hashMapOf<String, Any?>(
                    "id" to item.id,
                    "text" to item.text,
                    "done" to item.done,
                    "checkedBy" to item.checkedBy
                )
            },
            "createdBy" to saved.createdBy,
            "createdAt" to saved.createdAt,
            "updatedBy" to saved.updatedBy,
            "updatedAt" to saved.updatedAt,
            "lastChange" to lastChange
        )

        db.collection("notes").document(id).set(payload, SetOptions.merge()).await()
        return saved
    }

    override suspend fun setNotify(noteId: String, enabled: Boolean) {
        if (noteId.isBlank()) return
        db.collection("notes").document(noteId).update("notify", enabled).await()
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
        if (noteId.isBlank()) return
        db.collection("notes").document(noteId).delete().await()
    }

    override suspend fun addCategory(name: String, emoji: String, persona: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val slug = Normalizer.normalize(clean.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("[\\p{InCombiningDiacriticalMarks}]"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "pasta" }
        val id = "$slug-${System.currentTimeMillis().toString(36).takeLast(4)}"
        val payload = hashMapOf(
            "name" to clean,
            "emoji" to emoji.trim().ifBlank { "📁" },
            "createdAt" to System.currentTimeMillis(),
            "createdBy" to persona
        )
        db.collection("categories").document(id).set(payload).await()
    }

    override suspend fun deleteCategory(categoryId: String) {
        db.collection("categories").document(categoryId).delete().await()
    }

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toNote(): Note? {
        val rawItems = get("items") as? List<Map<String, Any?>> ?: emptyList()
        val items = rawItems.map { m ->
            ChecklistItem(
                id = (m["id"] as? String).orEmpty(),
                text = (m["text"] as? String).orEmpty(),
                done = (m["done"] as? Boolean) ?: false,
                checkedBy = m["checkedBy"] as? String
            )
        }
        return Note(
            id = id,
            type = getString("type") ?: Note.TYPE_NOTE,
            title = getString("title") ?: "",
            content = getString("content") ?: "",
            contentHtml = getString("contentHtml") ?: "",
            category = getString("category") ?: "ideias",
            color = Note.normalizeColor(getString("color")),
            pinned = getBoolean("pinned") ?: false,
            notify = getBoolean("notify") ?: false,
            items = items,
            createdBy = getString("createdBy") ?: "May",
            createdAt = getLong("createdAt") ?: 0L,
            updatedBy = getString("updatedBy") ?: (getString("createdBy") ?: "May"),
            updatedAt = getLong("updatedAt") ?: 0L
        )
    }
}
