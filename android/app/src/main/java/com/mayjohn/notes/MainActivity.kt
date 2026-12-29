package com.mayjohn.notes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mayjohn.notes.data.model.AuthState
import com.mayjohn.notes.data.model.ThemePreference
import com.mayjohn.notes.notifications.NotificationHelper
import com.mayjohn.notes.ui.MainViewModel
import com.mayjohn.notes.ui.screens.EditorScreen
import com.mayjohn.notes.ui.screens.HomeScreen
import com.mayjohn.notes.ui.screens.LoginScreen
import com.mayjohn.notes.ui.screens.PersonaPickerDialog
import com.mayjohn.notes.ui.theme.MayJohnTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        setContent {
            val authState by viewModel.authState.collectAsStateWithLifecycle()
            val isSigningIn by viewModel.isSigningIn.collectAsStateWithLifecycle()
            val notes by viewModel.notes.collectAsStateWithLifecycle()
            val categories by viewModel.categories.collectAsStateWithLifecycle()
            val activeCategory by viewModel.activeCategory.collectAsStateWithLifecycle()
            val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
            val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
            val editingNote by viewModel.editingNote.collectAsStateWithLifecycle()
            val themePref by viewModel.themePreference.collectAsStateWithLifecycle()

            val darkTheme = when (themePref) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                viewModel.toastMessage.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            val notifPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    NotificationHelper.schedulePeriodicSync(this@MainActivity)
                } else {
                    viewModel.emitToast("Permita notificações nas configurações do app para receber avisos.")
                }
            }

            val requestNotifPermissionIfNeeded: () -> Unit = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !NotificationHelper.hasPermission(this@MainActivity)
                ) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            MayJohnTheme(darkTheme = darkTheme) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { _ ->
                    when (val auth = authState) {
                        AuthState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        is AuthState.SignedOut -> {
                            LoginScreen(
                                errorMessage = auth.error,
                                hasGoogleServices = viewModel.authRepository.isFirebaseAvailable,
                                isSigningIn = isSigningIn,
                                onGoogleSignIn = { viewModel.signInWithGoogle(this@MainActivity) },
                                onGoogleBrowserSignIn = { viewModel.signInWithGoogleBrowser(this@MainActivity) },
                                onLocalDemoMode = { viewModel.startLocalDemoMode() }
                            )
                        }

                        is AuthState.SignedIn -> {
                            AnimatedContent(
                                targetState = editingNote,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "mainEditorTransition"
                            ) { activeDraft ->
                                if (activeDraft != null) {
                                    EditorScreen(
                                        initialNote = activeDraft,
                                        categories = categories,
                                        currentPersona = auth.persona.ifBlank { "May" },
                                        onSave = { viewModel.saveNote(it) },
                                        onDelete = { viewModel.deleteNote(it) },
                                        onRequestNotifPermission = requestNotifPermissionIfNeeded,
                                        onClose = { viewModel.closeEditor() },
                                        onToast = { viewModel.emitToast(it) }
                                    )
                                } else {
                                    HomeScreen(
                                        notes = notes,
                                        categories = categories,
                                        activeCategory = activeCategory,
                                        searchQuery = searchQuery,
                                        syncStatus = syncStatus,
                                        persona = auth.persona,
                                        email = auth.email,
                                        isDarkTheme = darkTheme,
                                        themePreference = themePref,
                                        onSelectCategory = { viewModel.setActiveCategory(it) },
                                        onSearchChange = { viewModel.setSearchQuery(it) },
                                        onOpenNote = { viewModel.openNote(it) },
                                        onNewNote = { viewModel.openNew("note") },
                                        onNewChecklist = { viewModel.openNew("checklist") },
                                        onToggleCheckItem = { n, itemId, done ->
                                            viewModel.toggleChecklistItem(n, itemId, done)
                                        },
                                        onToggleNotify = { noteId, enabled ->
                                            if (enabled) requestNotifPermissionIfNeeded()
                                            viewModel.toggleNotify(noteId, enabled)
                                        },
                                        onAddCategory = { name, emoji -> viewModel.addCategory(name, emoji) },
                                        onDeleteCategory = { viewModel.deleteCategory(it) },
                                        onChangePersona = { viewModel.setPersona(it) },
                                        onChangeTheme = { viewModel.setThemePreference(it) },
                                        onSignOut = { viewModel.signOut() }
                                    )
                                }
                            }

                            if (auth.persona.isBlank()) {
                                PersonaPickerDialog(onSelect = { viewModel.setPersona(it) })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        val noteId = intent?.getStringExtra(EXTRA_NOTE_ID)
        val createType = intent?.getStringExtra(EXTRA_CREATE_TYPE)
        if (!noteId.isNullOrBlank() || !createType.isNullOrBlank()) {
            viewModel.handleLaunchIntent(noteId, createType)
        }
    }

    companion object {
        const val EXTRA_NOTE_ID = "extra_note_id"
        const val EXTRA_CREATE_TYPE = "extra_create_type"
    }
}
