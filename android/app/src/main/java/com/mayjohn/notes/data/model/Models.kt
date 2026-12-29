package com.mayjohn.notes.data.model

data class ChecklistItem(
    val id: String = "",
    val text: String = "",
    val done: Boolean = false,
    val checkedBy: String? = null
)

data class Note(
    val id: String = "",
    val type: String = TYPE_NOTE,
    val title: String = "",
    val content: String = "",
    val contentHtml: String = "",
    val category: String = "ideias",
    val color: String = "default",
    val pinned: Boolean = false,
    val notify: Boolean = false,
    val items: List<ChecklistItem> = emptyList(),
    val createdBy: String = "May",
    val createdAt: Long = 0L,
    val updatedBy: String = "May",
    val updatedAt: Long = 0L
) {
    val isChecklist: Boolean get() = type == TYPE_CHECKLIST
    val isFullyCompleted: Boolean get() = isChecklist && items.isNotEmpty() && items.all { it.done }
    val sortedItems: List<ChecklistItem> get() = items.sortedBy { it.done }

    companion object {
        const val TYPE_NOTE = "note"
        const val TYPE_CHECKLIST = "checklist"

        fun normalizeColor(color: String?): String = when (color) {
            "rose", "lavender" -> "burgundy"
            "sage", "sky" -> "emerald"
            "emerald", "burgundy", "terracotta", "amber", "sand", "default" -> color
            else -> "default"
        }
    }
}

data class Category(
    val id: String = "",
    val name: String = "",
    val emoji: String = "📁",
    val isDefault: Boolean = false,
    val createdAt: Long = 0L,
    val createdBy: String = ""
)

val DEFAULT_CATEGORIES = listOf(
    Category(id = "casamento", name = "Casamento", emoji = "💍", isDefault = true),
    Category(id = "compras", name = "Compras", emoji = "🛒", isDefault = true),
    Category(id = "tarefas", name = "Tarefas", emoji = "✅", isDefault = true),
    Category(id = "ideias", name = "Ideias", emoji = "💡", isDefault = true)
)

enum class SyncStatus(val label: String) {
    SYNCED("Sincronizado"),
    SYNCING("Sincronizando..."),
    OFFLINE("Offline (salvo no celular)"),
    LOCAL("Modo Local")
}

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

sealed interface AuthState {
    data object Loading : AuthState
    data class SignedOut(val error: String? = null) : AuthState
    data class SignedIn(
        val uid: String,
        val email: String,
        val isLocalMode: Boolean,
        val persona: String
    ) : AuthState
}
