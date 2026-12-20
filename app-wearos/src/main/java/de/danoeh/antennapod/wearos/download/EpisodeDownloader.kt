package de.danoeh.antennapod.wearos.download

import android.os.SystemClock
import de.danoeh.antennapod.wearos.BuildConfig
import java.io.File
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request

private const val PROGRESS_INTERVAL_MS = 1000L
private const val BUFFER_SIZE = 8192
private val client = OkHttpClient()

class EpisodeDownloader(private val url: String, private val destination: File) {
    suspend fun download(onProgress: suspend (Float) -> Unit) {
        try {
            downloadToFile(onProgress)
        } catch (e: Exception) {
            destination.delete()
            throw e
        }
    }

    private suspend fun downloadToFile(onProgress: suspend (Float) -> Unit) {
        destination.parentFile?.mkdirs()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AntennaPod/wearos-" + BuildConfig.VERSION_NAME)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP code " + response.code)
            }
            val body = response.body ?: throw IOException("Empty response body")
            val total = body.contentLength()
            var downloaded = 0L
            var lastProgressUpdate = 0L
            currentCoroutineContext().ensureActive()
            body.byteStream().use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        currentCoroutineContext().ensureActive()
                        if (read < 0) {
                            break
                        }
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = SystemClock.elapsedRealtime()
                        if (total > 0 && now - lastProgressUpdate >= PROGRESS_INTERVAL_MS) {
                            lastProgressUpdate = now
                            onProgress(downloaded.toFloat() / total)
                        }
                    }
                }
            }
            if (total > 0 && downloaded != total) {
                throw IOException("Incomplete download")
            }
        }
    }
}
