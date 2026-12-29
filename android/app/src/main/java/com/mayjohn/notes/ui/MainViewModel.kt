package com.mayjohn.notes.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.mayjohn.notes.data.AuthRepository
import com.mayjohn.notes.data.FirestoreNotesRepository
import com.mayjohn.notes.data.LocalNotesRepository
import com.mayjohn.notes.data.NotesRepository
import com.mayjohn.notes.data.model.AuthState
import com.mayjohn.notes.data.model.Category
import com.mayjohn.notes.data.model.DEFAULT_CATEGORIES
import com.mayjohn.notes.data.model.Note
import com.mayjohn.notes.data.model.SyncStatus
import com.mayjohn.notes.data.model.ThemePreference
import com.mayjohn.notes.notifications.NotificationHelper
import com.mayjohn.notes.widget.WidgetStateHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val authRepository = AuthRepository(application.applicationContext)

    val authState: StateFlow<AuthState> = authRepository.authState
    val isSigningIn: StateFlow<Boolean> = authRepository.isSigningIn
    val themePreference: StateFlow<ThemePreference> = authRepository.themePreference

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    private val _categories = MutableStateFlow<List<Category>>(DEFAULT_CATEGORIES)
    val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.LOCAL)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _activeCategory = MutableStateFlow("all")
    val activeCategory: StateFlow<String> = _activeCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _editingNote = MutableStateFlow<Note?>(null)
    val editingNote: StateFlow<Note?> = _editingNote.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var repository: NotesRepository? = null
    private var collectorJobs: List<Job> = emptyList()
    private var pendingOpenNoteId: String? = null
    private var pendingCreateType: String? = null

    init {
        viewModelScope.launch {
            authRepository.initialize()
        }
        viewModelScope.launch {
            authState.collect { state ->
                when (state) {
                    is AuthState.SignedIn -> attachRepository(isLocal = state.isLocalMode)
                    is AuthState.SignedOut -> detachRepository()
                    AuthState.Loading -> Unit
                }
            }
        }
    }

    private fun attachRepository(isLocal: Boolean) {
        detachRepository()
        val ctx = getApplication<Application>().applicationContext
        val onNotesChanged: (List<Note>) -> Unit = { list ->
            viewModelScope.launch {
                WidgetStateHelper.updateWidgetCache(ctx, list)
            }
        }

        val repo: NotesRepository = if (isLocal) {
            LocalNotesRepository(ctx, onNotesChanged)
        } else {
            NotificationHelper.schedulePeriodicSync(ctx)
            FirestoreNotesRepository(
                db = FirebaseFirestore.getInstance(),
                onPermissionDenied = {
                    val email = (authState.value as? AuthState.SignedIn)?.email.orEmpty()
                    authRepository.signOutWithError(
                        "A conta $email não tem permissão nas regras do Firebase. Apenas May e John podem acessar."
                    )
                },
                onDataChanged = onNotesChanged
            )
        }
        repository = repo
        repo.start()

        collectorJobs = listOf(
            viewModelScope.launch {
                repo.notes.collect { list ->
                    _notes.value = list
                    consumePendingDeepLink(list)
                }
            },
            viewModelScope.launch {
                repo.categories.collect { cats ->
                    _categories.value = cats
                    if (_activeCategory.value != "all" && cats.none { it.id == _activeCategory.value }) {
                        _activeCategory.value = "all"
                    }
                }
            },
            viewModelScope.launch {
                repo.syncStatus.collect { _syncStatus.value = it }
            }
        )
    }

    private fun detachRepository() {
        collectorJobs.forEach { it.cancel() }
        collectorJobs = emptyList()
        repository?.stop()
        repository = null
        _notes.value = emptyList()
        _editingNote.value = null
    }

    fun handleLaunchIntent(noteId: String?, createType: String?) {
        if (!noteId.isNullOrBlank()) {
            pendingOpenNoteId = noteId
            consumePendingDeepLink(_notes.value)
        } else if (!createType.isNullOrBlank()) {
            pendingCreateType = createType
            if (authState.value is AuthState.SignedIn) {
                openNew(createType)
                pendingCreateType = null
            }
        }
    }

    private fun consumePendingDeepLink(list: List<Note>) {
        val targetId = pendingOpenNoteId
        if (!targetId.isNullOrBlank()) {
            val found = list.find { it.id == targetId }
            if (found != null) {
                pendingOpenNoteId = null
                _editingNote.value = found
            }
        }
        val createType = pendingCreateType
        if (!createType.isNullOrBlank() && authState.value is AuthState.SignedIn) {
            pendingCreateType = null
            openNew(createType)
        }
    }

    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch {
            authRepository.signInWithGoogle(activity)
        }
    }

    fun signInWithGoogleBrowser(activity: Activity) {
        viewModelScope.launch {
            authRepository.signInWithGoogleBrowser(activity)
        }
    }

    fun startLocalDemoMode() {
        authRepository.startLocalDemoMode()
    }

    fun setPersona(persona: String) {
        viewModelScope.launch {
            authRepository.setPersona(persona)
            emitToast("Perfil: $persona")
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        authRepository.setThemePreference(pref)
    }

    fun signOut() {
        NotificationHelper.cancelPeriodicSync(getApplication())
        authRepository.signOut()
    }

    fun setActiveCategory(catId: String) {
        _activeCategory.value = catId
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openNote(note: Note) {
        _editingNote.value = note
    }

    fun openNew(type: String) {
        val initialCat = if (_activeCategory.value != "all") {
            _activeCategory.value
        } else {
            _categories.value.firstOrNull()?.id ?: "ideias"
        }
        val me = currentPersona()
        _editingNote.value = Note(
            id = "",
            type = type,
            category = initialCat,
            color = "default",
            createdBy = me,
            updatedBy = me
        )
    }

    fun closeEditor() {
        _editingNote.value = null
    }

    suspend fun saveNote(note: Note): Note? {
        val repo = repository ?: return null
        val saved = repo.saveNote(note, currentPersona())
        if (_editingNote.value != null) {
            _editingNote.value = saved
        }
        return saved
    }

    fun toggleChecklistItem(note: Note, itemId: String, checked: Boolean) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.toggleChecklistItem(note, itemId, checked, currentPersona())
        }
    }

    fun toggleNotify(noteId: String, enabled: Boolean) {
        val repo = repository ?: return
        val ctx = getApplication<Application>().applicationContext
        viewModelScope.launch {
            repo.setNotify(noteId, enabled)
            if (enabled) {
                NotificationHelper.schedulePeriodicSync(ctx)
                emitToast("🔔 Avisos ligados (verifica a cada ~15 min)")
            } else {
                emitToast("🔕 Avisos desligados")
            }
        }
    }

    fun deleteNote(noteId: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            _editingNote.value = null
            repo.deleteNote(noteId)
            emitToast("Nota excluída")
        }
    }

    fun addCategory(name: String, emoji: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.addCategory(name, emoji, currentPersona())
            emitToast("Pasta \"$name\" criada!")
        }
    }

    fun deleteCategory(categoryId: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.deleteCategory(categoryId)
            emitToast("Pasta removida")
        }
    }

    fun emitToast(message: String) {
        _toastMessage.tryEmit(message)
    }

    private fun currentPersona(): String {
        val p = (authState.value as? AuthState.SignedIn)?.persona
        return if (p == "May" || p == "John") p else "May"
    }

    override fun onCleared() {
        detachRepository()
        super.onCleared()
    }
}
