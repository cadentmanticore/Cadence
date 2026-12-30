package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cadentelite.cadence.developer.AppConsoleHost
import com.cadentelite.cadence.developer.CadenceScript
import com.cadentelite.cadence.developer.DebugLog
import com.cadentelite.cadence.developer.Errors
import com.cadentelite.cadence.settings.LogLevel
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.resonance.Pill
import com.cadentelite.cadence.ui.resonance.Pills
import java.text.DateFormat
import java.util.Date

private val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp, color = Color.White)

private val lessons = listOf(
    "1. Ask a question" to "get speed",
    "2. Change something" to "set speed 1.1; get speed",
    "3. Undo it" to "reset speed",
    "4. Find settings" to "list lyrics",
    "5. Control music" to "if playing : pause",
    "6. Make a shortcut" to "alias night = set theme BLACK; set speed 0.95",
    "7. Handle broken songs" to "rule 103 skip; set errorRetries 3",
    "8. Repair" to "fix all; retry",
    "All commands" to "help",
)

@Composable
fun ConsoleScreen() {
    val app = LocalApp.current
    val engine = remember { CadenceScript(AppConsoleHost(app)) }
    val output = remember { mutableStateListOf("Cadence Script 1.00. Type help, or tap a lesson below.") }
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    fun run(command: String) {
        if (command.isBlank()) return
        output += "› $command"
        output += runCatching { engine.run(command) }.getOrElse { "error: ${it.message}" }
        while (output.size > 200) output.removeAt(0)
        input = ""
    }
    LaunchedEffect(output.size) { list.animateScrollToItem(output.lastIndex) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Console")
        LazyColumn(Modifier.weight(1f).fillMaxWidth().background(Color.Black), state = list, contentPadding = PaddingValues(16.dp)) {
            items(output) { Text(it, style = mono, color = if (it.startsWith("error")) Color(0xFFFF8A80) else Color.White) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lessons.forEach { (title, command) -> Pill(title) { input = command } }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp).padding(bottom = LocalBottomSpace.current)) {
            OutlinedTextField(
                input, { input = it }, Modifier.weight(1f), textStyle = mono.copy(color = MaterialTheme.colorScheme.onSurface), placeholder = { Text("command") }, maxLines = 4,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { run(input) }),
            )
            Pill("Run", filled = true, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) { run(input) }
        }
    }
}

@Composable
fun DebugLogScreen() {
    val app = LocalApp.current
    val plus = LocalSettings.current.plus
    val entries by DebugLog.entries.collectAsState()
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf<Long?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(LogLevel.DEBUG) }
    if (clearing) Confirm("Clear the log?", "All entries are removed.", "Clear", { clearing = false }) { DebugLog.clear() }
    Column(Modifier.fillMaxSize()) {
        TopBar("Debug log")
        Pills(LogLevel.entries, filter, { it.label }) { filter = it }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Copy") { clipboard.setText(AnnotatedString(entries.joinToString("\n") { "${Date(it.at)} ${it.level} ${it.code} ${it.message}" })); app.toast("Copied") }
            Pill("Clear") { clearing = true }
            Pill("Record: ${plus.logLevel.label}") {
                val next = LogLevel.entries[(plus.logLevel.ordinal + 1) % LogLevel.entries.size]
                DebugLog.level = next
                app.graph.settings.update { it.plus { copy(logLevel = next) } }
            }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp, 10.dp, 16.dp, LocalBottomSpace.current + 24.dp)) {
            val shown = entries.filter { it.level.ordinal <= filter.ordinal }.asReversed()
            if (shown.isEmpty()) item { Text("Nothing logged. That is good news.") }
            items(shown) { e ->
                Column(Modifier.fillMaxWidth().clickable { open = if (open == e.at) null else e.at }.padding(vertical = 6.dp)) {
                    Text("${DateFormat.getTimeInstance().format(Date(e.at))}  ${e.level.name}  ${e.code}", style = MaterialTheme.typography.labelMedium)
                    Text(e.message, style = MaterialTheme.typography.bodySmall)
                    val known = if (open == e.at) Errors.find(e.code.ifEmpty { "none" }) else null
                    if (known != null) {
                        Text("${known.title}: ${known.meaning} ${known.fix}", Modifier.padding(vertical = 6.dp))
                        Pill("Run fix: ${known.fixCommand}", filled = true) { app.toast(CadenceScript(AppConsoleHost(app)).run(known.fixCommand).take(120)) }
                    }
                }
            }
        }
    }
}
