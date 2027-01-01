package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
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

private val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)

/** 0 means "follow the theme" for both colours. */
private val consoleBackgrounds = listOf("Theme" to 0L, "Black" to 0xFF000000, "Navy" to 0xFF0B1220, "Forest" to 0xFF07150E, "Plum" to 0xFF190B1C, "Paper" to 0xFFF6F1E7, "White" to 0xFFFFFFFF)
private val consoleInks = listOf("Auto" to 0L, "White" to 0xFFFFFFFF, "Green" to 0xFF5CFF8F, "Amber" to 0xFFFFC857, "Cyan" to 0xFF6FE7FF, "Black" to 0xFF111111)

@Composable
fun ConsoleScreen() {
    val app = LocalApp.current
    val plus = LocalSettings.current.plus
    val theme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val paper = if (plus.consoleBackground == 0L) theme.surfaceContainerLowest else Color(plus.consoleBackground)
    // An ink that would vanish on the chosen background is replaced with one that reads.
    val auto = if (paper.luminance() > 0.4f) Color(0xFF111111) else Color(0xFFF2F2F2)
    val ink = Color(plus.consoleText).takeIf { plus.consoleText != 0L && kotlin.math.abs(it.luminance() - paper.luminance()) > 0.25f } ?: auto
    val failure = if (paper.luminance() > 0.4f) Color(0xFFB3261E) else Color(0xFFFF8A80)
    val size = plus.consoleTextSize.sp
    var styling by remember { mutableStateOf(false) }
    val past = remember { mutableStateListOf<String>() }
    val output = remember { mutableStateListOf("Cadence Script 1.00. Type help, or server help.") }
    val engine = remember { CadenceScript(AppConsoleHost(app) { output += it }) }
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    fun run(command: String) {
        if (command.isBlank()) return
        output += "› $command"
        past.remove(command)
        past.add(0, command)
        output += runCatching { engine.run(command) }.getOrElse { "error: ${it.message}" }
        while (output.size > 200) output.removeAt(0)
        input = ""
    }
    LaunchedEffect(output.size) { list.animateScrollToItem(output.lastIndex) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Console") {
            Pill("Copy") { clipboard.setText(AnnotatedString(output.joinToString("\n"))); app.toast("Copied") }
            Pill("Clear") { output.clear(); output += "Cleared." }
            Pill("Look", styling) { styling = !styling }
        }
        if (styling) {
            Pills(consoleBackgrounds, consoleBackgrounds.firstOrNull { it.second == plus.consoleBackground } ?: consoleBackgrounds[0], { "▇ " + it.first }) { (_, v) ->
                app.graph.settings.update { it.plus { copy(consoleBackground = v) } }
            }
            Pills(consoleInks, consoleInks.firstOrNull { it.second == plus.consoleText } ?: consoleInks[0], { "Text: " + it.first }) { (_, v) ->
                app.graph.settings.update { it.plus { copy(consoleText = v) } }
            }
            Pills(listOf(11f, 13f, 15f, 18f), plus.consoleTextSize, { "${it.toInt()} sp" }) { v -> app.graph.settings.update { it.plus { copy(consoleTextSize = v) } } }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().background(paper), state = list, contentPadding = PaddingValues(16.dp)) {
            items(output) { line ->
                SelectionContainer {
                    Text(
                        line, style = mono.copy(fontSize = size, lineHeight = size * 1.4f, fontWeight = if (line.startsWith("›")) FontWeight.Bold else FontWeight.Normal),
                        color = if (line.startsWith("error")) failure else ink,
                    )
                }
            }
        }
        Pills((past.take(8) + listOf("help", "server help", "clear")).distinct(), "", { it }) { if (it == "clear") output.clear().also { output += "Cleared." } else input = it }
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
