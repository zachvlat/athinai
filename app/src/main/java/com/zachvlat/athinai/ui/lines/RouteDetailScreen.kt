package com.zachvlat.athinai.ui.lines

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.R
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.LoadingContent
import com.zachvlat.athinai.ui.components.SectionHeader
import com.zachvlat.athinai.ui.components.ageLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetailScreen(
    lineCode: String,
    routeCode: String,
    onBack: () -> Unit,
    onStopClick: (stopCode: String) -> Unit,
    vm: RouteDetailViewModel = viewModel(
        key = "route-$routeCode",
        factory = RouteDetailViewModel.factory(lineCode, routeCode),
    ),
) {
    val state = vm.uiState

    DisposableEffect(Unit) {
        vm.startPolling()
        onDispose { vm.stopPolling() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.route?.routeId?.ifEmpty { state.line?.lineId.orEmpty() } ?: state.line?.lineId.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::refreshBuses) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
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
                    headlineContent = { Text(state.route?.descr ?: state.line?.descr.orEmpty()) },
                    supportingContent = {
                        val parts = buildList {
                            state.line?.let { add("${it.lineId} · ${it.descr}") }
                            state.route?.descrEng?.let { add(it) }
                        }
                        Text(parts.joinToString(" · "), maxLines = 2)
                    },
                    leadingContent = {
                        LineBadge(lineId = state.line?.lineId.orEmpty())
                    },
                )
            }

            item { SectionHeader(stringResource(R.string.route_live_buses)) }
            if (state.buses.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.route_no_buses),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.buses, key = { it.vehNo + it.routeCode }) { bus ->
                    ListItem(
                        headlineContent = {
                            Text(stringResource(R.string.route_veh, bus.vehNo))
                        },
                        supportingContent = {
                            val heading = bus.heading?.let {
                                stringResource(R.string.route_heading, it)
                            }.orEmpty()
                            val updated = ageLabel(ageSeconds)
                            Text("$heading · ${stringResource(R.string.route_updated, updated)}")
                        },
                        leadingContent = {
                            Icon(
                                Icons.Default.DirectionsBus,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                    )
                    HorizontalDivider()
                }
            }

            val stops = state.details?.stops.orEmpty()
            item {
                SectionHeader(
                    stringResource(R.string.route_stops) +
                        " · " + stringResource(R.string.route_stop_count, stops.size)
                )
            }
            itemsIndexed(stops, key = { _, stop -> stop.stopCode }) { index, stop ->
                ListItem(
                    headlineContent = { Text(stop.descr) },
                    supportingContent = {
                        val parts = buildList {
                            stop.street?.let { add(it) }
                            add(stringResource(R.string.stop_code, stop.stopCode))
                        }
                        Text(parts.joinToString(" · "))
                    },
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(30.dp),
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = (stop.orderOnRoute ?: index + 1).toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    },
                    trailingContent = if (stop.amea) {
                        {
                            Icon(
                                Icons.AutoMirrored.Default.Accessible,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    } else null,
                    modifier = Modifier.clickable { onStopClick(stop.stopCode) },
                )
                HorizontalDivider()
            }
        }
    }
}
