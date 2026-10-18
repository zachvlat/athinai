package com.zachvlat.athinai.ui.lines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.data.Line
import com.zachvlat.athinai.data.OasaRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Sorts lines by their displayed number, numerically when possible
 * ("21" < "203" < "811" < "B1"), then alphabetically.
 */
val NaturalLineOrdering = compareBy<Line>(
    { line -> line.lineId.filter { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE },
    { it.lineId },
    { it.descr },
)

fun searchLines(lines: List<Line>, rawQuery: String): List<Line> {
    val query = rawQuery.trim().lowercase()
    val filtered = if (query.isEmpty()) lines else lines.filter { line ->
        line.lineId.lowercase().startsWith(query) ||
            line.lineCode.startsWith(query) ||
            line.descr.lowercase().contains(query) ||
            line.descrEng?.lowercase()?.contains(query) == true
    }
    return filtered.sortedWith(NaturalLineOrdering)
}

class LinesViewModel(private val repository: OasaRepository) : ViewModel() {

    val lines: StateFlow<List<Line>?> = repository.lines
    val favorites: StateFlow<Set<String>> = repository.favoriteLines

    var query by mutableStateOf("")
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { repository.ensureLines() }
    }

    fun onQueryChange(value: String) {
        query = value
    }

    fun toggleFavorite(lineCode: String) {
        repository.toggleFavoriteLine(lineCode)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                LinesViewModel(app.repository)
            }
        }
    }
}
