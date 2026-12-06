package de.danoeh.antennapod.wearos.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.BuildConfig
import de.danoeh.antennapod.wearos.NotificationUtils
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class EpisodeDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val itemId = inputData.getLong(EpisodeDownloadManager.WORK_DATA_ITEM_ID, -1)
    private val title = inputData.getString(EpisodeDownloadManager.WORK_DATA_TITLE) ?: ""

    override suspend fun getForegroundInfo(): ForegroundInfo {
        NotificationUtils.createChannels(applicationContext)
        return createForegroundInfo()
    }

    override suspend fun doWork(): Result {
        val url = inputData.getString(EpisodeDownloadManager.WORK_DATA_DOWNLOAD_URL) ?: return Result.failure()
        val alreadyCompleted = withContext(Dispatchers.IO) {
            EpisodeDownloadManager.isDownloadCompleted(applicationContext, itemId)
        }
        if (alreadyCompleted) {
            return Result.success()
        }
        try {
            setForeground(getForegroundInfo())
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Unable to run in foreground", e)
        }
        try {
            withContext(Dispatchers.IO) {
                downloadTo(url, EpisodeDownloadManager.mediaFile(applicationContext, itemId))
                EpisodeDownloadManager.notifyDownloadCompleted(applicationContext, itemId, id)
            }
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Download failed", e)
            if (isStopped) {
                return Result.failure()
            }
            if (e is IOException && runAttemptCount + 1 < MAX_ATTEMPTS) {
                return Result.retry()
            }
            val removed = withContext(Dispatchers.IO) {
                EpisodeDownloadManager.notifyDownloadFailed(applicationContext, itemId, id)
            }
            if (removed) {
                withContext(Dispatchers.Main) {
                    showErrorToast()
                }
            }
            return Result.failure()
        }
    }

    private suspend fun downloadTo(url: String, file: File) {
        file.parentFile?.mkdirs()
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
                file.outputStream().use { output ->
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
                            val progress = downloaded.toFloat() / total
                            setProgress(workDataOf(EpisodeDownloadManager.WORK_DATA_PROGRESS to progress))
                        }
                    }
                }
            }
            if (total > 0 && downloaded != total) {
                throw IOException("Incomplete download")
            }
        }
    }

    private fun showErrorToast() {
        var shortTitle = title
        if (shortTitle.length > MAX_TOAST_TITLE_LENGTH) {
            shortTitle = shortTitle.substring(0, MAX_TOAST_TITLE_LENGTH - 1) + "…"
        }
        val message = applicationContext.getString(CommonR.string.download_error_not_retrying, shortTitle)
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val notification = NotificationUtils.createDownloadNotification(applicationContext, title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return ForegroundInfo(
                NotificationUtils.ID_DOWNLOADING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        }
        return ForegroundInfo(NotificationUtils.ID_DOWNLOADING, notification)
    }

    companion object {
        private const val TAG = "EpisodeDownloadWorker"
        private const val MAX_ATTEMPTS = 3
        private const val MAX_TOAST_TITLE_LENGTH = 20
        private const val PROGRESS_INTERVAL_MS = 1000L
        private const val BUFFER_SIZE = 8192
        private val client = OkHttpClient()
    }
}
