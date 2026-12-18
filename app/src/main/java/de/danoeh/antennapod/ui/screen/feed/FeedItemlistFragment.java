package de.danoeh.antennapod.ui.screen.feed;

import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.ContextMenu;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.databinding.FeedItemListFragmentBinding;
import de.danoeh.antennapod.databinding.FeeditemlistHeaderBinding;
import de.danoeh.antennapod.event.EpisodeDownloadEvent;
import de.danoeh.antennapod.event.FeedEvent;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.FeedListUpdateEvent;
import de.danoeh.antennapod.event.FeedUpdateRunningEvent;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.event.PlayerStatusEvent;
import de.danoeh.antennapod.event.QueueEvent;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.model.download.DownloadResult;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.net.download.serviceinterface.FeedUpdateManager;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.CoverLoader;
import de.danoeh.antennapod.ui.FeedItemFilterDialog;
import de.danoeh.antennapod.ui.MenuItemUtils;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;
import de.danoeh.antennapod.ui.cleaner.HtmlToPlainText;
import de.danoeh.antennapod.ui.common.ClipboardUtils;
import de.danoeh.antennapod.ui.common.IntentUtils;
import de.danoeh.antennapod.ui.episodeslist.EpisodeItemListAdapter;
import de.danoeh.antennapod.ui.episodeslist.EpisodeItemViewHolder;
import de.danoeh.antennapod.ui.episodeslist.EpisodeMultiSelectActionHandler;
import de.danoeh.antennapod.ui.episodeslist.FeedItemMenuHandler;
import de.danoeh.antennapod.ui.episodeslist.MoreContentListFooterUtil;
import de.danoeh.antennapod.ui.screen.SearchFragment;
import de.danoeh.antennapod.ui.screen.download.DownloadLogDetailsDialog;
import de.danoeh.antennapod.ui.screen.download.DownloadLogFragment;
import de.danoeh.antennapod.ui.screen.episode.ItemPagerFragment;
import de.danoeh.antennapod.ui.screen.feed.preferences.FeedSettingsFragment;
import de.danoeh.antennapod.ui.screen.subscriptions.FeedMenuHandler;
import de.danoeh.antennapod.ui.swipeactions.GroupedSwipeDecoration;
import de.danoeh.antennapod.ui.swipeactions.SwipeActions;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.apache.commons.lang3.StringUtils;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;

/**
 * Displays a list of FeedItems.
 */
public class FeedItemlistFragment extends Fragment implements AdapterView.OnItemClickListener,
        MaterialToolbar.OnMenuItemClickListener, EpisodeItemListAdapter.OnSelectModeListener {
    public static final String TAG = "ItemlistFragment";
    private static final String ARGUMENT_FEED_ID = "argument.de.danoeh.antennapod.feed_id";
    private static final String KEY_UP_ARROW = "up_arrow";
    protected static final int EPISODES_PER_PAGE = 150;
    protected int page = 1;
    protected boolean isLoadingMore = false;
    protected boolean hasMoreItems = false;

    private FeedItemListAdapter adapter;
    private SwipeActions swipeActions;
    private MoreContentListFooterUtil nextPageLoader;
    private boolean displayUpArrow;
    private long feedID;
    private Feed feed;
    private Disposable disposable;
    private FeedItemListFragmentBinding viewBinding;
    private Pair<Integer, Integer> scrollPosition = null;

    /**
     * Creates new ItemlistFragment which shows the Feeditems of a specific
     * feed. Sets 'showFeedtitle' to false
     *
     * @param feedId The id of the feed to show
     * @return the newly created instance of an ItemlistFragment
     */
    public static FeedItemlistFragment newInstance(long feedId) {
        FeedItemlistFragment i = new FeedItemlistFragment();
        Bundle b = new Bundle();
        b.putLong(ARGUMENT_FEED_ID, feedId);
        i.setArguments(b);
        return i;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle args = getArguments();
        Objects.requireNonNull(args);
        feedID = args.getLong(ARGUMENT_FEED_ID);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        viewBinding = FeedItemListFragmentBinding.inflate(inflater);
        viewBinding.toolbar.inflateMenu(R.menu.feedlist);
        viewBinding.toolbar.setOnMenuItemClickListener(this);
        viewBinding.toolbar.setOnLongClickListener(v -> {
            viewBinding.recyclerView.scrollToPosition(5);
            viewBinding.recyclerView.post(() -> viewBinding.recyclerView.smoothScrollToPosition(0));
            viewBinding.appBar.setExpanded(true);
            return false;
        });
        displayUpArrow = getParentFragmentManager().getBackStackEntryCount() != 0;
        if (savedInstanceState != null) {
            displayUpArrow = savedInstanceState.getBoolean(KEY_UP_ARROW);
        }
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).setupToolbarToggle(viewBinding.toolbar, displayUpArrow);
        } else {
            viewBinding.toolbar.setNavigationIcon(R.drawable.ic_close);
            viewBinding.toolbar.setNavigationOnClickListener(view -> getActivity().finish());
        }
        updateToolbar();
        setupLoadMoreScrollListener();
        setupHeaderView();

        adapter = new FeedItemListAdapter(getActivity());
        adapter.setOnSelectModeListener(this);
        viewBinding.recyclerView.setAdapter(adapter);
        swipeActions = new SwipeActions(this, TAG).attachTo(viewBinding.recyclerView);
        viewBinding.progressBar.setVisibility(View.VISIBLE);

        AppBarLayout.LayoutParams headerParams =
                (AppBarLayout.LayoutParams) viewBinding.collapsingToolbar.getLayoutParams();
        int scrollFlags = headerParams.getScrollFlags();
        viewBinding.appBar.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) ->
                headerParams.setScrollFlags(v.getHeight() <= viewBinding.getRoot().getHeight()
                        ? scrollFlags | AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP : scrollFlags));

        nextPageLoader = new MoreContentListFooterUtil(viewBinding.moreContent.moreContentListFooter);
        nextPageLoader.setClickListener(() -> {
            if (feed != null) {
                FeedUpdateManager.getInstance().runOnce(getContext(), feed, true);
            }
        });
        viewBinding.recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView view, int deltaX, int deltaY) {
                super.onScrolled(view, deltaX, deltaY);
                updateRecyclerPadding();
            }
        });

        EventBus.getDefault().register(this);

        viewBinding.swipeRefresh.setDistanceToTriggerSync(getResources().getInteger(R.integer.swipe_refresh_distance));
        viewBinding.swipeRefresh.setOnRefreshListener(() ->
                FeedUpdateManager.getInstance().runOnceOrAsk(requireContext(), feed));

        loadItems();

        viewBinding.floatingSelectMenu.inflate(R.menu.episodes_apply_action_speeddial);
        viewBinding.floatingSelectMenu.setOnMenuItemClickListener(menuItem -> {
            if (adapter.getSelectedCount() == 0) {
                EventBus.getDefault().post(new MessageEvent(getString(R.string.no_items_selected_message)));
                return false;
            }
            EpisodeMultiSelectActionHandler handler
                    = new EpisodeMultiSelectActionHandler(getActivity(), menuItem.getItemId());
            Completable.fromAction(() -> handleActionForAllSelectedItems(handler))
                    .subscribeOn(Schedulers.computation())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(() -> adapter.endSelectMode(),
                            error -> Log.e(TAG, Log.getStackTraceString(error)));
            return true;
        });
        return viewBinding.getRoot();
    }

    private void handleActionForAllSelectedItems(EpisodeMultiSelectActionHandler handler) {
        handler.handleAction(adapter.getSelectedItems());
        if (adapter.shouldSelectLazyLoadedItems()) {
            int applyPage = page + 1;
            List<FeedItem> nextPage;
            do {
                nextPage = loadMoreData(applyPage);
                handler.handleAction(nextPage);
                applyPage++;
            } while (nextPage.size() == EPISODES_PER_PAGE);
        }
    }

    private List<FeedItem> loadMoreData(int page) {
        Feed feed = DBReader.getFeed(feedID, true, (page - 1) * EPISODES_PER_PAGE, EPISODES_PER_PAGE);
        return feed != null ? feed.getItems() : Collections.emptyList();
    }

    private void updateRecyclerPadding() {
        boolean hasMorePages = feed != null && feed.isPaged() && feed.getNextPageLink() != null;
        boolean pageLoaderVisible = viewBinding.recyclerView.isScrolledToBottom() && hasMorePages;
        nextPageLoader.getRoot().setVisibility(pageLoaderVisible ? View.VISIBLE : View.GONE);
        int paddingBottom = 0;
        if (adapter.inActionMode()) {
            paddingBottom = (int) getResources().getDimension(R.dimen.floating_select_menu_height);
        } else if (pageLoaderVisible) {
            paddingBottom = nextPageLoader.getRoot().getMeasuredHeight();
        }
        viewBinding.recyclerView.setPadding(viewBinding.recyclerView.getPaddingLeft(), 0,
                viewBinding.recyclerView.getPaddingRight(), paddingBottom);
    }

    @Override
    public void onPause() {
        super.onPause();
        scrollPosition = viewBinding.recyclerView.getScrollPosition();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        EventBus.getDefault().unregister(this);
        if (disposable != null) {
            disposable.dispose();
        }
        adapter.endSelectMode();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean(KEY_UP_ARROW, displayUpArrow);
        super.onSaveInstanceState(outState);
    }

    private void updateToolbar() {
        if (feed == null) {
            return;
        }
        viewBinding.toolbar.getMenu().findItem(R.id.visit_website_item).setVisible(feed.getLink() != null);
        viewBinding.toolbar.getMenu().findItem(R.id.refresh_complete_item).setVisible(feed.isPaged());
        if (StringUtils.isBlank(feed.getLink())) {
            viewBinding.toolbar.getMenu().findItem(R.id.visit_website_item).setVisible(false);
        }
        if (feed.getState() == Feed.STATE_NOT_SUBSCRIBED) {
            viewBinding.toolbar.getMenu().findItem(R.id.sort_items).setVisible(false);
            viewBinding.toolbar.getMenu().findItem(R.id.refresh_item).setVisible(false);
            viewBinding.toolbar.getMenu().findItem(R.id.action_search).setVisible(false);
        } else if (feed.getState() == Feed.STATE_ARCHIVED) {
            viewBinding.toolbar.getMenu().findItem(R.id.sort_items).setVisible(false);
        }
        FeedMenuHandler.onPrepareMenu(viewBinding.toolbar.getMenu(), Collections.singletonList(feed));
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        configureHeader(newConfig);
        int horizontalSpacing = (int) getResources().getDimension(R.dimen.additional_horizontal_spacing);
        viewBinding.header.headerContainer.setPadding(
                horizontalSpacing, viewBinding.header.headerContainer.getPaddingTop(),
                horizontalSpacing, viewBinding.header.headerContainer.getPaddingBottom());
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (feed == null) {
            EventBus.getDefault().post(getString(R.string.please_wait_for_data));
            return true;
        }
        if (item.getItemId() == R.id.visit_website_item) {
            IntentUtils.openInBrowser(getContext(), feed.getLink());
            return true;
        } else if (item.getItemId() == R.id.refresh_item) {
            FeedUpdateManager.getInstance().runOnceOrAsk(getContext(), feed);
            return true;
        } else if (item.getItemId() == R.id.refresh_complete_item) {
            new Thread(() -> {
                feed.setNextPageLink(feed.getDownloadUrl());
                feed.setPageNr(0);
                try {
                    DBWriter.resetPagedFeedPage(feed).get();
                    FeedUpdateManager.getInstance().runOnce(getContext(), feed);
                } catch (ExecutionException | InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }).start();
            return true;
        } else if (item.getItemId() == R.id.sort_items) {
            SingleFeedSortDialog.newInstance(feed).show(getChildFragmentManager(), "SortDialog");
            return true;
        } else if (item.getItemId() == R.id.remove_archive_feed || item.getItemId() == R.id.remove_restore_feed) {
            new RemoveFeedDialogClose(Collections.singletonList(feed)).show(getParentFragmentManager(), null);
            return true;
        } else if (item.getItemId() == R.id.action_search) {
            ((MainActivity) getActivity()).loadChildFragment(SearchFragment.newInstance(feed.getId(), feed.getTitle()));
            return true;
        }

        return FeedMenuHandler.onMenuItemClicked(this, item.getItemId(), feed);
    }

    public static class RemoveFeedDialogClose extends RemoveFeedDialog {
        public RemoveFeedDialogClose(@NonNull List<Feed> feeds) {
            super(feeds);
        }

        public RemoveFeedDialogClose() {
            super();
        }

        @Override
        protected void onRemoveButtonPressed() {
            // Make sure fragment is hidden before actually starting to delete
            ((MainActivity) getActivity()).loadFragment(UserPreferences.getDefaultPage(), null);
            getActivity().getSupportFragmentManager().executePendingTransactions();
            super.onRemoveButtonPressed();
        }
    }

    @Override
    public boolean onContextItemSelected(@NonNull MenuItem item) {
        FeedItem selectedItem = adapter.getLongPressedItem();
        if (selectedItem == null) {
            Log.i(TAG, "Selected item at current position was null, ignoring selection");
            return super.onContextItemSelected(item);
        }
        if (adapter.onContextItemSelected(item)) {
            return true;
        }
        return FeedItemMenuHandler.onMenuItemClicked(this, item.getItemId(), selectedItem);
    }

    private void setupLoadMoreScrollListener() {
        viewBinding.recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView view, int deltaX, int deltaY) {
                super.onScrolled(view, deltaX, deltaY);
                if (!isLoadingMore && hasMoreItems && viewBinding.recyclerView.isScrolledToBottom()) {
                    /* The end of the list has been reached. Load more data. */
                    page++;
                    loadMoreItems();
                    isLoadingMore = true;
                }
            }
        });
    }

    @Override
    public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        MainActivity activity = (MainActivity) getActivity();
        activity.loadChildFragment(ItemPagerFragment.newInstance(feed.getItems(), feed.getItems().get(position)));
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEvent(FeedEvent event) {
        Log.d(TAG, "onEvent() called with: " + "event = [" + event + "]");
        if (event.feedId == feedID) {
            loadItems();
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventMainThread(FeedItemEvent event) {
        Log.d(TAG, "onEventMainThread() called with: " + "event = [" + event + "]");
        if (event.unreadStatusChanged && event.items.isEmpty()) {
            updateUi();
            return;
        }
        if (feed == null || feed.getItems() == null) {
            return;
        }
        for (int i = 0, size = event.items.size(); i < size; i++) {
            FeedItem item = event.items.get(i);
            int pos = FeedItemEvent.indexOfItemWithId(feed.getItems(), item.getId());
            if (pos >= 0) {
                feed.getItems().remove(pos);
                feed.getItems().add(pos, item);
                adapter.notifyItemChangedCompat(pos);
            } else if (item.getFeedId() == feedID) {
                // Filtered-out item of this feed was touched, reload all
                updateUi();
                return;
            }
        }
    }

    @Subscribe(sticky = true, threadMode = ThreadMode.MAIN)
    public void onEventMainThread(EpisodeDownloadEvent event) {
        if (feed == null) {
            return;
        }
        for (String downloadUrl : event.getUrls()) {
            int pos = EpisodeDownloadEvent.indexOfItemWithDownloadUrl(feed.getItems(), downloadUrl);
            if (pos >= 0) {
                adapter.notifyItemChangedCompat(pos);
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventMainThread(PlaybackPositionEvent event) {
        for (int i = 0; i < adapter.getItemCount(); i++) {
            EpisodeItemViewHolder holder = (EpisodeItemViewHolder)
                    viewBinding.recyclerView.findViewHolderForAdapterPosition(i);
            if (holder != null && holder.isPlayingItem()) {
                holder.notifyPlaybackPositionUpdated(event);
                break;
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onQueueChanged(QueueEvent event) {
        updateUi();
    }

    @Override
    public void onStartSelectMode() {
        viewBinding.floatingSelectMenu.setVisibility(View.VISIBLE);
        swipeActions.detach();
        updateRecyclerPadding();
        updateToolbar();
    }

    @Override
    public void onEndSelectMode() {
        viewBinding.floatingSelectMenu.setVisibility(View.GONE);
        updateRecyclerPadding();
        swipeActions.attachTo(viewBinding.recyclerView);
    }

    private void updateUi() {
        loadItems();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlayerStatusChanged(PlayerStatusEvent event) {
        updateUi();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onFeedListChanged(FeedListUpdateEvent event) {
        if (feed != null && event.contains(feed)) {
            updateUi();
        }
    }

    @Subscribe(sticky = true, threadMode = ThreadMode.MAIN)
    public void onEventMainThread(FeedUpdateRunningEvent event) {
        nextPageLoader.setLoadingState(event.isFeedUpdateRunning);
        if (!event.isFeedUpdateRunning) {
            nextPageLoader.getRoot().setVisibility(View.GONE);
        }
        viewBinding.swipeRefresh.setRefreshing(event.isFeedUpdateRunning);
    }

    private void refreshHeaderView() {
        if (viewBinding == null || feed == null) {
            Log.e(TAG, "Unable to refresh header view");
            return;
        }
        loadFeedImage();
        if (feed.hasLastUpdateFailed()) {
            viewBinding.header.txtvFailure.setVisibility(View.VISIBLE);
        } else {
            viewBinding.header.txtvFailure.setVisibility(View.GONE);
        }
        if ((!feed.getPreferences().getKeepUpdated() && feed.getState() != Feed.STATE_NOT_SUBSCRIBED)
                || feed.getState() == Feed.STATE_ARCHIVED) {
            viewBinding.header.txtvUpdatesDisabled.setText(R.string.updates_disabled_label);
            viewBinding.header.txtvUpdatesDisabled.setVisibility(View.VISIBLE);
        } else {
            viewBinding.header.txtvUpdatesDisabled.setVisibility(View.GONE);
        }
        viewBinding.collapsingToolbar.setTitle(feed.getTitle());
        viewBinding.header.txtvTitle.setText(feed.getTitle());
        viewBinding.header.txtvAuthor.setText(feed.getAuthor());
        viewBinding.header.txtvAuthor.setVisibility(StringUtils.isBlank(feed.getAuthor()) ? View.GONE : View.VISIBLE);
        viewBinding.header.descriptionContainer.setVisibility(View.GONE);
        if (feed.getState() == Feed.STATE_NOT_SUBSCRIBED) {
            viewBinding.header.descriptionContainer.setVisibility(View.VISIBLE);
            viewBinding.header.headerDescriptionLabel.setText(HtmlToPlainText.getPlainText(feed.getDescription()));
            viewBinding.header.subscribeNagLabel.setVisibility(
                    feed.hasInteractedWithEpisode() ? View.VISIBLE : View.GONE);
        }
        FeedItemFilter filter = feed.getItemFilter();
        boolean filtered = filter != null && filter.getValues().length > 0;
        viewBinding.header.butFilter.setChecked(filtered);
        ViewCompat.setStateDescription(viewBinding.header.butFilter,
                filtered ? getString(R.string.filtered_label) : null);
        boolean isNotSubscribed = feed.getState() == Feed.STATE_NOT_SUBSCRIBED;
        boolean isArchived = feed.getState() == Feed.STATE_ARCHIVED;
        boolean showSettingsButtons = !isNotSubscribed && !isArchived;
        viewBinding.header.txtvInformation.setVisibility(isArchived && filtered ? View.VISIBLE : View.GONE);
        viewBinding.header.butShowInfo.setVisibility(!isNotSubscribed ? View.VISIBLE : View.GONE);
        viewBinding.header.butFilter.setVisibility(showSettingsButtons ? View.VISIBLE : View.GONE);
        viewBinding.header.butShowSettings.setVisibility(showSettingsButtons ? View.VISIBLE : View.GONE);
        viewBinding.header.butSubscribe.setVisibility(isNotSubscribed ? View.VISIBLE : View.GONE);
        viewBinding.header.butRestore.setVisibility(isArchived ? View.VISIBLE : View.GONE);

        if (isNotSubscribed && feed.getLastRefreshAttempt() < System.currentTimeMillis() - 1000L * 3600 * 24) {
            FeedUpdateManager.getInstance().runOnce(getContext(), feed, true);
        }
    }

    private void configureHeader(Configuration config) {
        boolean compact = config.screenHeightDp < 480 && config.screenWidthDp >= 560;
        FeeditemlistHeaderBinding header = viewBinding.header;
        header.podcastHeader.setOrientation(compact ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int size = getResources().getDimensionPixelSize(compact
                ? R.dimen.feed_cover_size_compact : R.dimen.feed_cover_size);
        ViewGroup.LayoutParams params = header.coverHolder.getLayoutParams();
        params.width = size;
        params.height = size;
        header.coverHolder.setLayoutParams(params);
        header.txtvTitle.setMaxLines(compact ? 1 : 2);
        header.txtvAuthor.setMaxLines(compact ? 1 : 2);
        header.episodeCount.setVisibility(config.screenHeightDp < 360 ? View.GONE : View.VISIBLE);
    }

    private void setupActionLabels() {
        FeeditemlistHeaderBinding header = viewBinding.header;
        MaterialButton[] actions = {header.butShowInfo, header.butFilter, header.butShowSettings};
        CharSequence[] labels = {header.butShowInfo.getText(), header.butFilter.getText(),
                header.butShowSettings.getText()};
        header.buttonContainer.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            boolean showLabels = true;
            for (int i = 0; i < actions.length; i++) {
                MaterialButton action = actions[i];
                int available = action.getWidth() - action.getPaddingLeft() - action.getPaddingRight()
                        - action.getIconSize() - action.getIconPadding();
                if (action.getVisibility() == View.VISIBLE
                        && action.getPaint().measureText(labels[i].toString()) > available) {
                    showLabels = false;
                    break;
                }
            }
            if (showLabels == (header.butShowInfo.length() > 0)) {
                return;
            }
            for (int i = 0; i < actions.length; i++) {
                actions[i].setText(showLabels ? labels[i] : null);
                TooltipCompat.setTooltipText(actions[i], showLabels ? null : labels[i]);
            }
        });
    }

    private void setupHeaderView() {
        configureHeader(getResources().getConfiguration());
        setupActionLabels();
        viewBinding.header.txtvInformation.setOnClickListener(v -> viewBinding.header.butFilter.performClick());
        viewBinding.header.butShowInfo.setOnClickListener(v -> showFeedInfo());
        viewBinding.header.imgvCover.setOnClickListener(v -> showFeedInfo());
        viewBinding.header.headerDescriptionLabel.setOnClickListener(v -> showFeedInfo());
        viewBinding.header.butSubscribe.setOnClickListener(view -> {
            if (feed == null) {
                return;
            }
            DBWriter.setFeedState(getContext(), feed, Feed.STATE_SUBSCRIBED);
            MainActivityStarter mainActivityStarter = new MainActivityStarter(getContext());
            mainActivityStarter.withOpenFeed(feed.getId());
            getActivity().finish();
            startActivity(mainActivityStarter.getIntent());
        });
        viewBinding.header.butRestore.setOnClickListener(v -> {
            if (feed == null) {
                return;
            }
            DBWriter.setFeedState(getContext(), feed, Feed.STATE_SUBSCRIBED);
        });
        viewBinding.header.butShowSettings.setOnClickListener(v -> {
            if (feed == null) {
                return;
            }
            ((MainActivity) getActivity()).loadChildFragment(FeedSettingsFragment.newInstance(feed));
        });
        viewBinding.header.butFilter.setOnClickListener(v -> {
            if (feed == null) {
                return;
            }
            FeedItemFilterDialog.newInstance(feed).show(getChildFragmentManager(), null);
        });
        viewBinding.header.txtvFailure.setOnClickListener(v -> showErrorDetails());
        viewBinding.header.txtvAuthor.setOnLongClickListener(view -> {
            ClipboardUtils.copyText(viewBinding.header.txtvAuthor);
            return true;
        });
        viewBinding.header.txtvTitle.setOnLongClickListener(view -> {
            ClipboardUtils.copyText(viewBinding.header.txtvTitle);
            return true;
        });
    }

    private void showErrorDetails() {
        Maybe.fromCallable(
                () -> {
                    List<DownloadResult> feedDownloadLog = DBReader.getFeedDownloadLog(feedID, 1);
                    if (feedDownloadLog.isEmpty() || feedDownloadLog.get(0).isSuccessful()) {
                        return null;
                    }
                    return feedDownloadLog.get(0);
                })
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    downloadStatus -> DownloadLogDetailsDialog.newInstance(downloadStatus, false)
                            .show(getChildFragmentManager(), DownloadLogDetailsDialog.TAG),
                    error -> error.printStackTrace(),
                    () -> new DownloadLogFragment().show(getChildFragmentManager(), DownloadLogFragment.TAG));
    }

    private void showFeedInfo() {
        if (feed == null) {
            return;
        }
        FeedInfoFragment fragment = FeedInfoFragment.newInstance(feed);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).loadChildFragment(fragment);
        } else {
            getActivity().getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, fragment, "Info")
                    .addToBackStack("Info")
                    .commitAllowingStateLoss();
        }
    }

    private void loadFeedImage() {
        // https://github.com/bumptech/glide/issues/529
        Glide.with(this)
                .load(feed.getImageUrl())
                .apply(new RequestOptions()
                    .placeholder(R.color.light_gray)
                    .error(R.color.light_gray)
                    .fitCenter()
                    .dontAnimate())
                .into(viewBinding.header.imgvCover);
    }

    private void loadItems() {
        if (disposable != null) {
            disposable.dispose();
        }
        disposable = Observable.fromCallable(
                () -> {
                    feed = DBReader.getFeed(feedID, true, 0, page * EPISODES_PER_PAGE);
                    int count = DBReader.getFeedEpisodeCount(feed.getId(), feed.getItemFilter());
                    return new Pair<>(feed, count);
                })
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                    result -> {
                        hasMoreItems = !(page == 1 && feed.getItems().size() < EPISODES_PER_PAGE);
                        swipeActions.setFilter(feed.getItemFilter());
                        refreshHeaderView();
                        viewBinding.header.episodeCount.setText(getResources().getQuantityString(
                                R.plurals.num_episodes, result.second, result.second));
                        viewBinding.progressBar.setVisibility(View.GONE);
                        adapter.setDummyViews(0);
                        adapter.updateItems(feed.getItems());
                        adapter.setTotalNumberOfItems(result.second);
                        updateToolbar();
                        viewBinding.recyclerView.restoreScrollPosition(scrollPosition);
                        scrollPosition = null;
                    }, error -> {
                        feed = null;
                        refreshHeaderView();
                        viewBinding.header.episodeCount.setText(null);
                        adapter.setDummyViews(0);
                        adapter.updateItems(Collections.emptyList());
                        updateToolbar();
                        Log.e(TAG, Log.getStackTraceString(error));
                    });
    }

    private void loadMoreItems() {
        if (disposable != null) {
            disposable.dispose();
        }
        isLoadingMore = true;
        adapter.setDummyViews(1);
        adapter.notifyItemInserted(adapter.getItemCount() - 1);
        disposable = Observable.fromCallable(() -> loadMoreData(page))
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        items -> {
                            if (items.size() < EPISODES_PER_PAGE) {
                                hasMoreItems = false;
                            }
                            feed.getItems().addAll(items);
                            adapter.setDummyViews(0);
                            adapter.updateItems(feed.getItems());
                            if (adapter.shouldSelectLazyLoadedItems()) {
                                adapter.setSelected(feed.getItems().size() - items.size(),
                                        feed.getItems().size(), true);
                            }
                        }, error -> {
                            adapter.setDummyViews(0);
                            adapter.updateItems(Collections.emptyList());
                            Log.e(TAG, Log.getStackTraceString(error));
                        }, () -> {
                            // Make sure to not always load 2 pages at once
                            viewBinding.recyclerView.post(() -> isLoadingMore = false);
                        });
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onKeyUp(KeyEvent event) {
        if (!isAdded() || !isVisible() || !isMenuVisible()) {
            return;
        }
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_T:
                viewBinding.recyclerView.smoothScrollToPosition(0);
                break;
            case KeyEvent.KEYCODE_B:
                viewBinding.recyclerView.smoothScrollToPosition(adapter.getItemCount() - 1);
                break;
            default:
                break;
        }
    }

    static float[] setEpisodeBackground(View row, int position, int count) {
        row.setBackgroundResource(R.drawable.bg_feed_episode);
        InsetDrawable background = (InsetDrawable) row.getBackground().mutate();
        RippleDrawable ripple = (RippleDrawable) background.getDrawable();
        GradientDrawable shape = (GradientDrawable) ripple.findDrawableByLayerId(android.R.id.background);
        float outer = row.getResources().getDimension(R.dimen.feed_episode_outer_radius);
        float inner = row.getResources().getDimension(R.dimen.feed_episode_inner_radius);
        float top = position == 0 ? outer : inner;
        float bottom = position == count - 1 ? outer : inner;
        float[] corners = {top, top, top, top, bottom, bottom, bottom, bottom};
        shape.setCornerRadii(corners);
        return corners;
    }

    private class FeedItemListAdapter extends EpisodeItemListAdapter {
        public FeedItemListAdapter(FragmentActivity mainActivity) {
            super(mainActivity);
        }

        @Override
        protected void beforeBindViewHolder(EpisodeItemViewHolder holder, int pos) {
            holder.coverHolder.setVisibility(View.GONE); // Load it ourselves
            holder.coverHolder.setRadius(getResources().getDimension(R.dimen.feed_episode_corner_radius));
            holder.container.setBackground(null);
            if (holder.swipeDecoration == null) {
                holder.swipeDecoration = new GroupedSwipeDecoration();
            }
            float[] corners = setEpisodeBackground(holder.itemView, pos, getItemCount());
            holder.swipeDecoration.setCornerRadii(corners);
            holder.secondaryActionButton.setBackgroundResource(R.drawable.bg_feed_action);
        }

        @Override
        protected void afterBindViewHolder(EpisodeItemViewHolder holder, int pos) {
            holder.coverHolder.setVisibility(View.VISIBLE);
            new CoverLoader()
                    .withUri(holder.getFeedItem().getImageLocation()) // Ignore "Show episode cover" setting
                    .withFallbackUri(holder.getFeedItem().getFeed().getImageUrl())
                    .withPlaceholderView(holder.placeholder)
                    .withCoverView(holder.cover)
                    .load();
            if (feed.getState() != Feed.STATE_SUBSCRIBED) {
                holder.secondaryActionButton.setVisibility(View.GONE);
            } else {
                FeedMedia media = holder.getFeedItem().getMedia();
                boolean downloading = media != null
                        && DownloadServiceInterface.get().isDownloadingEpisode(media.getDownloadUrl());
                holder.secondaryActionButton.findViewById(R.id.secondaryActionProgress)
                        .setVisibility(downloading ? View.VISIBLE : View.INVISIBLE);
            }
        }

        @Override
        public void onCreateContextMenu(ContextMenu menu, View v, ContextMenu.ContextMenuInfo menuInfo) {
            super.onCreateContextMenu(menu, v, menuInfo);
            if (!inActionMode() && feed.getState() != Feed.STATE_NOT_SUBSCRIBED) {
                menu.findItem(R.id.multi_select).setVisible(true);
            }
            MenuItemUtils.setOnClickListeners(menu, FeedItemlistFragment.this::onContextItemSelected);
        }

        @Override
        protected void onSelectedItemsUpdated() {
            super.onSelectedItemsUpdated();
            FeedItemMenuHandler.onPrepareMenu(viewBinding.floatingSelectMenu.getMenu(), getSelectedItems());
            viewBinding.floatingSelectMenu.updateItemVisibility();
        }
    }
}
