package de.danoeh.antennapod.wearos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModelProvider
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import de.danoeh.antennapod.model.feed.Feed
import de.danoeh.antennapod.model.feed.FeedItem
import de.danoeh.antennapod.ui.common.DateFormatter
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.ui.notifications.R as NotificationsR
import de.danoeh.antennapod.wearos.composable.ListItem

class EpisodeActionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val episode = IntentCompat.getSerializableExtra(intent, EXTRA_EPISODE, FeedItem::class.java) ?: run {
            finish()
            return
        }
        episode.feed = IntentCompat.getSerializableExtra(intent, EXTRA_FEED, Feed::class.java)
        val viewModel = ViewModelProvider(this, EpisodeActionsViewModel.factory(episode))
            .get(EpisodeActionsViewModel::class.java)

        setContent {
            MaterialTheme(colorScheme = dynamicColorScheme(this) ?: MaterialTheme.colorScheme) {
                val uiState by viewModel.uiState.collectAsState()
                EpisodeActionsScreen(
                    uiState = uiState,
                    onOpenOnPhone = { viewModel.openOnPhone() },
                    onNextPlaybackSpeed = { viewModel.nextPlaybackSpeed() },
                    onSkipEpisode = { viewModel.skipEpisode() },
                    onDownloadToWatch = { viewModel.downloadToWatch() },
                    onDeleteFromWatch = { viewModel.deleteFromWatch() }
                )
            }
        }
    }

    companion object {
        const val EXTRA_EPISODE = "episode"
        const val EXTRA_FEED = "feed"
    }
}

@Composable
fun EpisodeActionsScreen(
    uiState: EpisodeActionsUiState,
    onOpenOnPhone: () -> Unit,
    onNextPlaybackSpeed: () -> Unit,
    onSkipEpisode: () -> Unit,
    onDownloadToWatch: () -> Unit,
    onDeleteFromWatch: () -> Unit
) {
    val item = uiState.item
    val scrollState = rememberScalingLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = scrollState,
            contentPadding = PaddingValues(start = 8.dp, top = 40.dp, end = 8.dp, bottom = 64.dp),
            autoCentering = null
        ) {
            item {
                Text(
                    text = DateFormatter.formatAbbrev(LocalContext.current, item.getPubDate()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            item {
                Text(
                    text = item.feed?.title ?: "",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            item {
                Text(
                    text = item.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (uiState.isCurrentEpisode) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilledTonalButton(onClick = onNextPlaybackSpeed, modifier = Modifier.weight(1f)) {
                            Icon(
                                painter = painterResource(NotificationsR.drawable.ic_notification_playback_speed),
                                contentDescription = stringResource(CommonR.string.playback_speed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .size(24.dp)
                            )
                        }
                        FilledTonalButton(onClick = onSkipEpisode, modifier = Modifier.weight(1f)) {
                            Icon(
                                painter = painterResource(CommonR.drawable.ic_skip_24dp),
                                contentDescription = stringResource(CommonR.string.skip_episode_label),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .size(24.dp)
                            )
                        }
                    }
                }
            }
            item {
                ListItem(
                    text = stringResource(CommonR.string.wearos_open_on_phone),
                    iconRes = CommonR.drawable.ic_phone_black,
                    onClick = onOpenOnPhone
                )
            }
            if (uiState.download != null || item.media?.downloadUrl != null) {
                item {
                    when {
                        uiState.download == null -> ListItem(
                            text = stringResource(CommonR.string.wearos_download_to_watch),
                            iconRes = R.drawable.ic_watch_download,
                            onClick = onDownloadToWatch
                        )
                        uiState.download.progress != null -> ListItem(
                            text = stringResource(CommonR.string.cancel_download_label),
                            iconRes = R.drawable.ic_watch_download,
                            progress = uiState.download.progress,
                            onClick = onDeleteFromWatch
                        )
                        else -> ListItem(
                            text = stringResource(CommonR.string.wearos_delete_from_watch),
                            iconRes = CommonR.drawable.ic_delete,
                            onClick = onDeleteFromWatch
                        )
                    }
                }
            }
        }
        ScrollIndicator(state = scrollState, modifier = Modifier.align(Alignment.CenterEnd))
    }
}
