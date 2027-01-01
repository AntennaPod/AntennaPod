package de.danoeh.antennapod.playback.service.internal;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.util.Pair;
import androidx.media.utils.MediaConstants;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.CommandButton;
import androidx.media3.session.LibraryResult;
import androidx.media3.session.MediaLibraryService;
import androidx.media3.session.MediaSession;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionCommands;
import androidx.media3.session.SessionError;
import androidx.media3.session.SessionResult;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.SettableFuture;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.playback.base.MediaItemAdapter;
import de.danoeh.antennapod.playback.base.RewindAfterPauseUtils;
import de.danoeh.antennapod.ui.appstartintent.MediaButtonStarter;
import de.danoeh.antennapod.playback.service.R;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.LongList;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.event.playback.SleepTimerUpdatedEvent;
import org.greenrobot.eventbus.EventBus;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MediaLibrarySessionCallback implements MediaLibraryService.MediaLibrarySession.Callback {
    private static final String TAG = "M3SessionCallback";
    private static final String MEDIA_ID_ROOT = "root";
    private static final String MEDIA_ID_QUEUE = "queue";
    private static final String MEDIA_ID_DOWNLOADS = "downloads";
    private static final String MEDIA_ID_EPISODES = "episodes";
    private static final String MEDIA_ID_SUBSCRIPTIONS = "subscriptions";
    private static final String MEDIA_ID_CONTINUE_LISTENING = "continue_listening";
    private static final int CONTINUE_LISTENING_NUM_EPISODES = 8;
    private static final long VOICE_SEARCH_MISS_GRACE_MS = 5000;
    private static final ImmutableList<String> BROWSABLE_MEDIA_IDS = ImmutableList.of(
            MEDIA_ID_ROOT, MEDIA_ID_QUEUE, MEDIA_ID_DOWNLOADS, MEDIA_ID_EPISODES,
            MEDIA_ID_SUBSCRIPTIONS, MEDIA_ID_CONTINUE_LISTENING);

    protected static final SessionCommand SESSION_COMMAND_REWIND
            = new SessionCommand("rewind", Bundle.EMPTY);
    protected static final SessionCommand SESSION_COMMAND_FAST_FORWARD
            = new SessionCommand("fast_forward", Bundle.EMPTY);
    public static final SessionCommand SESSION_COMMAND_PLAYBACK_SPEED
            = new SessionCommand("playback_speed", Bundle.EMPTY);
    protected static final SessionCommand SESSION_COMMAND_NEXT_CHAPTER
            = new SessionCommand("next_chapter", Bundle.EMPTY);
    protected static final SessionCommand SESSION_COMMAND_SKIP_EPISODE
            = new SessionCommand("skip_episode", Bundle.EMPTY);
    public static final SessionCommand SESSION_COMMAND_SKIP_SILENCE
            = new SessionCommand("skip_silence", Bundle.EMPTY);
    public static final SessionCommand SESSION_COMMAND_SET_SLEEP_TIMER
            = new SessionCommand("set_sleep_timer", Bundle.EMPTY);
    public static final SessionCommand SESSION_COMMAND_DISABLE_SLEEP_TIMER
            = new SessionCommand("disable_sleep_timer", Bundle.EMPTY);
    public static final SessionCommand SESSION_COMMAND_EXTEND_SLEEP_TIMER
            = new SessionCommand("extend_sleep_timer", Bundle.EMPTY);

    private static final String EXTRA_VALUE = "value";

    public static Bundle createBundle(boolean value) {
        Bundle args = new Bundle();
        args.putBoolean(EXTRA_VALUE, value);
        return args;
    }

    public static Bundle createBundle(long value) {
        Bundle args = new Bundle();
        args.putLong(EXTRA_VALUE, value);
        return args;
    }

    public static boolean getBoolean(Bundle args, boolean defaultValue) {
        return args != null ? args.getBoolean(EXTRA_VALUE, defaultValue) : defaultValue;
    }

    public static long getLong(Bundle args, long defaultValue) {
        return args != null ? args.getLong(EXTRA_VALUE, defaultValue) : defaultValue;
    }

    private final Context context;
    private List<String> latestWords;
    private List<String> oldestWords;
    private List<String> nextWords;
    private List<String> numberWords;
    private volatile long lastVoiceSearchMiss = 0;

    public MediaLibrarySessionCallback(Context context) {
        this.context = context;
    }

    private synchronized void loadVoiceSearchWords() {
        if (latestWords != null) {
            return;
        }
        oldestWords = wordList(R.string.voice_search_oldest_words);
        nextWords = wordList(R.string.voice_search_next_words);
        numberWords = wordList(R.string.voice_search_number_words);
        latestWords = wordList(R.string.voice_search_latest_words);
    }

    @Override
    @NonNull
    @UnstableApi
    public MediaSession.ConnectionResult onConnect(@NonNull MediaSession session,
                                                   @NonNull MediaSession.ControllerInfo controller) {
        SessionCommands sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SESSION_COMMAND_REWIND)
                .add(SESSION_COMMAND_FAST_FORWARD)
                .add(SESSION_COMMAND_PLAYBACK_SPEED)
                .add(SESSION_COMMAND_NEXT_CHAPTER)
                .add(SESSION_COMMAND_SKIP_EPISODE)
                .add(SESSION_COMMAND_SKIP_SILENCE)
                .add(SESSION_COMMAND_SET_SLEEP_TIMER)
                .add(SESSION_COMMAND_DISABLE_SLEEP_TIMER)
                .add(SESSION_COMMAND_EXTEND_SLEEP_TIMER)
                .build();
        Player.Commands.Builder playerCommands = new Player.Commands.Builder()
                .addAllCommands();
        if (controller.getControllerVersion() != MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION
                && !context.getPackageName().equals(controller.getPackageName())) {
            playerCommands.removeAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM);
        }
        return new MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setMediaButtonPreferences(buildCustomLayout())
                .setAvailablePlayerCommands(playerCommands.build())
                .build();
    }

    @Override
    @UnstableApi
    public void onPostConnect(@NonNull MediaSession session, @NonNull MediaSession.ControllerInfo controller) {
        session.setMediaButtonPreferences(buildCustomLayout());
    }

    @UnstableApi
    public void refreshNotification(MediaLibraryService.MediaLibrarySession session) {
        session.setMediaButtonPreferences(buildCustomLayout());
    }

    @UnstableApi
    private ImmutableList<CommandButton> buildCustomLayout() {
        ImmutableList.Builder<CommandButton> buttons = ImmutableList.builder();

        buttons.add(new CommandButton.Builder(CommandButton.ICON_REWIND)
                .setSessionCommand(SESSION_COMMAND_REWIND)
                .setDisplayName(context.getString(R.string.rewind_label))
                .build());

        buttons.add(new CommandButton.Builder(CommandButton.ICON_FAST_FORWARD)
                .setSessionCommand(SESSION_COMMAND_FAST_FORWARD)
                .setDisplayName(context.getString(R.string.fast_forward_label))
                .build());

        if (UserPreferences.showPlaybackSpeedOnFullNotification()) {
            buttons.add(new CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                    .setSessionCommand(SESSION_COMMAND_PLAYBACK_SPEED)
                    .setCustomIconResId(R.drawable.ic_notification_playback_speed)
                    .setDisplayName(context.getString(R.string.playback_speed))
                    .build());
        }

        if (UserPreferences.showNextChapterOnFullNotification()) {
            buttons.add(new CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                    .setSessionCommand(SESSION_COMMAND_NEXT_CHAPTER)
                    .setCustomIconResId(R.drawable.ic_notification_next_chapter)
                    .setDisplayName(context.getString(R.string.next_chapter))
                    .build());
        }

        if (UserPreferences.showSkipOnFullNotification()) {
            buttons.add(new CommandButton.Builder(CommandButton.ICON_NEXT)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .setSessionCommand(SESSION_COMMAND_SKIP_EPISODE)
                    .setDisplayName(context.getString(R.string.skip_episode_label))
                    .build());
        }

        if (UserPreferences.showSleepTimerOnFullNotification()) {
            SleepTimerUpdatedEvent sleepEvent = EventBus.getDefault().getStickyEvent(SleepTimerUpdatedEvent.class);
            boolean sleepTimerActive = sleepEvent != null && !sleepEvent.isCancelled() && !sleepEvent.isOver();
            int sleepIcon = sleepTimerActive ? R.drawable.ic_notification_sleep_off : R.drawable.ic_notification_sleep;
            SessionCommand sleepCommand = sleepTimerActive
                    ? SESSION_COMMAND_DISABLE_SLEEP_TIMER : SESSION_COMMAND_SET_SLEEP_TIMER;
            buttons.add(new CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                    .setSessionCommand(sleepCommand)
                    .setCustomIconResId(sleepIcon)
                    .setDisplayName(context.getString(R.string.sleep_timer_label))
                    .build());
        }

        return buttons.build();
    }

    @Override
    @UnstableApi
    public boolean onMediaButtonEvent(@NonNull MediaSession session,
            @NonNull MediaSession.ControllerInfo controllerInfo, @NonNull Intent intent) {
        KeyEvent keyEvent = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (keyEvent != null && keyEvent.getAction() == KeyEvent.ACTION_DOWN
                && keyEvent.getRepeatCount() == 0) {
            boolean fromWidget = MediaButtonStarter.MEDIA_BUTTON_SOURCE_WIDGET.equals(
                    intent.getStringExtra(MediaButtonStarter.EXTRA_MEDIA_BUTTON_SOURCE));
            int keyCode = keyEvent.getKeyCode();
            if (keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                session.getPlayer().seekForward();
                return true;
            } else if (keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) {
                session.getPlayer().seekBack();
                return true;
            } else if (fromWidget && keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
                session.getPlayer().seekToNextMediaItem();
                return true;
            }
        }
        return false;
    }

    @Override
    @NonNull
    @UnstableApi
    public ListenableFuture<SessionResult> onCustomCommand(@NonNull MediaSession session,
                                                           @NonNull MediaSession.ControllerInfo controller,
                                                           @NonNull SessionCommand customCommand,
                                                           @NonNull Bundle args) {
        if (customCommand.customAction.equals(SESSION_COMMAND_REWIND.customAction)) {
            session.getPlayer().seekBack();
            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
        } else if (customCommand.customAction.equals(SESSION_COMMAND_FAST_FORWARD.customAction)) {
            session.getPlayer().seekForward();
            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
        } else if (customCommand.customAction.equals(SESSION_COMMAND_SKIP_EPISODE.customAction)) {
            session.getPlayer().seekToNextMediaItem();
            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
        }
        return Futures.immediateFuture(new SessionResult(SessionError.ERROR_NOT_SUPPORTED));
    }

    @Override
    @NonNull
    @UnstableApi
    public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(
            @NonNull MediaSession mediaSession, @NonNull MediaSession.ControllerInfo controller,
            @NonNull List<MediaItem> mediaItems, int startIndex, long startPositionMs) {
        int index = startIndex == C.INDEX_UNSET ? 0 : startIndex;
        if (mediaItems.isEmpty()) {
            return Futures.immediateFuture(new MediaSession.MediaItemsWithStartPosition(
                    mediaItems, index, startPositionMs));
        }
        String searchQuery = mediaItems.get(index).requestMetadata.searchQuery;
        if (searchQuery != null) {
            if ("".equals(searchQuery)) {
                return playbackResumption(true); // "Play something" voice action
            }
            SettableFuture<MediaSession.MediaItemsWithStartPosition> future = SettableFuture.create();
            Bundle searchExtras = mediaItems.get(index).requestMetadata.extras;
            Player player = mediaSession.getPlayer();
            MediaItem currentItem = player != null ? player.getCurrentMediaItem() : null;
            long currentPosition = player != null ? player.getCurrentPosition() : 0;
            Maybe.fromCallable(() -> {
                FeedMedia found = findVoiceSearchMedia(searchQuery, searchExtras);
                if (found != null && !DBReader.getQueueIDList().contains(found.getItemId())) {
                    DBWriter.addQueueItemAt(context, found.getItemId(), 0);
                }
                return found;
            })
                    .subscribeOn(Schedulers.io())
                    .subscribe(media -> {
                        long startPosition = SkipUtils.skipIntroIfNecessary(context, media);
                        startPosition = RewindAfterPauseUtils.calculatePositionWithRewind(
                                (int) startPosition, media.getLastPlayedTimeStatistics());
                        future.set(new MediaSession.MediaItemsWithStartPosition(
                                Collections.singletonList(MediaItemAdapter.fromPlayable(context, media, false)),
                                0, startPosition));
                    }, error -> {
                        Log.e(TAG, "Voice search failed", error);
                        future.set(new MediaSession.MediaItemsWithStartPosition(
                                Collections.emptyList(), index, startPositionMs));
                    },
                        () -> {
                            lastVoiceSearchMiss = System.currentTimeMillis();
                            future.set(currentItem != null
                                    ? new MediaSession.MediaItemsWithStartPosition(
                                            Collections.singletonList(currentItem), 0, currentPosition)
                                    : new MediaSession.MediaItemsWithStartPosition(
                                            Collections.emptyList(), index, startPositionMs));
                            new Handler(Looper.getMainLooper()).post(() ->
                                    mediaSession.sendError(controller, new SessionError(SessionError.ERROR_BAD_VALUE,
                                            context.getString(R.string.app_action_not_found, searchQuery))));
                        });
            return future;
        }
        SettableFuture<MediaSession.MediaItemsWithStartPosition> future = SettableFuture.create();
        Single.fromCallable(
                () -> {
                    List<MediaItem> updatedItems = onAddMediaItems(mediaSession, controller, mediaItems).get();
                    long mediaId = Long.parseLong(updatedItems.get(index).mediaId);
                    FeedMedia mediaDetails = DBReader.getFeedMedia(mediaId);
                    return new Pair<>(updatedItems, mediaDetails);
                })
                .subscribeOn(Schedulers.io())
                .subscribe(result -> {
                    long startPosition = startPositionMs;
                    if (startPosition == C.TIME_UNSET) {
                        startPosition = SkipUtils.skipIntroIfNecessary(context, result.second);
                        startPosition = RewindAfterPauseUtils.calculatePositionWithRewind(
                                (int) startPosition, result.second.getLastPlayedTimeStatistics());
                    }
                    future.set(new MediaSession.MediaItemsWithStartPosition(result.first, index, startPosition));
                }, error -> {
                    Log.e(TAG, "Failed to load media", error);
                    future.set(new MediaSession.MediaItemsWithStartPosition(
                            Collections.emptyList(), index, startPositionMs));
                });
        return future;
    }

    @Override
    @NonNull
    public ListenableFuture<List<MediaItem>> onAddMediaItems(@NonNull MediaSession mediaSession,
            @NonNull MediaSession.ControllerInfo controller, @NonNull List<MediaItem> mediaItems) {

        if (mediaItems.isEmpty()) {
            return Futures.immediateFuture(Collections.emptyList());
        }

        SettableFuture<List<MediaItem>> future = SettableFuture.create();
        Single.fromCallable(() -> enrichMediaItems(mediaItems))
                .subscribeOn(Schedulers.io())
                .subscribe(
                        items -> future.set(items.isEmpty() ? Collections.emptyList() : items),
                        error -> {
                            Log.e(TAG, "Failed to load media items", error);
                            future.set(Collections.emptyList());
                        }
                );
        return future;
    }

    @UnstableApi
    @Override
    @NonNull
    public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onPlaybackResumption(
            @NonNull MediaSession mediaSession, @NonNull MediaSession.ControllerInfo controller) {
        Log.d(TAG, "onPlaybackResumption() called");
        if (System.currentTimeMillis() - lastVoiceSearchMiss < VOICE_SEARCH_MISS_GRACE_MS) {
            return Futures.immediateFuture(new MediaSession.MediaItemsWithStartPosition(
                    Collections.emptyList(), C.INDEX_UNSET, C.TIME_UNSET));
        }
        return playbackResumption(false);
    }

    @UnstableApi
    private ListenableFuture<MediaSession.MediaItemsWithStartPosition> playbackResumption(
            boolean fallbackToRecentEpisode) {
        SettableFuture<MediaSession.MediaItemsWithStartPosition> future = SettableFuture.create();
        Maybe.fromCallable(() -> {
            FeedMedia media = DBReader.getFeedMedia(PlaybackPreferences.getCurrentlyPlayingFeedMediaId());
            if (media == null) {
                Log.d(TAG, "onPlaybackResumption: trying paused queue now");
                List<FeedItem> recentQueue = DBReader.getPausedQueue(1);
                if (!recentQueue.isEmpty()) {
                    media = recentQueue.get(0).getMedia();
                }
            }
            if (media == null && fallbackToRecentEpisode) {
                Log.d(TAG, "onPlaybackResumption: trying recent episodes now");
                List<FeedItem> items = DBReader.getEpisodes(0, 1, FeedItemFilter.unfiltered(), SortOrder.DATE_NEW_OLD);
                if (!items.isEmpty()) {
                    media = items.get(0).getMedia();
                }
            }
            return media;
        })
                .subscribeOn(Schedulers.io())
                .subscribe(
                        media -> {
                            long startPosition = SkipUtils.skipIntroIfNecessary(context, media);
                            startPosition = RewindAfterPauseUtils.calculatePositionWithRewind(
                                    (int) startPosition, media.getLastPlayedTimeStatistics());
                            Log.d(TAG, "onPlaybackResumption: resuming id=" + media.getId()
                                    + ", title=" + (media.getItem() != null ? media.getItem().getTitle() : "null")
                                    + ", startPosition=" + startPosition);
                            MediaSession.MediaItemsWithStartPosition result =
                                    new MediaSession.MediaItemsWithStartPosition(
                                            Collections.singletonList(
                                                    MediaItemAdapter.fromPlayable(context, media, false)),
                                            0, startPosition);
                            future.set(result);
                        },
                        future::setException,
                        () -> {
                            Log.d(TAG, "onPlaybackResumption: nothing to resume");
                            future.set(new MediaSession.MediaItemsWithStartPosition(
                                    Collections.emptyList(), C.INDEX_UNSET, C.TIME_UNSET));
                        }
                );
        return future;
    }

    @Override
    @NonNull
    @UnstableApi
    public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(
            @NonNull MediaLibraryService.MediaLibrarySession session, @NonNull MediaSession.ControllerInfo browser,
            @Nullable MediaLibraryService.LibraryParams params) {
        Bundle rootExtras = new Bundle();
        rootExtras.putBoolean(MediaConstants.BROWSER_SERVICE_EXTRAS_KEY_SEARCH_SUPPORTED, true);
        rootExtras.putBoolean(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, true);
        final MediaLibraryService.LibraryParams libraryParams = new MediaLibraryService.LibraryParams.Builder()
                .setExtras(rootExtras).build();
        if ("com.google.android.googlequicksearchbox".equals(browser.getPackageName())) {
            // Android Auto "for you" screen
            return Futures.immediateFuture(LibraryResult.ofItem(
                    createBrowsableMediaItem(MEDIA_ID_CONTINUE_LISTENING), libraryParams));
        }
        return Futures.immediateFuture(LibraryResult.ofItem(createBrowsableMediaItem(MEDIA_ID_ROOT), libraryParams));
    }

    @Override
    @NonNull
    public ListenableFuture<LibraryResult<MediaItem>> onGetItem(
            @NonNull MediaLibraryService.MediaLibrarySession session,
            @NonNull MediaSession.ControllerInfo browser, @NonNull String mediaId) {
        if (BROWSABLE_MEDIA_IDS.contains(mediaId) || mediaId.startsWith(MediaItemAdapter.MEDIA_ID_FEED_PREFIX)) {
            SettableFuture<LibraryResult<MediaItem>> future = SettableFuture.create();
            Single.fromCallable(() -> createBrowsableMediaItem(mediaId))
                    .subscribeOn(Schedulers.io())
                    .subscribe(item -> future.set(LibraryResult.ofItem(item, null)),
                            future::setException);
            return future;
        }
        return MediaLibraryService.MediaLibrarySession.Callback.super.onGetItem(session, browser, mediaId);
    }

    @Override
    @NonNull
    public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(
            @NonNull MediaLibraryService.MediaLibrarySession session, @NonNull MediaSession.ControllerInfo browser,
            @NonNull String parentId, int page, int pageSizeRequest,
            @Nullable MediaLibraryService.LibraryParams params) {
        final int pageSize = Math.min(100, pageSizeRequest); // Safety limit when calling application wants too much
        SettableFuture<LibraryResult<ImmutableList<MediaItem>>> future = SettableFuture.create();

        switch (parentId) {
            case MEDIA_ID_ROOT:
                Single.fromCallable(() -> ImmutableList.of(
                                createBrowsableMediaItem(MEDIA_ID_CONTINUE_LISTENING),
                                createBrowsableMediaItem(MEDIA_ID_QUEUE),
                                createBrowsableMediaItem(MEDIA_ID_DOWNLOADS),
                                createBrowsableMediaItem(MEDIA_ID_EPISODES),
                                createBrowsableMediaItem(MEDIA_ID_SUBSCRIPTIONS)))
                        .subscribeOn(Schedulers.io())
                        .subscribe(items -> future.set(LibraryResult.ofItemList(items, params)),
                                future::setException);
                return future;
            case MEDIA_ID_SUBSCRIPTIONS:
                Single.fromCallable(DBReader::getFeedList)
                        .subscribeOn(Schedulers.io())
                        .subscribe(
                                items -> {
                                    ImmutableList.Builder<MediaItem> builder = new ImmutableList.Builder<>();
                                    for (Feed feed : items) {
                                        if (feed.getState() == Feed.STATE_SUBSCRIBED) {
                                            builder.add(MediaItemAdapter.fromFeed(context, feed));
                                        }
                                    }
                                    future.set(LibraryResult.ofItemList(builder.build(), params));
                                },
                                future::setException);
                return future;
            case MEDIA_ID_CONTINUE_LISTENING:
                Single.fromCallable(
                                () -> DBReader.getPausedQueue(CONTINUE_LISTENING_NUM_EPISODES))
                        .subscribeOn(Schedulers.io())
                        .subscribe(
                                items -> future.set(LibraryResult.ofItemList(
                                        MediaItemAdapter.fromItemList(context, items), params)),
                                error -> {
                                    Log.e(TAG, "Failed to load continue listening", error);
                                    future.set(LibraryResult.ofItemList(ImmutableList.of(), params));
                                }
                        );
                return future;
            default: // Episodes lists
                Single.fromCallable(() -> {
                    if (parentId.startsWith(MediaItemAdapter.MEDIA_ID_FEED_PREFIX)) {
                        long feedId = Long.parseLong(parentId.split(":")[1]);
                        return DBReader.getFeed(feedId, true, page * pageSize, pageSize).getItems();
                    }
                    return switch (parentId) {
                        case MEDIA_ID_QUEUE -> DBReader.getQueue();
                        case MEDIA_ID_DOWNLOADS -> DBReader.getEpisodes(page * pageSize, pageSize,
                                new FeedItemFilter(FeedItemFilter.DOWNLOADED),
                                UserPreferences.getDownloadsSortedOrder());
                        case MEDIA_ID_EPISODES -> DBReader.getEpisodes(page * pageSize, pageSize,
                                new FeedItemFilter(UserPreferences.getPrefFilterAllEpisodes()),
                                UserPreferences.getAllEpisodesSortOrder());
                        default -> throw new IllegalArgumentException("Unknown parentId: " + parentId);
                    };
                })
                        .subscribeOn(Schedulers.io())
                        .subscribe(items -> future.set(LibraryResult.ofItemList(
                                        MediaItemAdapter.fromItemList(context, items), params)),
                                future::setException);
                return future;
        }
    }

    @Override
    @NonNull
    public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetSearchResult(
            @NonNull MediaLibraryService.MediaLibrarySession session, @NonNull MediaSession.ControllerInfo browser,
            @NonNull String query, int page, int pageSize, @Nullable MediaLibraryService.LibraryParams params) {
        SettableFuture<LibraryResult<ImmutableList<MediaItem>>> future = SettableFuture.create();
        Single.fromCallable(() -> {
            ImmutableList.Builder<MediaItem> builder = ImmutableList.builder();
            for (Feed feed : DBReader.searchFeeds(query, FeedItemFilter.unfiltered())) {
                builder.add(MediaItemAdapter.fromFeed(context, feed));
            }
            builder.addAll(MediaItemAdapter.fromItemList(context,
                    DBReader.searchFeedItems(0, query, FeedItemFilter.unfiltered())));
            return builder.build();
        })
                .subscribeOn(Schedulers.io())
                .subscribe(items -> future.set(LibraryResult.ofItemList(items, params)),
                        future::setException);
        return future;
    }

    @Override
    @NonNull
    public ListenableFuture<LibraryResult<Void>> onSearch(@NonNull MediaLibraryService.MediaLibrarySession session,
              @NonNull MediaSession.ControllerInfo browser, @NonNull String query,
              @Nullable MediaLibraryService.LibraryParams params) {
        if (query.isEmpty()) {
            session.notifySearchResultChanged(browser, query, 0, params);
            return Futures.immediateFuture(LibraryResult.ofVoid());
        }
        Single.fromCallable(() -> DBReader.searchFeeds(query, FeedItemFilter.unfiltered()).size()
                        + DBReader.searchFeedItems(0, query, FeedItemFilter.unfiltered()).size())
                .subscribeOn(Schedulers.io())
                .subscribe(
                        count -> session.notifySearchResultChanged(browser, query, count, params),
                        error -> {
                            Log.e(TAG, "Search failed", error);
                            session.notifySearchResultChanged(browser, query, 0, params);
                        });
        return Futures.immediateFuture(LibraryResult.ofVoid());
    }

    @WorkerThread
    @Nullable
    private FeedMedia findVoiceSearchMedia(String query, @Nullable Bundle extras) {
        loadVoiceSearchWords();
        String album = extras != null ? extras.getString(MediaStore.EXTRA_MEDIA_ALBUM) : null;
        String artist = extras != null ? extras.getString(MediaStore.EXTRA_MEDIA_ARTIST) : null;
        String title = extras != null ? extras.getString(MediaStore.EXTRA_MEDIA_TITLE) : null;
        Log.d(TAG, "Voice search: query=" + query + ", album=" + album + ", artist=" + artist + ", title=" + title);
        String leftover = normalize(TextUtils.isEmpty(title) ? "" : title);
        Feed feed = findFeed(album);
        if (feed == null) {
            feed = findFeed(artist);
        }
        if (feed == null) {
            feed = findFeed(query);
        }
        if (feed == null) {
            String normalizedQuery = normalize(query);
            for (Feed candidate : DBReader.getFeedList()) {
                String feedTitle = normalize(candidate.getTitle());
                if (candidate.getState() == Feed.STATE_SUBSCRIBED && !feedTitle.isEmpty()
                        && (" " + normalizedQuery + " ").contains(" " + feedTitle + " ")
                        && (feed == null || feedTitle.length() > normalize(feed.getTitle()).length())) {
                    feed = candidate;
                }
            }
            if (feed != null) {
                leftover = normalize((" " + normalizedQuery + " ")
                        .replace(" " + normalize(feed.getTitle()) + " ", " ") + " " + leftover);
            }
        }
        if (feed == null) {
            leftover = normalize(query + " " + leftover);
        }
        boolean latest = false;
        boolean oldest = false;
        boolean next = false;
        List<String> words = new ArrayList<>();
        for (String word : leftover.split(" ")) {
            if (latestWords.contains(word)) {
                latest = true;
            } else if (oldestWords.contains(word)) {
                oldest = true;
            } else if (nextWords.contains(word)) {
                next = true;
            } else if (word.length() > 1 || (!word.isEmpty() && Character.isDigit(word.charAt(0)))) {
                words.add(word);
            }
        }
        LongList queue = DBReader.getQueueIDList();
        long feedId = feed != null ? feed.getId() : 0;
        boolean ordered = latest || oldest || next;
        FeedItem match = ordered && feed != null ? null : findBestEpisode(feedId, words, queue);
        if (match != null) {
            return match.getMedia();
        }
        if (feed == null) {
            return null;
        }
        if (latest) {
            return firstWithMedia(DBReader.getFeedItemList(feed,
                    new FeedItemFilter(FeedItemFilter.HAS_MEDIA), SortOrder.DATE_NEW_OLD, 0, 1));
        }
        if (next) {
            FeedMedia media = findEpisodeAfterLastPlayed(feed);
            if (media != null) {
                return media;
            }
        }
        if (oldest || next) {
            FeedMedia media = firstWithMedia(DBReader.getFeedItemList(feed, new FeedItemFilter(
                    FeedItemFilter.UNPLAYED, FeedItemFilter.HAS_MEDIA), SortOrder.DATE_OLD_NEW, 0, 1));
            if (media != null) {
                return media;
            }
        }
        String[][] preferences = {
            {FeedItemFilter.PAUSED, FeedItemFilter.HAS_MEDIA},
            {FeedItemFilter.UNPLAYED, FeedItemFilter.QUEUED, FeedItemFilter.HAS_MEDIA},
            {FeedItemFilter.UNPLAYED, FeedItemFilter.DOWNLOADED, FeedItemFilter.HAS_MEDIA},
            {FeedItemFilter.UNPLAYED, FeedItemFilter.HAS_MEDIA},
            {FeedItemFilter.HAS_MEDIA}};
        for (String[] preference : preferences) {
            FeedMedia media = firstWithMedia(DBReader.getFeedItemList(feed,
                    new FeedItemFilter(preference), SortOrder.DATE_NEW_OLD, 0, 1));
            if (media != null) {
                return media;
            }
        }
        return null;
    }

    @WorkerThread
    @Nullable
    private FeedMedia findEpisodeAfterLastPlayed(Feed feed) {
        List<FeedItem> items = DBReader.getFeedItemList(feed,
                new FeedItemFilter(FeedItemFilter.HAS_MEDIA), SortOrder.DATE_OLD_NEW, 0, Integer.MAX_VALUE);
        int lastPlayed = -1;
        long lastPlayedTime = 0;
        for (int i = 0; i < items.size(); i++) {
            FeedMedia media = items.get(i).getMedia();
            if (media != null && media.getLastPlayedTimeHistory() != null
                    && media.getLastPlayedTimeHistory().getTime() > lastPlayedTime) {
                lastPlayedTime = media.getLastPlayedTimeHistory().getTime();
                lastPlayed = i;
            }
        }
        if (lastPlayed < 0 || lastPlayed + 1 >= items.size()) {
            return null;
        }
        return items.get(lastPlayed + 1).getMedia();
    }

    @WorkerThread
    @Nullable
    private FeedItem findBestEpisode(long feedId, List<String> words, LongList queue) {
        if (words.isEmpty()) {
            return null;
        }
        int total = Math.max(1, feedId != 0
                ? DBReader.getFeedEpisodeCount(feedId, FeedItemFilter.unfiltered())
                : DBReader.getTotalEpisodeCount(FeedItemFilter.unfiltered()));
        Map<Long, FeedItem> items = new HashMap<>();
        Map<Long, Double> scores = new HashMap<>();
        List<List<FeedItem>> hitLists = new ArrayList<>();
        int rarest = Integer.MAX_VALUE;
        for (String word : words) {
            List<FeedItem> hits = DBReader.searchFeedItems(feedId, word, FeedItemFilter.unfiltered());
            hitLists.add(hits);
            if (!hits.isEmpty()) {
                rarest = Math.min(rarest, hits.size());
            }
        }
        for (List<FeedItem> hits : hitLists) {
            if (hits.isEmpty() || hits.size() > Math.max(3, total / 10) || hits.size() > rarest * 5) {
                continue;
            }
            for (FeedItem hit : hits) {
                if (hit.getMedia() != null) {
                    items.put(hit.getId(), hit);
                    Double score = scores.get(hit.getId());
                    scores.put(hit.getId(), (score != null ? score : 0) + 1.0 / hits.size());
                }
            }
        }
        FeedItem best = null;
        for (FeedItem item : items.values()) {
            if (best == null || compareEpisodes(item, best, scores, words, queue) > 0) {
                best = item;
            }
        }
        return best;
    }

    private int compareEpisodes(FeedItem a, FeedItem b, Map<Long, Double> scores,
                                       List<String> words, LongList queue) {
        int result = Double.compare(scores.get(a.getId()), scores.get(b.getId()));
        if (result == 0) {
            result = Integer.compare(titleMatches(a, words), titleMatches(b, words));
        }
        if (result == 0 && a.getPubDate() != null && b.getPubDate() != null) {
            result = b.getPubDate().compareTo(a.getPubDate());
        }
        if (result == 0) {
            result = Boolean.compare(queue.contains(a.getId()), queue.contains(b.getId()));
        }
        if (result == 0) {
            result = Boolean.compare(a.getMedia().isDownloaded(), b.getMedia().isDownloaded());
        }
        return result;
    }

    private int titleMatches(FeedItem item, List<String> words) {
        List<String> titleWords = new ArrayList<>();
        for (String word : normalize(item.getTitle()).split(" ")) {
            titleWords.add(numberWord(word));
        }
        int matches = 0;
        for (String word : words) {
            if (titleWords.contains(numberWord(word))) {
                matches++;
            }
        }
        return matches;
    }

    private String numberWord(String word) {
        int index = numberWords.indexOf(word);
        return index >= 0 ? String.valueOf(index) : word;
    }

    private List<String> wordList(int resId) {
        List<String> words = new ArrayList<>();
        for (String word : normalize(context.getString(resId)).split(" ")) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    private static String normalize(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    @WorkerThread
    @Nullable
    private Feed findFeed(@Nullable String name) {
        if (TextUtils.isEmpty(name)) {
            return null;
        }
        List<Feed> feeds = DBReader.searchFeeds(name, FeedItemFilter.unfiltered());
        for (Feed feed : feeds) {
            if (name.equalsIgnoreCase(feed.getTitle())) {
                return feed;
            }
        }
        return feeds.isEmpty() ? null : feeds.get(0);
    }

    @Nullable
    private static FeedMedia firstWithMedia(List<FeedItem> items) {
        for (FeedItem item : items) {
            if (item.getMedia() != null) {
                return item.getMedia();
            }
        }
        return null;
    }

    @WorkerThread
    private List<MediaItem> enrichMediaItems(List<MediaItem> mediaItems) {
        ImmutableList.Builder<MediaItem> builder = ImmutableList.builder();
        for (MediaItem item : mediaItems) {
            try {
                long mediaId = Long.parseLong(item.mediaId);
                FeedMedia media = DBReader.getFeedMedia(mediaId);
                if (media == null) {
                    Log.e(TAG, "Media not found for ID: " + mediaId);
                    continue;
                }
                builder.add(MediaItemAdapter.fromPlayable(context, media, false));
            } catch (NumberFormatException e) {
                Log.e(TAG, "Invalid media ID: " + item.mediaId, e);
            }
        }
        return builder.build();
    }

    @WorkerThread
    private MediaItem createBrowsableMediaItem(String id) {
        if (id.startsWith(MediaItemAdapter.MEDIA_ID_FEED_PREFIX)) {
            long feedId = Long.parseLong(id.split(":")[1]);
            Feed feed = DBReader.getFeed(feedId, false, 0, 0);
            return MediaItemAdapter.fromFeed(context, feed);
        }
        switch (id) {
            case MEDIA_ID_ROOT:
                return MediaItemAdapter.from(context, MEDIA_ID_ROOT,
                        context.getString(R.string.app_name), R.drawable.ic_notification, null);
            case MEDIA_ID_QUEUE: {
                int numEpisodes = DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.QUEUED));
                return MediaItemAdapter.from(context, MEDIA_ID_QUEUE,
                        context.getString(R.string.queue_label), R.drawable.ic_playlist_play_black,
                        context.getResources().getQuantityString(R.plurals.num_episodes, numEpisodes, numEpisodes));
            }
            case MEDIA_ID_DOWNLOADS: {
                int numEpisodes = DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.DOWNLOADED));
                return MediaItemAdapter.from(context, MEDIA_ID_DOWNLOADS,
                        context.getString(R.string.downloads_label), R.drawable.ic_download_black,
                        context.getResources().getQuantityString(R.plurals.num_episodes, numEpisodes, numEpisodes));
            }
            case MEDIA_ID_EPISODES: {
                int numEpisodes = DBReader.getTotalEpisodeCount(new FeedItemFilter());
                return MediaItemAdapter.from(context, MEDIA_ID_EPISODES,
                        context.getString(R.string.episodes_label), R.drawable.ic_feed_black,
                        context.getResources().getQuantityString(R.plurals.num_episodes, numEpisodes, numEpisodes));
            }
            case MEDIA_ID_SUBSCRIPTIONS:
                return MediaItemAdapter.from(context, MEDIA_ID_SUBSCRIPTIONS,
                        context.getString(R.string.subscriptions_label), R.drawable.ic_subscriptions_black, null);
            case MEDIA_ID_CONTINUE_LISTENING:
                return MediaItemAdapter.from(context, MEDIA_ID_CONTINUE_LISTENING,
                        context.getString(R.string.current_playing_episode), R.drawable.ic_play_48dp_black, null);
            default:
                throw new IllegalArgumentException("ID not known: " + id);
        }
    }
}
