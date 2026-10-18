package com.zachvlat.athinai.ui.stops

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.R
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.LoadingContent
import com.zachvlat.athinai.ui.components.SectionHeader
import com.zachvlat.athinai.ui.components.ageLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopDetailScreen(
    stopCode: String,
    onBack: () -> Unit,
    onRouteClick: (lineCode: String, routeCode: String) -> Unit,
    vm: StopDetailViewModel = viewModel(
        key = "stop-$stopCode",
        factory = StopDetailViewModel.factory(stopCode),
    ),
) {
    val state = vm.uiState
    val favorites by vm.favoriteStops.collectAsStateWithLifecycle()
    val favorite = stopCode in favorites

    DisposableEffect(Unit) {
        vm.startPolling()
        onDispose { vm.stopPolling() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.stop?.descr ?: stringResource(R.string.nav_stops),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::refreshArrivals) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                        )
                    }
                    IconButton(onClick = vm::toggleFavorite) {
                        Icon(
                            if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = stringResource(R.string.stop_favorite),
                            tint = if (favorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            LoadingContent(Modifier.padding(padding))
            return@Scaffold
        }

        val ageSeconds = state.lastUpdatedMs?.let {
            (System.currentTimeMillis() - it) / 1000
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
        ) {
            item {
                ListItem(
                    headlineContent = { Text(state.stop?.descr.orEmpty()) },
                    supportingContent = {
                        val parts = buildList {
                            state.stop?.street?.let { add(it) }
                            add(stringResource(R.string.stop_code, stopCode))
                        }
                        Text(parts.joinToString(" · "))
                    },
                    trailingContent = if (state.stop?.amea == true) {
                        {
                            Icon(
                                Icons.AutoMirrored.Default.Accessible,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    } else null,
                )
            }

            item {
                SectionHeader(
                    stringResource(R.string.stop_arrivals) +
                        (ageSeconds?.let { " · " + stringResource(R.string.route_updated, ageLabel(it)) }
                            .orEmpty())
                )
            }
            if (state.arrivals.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.stop_no_arrivals),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.arrivals, key = { it.arrival.routeCode + it.arrival.vehNo }) { row ->
                    ListItem(
                        headlineContent = {
                            Text(row.route?.descr ?: "Route ${row.arrival.routeCode}")
                        },
                        supportingContent = row.arrival.vehNo?.let {
                            { Text(stringResource(R.string.stop_eta, it)) }
                        },
                        leadingContent = {
                            LineBadge(lineId = row.route?.lineId ?: "—")
                        },
                        trailingContent = {
                            val minutes = row.arrival.minutes?.toIntOrNull()
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (minutes != null && minutes <= 5)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = if (row.arrival.minutes.isNullOrBlank()) "—"
                                    else stringResource(
                                        R.string.stop_in_minutes,
                                        row.arrival.minutes,
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }

            item { SectionHeader(stringResource(R.string.stop_routes)) }
            items(state.routes, key = { it.routeCode }) { route ->
                ListItem(
                    headlineContent = { Text(route.descr) },
                    supportingContent = route.descrEng?.let {
                        { Text(it, maxLines = 1) }
                    },
                    leadingContent = { LineBadge(lineId = route.lineId) },
                    modifier = Modifier
                        .clickable { onRouteClick(route.lineCode, route.routeCode) },
                )
                HorizontalDivider()
            }
        }
    }
}
