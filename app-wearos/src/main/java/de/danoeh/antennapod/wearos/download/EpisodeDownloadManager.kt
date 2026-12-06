package de.danoeh.antennapod.wearos.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import de.danoeh.antennapod.model.feed.FeedItem
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

data class Download(val item: FeedItem, val progress: Float?)

object EpisodeDownloadManager {
    const val PATH = "/local_downloads"
    const val WORK_TAG = "episodeDownload"
    const val WORK_TAG_EPISODE_URL = "episodeUrl:"
    const val WORK_DATA_PROGRESS = "progress"
    const val WORK_DATA_ITEM_ID = "item_id"
    const val WORK_DATA_TITLE = "title"
    const val WORK_DATA_DOWNLOAD_URL = "download_url"

    private var adapter: PodDBAdapter? = null
    private val items = MutableStateFlow<List<FeedItem>?>(null)

    fun downloads(context: Context): Flow<List<Download>> {
        return combine(
            items.filterNotNull(),
            WorkManager.getInstance(context).getWorkInfosByTagFlow(WORK_TAG)
        ) { items, infos ->
            val active = activeWork(infos)
            items.map { item ->
                val progress = active[item.media?.downloadUrl]?.progress?.getFloat(WORK_DATA_PROGRESS, 0f)
                Download(item, if (isDownloaded(item)) null else progress ?: 0f)
            }
        }.onStart {
            withContext(Dispatchers.IO) {
                loadAndCleanUpIfNeeded(context)
            }
        }
    }

    fun mediaFile(context: Context, itemId: Long): File {
        return File(mediaDir(context), itemId.toString())
    }

    private fun mediaDir(context: Context): File {
        return File(context.filesDir, "media")
    }

    fun downloadNow(context: Context, item: FeedItem) {
        val downloadUrl = item.media?.downloadUrl ?: return
        val request = OneTimeWorkRequestBuilder<EpisodeDownloadWorker>()
            .setInputData(
                workDataOf(
                    WORK_DATA_ITEM_ID to item.id,
                    WORK_DATA_TITLE to item.title,
                    WORK_DATA_DOWNLOAD_URL to downloadUrl
                )
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(true)
                    .build()
            )
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(WORK_TAG)
            .addTag(WORK_TAG_EPISODE_URL + downloadUrl)
            .build()
        synchronized(this) {
            loadAndCleanUpIfNeeded(context)
            db(context).insertDownload(item)
            reloadItems(context)
            WorkManager.getInstance(context).enqueueUniqueWork(downloadUrl, ExistingWorkPolicy.KEEP, request)
        }
    }

    @Synchronized
    fun deleteDownload(context: Context, item: FeedItem) {
        val downloadUrl = item.media?.downloadUrl
        if (downloadUrl != null) {
            WorkManager.getInstance(context).cancelUniqueWork(downloadUrl).result.get()
        }
        removeDownload(context, item.id)
    }

    @Synchronized
    fun isDownloadCompleted(context: Context, itemId: Long): Boolean {
        loadAndCleanUpIfNeeded(context)
        val item = items.value.orEmpty().firstOrNull { it.id == itemId }
        return item != null && isDownloaded(item) && mediaFile(context, itemId).exists()
    }

    @Synchronized
    fun notifyDownloadCompleted(context: Context, itemId: Long, workId: UUID) {
        loadAndCleanUpIfNeeded(context)
        if (isCancelled(context, workId) || items.value.orEmpty().none { it.id == itemId }) {
            return
        }
        db(context).setDownloaded(itemId, mediaFile(context, itemId).absolutePath, System.currentTimeMillis())
        reloadItems(context)
    }

    @Synchronized
    fun notifyDownloadFailed(context: Context, itemId: Long, workId: UUID): Boolean {
        if (isCancelled(context, workId)) {
            return false
        }
        removeDownload(context, itemId)
        return true
    }

    private fun isCancelled(context: Context, workId: UUID): Boolean {
        val info = WorkManager.getInstance(context).getWorkInfoById(workId).get()
        return info == null || info.state == WorkInfo.State.CANCELLED
    }

    private fun removeDownload(context: Context, itemId: Long) {
        db(context).deleteDownload(itemId)
        mediaFile(context, itemId).delete()
        reloadItems(context)
    }

    @Synchronized
    private fun loadAndCleanUpIfNeeded(context: Context) {
        if (items.value != null) {
            return
        }
        val active = activeWork(WorkManager.getInstance(context).getWorkInfosByTag(WORK_TAG).get())
        val (valid, stale) = db(context).getDownloads().partition {
            isDownloaded(it) || it.media?.downloadUrl in active
        }
        stale.forEach { db(context).deleteDownload(it.id) }
        items.value = valid
        val keep = valid.map { mediaFile(context, it.id) }
        mediaDir(context).listFiles()?.filter { it !in keep }?.forEach { it.delete() }
    }

    private fun isDownloaded(item: FeedItem): Boolean {
        return (item.media?.downloadDate ?: 0) > 0
    }

    private fun reloadItems(context: Context) {
        items.value = db(context).getDownloads()
    }

    private fun activeWork(infos: List<WorkInfo>): Map<String, WorkInfo> {
        return infos
            .filter { !it.state.isFinished }
            .mapNotNull { info ->
                val downloadUrl = info.tags.firstOrNull { it.startsWith(WORK_TAG_EPISODE_URL) }
                    ?.removePrefix(WORK_TAG_EPISODE_URL)
                downloadUrl?.let { it to info }
            }.toMap()
    }

    private fun db(context: Context): PodDBAdapter {
        return adapter ?: PodDBAdapter(context.applicationContext).also { adapter = it }
    }
}
