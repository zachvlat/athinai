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
import com.zachvlat.athinai.data.Route
import com.zachvlat.athinai.data.Schedule
import com.zachvlat.athinai.data.ScheduleDay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LineDetailUiState(
    val loading: Boolean = true,
    val line: Line? = null,
    val routes: List<Route> = emptyList(),
    val days: List<ScheduleDay> = emptyList(),
    /** null = today (the API resolves the day type itself). */
    val selectedDayCode: String? = null,
    val schedule: Schedule? = null,
    val scheduleLoading: Boolean = false,
)

class LineDetailViewModel(
    private val repository: OasaRepository,
    private val lineCode: String,
) : ViewModel() {

    var uiState by mutableStateOf(LineDetailUiState())
        private set

    val favoriteLines: StateFlow<Set<String>> = repository.favoriteLines

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            uiState = LineDetailUiState(loading = true)
            val line = repository.lineByCode(lineCode)
                ?: repository.ensureLines().firstOrNull { it.lineCode == lineCode }
            val routes = repository.routes(lineCode)
            val days = repository.scheduleDays(lineCode)
            uiState = uiState.copy(
                loading = false,
                line = line,
                routes = routes,
                days = days,
            )
            loadSchedule(uiState.selectedDayCode)
        }
    }

    fun selectDay(sdcCode: String?) {
        if (uiState.selectedDayCode == sdcCode && uiState.schedule != null) return
        uiState = uiState.copy(selectedDayCode = sdcCode)
        viewModelScope.launch { loadSchedule(sdcCode) }
    }

    private suspend fun loadSchedule(sdcCode: String?) {
        uiState = uiState.copy(scheduleLoading = true)
        val schedule = if (sdcCode == null) {
            repository.todaySchedule(lineCode)
        } else {
            repository.scheduleForDay(lineCode, sdcCode)
        }
        uiState = uiState.copy(schedule = schedule, scheduleLoading = false)
    }

    fun toggleFavorite() {
        repository.toggleFavoriteLine(lineCode)
    }

    companion object {
        fun factory(lineCode: String) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                LineDetailViewModel(app.repository, lineCode)
            }
        }
    }
}
