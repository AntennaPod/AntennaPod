package de.danoeh.antennapod.net.download.service.feed;

import android.content.Context;
import androidx.lifecycle.LifecycleOwner;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.OutOfQuotaPolicy;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import de.danoeh.antennapod.event.EpisodeDownloadEvent;
import de.danoeh.antennapod.model.download.DownloadStatus;
import de.danoeh.antennapod.net.download.service.episode.EpisodeDownloadWorker;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.greenrobot.eventbus.EventBus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class DownloadServiceInterfaceImpl extends DownloadServiceInterface {
    public void downloadNow(Context context, FeedItem item, boolean ignoreConstraints) {
        OneTimeWorkRequest.Builder workRequest = getRequest(context, item);
        workRequest.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST);
        if (ignoreConstraints) {
            workRequest.setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build());
        } else {
            workRequest.setConstraints(getConstraints());
        }
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_TAG_MEDIA_ID + item.getMedia().getId(),
                ExistingWorkPolicy.KEEP, workRequest.build());
    }

    public void download(Context context, FeedItem item) {
        if (item.isDownloaded()) {
            return;
        }
        OneTimeWorkRequest.Builder workRequest = getRequest(context, item);
        workRequest.setConstraints(getConstraints());
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_TAG_MEDIA_ID + item.getMedia().getId(),
                ExistingWorkPolicy.KEEP, workRequest.build());
    }

    private static OneTimeWorkRequest.Builder getRequest(Context context, FeedItem item) {
        OneTimeWorkRequest.Builder workRequest = new OneTimeWorkRequest.Builder(EpisodeDownloadWorker.class)
                .setInitialDelay(0L, TimeUnit.MILLISECONDS)
                .addTag(DownloadServiceInterface.WORK_TAG)
                .addTag(DownloadServiceInterface.WORK_TAG_MEDIA_ID + item.getMedia().getId());
        if (!item.isTagged(FeedItem.TAG_QUEUE) && UserPreferences.enqueueDownloadedEpisodes()) {
            DBWriter.addQueueItem(context, item);
            workRequest.addTag(DownloadServiceInterface.WORK_DATA_WAS_QUEUED);
        }
        workRequest.setInputData(new Data.Builder().putLong(WORK_DATA_MEDIA_ID, item.getMedia().getId()).build());
        return workRequest;
    }

    private static Constraints getConstraints() {
        Constraints.Builder constraints = new Constraints.Builder();
        if (UserPreferences.isAllowMobileEpisodeDownload()) {
            constraints.setRequiredNetworkType(NetworkType.CONNECTED);
        } else {
            constraints.setRequiredNetworkType(NetworkType.UNMETERED);
        }
        return constraints.build();
    }

    @Override
    public void cancel(Context context, FeedMedia media) {
        // This needs to be done here, not in the worker. Reason: The worker might or might not be running.
        if (media.fileExists()) {
            DBWriter.deleteFeedMediaOfItem(context, media); // Remove partially downloaded file
        }
        String tag = WORK_TAG_MEDIA_ID + media.getId();
        Future<List<WorkInfo>> future = WorkManager.getInstance(context).getWorkInfosByTag(tag);
        Observable.fromFuture(future)
                .subscribeOn(Schedulers.computation())
                .observeOn(Schedulers.computation())
                .subscribe(
                    workInfos -> {
                        for (WorkInfo info : workInfos) {
                            if (info.getTags().contains(DownloadServiceInterface.WORK_DATA_WAS_QUEUED)) {
                                DBWriter.removeQueueItem(context, false, media.getItem());
                            }
                        }
                        WorkManager.getInstance(context).cancelAllWorkByTag(tag);
                    }, exception -> {
                        WorkManager.getInstance(context).cancelAllWorkByTag(tag);
                        exception.printStackTrace();
                    });
    }

    @Override
    public void cancelAll(Context context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(WORK_TAG);
    }

    @Override
    public int getNumberOfActiveDownloads(Context context) {
        try {
            List<WorkInfo> workInfos = WorkManager.getInstance(context)
                    .getWorkInfosByTag(DownloadServiceInterface.WORK_TAG).get();
            int count = 0;
            for (WorkInfo info : workInfos) {
                if (info.getState() == WorkInfo.State.RUNNING
                        || info.getState() == WorkInfo.State.ENQUEUED
                        || info.getState() == WorkInfo.State.BLOCKED) {
                    count++;
                }
            }
            return count;
        } catch (ExecutionException | InterruptedException e) {
            return 0;
        }
    }

    @Override
    public void observeDownloads(Context context, LifecycleOwner lifecycleOwner) {
        WorkManager.getInstance(context)
                .getWorkInfosByTagLiveData(DownloadServiceInterface.WORK_TAG)
                .observe(lifecycleOwner, this::updateCurrentDownloads);
    }

    private void updateCurrentDownloads(List<WorkInfo> workInfos) {
        Map<Long, DownloadStatus> updatedEpisodes = new HashMap<>();
        for (WorkInfo workInfo : workInfos) {
            Long mediaId = null;
            for (String tag : workInfo.getTags()) {
                if (tag.startsWith(DownloadServiceInterface.WORK_TAG_MEDIA_ID)) {
                    mediaId = Long.parseLong(tag.substring(DownloadServiceInterface.WORK_TAG_MEDIA_ID.length()));
                }
            }
            if (mediaId == null) {
                continue;
            }
            int status;
            if (workInfo.getState() == WorkInfo.State.RUNNING) {
                status = DownloadStatus.STATE_RUNNING;
            } else if (workInfo.getState() == WorkInfo.State.ENQUEUED
                    || workInfo.getState() == WorkInfo.State.BLOCKED) {
                status = DownloadStatus.STATE_QUEUED;
            } else {
                status = DownloadStatus.STATE_COMPLETED;
            }
            int progress = workInfo.getProgress().getInt(DownloadServiceInterface.WORK_DATA_PROGRESS, -1);
            if (progress == -1 && status != DownloadStatus.STATE_COMPLETED) {
                status = DownloadStatus.STATE_QUEUED;
                progress = 0;
            }
            if (updatedEpisodes.containsKey(mediaId) && status == DownloadStatus.STATE_COMPLETED) {
                continue; // In case of a duplicate, prefer running/queued over completed
            }
            updatedEpisodes.put(mediaId, new DownloadStatus(status, progress));
        }
        setCurrentDownloads(updatedEpisodes);
        EventBus.getDefault().postSticky(new EpisodeDownloadEvent(updatedEpisodes));
    }
}
