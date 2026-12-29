package com.mayjohn.notes.data

import com.mayjohn.notes.data.model.Note

/**
 * Conversor puro (sem dependência do Android) compatível com js/richtext.js da versão web:
 * - Sanitiza HTML mantendo apenas tags seguras (b/strong/i/em/s/strike/del/ul/ol/li/br/div/p)
 * - Converte HTML <-> sintaxe leve de edição/WhatsApp (*negrito*, _itálico_, ~tachado~, •, 1.)
 * - Converte HTML -> texto puro (para busca e prévia nos cards)
 * - Monta texto final de compartilhamento (WhatsApp) para Notas e Listas com ☑/☐
 */
object RichTextConverter {

    private val DROP_BLOCKS = Regex(
        "<(script|style|iframe|object|embed|noscript|template)[^>]*>[\\s\\S]*?</\\1>",
        RegexOption.IGNORE_CASE
    )
    private val ALLOWED_TAGS = setOf(
        "b", "strong", "i", "em", "s", "strike", "del",
        "ul", "ol", "li", "br", "div", "p"
    )
    private val ANY_TAG = Regex("<(/?)([a-zA-Z0-9]+)([^>]*)>")

    fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    fun unescapeHtml(text: String): String = text
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")

    /**
     * Remove scripts/estilos, tags não permitidas e todos os atributos.
     */
    fun sanitizeHtml(html: String?): String {
        if (html.isNullOrEmpty()) return ""
        val withoutDropped = DROP_BLOCKS.replace(html, "")
        return ANY_TAG.replace(withoutDropped) { m ->
            val closing = m.groupValues[1]
            val tag = m.groupValues[2].lowercase()
            if (tag in ALLOWED_TAGS) {
                if (tag == "br") "<br>" else "<$closing$tag>"
            } else {
                ""
            }
        }
    }

    fun plainTextToHtml(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        return text.replace("\r\n", "\n").split("\n").joinToString("") { line ->
            if (line.isEmpty()) "<div><br></div>" else "<div>${escapeHtml(line)}</div>"
        }
    }

    /**
     * Converte sintaxe do editor rico (*negrito*, _itálico_, ~tachado~, • item, 1. item)
     * em HTML limpo 100% compatível com o editor web (contenteditable).
     */
    fun markupToHtml(markup: String?): String {
        if (markup.isNullOrBlank()) return ""
        val lines = markup.replace("\r\n", "\n").split("\n")
        val sb = StringBuilder()
        var listMode: String? = null // "ul" or "ol"

        fun closeList() {
            if (listMode != null) {
                sb.append("</").append(listMode).append(">")
                listMode = null
            }
        }

        val bulletRegex = Regex("^\\s*[•\\-*]\\s+(.*)$")
        val orderedRegex = Regex("^\\s*\\d+\\.\\s+(.*)$")

        for (rawLine in lines) {
            val bulletMatch = bulletRegex.matchEntire(rawLine)
            val orderedMatch = orderedRegex.matchEntire(rawLine)

            when {
                bulletMatch != null -> {
                    if (listMode != "ul") {
                        closeList()
                        sb.append("<ul>")
                        listMode = "ul"
                    }
                    sb.append("<li>").append(inlineMarkupToHtml(bulletMatch.groupValues[1])).append("</li>")
                }
                orderedMatch != null -> {
                    if (listMode != "ol") {
                        closeList()
                        sb.append("<ol>")
                        listMode = "ol"
                    }
                    sb.append("<li>").append(inlineMarkupToHtml(orderedMatch.groupValues[1])).append("</li>")
                }
                else -> {
                    closeList()
                    if (rawLine.isEmpty()) {
                        sb.append("<div><br></div>")
                    } else {
                        sb.append("<div>").append(inlineMarkupToHtml(rawLine)).append("</div>")
                    }
                }
            }
        }
        closeList()
        return sb.toString()
    }

    private val BOLD_INLINE = Regex("\\*([^*\n]+)\\*")
    private val ITALIC_INLINE = Regex("_([^_\n]+)_")
    private val STRIKE_INLINE = Regex("~([^~\n]+)~")

    private fun inlineMarkupToHtml(line: String): String {
        var s = escapeHtml(line)
        s = BOLD_INLINE.replace(s) { "<b>${it.groupValues[1]}</b>" }
        s = ITALIC_INLINE.replace(s) { "<i>${it.groupValues[1]}</i>" }
        s = STRIKE_INLINE.replace(s) { "<s>${it.groupValues[1]}</s>" }
        return s
    }

    /**
     * Converte HTML sanitizado para sintaxe WhatsApp (*negrito*, _itálico_, ~tachado~, •, 1.).
     */
    fun htmlToWhatsApp(html: String?): String = convertHtml(html, withMarks = true)

    /**
     * Converte HTML sanitizado para texto puro (sem marcadores, para busca e cards).
     */
    fun htmlToPlainText(html: String?): String = convertHtml(html, withMarks = false)

    private val BLOCK_TOKEN = Regex(
        "<(ul|ol|div|p)>([\\s\\S]*?)</\\1>",
        RegexOption.IGNORE_CASE
    )

    private fun convertHtml(html: String?, withMarks: Boolean): String {
        if (html.isNullOrBlank()) return ""
        val clean = sanitizeHtml(html)
        val lines = mutableListOf<String>()

        fun formatInline(fragment: String): String {
            var s = fragment
            if (withMarks) {
                s = wrapInlineTag(s, "b", "*")
                s = wrapInlineTag(s, "strong", "*")
                s = wrapInlineTag(s, "i", "_")
                s = wrapInlineTag(s, "em", "_")
                s = wrapInlineTag(s, "s", "~")
                s = wrapInlineTag(s, "strike", "~")
                s = wrapInlineTag(s, "del", "~")
            } else {
                s = s.replace(Regex("</?(b|strong|i|em|s|strike|del)>", RegexOption.IGNORE_CASE), "")
            }
            s = s.replace(Regex("<br>", RegexOption.IGNORE_CASE), "\n")
            s = s.replace(Regex("<[^>]+>"), "")
            return unescapeHtml(s).trimEnd('\n')
        }

        var cursor = 0
        for (match in BLOCK_TOKEN.findAll(clean)) {
            if (match.range.first > cursor) {
                val loose = formatInline(clean.substring(cursor, match.range.first))
                if (loose.isNotEmpty()) lines.add(loose)
            }
            val tag = match.groupValues[1].lowercase()
            val inner = match.groupValues[2]
            when (tag) {
                "ul" -> {
                    Regex("<li>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE)
                        .findAll(inner)
                        .forEach { li -> lines.add("• " + formatInline(li.groupValues[1])) }
                }
                "ol" -> {
                    var idx = 1
                    Regex("<li>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE)
                        .findAll(inner)
                        .forEach { li -> lines.add("${idx++}. " + formatInline(li.groupValues[1])) }
                }
                "div", "p" -> {
                    if (inner.equals("<br>", ignoreCase = true) || inner.isEmpty()) {
                        lines.add("")
                    } else {
                        lines.add(formatInline(inner))
                    }
                }
            }
            cursor = match.range.last + 1
        }

        if (cursor < clean.length) {
            val tail = formatInline(clean.substring(cursor))
            if (tail.isNotEmpty()) lines.add(tail)
        }

        return lines.joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun wrapInlineTag(input: String, tag: String, mark: String): String {
        val regex = Regex("<$tag>([\\s\\S]*?)</$tag>", RegexOption.IGNORE_CASE)
        return regex.replace(input) { m ->
            val inner = m.groupValues[1]
            if (inner.trim().isEmpty()) {
                inner
            } else {
                val lead = inner.takeWhile { it.isWhitespace() }
                val trail = inner.takeLastWhile { it.isWhitespace() }
                "$lead$mark${inner.trim()}$mark$trail"
            }
        }
    }

    private fun cleanBlockLine(raw: String): String =
        raw.replace(Regex("<br>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</?(div|p)>", RegexOption.IGNORE_CASE), "")
            .trimEnd('\n')

    /**
     * Texto pronto para compartilhar no WhatsApp ou copiar para a área de transferência.
     */
    fun buildShareText(note: Note): String {
        val parts = mutableListOf<String>()
        val title = note.title.trim()
        if (title.isNotEmpty()) {
            parts.add("*$title*")
        }

        if (note.isChecklist && note.items.isNotEmpty()) {
            parts.add(
                note.items.joinToString("\n") { item ->
                    "${if (item.done) "☑" else "☐"} ${item.text}"
                }
            )
        }

        val body = if (note.contentHtml.isNotBlank()) {
            htmlToWhatsApp(note.contentHtml)
        } else {
            note.content.trim()
        }
        if (body.isNotEmpty()) {
            parts.add(body)
        }

        return parts.joinToString("\n\n")
    }

    fun computeLastChange(
        prev: Note?,
        next: Note,
        by: String,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        fun shorten(s: String, max: Int = 60): String {
            val t = s.trim()
            return if (t.length > max) "${t.take(max - 1)}…" else t
        }

        val title = shorten(next.title).ifBlank { "Sem título" }
        val id = "${now}_${(100000..999999).random()}"
        fun make(kind: String, text: String) = mapOf(
            "id" to id,
            "by" to by,
            "kind" to kind,
            "text" to text,
            "at" to now
        )

        if (prev == null) {
            return if (next.isChecklist) {
                make("created", "$by criou a lista \"$title\" (${next.items.size} itens)")
            } else {
                make("created", "$by criou a nota \"$title\"")
            }
        }

        if (next.isChecklist) {
            val prevIds = prev.items.map { it.id }.toSet()
            val added = next.items.filter { it.id !in prevIds }
            if (added.isNotEmpty()) {
                val names = shorten(added.joinToString(", ") { it.text }, 80)
                return make("items_added", "$by adicionou \"$names\" em \"$title\"")
            }
            val prevDone = prev.items.associate { it.id to it.done }
            val checked = next.items.filter { it.done && prevDone[it.id] == false }
            if (checked.size == 1) {
                return make("items_checked", "$by marcou \"${shorten(checked[0].text)}\" em \"$title\"")
            }
            if (checked.size > 1) {
                return make("items_checked", "$by marcou ${checked.size} itens em \"$title\"")
            }
        }

        return make("edited", "$by editou \"$title\"")
    }
}
