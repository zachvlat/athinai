package com.zachvlat.athinai.ui.lines

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.R
import com.zachvlat.athinai.data.Departure
import com.zachvlat.athinai.ui.components.ErrorContent
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.LoadingContent
import com.zachvlat.athinai.ui.components.SectionHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LineDetailScreen(
    lineCode: String,
    onBack: () -> Unit,
    onRouteClick: (routeCode: String) -> Unit,
    onTrackOnMap: () -> Unit,
    vm: LineDetailViewModel = viewModel(
        key = "line-$lineCode",
        factory = LineDetailViewModel.factory(lineCode),
    ),
) {
    val state = vm.uiState
    val favorites by vm.favoriteLines.collectAsStateWithLifecycle()
    val tracked = lineCode in favorites
    val todayName = remember {
        SimpleDateFormat("EEEE", Locale.getDefault()).format(Date())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.line?.lineId ?: stringResource(R.string.nav_lines)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::toggleFavorite) {
                        Icon(
                            if (tracked) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = stringResource(R.string.line_favorite),
                            tint = if (tracked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingContent(Modifier.padding(padding))
            state.line == null -> ErrorContent(
                onRetry = vm::load,
                modifier = Modifier.padding(padding),
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding,
            ) {
                item {
                    ListItem(
                        headlineContent = { Text(state.line.descr) },
                        supportingContent = state.line.descrEng?.let {
                            { Text(it) }
                        },
                        leadingContent = { LineBadge(lineId = state.line.lineId) },
                    )
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = {
                            if (!tracked) vm.toggleFavorite()
                            onTrackOnMap()
                        }) {
                            Icon(Icons.Default.Map, contentDescription = null)
                            Text(
                                stringResource(R.string.line_track_on_map),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        if (tracked) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        }
                    }
                }

                item { SectionHeader(stringResource(R.string.line_routes)) }
                if (state.routes.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.state_empty),
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.routes, key = { it.routeCode }) { route ->
                    ListItem(
                        headlineContent = { Text(route.descr) },
                        supportingContent = {
                            val parts = buildList {
                                if (route.routeId.isNotEmpty()) add(route.routeId)
                                route.descrEng?.let { add(it) }
                            }
                            Text(parts.joinToString(" · "), maxLines = 2)
                        },
                        trailingContent = {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (route.active) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    stringResource(
                                        if (route.active) R.string.line_active else R.string.line_inactive
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        },
                        modifier = Modifier.clickable { onRouteClick(route.routeCode) },
                    )
                }

                item { SectionHeader(stringResource(R.string.line_schedule)) }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.selectedDayCode == null,
                            onClick = { vm.selectDay(null) },
                            label = {
                                Text(stringResource(R.string.line_schedule_today_fmt, todayName))
                            },
                        )
                        state.days.forEach { day ->
                            FilterChip(
                                selected = state.selectedDayCode == day.sdcCode,
                                onClick = { vm.selectDay(day.sdcCode) },
                                label = { Text(day.descr, maxLines = 1) },
                            )
                        }
                    }
                }
                if (state.scheduleLoading) {
                    item {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    val schedule = state.schedule
                    if (schedule == null) {
                        item {
                            Text(
                                stringResource(R.string.line_no_departures),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        item {
                            DeparturesBlock(
                                label = stringResource(R.string.line_departures_out),
                                departures = schedule.go,
                            )
                        }
                        item {
                            DeparturesBlock(
                                label = stringResource(R.string.line_departures_back),
                                departures = schedule.come,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeparturesBlock(label: String, departures: List<Departure>) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleSmall,
        )
        if (departures.isEmpty()) {
            Text(
                text = stringResource(R.string.line_no_departures),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                departures.sortedBy { it.time }.forEach { departure ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = if (departure.note != null) "${departure.time} *" else departure.time,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            departures.mapNotNull { it.note }.distinct().forEach { note ->
                Text(
                    text = "* $note",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}
