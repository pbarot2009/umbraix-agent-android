package com.umbraix.agent.ui.components

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umbraix.agent.ui.theme.CodeBlockStyle
import com.umbraix.agent.ui.theme.GoogleSansCodeFamily
import com.umbraix.agent.ui.theme.LocalSemanticColors
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
private val BULLET_REGEX = Regex("^(\\s*)([-*•])\\s+(.+)$")
private val ORDERED_REGEX = Regex("^(\\s*)(\\d+\\.)\\s+(.+)$")
private val TABLE_SEP_REGEX = Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?$")
private val FENCE_OPEN_REGEX = Regex("^(`{3,}|~{3,})\\s*([^\\s`~]*)?.*$")

private enum class TableAlign { START, CENTER, END }

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class BulletItem(val indentLevel: Int, val marker: String, val text: String) : MdBlock
    data class BlockQuote(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlign>,
        val rows: List<List<String>>
    ) : MdBlock
    data object Divider : MdBlock
}

/**
 * Splits a markdown table row on unescaped `|` pipes and unescapes `\|`.
 */
private fun parseTableCells(line: String): List<String> {
    var content = line.trim()
    if (content.startsWith("|")) {
        content = content.substring(1)
    }
    if (content.endsWith("|") && !isEscaped(content, content.lastIndex)) {
        content = content.substring(0, content.lastIndex)
    }
    val cells = mutableListOf<String>()
    val buf = StringBuilder()
    var i = 0
    while (i < content.length) {
        val ch = content[i]
        if (ch == '\\' && i + 1 < content.length && (content[i + 1] == '|' || content[i + 1] == '\\')) {
            buf.append(content[i + 1])
            i += 2
        } else if (ch == '|') {
            cells.add(buf.toString().trim())
            buf.clear()
            i++
        } else {
            buf.append(ch)
            i++
        }
    }
    cells.add(buf.toString().trim())
    return cells
}

private fun isEscaped(text: String, index: Int): Boolean {
    var backslashes = 0
    var pos = index - 1
    while (pos >= 0 && text[pos] == '\\') {
        backslashes++
        pos--
    }
    return backslashes % 2 == 1
}

private fun parseTableAlignments(separatorLine: String): List<TableAlign> =
    parseTableCells(separatorLine).map { cell ->
        val t = cell.trim()
        val left = t.startsWith(":")
        val right = t.endsWith(":")
        when {
            left && right -> TableAlign.CENTER
            right -> TableAlign.END
            else -> TableAlign.START
        }
    }

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MdBlock>()
    val paragraphBuffer = StringBuilder()
    var i = 0

    fun flushParagraph() {
        val text = paragraphBuffer.toString().trim()
        if (text.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(text))
        }
        paragraphBuffer.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // Fenced code blocks supporting ```, ````, ~~~, etc.
        val fenceMatch = FENCE_OPEN_REGEX.matchEntire(trimmed)
        if (fenceMatch != null &&
            !(fenceMatch.groupValues[1][0] == '`' &&
                trimmed.substring(fenceMatch.groupValues[1].length).contains('`'))
        ) {
            flushParagraph()
            val fence = fenceMatch.groupValues[1]
            val fenceChar = fence[0]
            val fenceLen = fence.length
            val lang = fenceMatch.groupValues[2].trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size) {
                val closeTrimmed = lines[i].trim()
                val isClosing = closeTrimmed.length >= fenceLen &&
                    closeTrimmed.all { it == fenceChar }
                if (isClosing) {
                    i++
                    break
                }
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            blocks.add(MdBlock.CodeBlock(lang, codeBuf.toString()))
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        if (trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            flushParagraph()
            val headers = parseTableCells(trimmed)
            val alignments = parseTableAlignments(lines[i + 1].trim())
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotEmpty()) {
                rows.add(parseTableCells(lines[i]))
                i++
            }
            blocks.add(MdBlock.Table(headers, alignments, rows))
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteBuf = StringBuilder()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                if (quoteBuf.isNotEmpty()) quoteBuf.append('\n')
                quoteBuf.append(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MdBlock.BlockQuote(quoteBuf.toString()))
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2]))
            i++
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3)
            blocks.add(MdBlock.BulletItem(indent, "•", bulletMatch.groupValues[3]))
            i++
            continue
        }

        val orderedMatch = ORDERED_REGEX.matchEntire(line)
        if (orderedMatch != null) {
            flushParagraph()
            val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(3)
            blocks.add(MdBlock.BulletItem(indent, orderedMatch.groupValues[2], orderedMatch.groupValues[3]))
            i++
            continue
        }

        if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append('\n')
        paragraphBuffer.append(line)
        i++
    }
    flushParagraph()
    return blocks
}

/**
 * Finds the closing `)` for a markdown link URL while handling balanced parentheses
 * such as `https://en.wikipedia.org/wiki/Kotlin_(programming_language)`.
 */
private fun findClosingUrlParen(text: String, openParenIndex: Int): Int {
    var depth = 0
    for (i in openParenIndex until text.length) {
        when (text[i]) {
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0) return i
            }
            ' ', '\n', '\t' -> if (depth == 1) return -1
        }
    }
    return -1
}

private fun AnnotatedString.Builder.appendInline(
    text: String,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    depth: Int = 0
) {
    var idx = 0
    val len = text.length
    while (idx < len) {
        when {
            // Backslash escapes
            text[idx] == '\\' && idx + 1 < len && text[idx + 1] in "\\`*_~[]()" -> {
                append(text[idx + 1])
                idx += 2
            }
            // Inline links with balanced parenthesis support
            text[idx] == '[' -> {
                val closeBracket = text.indexOf(']', idx + 1)
                if (closeBracket > idx && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                    val closeParen = findClosingUrlParen(text, closeBracket + 1)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(idx + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen)
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = url,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            textDecoration = TextDecoration.Underline
                                        )
                                    )
                                )
                            ) {
                                if (depth < 3) {
                                    appendInline(label, codeBg, codeFg, linkColor, depth + 1)
                                } else {
                                    append(label)
                                }
                            }
                            idx = closeParen + 1
                            continue
                        }
                    }
                }
                append('[')
                idx++
            }
            // Bold + Italic (***text***)
            text.startsWith("***", idx) && depth < 4 -> {
                val end = text.indexOf("***", idx + 3)
                if (end > idx + 3) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            fontStyle = FontStyle.Italic
                        )
                    ) {
                        appendInline(text.substring(idx + 3, end), codeBg, codeFg, linkColor, depth + 1)
                    }
                    idx = end + 3
                } else {
                    append("***")
                    idx += 3
                }
            }
            // Bold (**text**)
            text.startsWith("**", idx) && depth < 4 -> {
                val end = text.indexOf("**", idx + 2)
                if (end > idx + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        appendInline(text.substring(idx + 2, end), codeBg, codeFg, linkColor, depth + 1)
                    }
                    idx = end + 2
                } else {
                    append("**")
                    idx += 2
                }
            }
            // Strikethrough (~~text~~)
            text.startsWith("~~", idx) && depth < 4 -> {
                val end = text.indexOf("~~", idx + 2)
                if (end > idx + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendInline(text.substring(idx + 2, end), codeBg, codeFg, linkColor, depth + 1)
                    }
                    idx = end + 2
                } else {
                    append("~~")
                    idx += 2
                }
            }
            // Inline code (`code`) without \u00A0 padding
            text[idx] == '`' -> {
                val end = text.indexOf('`', idx + 1)
                if (end > idx + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = GoogleSansCodeFamily,
                            fontSize = 13.5.sp,
                            background = codeBg,
                            color = codeFg
                        )
                    ) {
                        append(text.substring(idx + 1, end))
                    }
                    idx = end + 1
                } else {
                    append('`')
                    idx++
                }
            }
            // Italic (*text*)
            text[idx] == '*' && idx + 1 < len && text[idx + 1] != ' ' && depth < 4 -> {
                val end = text.indexOf('*', idx + 1)
                if (end > idx + 1 && text[end - 1] != ' ') {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendInline(text.substring(idx + 1, end), codeBg, codeFg, linkColor, depth + 1)
                    }
                    idx = end + 1
                } else {
                    append('*')
                    idx++
                }
            }
            else -> {
                append(text[idx])
                idx++
            }
        }
    }
}

@Composable
private fun rememberInlineAnnotated(text: String): AnnotatedString {
    val chrome = LocalUmbraixChrome.current
    val codeBg = if (chrome.isDark) Color(0xFF313138) else Color(0xFFEBEEF3)
    val codeFg = if (chrome.isDark) lerp(chrome.accent, Color.White, 0.36f) else Color(0xFF1F4E8C)
    val linkColor = if (chrome.isDark) lerp(chrome.accent, Color.White, 0.30f) else chrome.accent
    return remember(text, codeBg, codeFg, linkColor) {
        buildAnnotatedString {
            appendInline(text, codeBg, codeFg, linkColor)
        }
    }
}

// -----------------------------------------------------------------------------
// Lightweight muted syntax highlighter (Kotlin, Python, JS/TS, JSON, Bash)
// -----------------------------------------------------------------------------

private val KOTLIN_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum",
    "if", "else", "when", "for", "while", "do", "return", "break", "continue",
    "package", "import", "private", "public", "internal", "protected", "override",
    "suspend", "inline", "reified", "companion", "null", "true", "false", "this",
    "super", "in", "is", "as", "try", "catch", "finally", "throw", "by", "lazy"
)

private val PYTHON_KEYWORDS = setOf(
    "def", "class", "return", "if", "elif", "else", "for", "while", "break",
    "continue", "import", "from", "as", "pass", "with", "try", "except", "finally",
    "raise", "lambda", "yield", "async", "await", "None", "True", "False", "and",
    "or", "not", "in", "is", "self"
)

private val JS_KEYWORDS = setOf(
    "const", "let", "var", "function", "return", "if", "else", "for", "while",
    "switch", "case", "break", "continue", "class", "extends", "import", "export",
    "from", "default", "new", "try", "catch", "finally", "throw", "async", "await",
    "true", "false", "null", "undefined", "this", "typeof", "interface", "type"
)

private val BASH_KEYWORDS = setOf(
    "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "case",
    "esac", "function", "return", "export", "local", "echo", "cd", "ls", "grep",
    "sudo", "apt", "git", "curl", "true", "false", "exit"
)

private fun highlightCode(
    code: String,
    language: String,
    isDark: Boolean,
    baseColor: Color,
    accent: Color,
    success: Color,
    warning: Color,
    info: Color,
    muted: Color
): AnnotatedString {
    val lang = language.lowercase()
    val isJson = lang == "json"
    val isBash = lang in setOf("sh", "bash", "zsh", "shell")
    val isPython = lang in setOf("py", "python")
    val isKotlin = lang in setOf("kt", "kotlin", "java", "kts")
    val isJs = lang in setOf("js", "ts", "jsx", "tsx", "javascript", "typescript")
    val supported = isJson || isBash || isPython || isKotlin || isJs
    if (!supported) {
        return AnnotatedString(code)
    }

    val keywords = when {
        isKotlin -> KOTLIN_KEYWORDS
        isPython -> PYTHON_KEYWORDS
        isJs -> JS_KEYWORDS
        isBash -> BASH_KEYWORDS
        else -> emptySet()
    }

    val kwColor = if (isDark) lerp(accent, Color.White, 0.34f) else accent
    val strColor = if (isDark) lerp(success, Color.White, 0.12f) else success
    val numColor = if (isDark) lerp(warning, Color.White, 0.10f) else warning
    val keyColor = if (isDark) lerp(info, Color.White, 0.14f) else info
    val commentStyle = SpanStyle(color = muted, fontStyle = FontStyle.Italic)
    val kwStyle = SpanStyle(color = kwColor, fontWeight = FontWeight.Medium)
    val strStyle = SpanStyle(color = strColor)
    val numStyle = SpanStyle(color = numColor)
    val keyStyle = SpanStyle(color = keyColor)

    return buildAnnotatedString {
        append(code)
        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]
            // Line comments
            if ((isKotlin || isJs) && ch == '/' && i + 1 < n && code[i + 1] == '/') {
                val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                addStyle(commentStyle, i, end)
                i = end
            } else if ((isPython || isBash) && ch == '#') {
                val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                addStyle(commentStyle, i, end)
                i = end
            } else if ((isKotlin || isJs) && ch == '/' && i + 1 < n && code[i + 1] == '*') {
                val end = code.indexOf("*/", i + 2).let { if (it == -1) n else it + 2 }
                addStyle(commentStyle, i, end)
                i = end
            } else if (ch == '"' || ch == '\'' || (isJs && ch == '`')) {
                val quote = ch
                var end = i + 1
                while (end < n) {
                    if (code[end] == '\\') {
                        end += 2
                        continue
                    }
                    if (code[end] == quote) {
                        end++
                        break
                    }
                    if (code[end] == '\n' && !isJson) {
                        break
                    }
                    end++
                }
                val safeEnd = end.coerceAtMost(n)
                var isJsonKey = false
                if (isJson) {
                    var p = safeEnd
                    while (p < n && (code[p] == ' ' || code[p] == '\t')) p++
                    if (p < n && code[p] == ':') isJsonKey = true
                }
                addStyle(if (isJsonKey) keyStyle else strStyle, i, safeEnd)
                i = safeEnd
            } else if (ch.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit() && code[i - 1] != '_')) {
                var end = i + 1
                while (end < n && (code[end].isDigit() || code[end] == '.' || code[end] == '_' || code[end] == 'f' || code[end] == 'L' || code[end] == 'x' || code[end] in 'a'..'f' || code[end] in 'A'..'F')) {
                    end++
                }
                addStyle(numStyle, i, end)
                i = end
            } else if (ch.isLetter() || ch == '_') {
                var end = i + 1
                while (end < n && (code[end].isLetterOrDigit() || code[end] == '_' || (isBash && code[end] == '-'))) {
                    end++
                }
                val word = code.substring(i, end)
                when {
                    isJson && (word == "true" || word == "false" || word == "null") -> addStyle(kwStyle, i, end)
                    word in keywords -> addStyle(kwStyle, i, end)
                    (isKotlin || isJs) && word.first().isUpperCase() && word.any { it.isLowerCase() } -> addStyle(keyStyle, i, end)
                }
                i = end
            } else {
                i++
            }
        }
        // Subtle baseline ensure unused warning stays clean
        if (n == 0) addStyle(SpanStyle(color = baseColor), 0, 0)
    }
}

// -----------------------------------------------------------------------------
// Row-major table with synchronized column widths & GFM alignment
// -----------------------------------------------------------------------------

@Composable
private fun MarkdownTable(
    table: MdBlock.Table,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    val colCount = maxOf(
        table.headers.size,
        table.rows.maxOfOrNull { it.size } ?: 0
    )
    if (colCount == 0) return

    val rowCount = 1 + table.rows.size
    val headerBgColor = if (chrome.isDark) chrome.cardElevated else Color(0xFFF1F3F6)
    val dividerColor = chrome.divider
    val scrollState = rememberScrollState()

    val tableShape = RoundedCornerShape(12.dp)
    Surface(
        shape = tableShape,
        color = chrome.card,
        border = BorderStroke(1.dp, chrome.divider),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
        ) {
            Layout(
                content = {
                    // Slot 0: full-width header background strip
                    Box(modifier = Modifier.background(headerBgColor))
                    // Slots 1..table.rows.size: full-width row dividers (header bottom + data rows)
                    for (r in 1 until rowCount) {
                        Box(modifier = Modifier.background(dividerColor))
                    }
                    // Header cells (row-major)
                    for (c in 0 until colCount) {
                        val align = table.alignments.getOrElse(c) { TableAlign.START }
                        val textAlign = when (align) {
                            TableAlign.START -> TextAlign.Start
                            TableAlign.CENTER -> TextAlign.Center
                            TableAlign.END -> TextAlign.End
                        }
                        Text(
                            text = rememberInlineAnnotated(table.headers.getOrElse(c) { "" }),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                textAlign = textAlign
                            ),
                            color = chrome.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                    // Body cells (row-major)
                    for (row in table.rows) {
                        for (c in 0 until colCount) {
                            val align = table.alignments.getOrElse(c) { TableAlign.START }
                            val textAlign = when (align) {
                                TableAlign.START -> TextAlign.Start
                                TableAlign.CENTER -> TextAlign.Center
                                TableAlign.END -> TextAlign.End
                            }
                            Text(
                                text = rememberInlineAnnotated(row.getOrElse(c) { "" }),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textAlign = textAlign
                                ),
                                color = chrome.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            ) { measurables, constraints ->
                val minColPx = 68.dp.roundToPx()
                val maxColPx = 220.dp.roundToPx()
                val dividerPx = 1.dp.roundToPx().coerceAtLeast(1)

                val headerBgMeasurable = measurables[0]
                val dividerCount = (rowCount - 1).coerceAtLeast(0)
                val dividerMeasurables = measurables.subList(1, 1 + dividerCount)
                val cellStart = 1 + dividerCount
                val cellMeasurables = measurables.subList(cellStart, measurables.size)

                // Single measure pass per cell constrained to maxColPx so wrapping works naturally
                val cellConstraints = Constraints(minWidth = 0, maxWidth = maxColPx)
                val cellPlaceables = cellMeasurables.map { it.measure(cellConstraints) }

                val colWidths = IntArray(colCount) { minColPx }
                val rowHeights = IntArray(rowCount)
                for (r in 0 until rowCount) {
                    var maxH = 0
                    for (c in 0 until colCount) {
                        val p = cellPlaceables[r * colCount + c]
                        if (p.width > colWidths[c]) {
                            colWidths[c] = p.width.coerceAtMost(maxColPx)
                        }
                        if (p.height > maxH) {
                            maxH = p.height
                        }
                    }
                    rowHeights[r] = maxH
                }

                val naturalWidth = colWidths.sum()
                val targetWidth = if (constraints.hasBoundedWidth) {
                    maxOf(naturalWidth, constraints.minWidth)
                } else {
                    naturalWidth
                }
                val totalHeight = rowHeights.sum() + dividerCount * dividerPx

                val headerBgPlaceable = headerBgMeasurable.measure(
                    Constraints.fixed(targetWidth, rowHeights[0])
                )
                val dividerPlaceables = dividerMeasurables.map {
                    it.measure(Constraints.fixed(targetWidth, dividerPx))
                }

                layout(targetWidth, totalHeight) {
                    headerBgPlaceable.placeRelative(0, 0)
                    var y = 0
                    for (r in 0 until rowCount) {
                        var x = 0
                        val rowH = rowHeights[r]
                        for (c in 0 until colCount) {
                            val colW = colWidths[c]
                            val p = cellPlaceables[r * colCount + c]
                            val align = table.alignments.getOrElse(c) { TableAlign.START }
                            val cellX = when (align) {
                                TableAlign.START -> x
                                TableAlign.CENTER -> x + (colW - p.width) / 2
                                TableAlign.END -> x + (colW - p.width)
                            }
                            val cellY = y + (rowH - p.height) / 2
                            p.placeRelative(cellX, cellY)
                            x += colW
                        }
                        y += rowH
                        if (r < dividerCount) {
                            dividerPlaceables[r].placeRelative(0, y)
                            y += dividerPx
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Compact code block with wrap/scroll toggle, syntax highlight, edge fade hints
// -----------------------------------------------------------------------------

@Composable
private fun MarkdownCodeBlock(
    blockIndex: Int,
    language: String,
    code: String,
    onCopiedFeedback: ((String) -> Unit)?
) {
    val chrome = LocalUmbraixChrome.current
    val semantic = LocalSemanticColors.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val latestCode by rememberUpdatedState(code)

    // Key copied & wrap state stably on block index so streaming code appends don't reset state
    var copied by remember(blockIndex) { mutableStateOf(false) }
    var wrapCode by remember(blockIndex) { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    val codeSurfaceColor = if (chrome.isDark) {
        if (chrome.isAmoled) Color(0xFF0D0D10) else Color(0xFF18181B)
    } else {
        Color(0xFFF4F6F8)
    }
    val headerBgColor = if (chrome.isDark) chrome.card else Color(0xFFECEFF3)

    val highlighted = remember(
        code,
        language,
        chrome.isDark,
        chrome.textPrimary,
        chrome.accent,
        semantic.success,
        semantic.warning,
        semantic.info,
        chrome.textSecondary
    ) {
        highlightCode(
            code = code,
            language = language,
            isDark = chrome.isDark,
            baseColor = chrome.textPrimary,
            accent = chrome.accent,
            success = semantic.success,
            warning = semantic.warning,
            info = semantic.info,
            muted = chrome.textSecondary
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = codeSurfaceColor,
        border = BorderStroke(1.dp, chrome.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Compact 36dp header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(headerBgColor)
                    .padding(start = 12.dp, end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GoogleSansCodeFamily,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = chrome.textSecondary,
                    maxLines = 1
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (wrapCode) "Scroll" else "Wrap",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = chrome.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) { wrapCode = !wrapCode }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) {
                                scope.launch {
                                    clipboard.setClipEntry(
                                        ClipData.newPlainText("code", latestCode).toClipEntry()
                                    )
                                    copied = true
                                    onCopiedFeedback?.invoke("Code copied")
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (copied) UmbraixIcons.Check else UmbraixIcons.Copy,
                            contentDescription = if (copied) "Copied" else "Copy code",
                            tint = if (copied) semantic.success else chrome.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (copied) "Copied" else "Copy",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (copied) semantic.success else chrome.textSecondary
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = chrome.divider)

            val codeTextStyle = CodeBlockStyle.copy(
                color = chrome.textPrimary,
                textDirection = TextDirection.Ltr
            )

            if (wrapCode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = highlighted,
                        style = codeTextStyle,
                        softWrap = true
                    )
                }
            } else {
                // Edge fade hint on horizontal scroll when content overflows left or right
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            drawContent()
                            val fadeWidth = 24.dp.toPx().coerceAtMost(size.width / 3f)
                            if (scrollState.canScrollBackward) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(codeSurfaceColor, Color.Transparent),
                                        startX = 0f,
                                        endX = fadeWidth
                                    ),
                                    topLeft = Offset.Zero,
                                    size = Size(fadeWidth, size.height)
                                )
                            }
                            if (scrollState.canScrollForward) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, codeSurfaceColor),
                                        startX = size.width - fadeWidth,
                                        endX = size.width
                                    ),
                                    topLeft = Offset(size.width - fadeWidth, 0f),
                                    size = Size(fadeWidth, size.height)
                                )
                            }
                        }
                ) {
                    // Put padding INSIDE the scrollable Row so right-edge characters never clip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                    ) {
                        Text(
                            text = highlighted,
                            style = codeTextStyle,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Public MarkdownText entry point
// -----------------------------------------------------------------------------

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    onCopiedFeedback: ((String) -> Unit)? = null
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val chrome = LocalUmbraixChrome.current

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEachIndexed { index, block ->
                key(index) {
                    when (block) {
                        is MdBlock.Heading -> {
                            val style: TextStyle = when (block.level) {
                                1 -> MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 22.sp,
                                    lineHeight = 28.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.2).sp
                                )
                                2 -> MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 19.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.15).sp
                                )
                                3 -> MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.5.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.05).sp
                                )
                                else -> MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.sp
                                )
                            }
                            Text(
                                text = rememberInlineAnnotated(block.text),
                                style = style,
                                color = chrome.textPrimary,
                                modifier = Modifier
                                    .padding(top = if (index > 0) 6.dp else 0.dp)
                                    .semantics { heading() }
                            )
                        }
                        is MdBlock.Paragraph -> {
                            Text(
                                text = rememberInlineAnnotated(block.text),
                                style = MaterialTheme.typography.bodyLarge,
                                color = chrome.textPrimary
                            )
                        }
                        is MdBlock.BulletItem -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(start = (4 + block.indentLevel * 16).dp)
                            ) {
                                Text(
                                    text = block.marker,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = chrome.accent
                                )
                                Text(
                                    text = rememberInlineAnnotated(block.text),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = chrome.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        is MdBlock.BlockQuote -> {
                            // RTL-safe callout card using Row start accent bar
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (chrome.isDark) {
                                    chrome.cardElevated.copy(alpha = 0.55f)
                                } else {
                                    Color(0xFFF3F5F8)
                                },
                                border = BorderStroke(0.8.dp, chrome.divider),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(chrome.accent.copy(alpha = 0.72f))
                                    )
                                    Text(
                                        text = rememberInlineAnnotated(block.text),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = chrome.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        is MdBlock.Divider -> {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = chrome.divider,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        is MdBlock.Table -> {
                            MarkdownTable(table = block)
                        }
                        is MdBlock.CodeBlock -> {
                            MarkdownCodeBlock(
                                blockIndex = index,
                                language = block.language,
                                code = block.code,
                                onCopiedFeedback = onCopiedFeedback
                            )
                        }
                    }
                }
            }
        }
    }
}
