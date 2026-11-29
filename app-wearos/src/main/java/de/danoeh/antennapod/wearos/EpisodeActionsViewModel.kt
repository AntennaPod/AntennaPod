package de.danoeh.antennapod.wearos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.danoeh.antennapod.model.feed.FeedItem
import de.danoeh.antennapod.net.sync.wearinterface.WearDataPaths
import de.danoeh.antennapod.wearos.sync.WearMessageSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class EpisodeActionsUiState(val item: FeedItem)

class EpisodeActionsViewModel(application: Application, private val episode: FeedItem) :
    AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(EpisodeActionsUiState(item = episode))
    val uiState: StateFlow<EpisodeActionsUiState> = _uiState

    fun openOnPhone() {
        viewModelScope.launch(Dispatchers.IO) {
            WearMessageSender.send(getApplication(), WearDataPaths.openOnPhonePath(episode.id))
        }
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
