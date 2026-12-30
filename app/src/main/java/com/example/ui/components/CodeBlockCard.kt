package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DarkForestElevated
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LimeBright
import com.example.ui.theme.ObsidianBlack

sealed interface MessageSegment {
    data class TextSegment(val text: String) : MessageSegment
    data class CodeSegment(val language: String, val code: String, val suggestedFileName: String) : MessageSegment
}

fun parseMessageSegments(markdown: String): List<MessageSegment> {
    val segments = mutableListOf<MessageSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
    var lastIndex = 0
    val matches = regex.findAll(markdown)
    for (match in matches) {
        if (match.range.first > lastIndex) {
            val before = markdown.substring(lastIndex, match.range.first).trim()
            if (before.isNotEmpty()) segments += MessageSegment.TextSegment(before)
        }
        val lang = match.groupValues[1].ifBlank { "txt" }
        val code = match.groupValues[2].trimEnd()
        val beforeContext = markdown.substring(maxOf(0, match.range.first - 120), match.range.first)
        val fileHint = Regex("File:\\s*([^\\s`]+)").find(beforeContext)?.groupValues?.get(1)
        val ext = when (lang.lowercase()) {
            "json" -> "json"
            "java" -> "java"
            "javascript", "js" -> "js"
            "python", "py" -> "py"
            "yaml", "yml" -> "yaml"
            "xml" -> "xml"
            "mcfunction" -> "mcfunction"
            "html" -> "html"
            "css" -> "css"
            "toml" -> "toml"
            "csv" -> "csv"
            else -> "txt"
        }
        val suggested = fileHint?.substringAfterLast('/') ?: "mcai_generated_${segments.size + 1}.$ext"
        segments += MessageSegment.CodeSegment(lang, code, suggested)
        lastIndex = match.range.last + 1
    }
    if (lastIndex < markdown.length) {
        val tail = markdown.substring(lastIndex).trim()
        if (tail.isNotEmpty()) segments += MessageSegment.TextSegment(tail)
    }
    return if (segments.isEmpty()) listOf(MessageSegment.TextSegment(markdown)) else segments
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun CodeBlockCard(
    language: String,
    code: String,
    fileName: String,
    onSaveFile: (String, String) -> Unit,
    onCopied: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ObsidianBlack,
        border = BorderStroke(1.dp, ForestBorder),
    ) {
        Column {
            Surface(
                color = DarkForestElevated,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = language.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = LimeBright,
                        )
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row {
                        IconButton(
                            onClick = {
                                copyToClipboard(context, fileName, code)
                                onCopied()
                            },
                            modifier = Modifier.testTag("copy_code_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy code",
                                tint = EmeraldBright,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onSaveFile(fileName, code) },
                            modifier = Modifier.testTag("save_code_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = "Save code as file",
                                tint = LimeBright,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            Text(
                text = code,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}
