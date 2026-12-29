package com.cadentelite.cadence.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cadentelite.cadence.data.SongEntity
import com.cadentelite.cadence.graph
import com.cadentelite.cadence.settings.Quality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

private const val CHUNK = 1L shl 20

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString("id") ?: return@withContext Result.failure()
        val graph = applicationContext.graph
        val dao = graph.library.dao
        val target = File(graph.library.downloadDir(), "${id.replace(Regex("[^A-Za-z0-9_-]"), "_").takeLast(120)}.audio")
        val partial = File(target.path + ".part")
        try {
            val stream = graph.streams.resolve(id, graph.settings.value.downloadQuality != Quality.LOW)
            partial.outputStream().use { out ->
                var position = 0L
                var total = Long.MAX_VALUE
                while (position < total) {
                    ensureActive()
                    val request = Request.Builder().url(stream.url)
                        .header("User-Agent", stream.userAgent)
                        .header("Range", "bytes=$position-${position + CHUNK - 1}")
                        .build()
                    graph.http.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                        total = response.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                            ?: if (response.code == 200) response.body!!.contentLength() else total
                        val read = response.body!!.byteStream().copyTo(out)
                        if (read <= 0) throw IOException("Empty response")
                        position += read
                        if (response.code == 200) total = position
                    }
                }
            }
            if (!partial.renameTo(target)) throw IOException("Couldn't save the file")
            dao.setDownload(id, SongEntity.DOWNLOAD_DONE, target.absolutePath)
            Result.success()
        } catch (e: CancellationException) {
            partial.delete()
            throw e
        } catch (e: Exception) {
            partial.delete()
            if (runAttemptCount < 2) {
                graph.streams.invalidate(id)
                Result.retry()
            } else {
                dao.setDownload(id, SongEntity.DOWNLOAD_FAILED, null)
                Result.failure()
            }
        }
    }
}
