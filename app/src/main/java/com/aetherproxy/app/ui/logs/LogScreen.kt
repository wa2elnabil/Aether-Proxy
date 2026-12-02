package com.aetherproxy.app.ui.logs

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherproxy.app.ui.components.ScreenHeader
import com.aetherproxy.app.util.DiagLog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class Source(val label: String) { APP("App"), CORE("Core") }
private enum class Level(val label: String) { ALL("All"), DEBUG("Debug"), INFO("Info"), WARNING("Warning"), ERROR("Error") }

private fun levelOf(line: String, source: Source): Level {
    if (source == Source.CORE) {
        val lower = line.lowercase()
        return when {
            "[error]" in lower -> Level.ERROR
            "[warning]" in lower -> Level.WARNING
            "[info]" in lower -> Level.INFO
            "[debug]" in lower -> Level.DEBUG
            else -> Level.INFO
        }
    }
    val lower = line.lowercase()
    return if ("failed" in lower || "crash" in lower || "exception" in lower) Level.ERROR else Level.INFO
}

/** Live view of the app log and the Xray core log, with a level filter. */
@Composable
fun LogScreen(
    coreLogLevel: String,
    onCoreLogLevelChange: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var source by remember { mutableStateOf(Source.APP) }
    var level by remember { mutableStateOf(Level.ALL) }
    var lines by remember { mutableStateOf(emptyList<String>()) }
    val listState = rememberLazyListState()

    LaunchedEffect(source) {
        while (true) {
            val text = withContext(Dispatchers.IO) {
                when (source) {
                    Source.APP -> DiagLog.read(context)
                    Source.CORE -> runCatching {
                        File(context.filesDir, "xray.log").takeIf { it.exists() }?.readText().orEmpty()
                    }.getOrDefault("")
                }
            }
            lines = text.takeLast(120_000).lines().filter { it.isNotBlank() }
            delay(1_000L)
        }
    }

    val shown = remember(lines, level, source) {
        if (level == Level.ALL) lines else lines.filter { levelOf(it, source) == level }
    }
    LaunchedEffect(shown.size) {
        if (shown.isNotEmpty()) listState.scrollToItem(shown.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Logs", subtitle = "${shown.size} line${if (shown.size == 1) "" else "s"}") {
            Row {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shown.joinToString("\n").takeLast(60_000).ifBlank { "(empty)" })
                    }
                    context.startActivity(
                        Intent.createChooser(send, "Share log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Icon(Icons.Rounded.Share, contentDescription = "Share log") }
                IconButton(onClick = {
                    if (source == Source.APP) {
                        DiagLog.clear(context)
                    } else {
                        runCatching { File(context.filesDir, "xray.log").writeText("") }
                    }
                    lines = emptyList()
                }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear log") }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Source.values().forEach {
                FilterChip(selected = source == it, onClick = { source = it }, label = { Text(it.label) })
            }
            Level.values().forEach {
                FilterChip(selected = level == it, onClick = { level = it }, label = { Text(it.label) })
            }
        }
        if (source == Source.CORE) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Core detail:", style = MaterialTheme.typography.labelMedium)
                listOf("error", "warning", "info", "debug").forEach {
                    FilterChip(
                        selected = coreLogLevel == it,
                        onClick = { onCoreLogLevelChange(it) },
                        label = { Text(it.replaceFirstChar { c -> c.uppercase() }) }
                    )
                }
            }
            Text(
                "Applies the next time you connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        "Nothing logged yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
            items(shown) { line ->
                Text(
                    line,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = when (levelOf(line, source)) {
                        Level.ERROR -> MaterialTheme.colorScheme.error
                        Level.WARNING -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onBackground
                    }
                )
            }
        }
    }
}
