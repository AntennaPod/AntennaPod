package de.danoeh.antennapod.ui.screen.subscriptions;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.storage.database.NavDrawerData;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.SelectableAdapter;
import de.danoeh.antennapod.ui.common.ThemeUtils;
import de.danoeh.antennapod.ui.screen.feed.FeedItemlistFragment;

import java.lang.ref.WeakReference;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Adapter for subscriptions
 */
public class SubscriptionsRecyclerAdapter extends SelectableAdapter<SubscriptionViewHolder> {
    private final WeakReference<MainActivity> mainActivityRef;
    private List<ListItem> listItems;
    private Map<Long, Integer> feedCounters;
    private int columnCount = 3;

    public SubscriptionsRecyclerAdapter(MainActivity mainActivity) {
        super(mainActivity);
        this.mainActivityRef = new WeakReference<>(mainActivity);
        this.listItems = new ArrayList<>();
        this.feedCounters = Map.of();
        setHasStableIds(true);
    }

    public void setColumnCount(int columnCount) {
        this.columnCount = columnCount;
    }

    public Object getItem(int position) {
        return listItems.get(position).feed;
    }

    @NonNull
    @Override
    public SubscriptionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == R.id.view_type_subscription_section) {
            View itemView = LayoutInflater.from(mainActivityRef.get())
                    .inflate(R.layout.subscription_section_item, parent, false);
            return new SubscriptionViewHolder(itemView, mainActivityRef.get());
        }
        if (viewType == R.id.view_type_subscription_list) {
            View itemView = LayoutInflater.from(mainActivityRef.get())
                    .inflate(R.layout.subscription_list_item, parent, false);
            return new SubscriptionViewHolder(itemView, mainActivityRef.get());
        }
        View itemView = LayoutInflater.from(mainActivityRef.get())
                .inflate(R.layout.subscription_grid_item, parent, false);
        itemView.findViewById(R.id.titleLabel).setVisibility(
                viewType == R.id.view_type_subscription_grid_with_title ? View.VISIBLE : View.GONE);
        return new SubscriptionViewHolder(itemView, mainActivityRef.get());
    }

    @Override
    public void onBindViewHolder(@NonNull SubscriptionViewHolder holder, int position) {
        if (listItems.get(position).isSectionHeader()) {
            bindSection(holder, listItems.get(position).section);
            return;
        }
        Feed feed = listItems.get(position).feed;
        holder.bind(feed, columnCount, feedCounters.containsKey(feed.getId()) ? feedCounters.get(feed.getId()) : 0);
        int cardMargin = 0;
        if (inActionMode()) {
            if (holder.selectIcon != null) {
                holder.selectIcon.setVisibility(View.VISIBLE);
                holder.gradient.setVisibility(View.VISIBLE);
                holder.itemView.setSelected(isSelected(position));
                holder.selectIcon.setImageResource(isSelected(position)
                        ? R.drawable.circle_checked : R.drawable.circle_unchecked);
                cardMargin = isSelected(position) ? (int) convertDpToPixel(
                        holder.itemView.getContext(), 12f) : 0;
                holder.count.setVisibility(View.GONE);
            } else {
                holder.itemView.setSelected(isSelected(position));
                holder.itemView.setBackgroundResource(android.R.color.transparent);
                if (isSelected(position)) {
                    holder.itemView.setBackgroundColor(0x88000000
                            + (0xffffff & ThemeUtils.getColorFromAttr(mainActivityRef.get(), R.attr.colorAccent)));
                }
            }
        } else {
            holder.itemView.setSelected(false);
            holder.itemView.setBackgroundResource(android.R.color.transparent);
            if (holder.selectIcon != null) {
                holder.selectIcon.setVisibility(View.GONE);
                holder.gradient.setVisibility(View.GONE);
            }
        }
        animateCardMargin(holder, cardMargin);

        holder.itemView.setOnLongClickListener(v -> {
            if (!inActionMode()) {
                startSelectMode(holder.getBindingAdapterPosition());
                return true;
            }
            return false;
        });
        holder.itemView.setOnClickListener(v -> {
            if (inActionMode()) {
                toggleSelection(holder.getBindingAdapterPosition());
            } else {
                Fragment fragment = FeedItemlistFragment.newInstance(feed.getId());
                mainActivityRef.get().loadChildFragment(fragment);
            }
        });
    }

    private void bindSection(@NonNull SubscriptionViewHolder holder, NavDrawerData.TagItem section) {
        if (FeedPreferences.TAG_UNTAGGED.equals(section.getTitle())) {
            holder.title.setText(R.string.tag_untagged);
        } else {
            holder.title.setText(section.getTitle());
        }
        if (section.getCounter() > 0 && !section.isOpen()) {
            holder.count.setText(NumberFormat.getInstance().format(section.getCounter()));
            holder.count.setVisibility(View.VISIBLE);
        } else {
            holder.count.setVisibility(View.GONE);
        }
        holder.expandIcon.setRotation(section.isOpen() ? 180 : 0);
        holder.itemView.setOnLongClickListener(null);
        holder.itemView.setOnClickListener(v -> {
            if (!inActionMode()) {
                onSectionClick(section);
            }
        });
    }

    protected void onSectionClick(NavDrawerData.TagItem section) {
    }

    @Override
    public void setSelected(int pos, boolean selected) {
        if (!listItems.get(pos).isSectionHeader()) {
            super.setSelected(pos, selected);
        }
    }

    @Override
    protected int getSelectableItemCount() {
        int count = 0;
        for (ListItem item : listItems) {
            if (!item.isSectionHeader()) {
                count++;
            }
        }
        return count;
    }

    @Override
    protected void toggleSelection(int pos) {
        setSelected(pos, !isSelected(pos));
        notifyItemChanged(pos, Boolean.TRUE);
        if (getSelectedCount() == 0) {
            endSelectMode();
        }
    }

    @Override
    public void onBindViewHolder(@NonNull SubscriptionViewHolder holder, int position,
                                 @NonNull List<Object> payloads) {
        if (payloads.isEmpty() || holder.selectIcon == null) {
            super.onBindViewHolder(holder, position, payloads);
            return;
        }
        holder.itemView.setSelected(isSelected(position));
        holder.selectIcon.setImageResource(isSelected(position)
                ? R.drawable.circle_checked : R.drawable.circle_unchecked);
        int targetMargin = isSelected(position)
                ? (int) convertDpToPixel(holder.itemView.getContext(), 12f) : 0;
        animateCardMargin(holder, targetMargin);
    }

    private void animateCardMargin(@NonNull SubscriptionViewHolder holder, int targetMargin) {
        if (holder.selectIcon == null) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) holder.card.getLayoutParams();
        int startMargin = params.leftMargin;
        if (startMargin == targetMargin) {
            return;
        }
        ValueAnimator animator = ValueAnimator.ofInt(startMargin, targetMargin);
        animator.setDuration(100);
        animator.addUpdateListener(a -> {
            int margin = (int) a.getAnimatedValue();
            params.leftMargin = margin;
            params.topMargin = margin;
            params.rightMargin = margin;
            params.bottomMargin = margin;
            holder.card.setLayoutParams(params);
        });
        animator.start();
    }

    @Override
    public int getItemCount() {
        return listItems.size();
    }

    @Override
    public long getItemId(int position) {
        if (position >= listItems.size()) {
            return RecyclerView.NO_ID; // Dummy views
        }
        return listItems.get(position).getId();
    }

    public List<Feed> getSelectedItems() {
        List<Feed> items = new ArrayList<>();
        for (int i = 0; i < getItemCount(); i++) {
            if (isSelected(i) && !items.contains(listItems.get(i).feed)) {
                items.add(listItems.get(i).feed);
            }
        }
        return items;
    }

    public void setItems(List<Feed> listItems, List<NavDrawerData.TagItem> sections,
                         Map<Long, Integer> feedCounters) {
        this.listItems = new ArrayList<>();
        if (sections.isEmpty()) {
            for (Feed feed : listItems) {
                this.listItems.add(new ListItem(feed, null));
            }
        }
        for (NavDrawerData.TagItem section : sections) {
            this.listItems.add(new ListItem(null, section));
            if (section.isOpen()) {
                for (Feed feed : section.getFeeds()) {
                    this.listItems.add(new ListItem(feed, section));
                }
            }
        }
        this.feedCounters = feedCounters;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (listItems.get(position).isSectionHeader()) {
            return R.id.view_type_subscription_section;
        } else if (columnCount == 1) {
            return R.id.view_type_subscription_list;
        } else if (UserPreferences.shouldShowSubscriptionTitle()) {
            return R.id.view_type_subscription_grid_with_title;
        } else {
            return R.id.view_type_subscription_grid_without_title;
        }
    }

    public static float convertDpToPixel(Context context, float dp) {
        return dp * context.getResources().getDisplayMetrics().density;
    }

    // SelectableAdapter only knows how to select within one adapter, so all sections are flattened
    // into a single list of rows. If that ever changes, one adapter per section would be cleaner.
    private static class ListItem {
        final Feed feed;
        final NavDrawerData.TagItem section;

        ListItem(Feed feed, NavDrawerData.TagItem section) {
            this.feed = feed;
            this.section = section;
        }

        boolean isSectionHeader() {
            return feed == null;
        }

        long getId() {
            if (section == null) {
                return feed.getId();
            }
            return section.getId() + (isSectionHeader() ? 0 : feed.getId());
        }
    }

    public static class GridDividerItemDecorator extends RecyclerView.ItemDecoration {
        @Override
        public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
            super.onDraw(c, parent, state);
        }

        @Override
        public void getItemOffsets(@NonNull Rect outRect,
                                   @NonNull View view,
                                   @NonNull RecyclerView parent,
                                   @NonNull RecyclerView.State state) {
            super.getItemOffsets(outRect, view, parent, state);
            Context context = parent.getContext();
            int insetOffset = (int) convertDpToPixel(context, 1f);
            outRect.set(insetOffset, insetOffset, insetOffset, insetOffset);
        }
    }
}
