package com.cadentelite.cadence.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
import androidx.core.content.FileProvider
import com.cadentelite.cadence.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

@Serializable
data class ReleaseAsset(val name: String, @SerialName("browser_download_url") val url: String, val size: Long = 0)

@Serializable
data class Release(
    @SerialName("tag_name") val tag: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<ReleaseAsset> = emptyList(),
) {
    val apk: ReleaseAsset? get() = assets.firstOrNull { it.name.endsWith(".apk") }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Compares dotted version numbers such as "v5.2.1" and "5.10". */
fun isNewer(candidate: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(candidate)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

/** Updates only ever come from this repository. It is a constant on purpose: no setting, backup or script can redirect it. */
const val RELEASE_REPO = "cadentmanticore/Cadence"

class Updater(private val context: Context, private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutable = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutable

    suspend fun check(repo: String, prerelease: Boolean) = withContext(Dispatchers.IO) {
        mutable.value = UpdateState.Checking
        mutable.value = runCatching {
            val request = Request.Builder().url("https://api.github.com/repos/${repo.trim()}/releases?per_page=15")
                .header("Accept", "application/vnd.github+json").build()
            http.newCall(request).execute().use { r ->
                if (r.code == 404) error("No public releases found for $repo")
                if (!r.isSuccessful) error("GitHub answered ${r.code}. Try again later.")
                val releases = json.decodeFromString<List<Release>>(r.body!!.string())
                val latest = releases.filter { !it.draft && (prerelease || !it.prerelease) && it.apk != null }
                    .maxWithOrNull { a, b -> if (isNewer(a.tag, b.tag)) 1 else if (isNewer(b.tag, a.tag)) -1 else 0 }
                if (latest != null && isNewer(latest.tag, BuildConfig.VERSION_NAME)) UpdateState.Available(latest) else UpdateState.UpToDate
            }
        }.getOrElse { UpdateState.Failed(it.message ?: "Couldn't check for updates") }
    }

    suspend fun download(release: Release) = withContext(Dispatchers.IO) {
        val asset = release.apk ?: return@withContext
        mutable.value = UpdateState.Downloading(release, 0f)
        mutable.value = runCatching {
            require(asset.url.startsWith("https://github.com/")) { "Unexpected download address" }
            val folder = File(context.cacheDir, "updates").apply { mkdirs() }
            folder.listFiles()?.forEach { it.delete() }
            val file = File(folder, "cadence-update.apk")
            http.newCall(Request.Builder().url(asset.url).build()).execute().use { r ->
                if (!r.isSuccessful) error("Download failed (${r.code})")
                val total = r.body!!.contentLength().takeIf { it > 0 } ?: asset.size
                r.body!!.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            if (total > 0) mutable.value = UpdateState.Downloading(release, done.toFloat() / total)
                        }
                    }
                }
            }
            UpdateState.Ready(release, file)
        }.getOrElse { UpdateState.Failed(it.message ?: "Download failed") }
    }

    /** Hands the file to Android's installer, which also verifies it is signed with the same key. */
    fun install(file: File) {
        val intent = if (!context.packageManager.canRequestPackageInstalls()) {
            Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        } else {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
