package com.mayjohn.notes.data

import com.mayjohn.notes.data.model.Category
import com.mayjohn.notes.data.model.Note
import com.mayjohn.notes.data.model.SyncStatus
import kotlinx.coroutines.flow.StateFlow

interface NotesRepository {
    val notes: StateFlow<List<Note>>
    val categories: StateFlow<List<Category>>
    val syncStatus: StateFlow<SyncStatus>

    fun start()
    fun stop()

    suspend fun saveNote(note: Note, persona: String): Note
    suspend fun setNotify(noteId: String, enabled: Boolean)
    suspend fun toggleChecklistItem(note: Note, itemId: String, checked: Boolean, persona: String)
    suspend fun deleteNote(noteId: String)
    suspend fun addCategory(name: String, emoji: String, persona: String)
    suspend fun deleteCategory(categoryId: String)
}
