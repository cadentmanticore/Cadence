package com.cadentelite.cadence.ui.resonance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.imageLoader
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.rememberLoad
import com.cadentelite.cadence.ui.screens.TopBar
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

@Serializable
private data class Plane(val usedBytes: Double = 0.0, val quotaBytes: Double = 0.0, val level: String = "ok")

@Serializable
private data class StorageSlot(
    val id: Int, val label: String = "", val provider: String = "", val owner: String = "", val role: String = "",
    val health: String = "", val usedBytes: Double = 0.0, val quotaBytes: Double = 0.0, val level: String = "ok",
)

@Serializable
private data class Usage(
    val shared: Plane = Plane(), val slots: List<StorageSlot> = emptyList(), val options: List<String> = emptyList(),
    val supportUrl: String? = null, val donor: Boolean = false, val gifter: Boolean = false,
)

@Serializable
private data class StorageProvider(
    val id: String, val name: String = "", val kind: String = "", val enabled: Boolean = true, val oauth: Boolean = false,
    val giftable: Boolean = false, val fields: List<String> = emptyList(), val notes: String = "",
)

@Serializable
private data class ProviderList(val providers: List<StorageProvider> = emptyList())

@Serializable
private data class Gift(
    val id: Int, val label: String = "", val provider: String = "", val declaredBytes: Double = 0.0, val status: String = "",
    val gifter: String? = null, val mine: Boolean = false, val vouches: Int = 0, val flags: Int = 0, val health: String? = null, val bytesStored: Double = 0.0,
)

@Serializable
private data class GiftWall(val gifts: List<Gift> = emptyList())

@Serializable
private data class Link(val url: String)

private data class Everything(val usage: Usage, val providers: List<StorageProvider>, val gifts: List<Gift>)

private fun size(bytes: Double): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30))
    bytes >= 1 shl 20 -> "%.1f MB".format(bytes / (1 shl 20))
    else -> "${(bytes / 1024).toInt()} KB"
}

private val secretFields = setOf("secretAccessKey", "accessKeyId", "password", "connection", "accessToken", "apiKey")

@Composable
private fun UsageBar(used: Double, quota: Double, level: String) {
    if (quota > 0) {
        LinearProgressIndicator(progress = { (used / quota).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
        Text("${size(used)} of ${size(quota)}", style = MaterialTheme.typography.labelMedium)
    } else {
        Text("${size(used)} used", style = MaterialTheme.typography.labelMedium)
    }
    val warning = when (level) {
        "info" -> "Getting full."
        "warn" -> "80% full. Add or connect another slot."
        "rebalance" -> "90% full. Older files are being moved where there is room."
        "essential" -> "Almost full. Only essential uploads are accepted."
        "full" -> "Full. Uploads are paused here. Reading and chat still work."
        else -> ""
    }
    if (warning.isNotEmpty()) Text(warning, color = MaterialTheme.colorScheme.error)
}

/** A provider picker and the fields the server says that provider needs. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun SlotForm(providers: List<StorageProvider>, gift: Boolean, submit: (StorageProvider, String, Map<String, String>, Double, Boolean) -> Unit, connect: (StorageProvider) -> Unit) {
    var chosen by remember { mutableStateOf<StorageProvider?>(null) }
    var label by remember { mutableStateOf("") }
    var gigabytes by remember { mutableStateOf("") }
    var showName by remember { mutableStateOf(false) }
    val values = remember { mutableStateMapOf<String, String>() }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        providers.forEach { p -> Pill(p.name, filled = chosen?.id == p.id) { chosen = p; values.clear(); label = p.name } }
    }
    val provider = chosen ?: return
    if (provider.notes.isNotBlank()) Text(provider.notes, style = MaterialTheme.typography.bodySmall)
    if (!gift && provider.oauth) Pill("Sign in with ${provider.name}", filled = true) { connect(provider) }
    OutlinedTextField(label, { label = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
    provider.fields.forEach { field ->
        OutlinedTextField(
            values[field].orEmpty(), { values[field] = it }, Modifier.fillMaxWidth(), label = { Text(field) }, singleLine = true,
            visualTransformation = if (field in secretFields) PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
    OutlinedTextField(gigabytes, { gigabytes = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, Modifier.fillMaxWidth(), label = { Text("Size in GB (optional)") }, singleLine = true)
    if (gift) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Switch(showName, { showName = it })
        Text("Show my name on the gifts wall")
    }
    Pill(if (gift) "Give this slot" else "Add and test", filled = true) {
        submit(provider, label.ifBlank { provider.name }, values.filterValues { it.isNotBlank() }, (gigabytes.toDoubleOrNull() ?: 0.0) * (1L shl 30), showName)
        values.clear()
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun StorageScreen() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val me by api.me.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var giving by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Int?>(null) }
    var moving by remember { mutableStateOf<Int?>(null) }
    val operator = me?.role == "owner" || me?.role == "admin"

    fun change(done: String, path: String, body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) = act {
        api.send("POST", path, body)
        app.toast(done)
        reload++
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Storage & gifts")
        if (!api.signedIn) {
            Card {
                Text("Sign in to Cadence to manage storage.")
                Pill("Sign in", filled = true) { app.navigate("together") }
            }
            return@Column
        }
        val (state, retry) = rememberLoad("storage$reload") {
            Everything(api.get<Usage>("storage/usage"), api.get<ProviderList>("storage/providers").providers, api.get<GiftWall>("gifts").gifts)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            when (state) {
                Load.Loading -> item { Skeleton(6) }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> {
                    val usage = state.value.usage
                    item {
                        Card {
                            Eyebrow("Shared space")
                            UsageBar(usage.shared.usedBytes, usage.shared.quotaBytes, usage.shared.level)
                            if (usage.options.isNotEmpty()) Text("You can: ${usage.options.joinToString(" · ")}. Nothing is deleted automatically.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (usage.supportUrl != null || usage.donor || usage.gifter) item {
                        Card {
                            Eyebrow("Support Cadence")
                            if (usage.donor) Text("★ Supporter. Thank you.")
                            if (usage.gifter) Text("★ Storage giver. Thank you.")
                            usage.supportUrl?.takeIf { it.startsWith("https://") }?.let { link -> Pill("Open support page") { uri.openUri(link) } }
                        }
                    }
                    items(usage.slots, key = { "s${it.id}" }) { slot ->
                        Card {
                            Text(slot.label, style = MaterialTheme.typography.titleMedium)
                            Text("${if (slot.owner == "user") "Yours" else slot.owner} · ${slot.role} · ${slot.health.replace('_', ' ')}", style = MaterialTheme.typography.labelMedium)
                            UsageBar(slot.usedBytes, slot.quotaBytes, slot.level)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("Test") { change("Tested", "storage/slots/${slot.id}/test") }
                                if (slot.role != "primary" && slot.owner != "contributor" && slot.role != "archive_shard") Pill("Use first") { change("Saved", "storage/slots/${slot.id}/primary") }
                                if (usage.slots.any { it.id != slot.id && it.owner == slot.owner }) Pill("Move files") { moving = if (moving == slot.id) null else slot.id }
                                Pill(if (removing == slot.id) "Tap again to remove" else "Remove") {
                                    if (removing == slot.id) { removing = null; change("Removed", "storage/slots/${slot.id}/revoke") } else removing = slot.id
                                }
                            }
                            if (moving == slot.id) {
                                Text("Move to:")
                                usage.slots.filter { it.id != slot.id && it.owner == slot.owner }.forEach { to ->
                                    Pill(to.label) { moving = null; change("Moving. Files are checked before the old copy is removed.", "migrations") { put("from", slot.id); put("to", to.id) } }
                                }
                            }
                        }
                    }
                    item {
                        Card {
                            Text("Your own drives", style = MaterialTheme.typography.titleMedium)
                            Pill(if (adding) "Close" else "Add a slot", filled = !adding) { adding = !adding }
                            if (adding) SlotForm(
                                state.value.providers.filter { it.enabled && (it.kind == "drive" || it.kind == "media" || it.kind == "ephemeral") }, gift = false,
                                submit = { provider, label, fields, quota, _ ->
                                    adding = false
                                    change("Saved and tested", "storage/slots") {
                                        put("provider", provider.id); put("label", label); put("quotaBytes", quota.toLong())
                                        putJsonObject("credentials") { fields.forEach { (k, v) -> put(k, v) } }
                                    }
                                },
                                connect = { provider -> act { uri.openUri(api.get<Link>("oauth/${provider.id}/start").url) } },
                            )
                        }
                    }
                    item {
                        Card {
                            Text("Gift a slot", style = MaterialTheme.typography.titleMedium)
                            Text("Spare space helps keep a second copy of everyone's files. Keys are encrypted, never shown again, and you can withdraw at any time.", style = MaterialTheme.typography.bodySmall)
                            Pill(if (giving) "Close" else "Gift a slot", filled = !giving) { giving = !giving }
                            if (giving) SlotForm(
                                state.value.providers.filter { it.giftable }, gift = true,
                                submit = { provider, label, fields, quota, showName ->
                                    giving = false
                                    change("Thank you. It appears on the wall below.", "gifts") {
                                        put("provider", provider.id); put("label", label); put("declaredBytes", quota.toLong()); put("showName", showName)
                                        putJsonObject("credentials") { fields.forEach { (k, v) -> put(k, v) } }
                                    }
                                },
                                connect = {},
                            )
                        }
                    }
                    item { Card { Eyebrow("Gifts wall"); if (state.value.gifts.isEmpty()) Text("No gifts yet.") } }
                    items(state.value.gifts, key = { "g${it.id}" }) { gift ->
                        Card {
                            Text(gift.label, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(gift.provider, if (gift.declaredBytes > 0) size(gift.declaredBytes) else null, gift.gifter?.let { "from $it" }).joinToString(" · "))
                            Text("${gift.status} · ${gift.vouches} vouches · ${gift.flags} flags · ${gift.health ?: "not in use"} · ${size(gift.bytesStored)} stored", style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!gift.mine && gift.status != "revoked") {
                                    Pill("Vouch") { change("Vouched", "gifts/${gift.id}/vouch") }
                                    Pill("Flag") { change("Flagged", "gifts/${gift.id}/vouch") { put("flag", true) } }
                                }
                                if (operator && (gift.status == "pending" || gift.status == "vouched")) {
                                    Pill("Approve", filled = true) { change("Approved", "gifts/${gift.id}/approve") }
                                    Pill("Reject") { change("Rejected", "gifts/${gift.id}/reject") }
                                }
                                if ((gift.mine || operator) && gift.status != "revoked") Pill("Withdraw") { change("Withdrawn", "gifts/${gift.id}/revoke") }
                            }
                        }
                    }
                }
            }
            item {
                Card {
                    Eyebrow("On this phone")
                    Text("Cached pictures are downloaded again when needed. Your music downloads are not touched.", style = MaterialTheme.typography.bodySmall)
                    Pill("Clear picture cache") {
                        act {
                            context.imageLoader.memoryCache?.clear()
                            @OptIn(coil.annotation.ExperimentalCoilApi::class)
                            context.imageLoader.diskCache?.clear()
                            app.toast("Picture cache cleared")
                        }
                    }
                }
            }
        }
    }
}
