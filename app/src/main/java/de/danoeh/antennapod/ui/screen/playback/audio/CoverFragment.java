package de.danoeh.antennapod.ui.screen.playback.audio;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.media3.common.C;
import androidx.media3.common.DeviceInfo;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import androidx.media3.ui.AspectRatioFrameLayout;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.resource.bitmap.FitCenter;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.event.PlayerStatusEvent;
import de.danoeh.antennapod.event.playback.CoverVideoAttachedEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.playback.MediaType;
import de.danoeh.antennapod.playback.service.Media3PlaybackService;
import de.danoeh.antennapod.playback.service.PlaybackServiceInterface;
import de.danoeh.antennapod.playback.service.PlaybackServiceStarter;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;
import de.danoeh.antennapod.ui.appstartintent.OnlineFeedviewActivityStarter;
import de.danoeh.antennapod.ui.appstartintent.VideoPlayerActivityStarter;
import de.danoeh.antennapod.ui.chapters.ChapterUtils;
import de.danoeh.antennapod.ui.screen.chapter.ChaptersFragment;
import de.danoeh.antennapod.playback.service.PlaybackController;
import de.danoeh.antennapod.ui.common.DateFormatter;
import de.danoeh.antennapod.databinding.CoverFragmentBinding;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.model.feed.Chapter;
import de.danoeh.antennapod.model.feed.EmbeddedChapterImage;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.ui.episodes.ImageResourceUtils;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.apache.commons.lang3.StringUtils;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.List;
import java.util.concurrent.ExecutionException;

import static android.widget.LinearLayout.LayoutParams.MATCH_PARENT;
import static android.widget.LinearLayout.LayoutParams.WRAP_CONTENT;

/**
 * Displays the cover and the title of a FeedItem.
 */
public class CoverFragment extends Fragment {
    private static final String TAG = "CoverFragment";
    private CoverFragmentBinding viewBinding;
    private AnimatorSet titleAnimation;
    private Disposable disposable;
    private int displayedChapterIndex = -1;
    private FeedMedia media;
    private MediaController mediaController;
    private ListenableFuture<MediaController> controllerFuture;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        viewBinding = CoverFragmentBinding.inflate(inflater);
        viewBinding.imgvCover.setOnClickListener(v -> {
            if (PlaybackServiceInterface.isPlaying) {
                PlaybackController.bindToMedia3Service(getActivity(), MediaController::pause);
            } else if (media != null) {
                new PlaybackServiceStarter(getContext(), media).start();
            }
        });
        viewBinding.videoPlayerView.setOnClickListener(v ->
                startActivity(new VideoPlayerActivityStarter(requireContext()).getIntent()));
        viewBinding.chaptersLabel.setOnClickListener(v ->
                new ChaptersFragment().show(getChildFragmentManager(), ChaptersFragment.TAG));
        viewBinding.butPrevChapter.setOnClickListener(v -> seekToPrevChapter());
        viewBinding.butNextChapter.setOnClickListener(v -> seekToNextChapter());
        return viewBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        configureForOrientation(getResources().getConfiguration());
    }

    private void loadMediaInfo() {
        if (disposable != null) {
            disposable.dispose();
        }
        disposable = Maybe.<FeedMedia>create(emitter -> {
            FeedMedia media = DBReader.getFeedMedia(PlaybackPreferences.getCurrentlyPlayingFeedMediaId());
            if (media != null) {
                media.setChapters(ChapterUtils.getCachedChapters(media));
                emitter.onSuccess(media);
            } else {
                emitter.onComplete();
            }
        }).subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(media -> {
                    this.media = media;
                    displayMediaInfo(media);
                    if (media.getChapters() == null) {
                        loadChapters(media);
                    }
                }, error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    private void loadChapters(FeedMedia media) {
        disposable = Completable.fromAction(() -> ChapterUtils.loadChapters(media, getContext(), false))
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> displayMediaInfo(media), error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    private void displayMediaInfo(@NonNull FeedMedia media) {
        updateVideoPlayer();
        String pubDateStr = DateFormatter.formatAbbrev(getActivity(), media.getPubDate());
        viewBinding.txtvPodcastTitle.setText(StringUtils.stripToEmpty(media.getFeedTitle())
                + "\u00A0"
                + "・"
                + "\u00A0"
                + StringUtils.replace(StringUtils.stripToEmpty(pubDateStr), " ", "\u00A0"));
        viewBinding.txtvPodcastTitle.setOnClickListener(v -> openFeed(media.getItem().getFeed()));
        viewBinding.txtvPodcastTitle.setOnLongClickListener(v -> copyText(media.getFeedTitle()));
        viewBinding.txtvEpisodeTitle.setText(media.getEpisodeTitle());
        viewBinding.txtvEpisodeTitle.setOnLongClickListener(v -> copyText(media.getEpisodeTitle()));
        viewBinding.txtvEpisodeTitle.setOnClickListener(v -> {
            int lines = viewBinding.txtvEpisodeTitle.getLineCount();
            int animUnit = 1500;
            if (lines > viewBinding.txtvEpisodeTitle.getMaxLines()
                    && (titleAnimation == null || !titleAnimation.isStarted())) {
                int titleHeight = viewBinding.txtvEpisodeTitle.getHeight()
                        - viewBinding.txtvEpisodeTitle.getPaddingTop()
                        - viewBinding.txtvEpisodeTitle.getPaddingBottom();
                final ObjectAnimator verticalMarquee = ObjectAnimator.ofInt(
                        viewBinding.txtvEpisodeTitle, "scrollY", 0, (lines - viewBinding.txtvEpisodeTitle.getMaxLines())
                                        * (titleHeight / viewBinding.txtvEpisodeTitle.getMaxLines()))
                        .setDuration(lines * animUnit);
                ObjectAnimator fadeOut = ObjectAnimator.ofFloat(
                        viewBinding.txtvEpisodeTitle, "alpha", 0);
                fadeOut.setStartDelay(animUnit);
                fadeOut.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        v.scrollTo(0, 0);
                    }
                });
                ObjectAnimator fadeBackIn = ObjectAnimator.ofFloat(
                        viewBinding.txtvEpisodeTitle, "alpha", 1);
                titleAnimation = new AnimatorSet();
                titleAnimation.playSequentially(verticalMarquee, fadeOut, fadeBackIn);
                titleAnimation.start();
            }
        });
        
        displayedChapterIndex = -1;
        refreshChapterData(Chapter.getAfterPosition(media.getChapters(), media.getPosition()));
        updateChapterControlVisibility();
    }

    private void openFeed(Feed feed) {
        if (feed == null) {
            return;
        }
        if (feed.getState() == Feed.STATE_NOT_SUBSCRIBED) {
            startActivity(new OnlineFeedviewActivityStarter(getContext(), feed.getDownloadUrl()).getIntent());
        } else {
            new MainActivityStarter(getContext()).withOpenFeed(feed.getId()).withClearTop().start();
        }
    }

    private void updateChapterControlVisibility() {
        boolean chapterControlVisible = false;
        if (media.getChapters() != null) {
            chapterControlVisible = media.getChapters().size() > 0;
        } else {
            // If an item has chapters but they are not loaded yet, still display the button.
            chapterControlVisible = media.getItem() != null && media.getItem().hasChapters();
        }
        int newVisibility = chapterControlVisible ? View.VISIBLE : View.GONE;
        if (viewBinding.chapterButton.getVisibility() != newVisibility) {
            viewBinding.chapterButton.setVisibility(newVisibility);
            ObjectAnimator.ofFloat(viewBinding.chapterButton,
                    "alpha",
                    chapterControlVisible ? 0 : 1,
                    chapterControlVisible ? 1 : 0)
                    .start();
        }
    }

    private void refreshChapterData(int chapterIndex) {
        List<Chapter> chapters = media.getChapters();
        if (chapterIndex > -1 && chapters != null) {
            if (media.getPosition() > media.getDuration() || chapterIndex >= chapters.size() - 1) {
                displayedChapterIndex = chapters.size() - 1;
                viewBinding.butNextChapter.setEnabled(false);
            } else {
                displayedChapterIndex = chapterIndex;
                viewBinding.butNextChapter.setEnabled(true);
            }
        } else {
            displayedChapterIndex = -1;
            viewBinding.butNextChapter.setEnabled(true);
        }

        Chapter chapter = getCurrentChapter();
        String title = chapter == null ? null : chapter.getTitle();
        viewBinding.chaptersLabel.setText(TextUtils.isEmpty(title) ? getString(R.string.chapters_label) : title);
        viewBinding.chaptersLabel.setContentDescription(getString(R.string.chapters_label));
        ViewCompat.setStateDescription(viewBinding.chaptersLabel, title);
        displayCoverImage();
    }

    private Chapter getCurrentChapter() {
        if (media == null || media.getChapters() == null || displayedChapterIndex == -1) {
            return null;
        }
        return media.getChapters().get(displayedChapterIndex);
    }

    private void seekToPrevChapter() {
        Chapter curr = getCurrentChapter();

        if (curr == null || displayedChapterIndex == -1) {
            return;
        }

        PlaybackController.bindToMedia3Service(getActivity(), controller -> {
            if (displayedChapterIndex < 1) {
                controller.seekTo(0);
            } else if ((controller.getCurrentPosition() - 10000 * controller.getPlaybackParameters().speed)
                    < curr.getStart()) {
                refreshChapterData(displayedChapterIndex - 1);
                controller.seekTo(media.getChapters().get(displayedChapterIndex).getStart());
            } else {
                controller.seekTo(curr.getStart());
            }
        });
    }

    private void seekToNextChapter() {
        if (media == null || media.getChapters() == null
                || displayedChapterIndex + 1 >= media.getChapters().size()) {
            return;
        }

        refreshChapterData(displayedChapterIndex + 1);
        PlaybackController.bindToMedia3Service(getActivity(), controller ->
                controller.seekTo(media.getChapters().get(displayedChapterIndex).getStart()));
    }

    @Override
    public void onStart() {
        super.onStart();
        loadMediaInfo();
        EventBus.getDefault().register(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateVideoPlayer();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (viewBinding != null) {
            viewBinding.videoPlayerView.setPlayer(null);
        }
    }

    private void connectVideoController() {
        SessionToken token = new SessionToken(requireContext(),
                new ComponentName(requireContext(), Media3PlaybackService.class));
        ListenableFuture<MediaController> future = new MediaController.Builder(requireContext(), token).buildAsync();
        controllerFuture = future;
        future.addListener(() -> {
            if (controllerFuture != future) {
                return;
            }
            try {
                mediaController = future.get();
                mediaController.addListener(createVideoPlayerListener());
                updateVideoPlayer();
            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Error getting media controller", e);
                controllerFuture = null;
            }
        }, MoreExecutors.directExecutor());
    }

    private Player.Listener createVideoPlayerListener() {
        return new Player.Listener() {
            @Override
            public void onDeviceInfoChanged(@NonNull DeviceInfo deviceInfo) {
                updateVideoPlayer();
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_IDLE) {
                    updateVideoPlayer();
                }
            }

            @Override
            public void onRenderedFirstFrame() {
                if (mediaController != null && viewBinding != null
                        && viewBinding.videoPlayerView.getPlayer() == mediaController) {
                    setVideoFrameVisible(true);
                }
            }
        };
    }

    @OptIn(markerClass = UnstableApi.class)
    void updateVideoPlayer() {
        if (viewBinding == null) {
            return;
        }
        if (media == null || media.getMediaType() != MediaType.VIDEO) {
            releaseVideoPlayer();
            viewBinding.videoPlayerView.setVisibility(View.GONE);
            viewBinding.imgvCover.setVisibility(View.VISIBLE);
            return;
        }
        if (isResumed() && controllerFuture == null) {
            connectVideoController();
        }
        if (mediaController == null) {
            viewBinding.videoPlayerView.setVisibility(View.VISIBLE);
            setVideoFrameVisible(false);
            return;
        }
        boolean showVideo = mediaController.getDeviceInfo().playbackType != DeviceInfo.PLAYBACK_TYPE_REMOTE;
        viewBinding.videoPlayerView.setVisibility(showVideo ? View.VISIBLE : View.GONE);
        int sheetState = ((MainActivity) requireActivity()).getBottomSheet().getState();
        boolean sheetVisible = sheetState != BottomSheetBehavior.STATE_COLLAPSED
                && sheetState != BottomSheetBehavior.STATE_HIDDEN;
        Player player = showVideo && isResumed() && sheetVisible ? mediaController : null;
        boolean hasVideoFrames = player != null && player.getPlaybackState() != Player.STATE_IDLE
                && player.getCurrentTracks().isTypeSupported(C.TRACK_TYPE_VIDEO);
        setVideoFrameVisible(hasVideoFrames);
        if (player != null && viewBinding.videoPlayerView.getPlayer() != player) {
            EventBus.getDefault().post(new CoverVideoAttachedEvent());
        }
        viewBinding.videoPlayerView.setPlayer(player);
        if (player != null && player.getVideoSize().width == 0) {
            AspectRatioFrameLayout contentFrame = viewBinding.videoPlayerView.findViewById(R.id.exo_content_frame);
            contentFrame.setAspectRatio(16f / 9);
        }
    }

    private void setVideoFrameVisible(boolean visible) {
        viewBinding.videoPlayerView.findViewById(R.id.exo_content_frame).setAlpha(visible ? 1 : 0);
        viewBinding.imgvCover.setVisibility(visible ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onStop() {
        super.onStop();

        EventBus.getDefault().unregister(this);
        releaseVideoPlayer();
    }

    private void releaseVideoPlayer() {
        if (controllerFuture != null) {
            if (viewBinding != null) {
                viewBinding.videoPlayerView.setPlayer(null);
            }
            mediaController = null;
            MediaController.releaseFuture(controllerFuture);
            controllerFuture = null;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (titleAnimation != null) {
            titleAnimation.cancel();
            titleAnimation = null;
        }
        if (disposable != null) {
            disposable.dispose();
        }
        viewBinding = null;
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlayerStatusEvent(PlayerStatusEvent event) {
        loadMediaInfo();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventMainThread(PlaybackPositionEvent event) {
        if (media == null) {
            return;
        }
        int newChapterIndex = Chapter.getAfterPosition(media.getChapters(), event.getPosition());
        if (newChapterIndex != displayedChapterIndex) {
            refreshChapterData(newChapterIndex);
        }
    }

    private void displayCoverImage() {
        RequestOptions options = new RequestOptions()
                .dontAnimate()
                .transform(new FitCenter(),
                        new RoundedCorners((int) (16 * getResources().getDisplayMetrics().density)));

        RequestBuilder<Drawable> cover = Glide.with(this)
                .load(media.getImageLocation())
                .error(Glide.with(this)
                        .load(ImageResourceUtils.getFallbackImageLocation(media))
                        .apply(options))
                .apply(options);

        Chapter chapter = getCurrentChapter();
        if (chapter != null && !TextUtils.isEmpty(chapter.getImageUrl())) {
            cover = Glide.with(this)
                    .load(EmbeddedChapterImage.getModelFor(media, displayedChapterIndex))
                    .apply(options)
                    .thumbnail(cover)
                    .error(cover);
        }
        cover.into(viewBinding.imgvCover);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        configureForOrientation(newConfig);
    }

    private void configureForOrientation(Configuration newConfig) {
        boolean landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int spacing = getResources().getDimensionPixelSize(R.dimen.audioplayer_playercontrols_margin);
        viewBinding.coverFragment.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        viewBinding.coverHolder.setPadding(0, 0, 0, landscape ? spacing : 0);
        boolean compact = newConfig.screenHeightDp < 740;
        int top = landscape ? 0 : compact ? spacing : spacing * 2;
        viewBinding.coverFragmentTextContainer.setPadding(0, top, 0, 0);
        viewBinding.txtvPodcastTitle.setMaxLines(compact ? 1 : 2);
        int titleLines = !compact && newConfig.fontScale <= 1.2f ? 3 : 2;
        viewBinding.txtvEpisodeTitle.setMaxLines(landscape && newConfig.screenHeightDp < 380 ? 1 : titleLines);
        viewBinding.txtvEpisodeTitle.setTextAppearance(newConfig.screenHeightDp < 600
                ? R.style.TextAppearance_Material3_TitleMedium : R.style.TextAppearance_Material3_TitleLarge);

        ((ViewGroup) viewBinding.chapterButton.getParent()).removeView(viewBinding.chapterButton);
        if (landscape) {
            viewBinding.coverHolder.setLayoutParams(new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
            viewBinding.coverFragmentTextContainer.setLayoutParams(
                    new LinearLayout.LayoutParams(0, WRAP_CONTENT, compact ? 2 : 1));
            if (newConfig.screenHeightDp < 400) {
                viewBinding.coverFragment.addView(viewBinding.chapterButton,
                        new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.5f));
            } else {
                viewBinding.coverFragmentTextContainer.addView(viewBinding.chapterButton, WRAP_CONTENT, WRAP_CONTENT);
            }
        } else {
            viewBinding.coverHolder.setLayoutParams(new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
            viewBinding.coverFragmentTextContainer.setLayoutParams(
                    new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
            viewBinding.coverFragment.addView(viewBinding.chapterButton, WRAP_CONTENT, WRAP_CONTENT);
        }
    }

    private boolean copyText(String text) {
        ClipboardManager clipboardManager = ContextCompat.getSystemService(requireContext(), ClipboardManager.class);
        if (clipboardManager != null) {
            clipboardManager.setPrimaryClip(ClipData.newPlainText("AntennaPod", text));
        }
        if (Build.VERSION.SDK_INT <= 32) {
            EventBus.getDefault().post(new MessageEvent(getString(R.string.copied_to_clipboard)));
        }
        return true;
    }
}
