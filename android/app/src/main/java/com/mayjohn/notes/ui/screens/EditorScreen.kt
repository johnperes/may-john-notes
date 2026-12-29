package com.mayjohn.notes.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mayjohn.notes.data.RichTextConverter
import com.mayjohn.notes.data.model.Category
import com.mayjohn.notes.data.model.ChecklistItem
import com.mayjohn.notes.data.model.Note
import com.mayjohn.notes.ui.theme.LocalMayJohnColors
import com.mayjohn.notes.ui.theme.NoteColorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun EditorScreen(
    initialNote: Note,
    categories: List<Category>,
    currentPersona: String,
    onSave: suspend (Note) -> Note?,
    onDelete: (String) -> Unit,
    onRequestNotifPermission: () -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val extra = LocalMayJohnColors.current
    val scope = rememberCoroutineScope()

    var noteId by remember(initialNote.id) { mutableStateOf(initialNote.id) }
    var type by remember(initialNote.id) { mutableStateOf(initialNote.type) }
    var category by remember(initialNote.id) { mutableStateOf(initialNote.category) }
    var colorKey by remember(initialNote.id) { mutableStateOf(Note.normalizeColor(initialNote.color)) }
    var pinned by remember(initialNote.id) { mutableStateOf(initialNote.pinned) }
    var notify by remember(initialNote.id) { mutableStateOf(initialNote.notify) }
    var items by remember(initialNote.id) { mutableStateOf(initialNote.items) }
    // Se a lista já abre 100% concluída, a seção de concluídos começa colapsada
    var completedExpanded by remember(initialNote.id) {
        mutableStateOf(!(initialNote.isChecklist && initialNote.items.isNotEmpty() && initialNote.items.all { it.done }))
    }
    var createdBy by remember(initialNote.id) { mutableStateOf(initialNote.createdBy.ifBlank { currentPersona }) }
    var createdAt by remember(initialNote.id) { mutableStateOf(initialNote.createdAt) }
    var updatedBy by remember(initialNote.id) { mutableStateOf(initialNote.updatedBy) }
    var updatedAt by remember(initialNote.id) { mutableStateOf(initialNote.updatedAt) }

    // Em Modo Nota: editor unificado (1ª linha = título + corpo com marcação rica ao vivo)
    val initialBodyMarkup = remember(initialNote.id) {
        if (initialNote.contentHtml.isNotBlank()) {
            RichTextConverter.htmlToWhatsApp(initialNote.contentHtml)
        } else {
            initialNote.content
        }
    }
    var unifiedText by remember(initialNote.id) {
        val combined = buildString {
            append(initialNote.title)
            if (initialBodyMarkup.isNotEmpty()) {
                append("\n")
                append(initialBodyMarkup)
            }
        }
        mutableStateOf(TextFieldValue(combined))
    }

    // Em Modo Lista: título separado + observações em texto puro
    var checklistTitle by remember(initialNote.id) { mutableStateOf(initialNote.title) }
    var checklistObs by remember(initialNote.id) { mutableStateOf(initialNote.content) }
    var newItemText by remember { mutableStateOf("") }

    var isDirty by remember { mutableStateOf(false) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun buildCurrentNote(): Note {
        return if (type == Note.TYPE_CHECKLIST) {
            val pending = newItemText.trim()
            val finalItems = if (pending.isNotEmpty()) {
                items + ChecklistItem(
                    id = "chk_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                    text = pending,
                    done = false,
                    checkedBy = null
                )
            } else {
                items
            }
            Note(
                id = noteId,
                type = Note.TYPE_CHECKLIST,
                title = checklistTitle.trim(),
                content = checklistObs.trim(),
                contentHtml = "",
                category = category,
                color = colorKey,
                pinned = pinned,
                notify = notify,
                items = finalItems,
                createdBy = createdBy,
                createdAt = createdAt,
                updatedBy = updatedBy,
                updatedAt = updatedAt
            )
        } else {
            val full = unifiedText.text.replace("\r\n", "\n")
            val nl = full.indexOf('\n')
            val parsedTitle = if (nl >= 0) full.substring(0, nl).trim() else full.trim()
            val parsedBodyMarkup = if (nl >= 0) full.substring(nl + 1) else ""
            val html = RichTextConverter.markupToHtml(parsedBodyMarkup)
            val plain = RichTextConverter.htmlToPlainText(html)
            Note(
                id = noteId,
                type = Note.TYPE_NOTE,
                title = parsedTitle,
                content = plain,
                contentHtml = if (plain.isNotEmpty()) html else "",
                category = category,
                color = colorKey,
                pinned = pinned,
                notify = notify,
                items = items,
                createdBy = createdBy,
                createdAt = createdAt,
                updatedBy = updatedBy,
                updatedAt = updatedAt
            )
        }
    }

    suspend fun persistIfDirty() {
        if (!isDirty) return
        val candidate = buildCurrentNote()
        if (candidate.title.isBlank() && candidate.content.isBlank() && candidate.items.isEmpty()) {
            return
        }
        isDirty = false
        if (type == Note.TYPE_CHECKLIST && newItemText.isNotBlank()) {
            items = candidate.items
            newItemText = ""
        }
        val saved = onSave(candidate)
        if (saved != null) {
            noteId = saved.id
            createdAt = saved.createdAt
            updatedAt = saved.updatedAt
            updatedBy = saved.updatedBy
        }
    }

    // Autosave com debounce de 800ms
    LaunchedEffect(isDirty, unifiedText.text, checklistTitle, checklistObs, items, category, colorKey, pinned, notify, type) {
        if (isDirty) {
            delay(800)
            persistIfDirty()
        }
    }

    fun closeAndSave() {
        scope.launch {
            persistIfDirty()
            onClose()
        }
    }

    BackHandler { closeAndSave() }

    val cardPalette = extra.cardFor(colorKey)
    val animatedBg by animateColorAsState(cardPalette.background, label = "editorBg")

    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = extra.textMuted
    val richTransformation = remember(onSurfaceColor, mutedColor) {
        UnifiedNoteVisualTransformation(markerColor = mutedColor.copy(alpha = 0.45f))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(animatedBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Barra Superior
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { closeAndSave() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar e salvar")
                Spacer(Modifier.width(4.dp))
                Text("Salvar", style = MaterialTheme.typography.titleMedium)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Alternar Nota | Lista
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        TypeSegChip("📝 Nota", selected = type == Note.TYPE_NOTE) {
                            if (type != Note.TYPE_NOTE) {
                                val combined = buildString {
                                    append(checklistTitle.trim())
                                    if (checklistObs.isNotBlank()) {
                                        append("\n")
                                        append(checklistObs.trim())
                                    }
                                }
                                unifiedText = TextFieldValue(combined)
                                type = Note.TYPE_NOTE
                                isDirty = true
                            }
                        }
                        TypeSegChip("☑️ Lista", selected = type == Note.TYPE_CHECKLIST) {
                            if (type != Note.TYPE_CHECKLIST) {
                                val cur = buildCurrentNote()
                                checklistTitle = cur.title
                                checklistObs = cur.content
                                type = Note.TYPE_CHECKLIST
                                isDirty = true
                            }
                        }
                    }
                }

                IconButton(
                    onClick = {
                        notify = !notify
                        if (notify) onRequestNotifPermission()
                        isDirty = true
                        onToast(if (notify) "🔔 Avisos ligados" else "🔕 Avisos desligados")
                    }
                ) {
                    Icon(
                        imageVector = if (notify) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                        contentDescription = "Avisar mudanças",
                        tint = if (notify) extra.accentAmber else extra.textMuted
                    )
                }

                IconButton(
                    onClick = {
                        pinned = !pinned
                        isDirty = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Fixar no topo",
                        tint = if (pinned) MaterialTheme.colorScheme.primary else extra.textMuted
                    )
                }

                if (noteId.isNotBlank()) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Excluir",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))

        // Corpo rolável do editor
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pasta + Bolinhas de cor da paleta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    val catObj = categories.find { it.id == category }
                    Surface(
                        onClick = { showCategoryMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = "${catObj?.emoji ?: "📁"} ${catObj?.name ?: "Geral"} ▾",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showCategoryMenu,
                        onDismissRequest = { showCategoryMenu = false }
                    ) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text("${cat.emoji} ${cat.name}") },
                                onClick = {
                                    category = cat.id
                                    isDirty = true
                                    showCategoryMenu = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    NoteColorOptions.forEach { opt ->
                        val active = colorKey == opt.key
                        Box(
                            modifier = Modifier
                                .size(if (active) 26.dp else 23.dp)
                                .clip(CircleShape)
                                .background(opt.swatch)
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) MaterialTheme.colorScheme.onSurface else extra.textMuted.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    colorKey = opt.key
                                    isDirty = true
                                }
                        )
                    }
                }
            }

            // Barra de formatação (só em Nota) + Copiar/Compartilhar sempre alinhados à direita
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (type == Note.TYPE_NOTE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        FormatSmallBtn("B", FontWeight.Bold) {
                            unifiedText = wrapSelection(unifiedText, "*")
                            isDirty = true
                        }
                        FormatSmallBtn("I", FontWeight.Normal, FontStyle.Italic) {
                            unifiedText = wrapSelection(unifiedText, "_")
                            isDirty = true
                        }
                        FormatSmallBtn("S", FontWeight.Normal, decoration = TextDecoration.LineThrough) {
                            unifiedText = wrapSelection(unifiedText, "~")
                            isDirty = true
                        }
                        FormatSmallBtn("•") {
                            unifiedText = prefixCurrentLine(unifiedText, "• ")
                            isDirty = true
                        }
                        FormatSmallBtn("1.") {
                            unifiedText = prefixCurrentLine(unifiedText, "1. ")
                            isDirty = true
                        }
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val shareText = RichTextConverter.buildShareText(buildCurrentNote())
                            if (shareText.isBlank()) {
                                onToast("Nada para copiar ainda")
                            } else {
                                copyToClipboard(context, shareText)
                                onToast("Copiado!")
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Copiar", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            val shareText = RichTextConverter.buildShareText(buildCurrentNote())
                            if (shareText.isBlank()) {
                                onToast("Nada para compartilhar ainda")
                            } else {
                                shareTextNative(context, shareText)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Compartilhar", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))

            if (type == Note.TYPE_NOTE) {
                // Editor unificado (1ª linha = Título, demais = Corpo com formatação ao vivo)
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (unifiedText.text.isEmpty()) {
                        Text(
                            text = "Título\nEscreva sua nota aqui...",
                            style = MaterialTheme.typography.titleLarge,
                            color = extra.textMuted.copy(alpha = 0.55f)
                        )
                    }
                    BasicTextField(
                        value = unifiedText,
                        onValueChange = {
                            unifiedText = it
                            isDirty = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            lineHeight = 24.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = richTransformation
                    )
                }
            } else {
                // MODO LISTA
                BasicTextField(
                    value = checklistTitle,
                    onValueChange = {
                        checklistTitle = it
                        isDirty = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        if (checklistTitle.isEmpty()) {
                            Text(
                                "Título da lista...",
                                style = MaterialTheme.typography.titleLarge,
                                color = extra.textMuted.copy(alpha = 0.55f)
                            )
                        }
                        inner()
                    }
                )

                // Adicionar item rápido
                fun addCurrentItem() {
                    val clean = newItemText.trim()
                    if (clean.isEmpty()) return
                    items = items + ChecklistItem(
                        id = "chk_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                        text = clean,
                        done = false,
                        checkedBy = null
                    )
                    newItemText = ""
                    isDirty = true
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newItemText,
                        onValueChange = { newItemText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Adicionar item...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addCurrentItem() })
                    )
                    Button(
                        onClick = { addCurrentItem() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Adicionar")
                    }
                }

                if (items.isNotEmpty()) {
                    val doneCount = items.count { it.done }
                    val fraction = doneCount.toFloat() / items.size.toFloat()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(listOf(extra.accentWarm, extra.accentAmber))
                                    )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$doneCount de ${items.size} concluído(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.textMuted
                            )
                            if (doneCount > 0) {
                                Text(
                                    text = "Limpar marcados",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        items = items.filterNot { it.done }
                                        isDirty = true
                                    }
                                )
                            }
                        }
                    }

                    val pendingItems = items.filter { !it.done }
                    val completedItems = items.filter { it.done }

                    @Composable
                    fun ChecklistItemRow(item: ChecklistItem) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (item.done) 0.45f else 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.done,
                                    onCheckedChange = { checked ->
                                        items = items.map {
                                            if (it.id == item.id) {
                                                it.copy(
                                                    done = checked,
                                                    checkedBy = if (checked) currentPersona else null
                                                )
                                            } else it
                                        }
                                        isDirty = true
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                                )

                                BasicTextField(
                                    value = item.text,
                                    onValueChange = { txt ->
                                        items = items.map { if (it.id == item.id) it.copy(text = txt) else it }
                                        isDirty = true
                                    },
                                    modifier = Modifier.weight(1f),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = if (item.done) extra.textMuted else MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                                )

                                if (item.done && !item.checkedBy.isNullOrBlank()) {
                                    val isMay = item.checkedBy == "May"
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isMay) extra.mayBg else extra.johnBg
                                    ) {
                                        Text(
                                            text = item.checkedBy,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMay) extra.mayText else extra.johnText,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        items = items.filterNot { it.id == item.id }
                                        isDirty = true
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remover item",
                                        tint = extra.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Pendentes sempre no topo
                        pendingItems.forEach { item -> ChecklistItemRow(item) }

                        // Concluídos sempre no final (colapsáveis)
                        if (completedItems.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { completedExpanded = !completedExpanded }
                                    .padding(top = if (pendingItems.isNotEmpty()) 8.dp else 2.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "✓ Concluídos (${completedItems.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extra.textMuted
                                )
                                Icon(
                                    imageVector = if (completedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (completedExpanded) "Recolher concluídos" else "Expandir concluídos",
                                    tint = extra.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (completedExpanded) {
                                completedItems.forEach { item -> ChecklistItemRow(item) }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Observações em texto puro (sem formatação no modo Lista)
                BasicTextField(
                    value = checklistObs,
                    onValueChange = {
                        checklistObs = it
                        isDirty = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        if (checklistObs.isEmpty()) {
                            Text(
                                "Observações extras (links, medidas, detalhes opcionais)...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extra.textMuted.copy(alpha = 0.6f)
                            )
                        }
                        inner()
                    }
                )
            }
        }

        // Rodapé
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val attribution = if (noteId.isBlank()) {
                "Criando como $currentPersona"
            } else if (createdBy != updatedBy && updatedBy.isNotBlank()) {
                "Criado por $createdBy • Editado por $updatedBy (${formatRelativeTime(updatedAt)})"
            } else {
                "Por $createdBy • ${formatRelativeTime(updatedAt)}"
            }

            Text(
                text = attribution,
                style = MaterialTheme.typography.labelSmall,
                color = extra.textMuted,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { closeAndSave() },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Concluir")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Excluir nota?") },
            text = { Text("Tem certeza que deseja excluir esta nota permanentemente?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(noteId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun TypeSegChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else LocalMayJohnColors.current.textMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun FormatSmallBtn(
    label: String,
    weight: FontWeight = FontWeight.SemiBold,
    style: FontStyle = FontStyle.Normal,
    decoration: TextDecoration = TextDecoration.None,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .size(width = 34.dp, height = 34.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontWeight = weight,
                fontStyle = style,
                textDecoration = decoration,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun wrapSelection(value: TextFieldValue, marker: String): TextFieldValue {
    val text = value.text
    val start = value.selection.min
    val end = value.selection.max
    return if (start == end) {
        val inserted = text.substring(0, start) + marker + marker + text.substring(end)
        TextFieldValue(inserted, TextRange(start + marker.length))
    } else {
        val selected = text.substring(start, end)
        val wrapped = text.substring(0, start) + marker + selected + marker + text.substring(end)
        TextFieldValue(wrapped, TextRange(start + marker.length, end + marker.length))
    }
}

private fun prefixCurrentLine(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
    val updated = text.substring(0, lineStart) + prefix + text.substring(lineStart)
    return TextFieldValue(updated, TextRange(cursor + prefix.length))
}

/**
 * Estiliza ao vivo a 1ª linha como título grande em negrito e aplica
 * negrito (*...*), itálico (_..._) e tachado (~...~) mantendo 1:1 offset mapping.
 */
private class UnifiedNoteVisualTransformation(
    private val markerColor: Color
) : VisualTransformation {

    private val boldRegex = Regex("\\*([^*\n]+)\\*")
    private val italicRegex = Regex("_([^_\n]+)_")
    private val strikeRegex = Regex("~([^~\n]+)~")

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)
            val firstNewline = raw.indexOf('\n').let { if (it < 0) raw.length else it }
            if (firstNewline > 0) {
                addStyle(
                    SpanStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                    start = 0,
                    end = firstNewline
                )
            }
            if (firstNewline < raw.length) {
                val bodyOffset = firstNewline + 1
                val body = raw.substring(bodyOffset)
                applyInline(body, bodyOffset, boldRegex, SpanStyle(fontWeight = FontWeight.Bold))
                applyInline(body, bodyOffset, italicRegex, SpanStyle(fontStyle = FontStyle.Italic))
                applyInline(body, bodyOffset, strikeRegex, SpanStyle(textDecoration = TextDecoration.LineThrough))
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }

    private fun AnnotatedString.Builder.applyInline(
        body: String,
        offset: Int,
        regex: Regex,
        style: SpanStyle
    ) {
        regex.findAll(body).forEach { m ->
            val s = offset + m.range.first
            val e = offset + m.range.last + 1
            addStyle(SpanStyle(color = markerColor), s, s + 1)
            addStyle(style, s + 1, e - 1)
            addStyle(SpanStyle(color = markerColor), e - 1, e)
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("May & John Note", text))
}

private fun shareTextNative(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Compartilhar nota"))
}
