package com.zachvlat.athinai.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.data.Line
import com.zachvlat.athinai.data.OasaRepository
import com.zachvlat.athinai.data.Stop
import com.zachvlat.athinai.ui.lines.NaturalLineOrdering
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModel(private val repository: OasaRepository) : ViewModel() {

    init {
        viewModelScope.launch { repository.ensureLines() }
    }

    val favoriteLines: StateFlow<List<Line>> =
        combine(repository.favoriteLines, repository.lines) { favoriteCodes, lines ->
            lines.orEmpty()
                .filter { it.lineCode in favoriteCodes }
                .sortedWith(NaturalLineOrdering)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteStops: StateFlow<List<Stop>> = repository.favoriteStops
        .flatMapLatest { codes ->
            flow { emit(codes.mapNotNull { code -> repository.stopInfo(code) }) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun removeLine(lineCode: String) {
        repository.toggleFavoriteLine(lineCode)
    }

    fun removeStop(stopCode: String) {
        repository.toggleFavoriteStop(stopCode)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                FavoritesViewModel(app.repository)
            }
        }
    }
}
