package com.caelis.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.caelis.app.ui.theme.MonoStyle

@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    val blocks = parseBlocks(text)
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            blocks.forEach { b ->
                when (b) {
                    is Block.Code -> Text(
                        b.code, style = MonoStyle, color = color,
                        modifier = Modifier.fillMaxWidth().background(codeBg, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState()).padding(12.dp),
                        softWrap = false,
                    )
                    is Block.Heading -> Text(inline(b.text, codeBg), color = color,
                        style = if (b.level <= 2) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
                    is Block.Bullet -> Row(Modifier.padding(start = (b.indent * 14).dp)) {
                        Text(b.marker, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(end = 8.dp))
                        Text(inline(b.text, codeBg), color = color, style = MaterialTheme.typography.bodyLarge)
                    }
                    is Block.Para -> Text(inline(b.text, codeBg), color = color, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private sealed interface Block {
    data class Para(val text: String) : Block
    data class Heading(val level: Int, val text: String) : Block
    data class Bullet(val marker: String, val text: String, val indent: Int) : Block
    data class Code(val code: String) : Block
}

private val bulletRe = Regex("""^(\s*)([-*•]|\d+[.)])\s+(.*)$""")
private val headRe = Regex("""^(#{1,6})\s+(.*)$""")

private fun parseBlocks(src: String): List<Block> {
    val out = mutableListOf<Block>()
    val para = StringBuilder()
    fun flush() { if (para.isNotBlank()) out += Block.Para(para.toString().trim()); para.clear() }
    val lines = src.lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        when {
            line.trimStart().startsWith("```") -> {
                flush()
                val code = StringBuilder(); i++
                while (i < lines.size && !lines[i].trimStart().startsWith("```")) { code.appendLine(lines[i]); i++ }
                out += Block.Code(code.toString().trimEnd())
            }
            headRe.matches(line) -> { flush(); headRe.find(line)!!.let { out += Block.Heading(it.groupValues[1].length, it.groupValues[2]) } }
            bulletRe.matches(line) -> {
                flush(); val m = bulletRe.find(line)!!
                val marker = m.groupValues[2].let { if (it.first().isDigit()) it else "•" }
                out += Block.Bullet(marker, m.groupValues[3], m.groupValues[1].length / 2)
            }
            line.isBlank() -> flush()
            else -> { if (para.isNotEmpty()) para.append('\n'); para.append(line) }
        }
        i++
    }
    flush()
    return out
}

private val inlineRe = Regex("""\*\*(.+?)\*\*|__(.+?)__|`([^`]+)`|\*(?!\s)(.+?)\*|_(?!\s)(.+?)_""")

private fun inline(s: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in inlineRe.findAll(s)) {
        append(s.substring(last, m.range.first))
        val g = m.groupValues
        when {
            g[1].isNotEmpty() || g[2].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(g[1] + g[2]) }
            g[3].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(" ${g[3]} ") }
            else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[4] + g[5]) }
        }
        last = m.range.last + 1
    }
    append(s.substring(last))
}
