package com.mayjohn.notes.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mayjohn.notes.data.model.Category
import com.mayjohn.notes.data.model.Note
import com.mayjohn.notes.data.model.SyncStatus
import com.mayjohn.notes.data.model.ThemePreference
import com.mayjohn.notes.ui.theme.LocalMayJohnColors
import com.mayjohn.notes.ui.theme.PaletteAmber
import com.mayjohn.notes.ui.theme.PaletteEmerald
import com.mayjohn.notes.ui.theme.PaletteTerracotta
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    notes: List<Note>,
    categories: List<Category>,
    activeCategory: String,
    searchQuery: String,
    syncStatus: SyncStatus,
    persona: String,
    email: String,
    isDarkTheme: Boolean,
    themePreference: ThemePreference,
    onSelectCategory: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenNote: (Note) -> Unit,
    onNewNote: () -> Unit,
    onNewChecklist: () -> Unit,
    onToggleCheckItem: (Note, String, Boolean) -> Unit,
    onToggleNotify: (String, Boolean) -> Unit,
    onAddCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onChangePersona: (String) -> Unit,
    onChangeTheme: (ThemePreference) -> Unit,
    onSignOut: () -> Unit
) {
    val extra = LocalMayJohnColors.current
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    val filtered = remember(notes, activeCategory, searchQuery, categories) {
        val q = searchQuery.trim().lowercase()
        notes.filter { note ->
            if (activeCategory != "all" && note.category != activeCategory) return@filter false
            if (q.isEmpty()) return@filter true
            val catName = categories.find { it.id == note.category }?.name.orEmpty()
            note.title.lowercase().contains(q) ||
                note.content.lowercase().contains(q) ||
                catName.lowercase().contains(q) ||
                note.items.any { it.text.lowercase().contains(q) }
        }
    }

    val pinned = remember(filtered) { filtered.filter { it.pinned } }
    val activeOthers = remember(filtered) { filtered.filter { !it.pinned && !it.isFullyCompleted } }
    val completedLists = remember(filtered) { filtered.filter { !it.pinned && it.isFullyCompleted } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    // Header principal
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "May & John",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            SyncStatusPill(syncStatus)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    onChangeTheme(if (isDarkTheme) ThemePreference.LIGHT else ThemePreference.DARK)
                                }
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Alternar tema",
                                    tint = extra.textMuted
                                )
                            }

                            PersonaPillButton(
                                persona = persona.ifBlank { "May" },
                                onClick = { showAccountDialog = true }
                            )
                        }
                    }

                    // Busca
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        placeholder = {
                            Text(
                                "Buscar notas, itens, pastas...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extra.textMuted
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = extra.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Limpar busca")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Spacer(Modifier.height(10.dp))

                    // Barra de Pastas / Categorias
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryChip(
                            label = "Todas",
                            selected = activeCategory == "all",
                            onClick = { onSelectCategory("all") }
                        )
                        categories.forEach { cat ->
                            CategoryChip(
                                label = "${cat.emoji} ${cat.name}",
                                selected = activeCategory == cat.id,
                                onClick = { onSelectCategory(cat.id) }
                            )
                        }
                        Surface(
                            onClick = { showCategoriesDialog = true },
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, extra.accentWarm)
                        ) {
                            Text(
                                text = "+ Pasta",
                                style = MaterialTheme.typography.labelMedium,
                                color = extra.accentWarm,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                }
            }
        },
        floatingActionButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExtendedFloatingActionButton(
                    onClick = onNewChecklist,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = extra.accentWarm,
                    shape = RoundedCornerShape(50),
                    icon = { Icon(Icons.Rounded.CheckBox, contentDescription = null) },
                    text = { Text("Nova Lista", fontWeight = FontWeight.Bold) }
                )
                ExtendedFloatingActionButton(
                    onClick = onNewNote,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(50),
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Nova Nota", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { innerPadding ->
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "📝", fontSize = 46.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "Nenhum resultado encontrado"
                        else "Nenhuma nota por aqui ainda",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "Não encontramos notas com \"$searchQuery\"."
                        else "Toque em \"Nova Nota\" ou \"Nova Lista\" abaixo para começar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extra.textMuted
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pinned.isNotEmpty()) {
                    item(key = "header_pinned") {
                        Text(
                            text = "📌 FIXADAS",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.textMuted,
                            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(pinned, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            category = categories.find { it.id == note.category },
                            onClick = { onOpenNote(note) },
                            onToggleItem = { itemId, checked -> onToggleCheckItem(note, itemId, checked) },
                            onToggleNotify = { enabled -> onToggleNotify(note.id, enabled) }
                        )
                    }
                }

                if (activeOthers.isNotEmpty()) {
                    if (pinned.isNotEmpty()) {
                        item(key = "header_others") {
                            Text(
                                text = "OUTRAS",
                                style = MaterialTheme.typography.labelMedium,
                                color = extra.textMuted,
                                modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                            )
                        }
                    }
                    items(activeOthers, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            category = categories.find { it.id == note.category },
                            onClick = { onOpenNote(note) },
                            onToggleItem = { itemId, checked -> onToggleCheckItem(note, itemId, checked) },
                            onToggleNotify = { enabled -> onToggleNotify(note.id, enabled) }
                        )
                    }
                }

                if (completedLists.isNotEmpty()) {
                    item(key = "header_completed") {
                        Text(
                            text = "✓ CONCLUÍDAS (${completedLists.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.textMuted,
                            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp)
                        )
                    }
                    items(completedLists, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            category = categories.find { it.id == note.category },
                            onClick = { onOpenNote(note) },
                            onToggleItem = { itemId, checked -> onToggleCheckItem(note, itemId, checked) },
                            onToggleNotify = { enabled -> onToggleNotify(note.id, enabled) }
                        )
                    }
                }
            }
        }
    }

    if (showCategoriesDialog) {
        ManageCategoriesDialog(
            categories = categories,
            onDismiss = { showCategoriesDialog = false },
            onAdd = onAddCategory,
            onDelete = onDeleteCategory
        )
    }

    if (showAccountDialog) {
        AccountDialog(
            persona = persona.ifBlank { "May" },
            email = email,
            themePreference = themePreference,
            onDismiss = { showAccountDialog = false },
            onChangePersona = onChangePersona,
            onChangeTheme = onChangeTheme,
            onSignOut = {
                showAccountDialog = false
                onSignOut()
            }
        )
    }
}

@Composable
private fun SyncStatusPill(status: SyncStatus) {
    val extra = LocalMayJohnColors.current
    val dotColor = when (status) {
        SyncStatus.SYNCED -> PaletteEmerald
        SyncStatus.SYNCING, SyncStatus.OFFLINE -> PaletteAmber
        SyncStatus.LOCAL -> PaletteTerracotta
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = extra.textMuted
        )
    }
}

@Composable
private fun PersonaPillButton(persona: String, onClick: () -> Unit) {
    val extra = LocalMayJohnColors.current
    val isMay = persona == "May"
    val bg = if (isMay) extra.mayBg else extra.johnBg
    val fg = if (isMay) extra.mayText else extra.johnText

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = persona.firstOrNull()?.uppercase() ?: "M",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = fg
                )
            }
            Text(
                text = persona,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val extra = LocalMayJohnColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else extra.textMuted,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun NoteCard(
    note: Note,
    category: Category?,
    onClick: () -> Unit,
    onToggleItem: (String, Boolean) -> Unit,
    onToggleNotify: (Boolean) -> Unit
) {
    val extra = LocalMayJohnColors.current
    val isDoneList = note.isFullyCompleted
    var expandedWhenDone by remember(note.id, isDoneList) { mutableStateOf(false) }

    val palette = extra.cardFor(note.color)
    val cardBg = if (isDoneList) extra.surfaceSubtle else palette.background
    val cardBorder = if (isDoneList) MaterialTheme.colorScheme.outline.copy(alpha = 0.6f) else palette.border

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDoneList) 0.68f else 1f),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = if (isDoneList) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Topo: Pasta + Pin + Sininho
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                ) {
                    Text(
                        text = "${category?.emoji ?: "📝"} ${category?.name ?: "Geral"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.textMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (note.pinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Fixada",
                            tint = extra.accentWarm,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (note.notify) extra.accentAmber else Color.Transparent)
                            .clickable { onToggleNotify(!note.notify) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (note.notify) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                            contentDescription = if (note.notify) "Avisos ligados" else "Avisos desligados",
                            tint = if (note.notify) Color.White else extra.textMuted.copy(alpha = 0.7f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (note.title.isNotBlank()) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isDoneList) extra.textMuted else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isDoneList) TextDecoration.LineThrough else TextDecoration.None
                )
            }

            if (note.isChecklist && note.items.isNotEmpty()) {
                val total = note.items.size
                val done = note.items.count { it.done }
                val fraction = done.toFloat() / total.toFloat()
                val orderedItems = remember(note.items) { note.sortedItems }

                // Barra de progresso Terracota -> Âmbar (ou Esmeralda quando 100% concluída)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isDoneList) {
                                        Brush.horizontalGradient(listOf(PaletteEmerald, PaletteEmerald))
                                    } else {
                                        Brush.horizontalGradient(listOf(extra.accentWarm, extra.accentAmber))
                                    }
                                )
                        )
                    }
                    Text(
                        text = "$done/$total",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.textMuted
                    )
                }

                if (isDoneList) {
                    // Lista 100% concluída: colapsada por padrão com botão discreto para ver itens
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expandedWhenDone = !expandedWhenDone }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "✓ Lista concluída",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.textMuted
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (expandedWhenDone) "Ocultar" else "Ver itens",
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.textMuted
                            )
                            Icon(
                                imageVector = if (expandedWhenDone) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = extra.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (!isDoneList || expandedWhenDone) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        orderedItems.take(5).forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleItem(item.id, !item.done) }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(
                                    checked = item.done,
                                    onCheckedChange = { onToggleItem(item.id, it) },
                                    modifier = Modifier.size(28.dp),
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (item.done) extra.textMuted else MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (orderedItems.size > 5) {
                            Text(
                                text = "+ ${orderedItems.size - 5} item(ns)...",
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.textMuted,
                                modifier = Modifier.padding(start = 34.dp, top = 2.dp)
                            )
                        }
                    }
                }
            } else if (note.content.isNotBlank()) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.textMuted,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Rodapé: Autoria May/John + Horário
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val lastAuthor = note.updatedBy.ifBlank { note.createdBy.ifBlank { "May" } }
                val isMay = lastAuthor == "May"
                val label = if (note.createdBy.isNotBlank() && note.updatedBy.isNotBlank() && note.createdBy != note.updatedBy) {
                    "${note.createdBy} • ed. ${note.updatedBy}"
                } else {
                    lastAuthor
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isMay) extra.mayBg else extra.johnBg
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMay) extra.mayText else extra.johnText,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }

                Text(
                    text = formatRelativeTime(note.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.textMuted
                )
            }
        }
    }
}

@Composable
fun PersonaPickerDialog(onSelect: (String) -> Unit) {
    val extra = LocalMayJohnColors.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Quem está usando este aparelho?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Isso identifica quem criou ou marcou cada nota e item das listas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PersonaBigCard("May", extra.mayBg, extra.mayText, Modifier.weight(1f)) {
                        onSelect("May")
                    }
                    PersonaBigCard("John", extra.johnBg, extra.johnText, Modifier.weight(1f)) {
                        onSelect("John")
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun PersonaBigCard(
    name: String,
    avatarBg: Color,
    avatarFg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(avatarBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name.first().toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = avatarFg
                )
            }
            Text(text = name, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ManageCategoriesDialog(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    val extra = LocalMayJohnColors.current
    var emoji by remember { mutableStateOf("✨") }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pastas & Categorias") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { if (it.length <= 4) emoji = it },
                        modifier = Modifier.width(62.dp),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 28) name = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Nova pasta") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onAdd(name, emoji)
                                name = ""
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text("Criar")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extra.surfaceSubtle
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${cat.emoji} ${cat.name}", style = MaterialTheme.typography.bodyMedium)
                                if (cat.isDefault) {
                                    Text("Padrão", style = MaterialTheme.typography.labelSmall, color = extra.textMuted)
                                } else {
                                    IconButton(
                                        onClick = { onDelete(cat.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remover",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

@Composable
private fun AccountDialog(
    persona: String,
    email: String,
    themePreference: ThemePreference,
    onDismiss: () -> Unit,
    onChangePersona: (String) -> Unit,
    onChangeTheme: (ThemePreference) -> Unit,
    onSignOut: () -> Unit
) {
    val extra = LocalMayJohnColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perfil & Aparência") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extra.surfaceSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val isMay = persona == "May"
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (isMay) extra.mayBg else extra.johnBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = persona.first().toString(),
                                style = MaterialTheme.typography.titleLarge,
                                color = if (isMay) extra.mayText else extra.johnText
                            )
                        }
                        Column {
                            Text(persona, style = MaterialTheme.typography.titleMedium)
                            Text(email, style = MaterialTheme.typography.labelSmall, color = extra.textMuted)
                        }
                    }
                }

                Text("Identificar minhas edições como:", style = MaterialTheme.typography.labelMedium, color = extra.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("May", "John").forEach { option ->
                        val selected = persona == option
                        OutlinedButton(
                            onClick = { onChangePersona(option) },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(option, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }

                Text("Tema do aplicativo:", style = MaterialTheme.typography.labelMedium, color = extra.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        ThemePreference.SYSTEM to "Sistema",
                        ThemePreference.LIGHT to "Claro",
                        ThemePreference.DARK to "Escuro"
                    ).forEach { (pref, label) ->
                        val selected = themePreference == pref
                        OutlinedButton(
                            onClick = { onChangeTheme(pref) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Button(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extra.dangerSoft,
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Sair da conta")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}

fun formatRelativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return "agora"
    val diffSec = (System.currentTimeMillis() - timestamp) / 1000L
    if (diffSec < 45) return "agora"
    val diffMin = diffSec / 60
    if (diffMin < 60) return "há $diffMin min"
    val diffHours = diffMin / 60
    if (diffHours < 24) return "há ${diffHours}h"
    val diffDays = diffHours / 24
    if (diffDays == 1L) return "ontem"
    if (diffDays < 7) return "há $diffDays dias"
    return SimpleDateFormat("dd MMM", Locale("pt", "BR")).format(Date(timestamp))
}
