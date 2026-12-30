package com.cadentelite.cadence.ui.resonance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.ProviderDef
import com.cadentelite.cadence.resonance.ProviderKey
import com.cadentelite.cadence.resonance.Status
import com.cadentelite.cadence.resonance.TestResult
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.screens.SwitchRow
import com.cadentelite.cadence.ui.screens.TopBar
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@Composable
private fun Meter(used: Long, limit: Long) {
    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth((used.toFloat() / limit.coerceAtLeast(1)).coerceIn(0f, 1f)).height(10.dp).background(MaterialTheme.colorScheme.onSurface))
    }
}

/** Server status for the owner: providers, keys, live quotas and server rules. */
@Composable
fun StatusScreen() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var status by remember { mutableStateOf<Status?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf<ProviderDef?>(null) }
    var editing by remember { mutableStateOf<ProviderKey?>(null) }
    var deleting by remember { mutableStateOf<ProviderKey?>(null) }
    var setting by remember { mutableStateOf<String?>(null) }

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(reload) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { api.get<Status>("status") }.onSuccess { status = it; problem = null }.onFailure { problem = it.message }
                delay(30_000)
            }
        }
    }
    fun change(method: String, path: String, body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) = act {
        api.send(method, path, body)
        reload++
    }

    deleting?.let { key ->
        Confirm("Delete ${key.label}?", "The saved key is removed from the server.", "Delete", { deleting = null }) { change("DELETE", "status/providers/${key.id}") }
    }
    editing?.let { key ->
        TextPrompt("Priority (1-100) and daily limit", "${key.priority} ${key.limit}", "priority limit", confirm = "Save", onDismiss = { editing = null }) { value ->
            val parts = value.trim().split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
            if (parts.size == 2) change("PATCH", "status/providers/${key.id}") { put("priority", parts[0]); put("limit", parts[1]) } else app.toast("Enter two numbers")
        }
    }
    setting?.let { name ->
        val current = status?.config?.get(name)
        val shown = if (current is JsonArray) current.joinToString(", ") { (it as JsonPrimitive).content } else (current as? JsonPrimitive)?.content.orEmpty()
        TextPrompt(name, shown, "Value", confirm = "Save", onDismiss = { setting = null }) { raw ->
            change("PATCH", "status/config") {
                when {
                    current is JsonArray -> putJsonArray(name) { raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } }
                    current is JsonPrimitive && !current.isString -> put(name, raw.trim().toIntOrNull() ?: -1)
                    else -> put(name, raw)
                }
            }
        }
    }
    adding?.let { def -> AddKey(def, { adding = null }) { values -> change("POST", "status/providers") { put("provider", def.id); putJsonObject("secrets") { values.forEach { (k, v) -> put(k, v) } } }; adding = null } }

    Column(Modifier.fillMaxSize()) {
        TopBar("")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 32.dp)) {
            item { Text("Status.", Modifier.padding(horizontal = 24.dp), style = display(60)) }
            problem?.let { item { Card { Text(it) } } }
            val data = status ?: return@LazyColumn
            val s = data.server
            item {
                Card {
                    Eyebrow("Server ${s.version} · up ${s.uptimeSeconds / 60} min")
                    Text("${s.requests}", style = display(52))
                    Text("requests since start · ${s.errors} errors")
                    Text("${data.totals.accounts} accounts · ${data.totals.messages} messages · ${data.totals.sessions} sessions", Modifier.padding(vertical = 8.dp))
                    Text("Database ${s.databaseBytes / 1_048_576} MB of ${s.databaseLimit / 1_048_576} MB")
                    Meter(s.databaseBytes, s.databaseLimit)
                }
            }
            items(data.warnings) { Card { Text(it) } }
            items(data.keys, key = { it.id }) { key ->
                Card {
                    Text(key.label, style = MaterialTheme.typography.headlineSmall)
                    Eyebrow("${key.provider} · health ${key.health} · priority ${key.priority}")
                    val used = key.live?.used ?: key.used
                    val limit = key.live?.limit ?: key.limit
                    Text("$used" + if (limit > 0) " / $limit" else "", style = display(34), modifier = Modifier.padding(top = 8.dp))
                    Text(key.live?.label ?: "calls counted by your server today", style = MaterialTheme.typography.bodySmall)
                    if (limit > 0) Meter(used, limit)
                    key.fields.filterValues { it.isNotEmpty() }.forEach { (k, v) -> Text("$k: $v", style = MaterialTheme.typography.bodySmall, maxLines = 1) }
                    if (key.error.isNotEmpty()) Text("Last error: ${key.error}", color = MaterialTheme.colorScheme.error)
                    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Test") { act { app.toast(api.post<TestResult>("status/providers/${key.id}/test").message); reload++ } }
                        Pill(if (key.enabled) "Enabled" else "Disabled", filled = key.enabled) { change("PATCH", "status/providers/${key.id}") { put("enabled", !key.enabled) } }
                        Pill("Priority & limit") { editing = key }
                        Pill("Reset") { change("PATCH", "status/providers/${key.id}") { put("reset", true) } }
                        Pill("Delete") { deleting = key }
                    }
                }
            }
            item { Eyebrow("Add a key (you can add several per provider)", Modifier.padding(start = 28.dp, top = 18.dp)) }
            items(data.catalog) { def ->
                Card(onClick = { adding = def }) {
                    Text("+ ${def.name}", style = MaterialTheme.typography.titleLarge)
                    Text("${def.help} ${def.limitNote}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { Eyebrow("Server rules", Modifier.padding(start = 28.dp, top = 18.dp)) }
            item {
                Card {
                    data.config.forEach { (name, value) ->
                        val flag = (value as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                        if (flag != null) SwitchRow(name, null, flag) { v -> change("PATCH", "status/config") { put(name, v) } }
                        else com.cadentelite.cadence.ui.screens.ClickRow(name, value.toString()) { setting = name }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddKey(def: ProviderDef, dismiss: () -> Unit, save: (Map<String, String>) -> Unit) {
    var values by remember { mutableStateOf(mapOf<String, String>()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(def.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                def.fields.forEach { f ->
                    OutlinedTextField(
                        values[f.key].orEmpty(), { values = values + (f.key to it) }, Modifier.fillMaxWidth(), label = { Text(f.label) }, singleLine = true,
                        visualTransformation = if (f.secret) PasswordVisualTransformation() else VisualTransformation.None,
                    )
                }
            }
        },
        confirmButton = { Pill("Save", filled = true) { save(values) } },
        dismissButton = { Pill("Cancel", onClick = dismiss) },
    )
}
