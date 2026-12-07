package de.danoeh.antennapod.wearos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.danoeh.antennapod.model.feed.FeedItem
import de.danoeh.antennapod.net.sync.wearinterface.WearDataPaths
import de.danoeh.antennapod.wearos.sync.WearDataRepository
import de.danoeh.antennapod.wearos.sync.WearMessageSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EpisodeActionsUiState(val item: FeedItem, val isCurrentEpisode: Boolean = false)

class EpisodeActionsViewModel(application: Application, private val episode: FeedItem) :
    AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(EpisodeActionsUiState(item = episode))
    val uiState: StateFlow<EpisodeActionsUiState> = _uiState

    init {
        viewModelScope.launch {
            WearDataRepository.nowPlaying.collect { nowPlaying ->
                _uiState.update { it.copy(isCurrentEpisode = nowPlaying?.item?.id == episode.id) }
            }
        }
    }

    fun openOnPhone() {
        viewModelScope.launch(Dispatchers.IO) {
            WearMessageSender.send(getApplication(), WearDataPaths.openOnPhonePath(episode.id))
        }
    }

    fun nextPlaybackSpeed() {
        viewModelScope.launch(Dispatchers.IO) {
            WearMessageSender.send(getApplication(), WearDataPaths.NEXT_PLAYBACK_SPEED)
        }
    }

    fun skipEpisode() {
        viewModelScope.launch(Dispatchers.IO) { WearMessageSender.send(getApplication(), WearDataPaths.SKIP_EPISODE) }
    }

    companion object {
        fun factory(episode: FeedItem): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EpisodeActionsViewModel(
                    checkNotNull(get(ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY)),
                    episode
                )
            }
        }
    }
}
