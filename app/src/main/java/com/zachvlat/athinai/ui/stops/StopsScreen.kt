package com.zachvlat.athinai.ui.stops

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.R
import com.zachvlat.athinai.ui.components.EmptyContent
import com.zachvlat.athinai.ui.components.ErrorContent
import com.zachvlat.athinai.ui.components.LoadingContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopsScreen(
    onStopClick: (stopCode: String) -> Unit,
    vm: StopsViewModel = viewModel(factory = StopsViewModel.Factory),
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as AthinaiApp }
    var granted by remember {
        mutableStateOf(app.locationProvider.hasPermission(context))
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        granted = results.values.any { it }
        if (granted) vm.refresh()
    }

    LaunchedEffect(Unit) {
        if (granted) vm.refresh()
    }

    val state = vm.uiState

    fun requestPermission() {
        launcher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stops_title)) },
                actions = {
                    IconButton(onClick = {
                        if (granted) vm.refresh() else requestPermission()
                    }) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!granted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.stops_permission_rationale),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(
                            modifier = Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(onClick = ::requestPermission) {
                                Icon(Icons.Default.LocationSearching, contentDescription = null)
                                Text(
                                    stringResource(R.string.stops_grant),
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                            TextButton(onClick = { vm.loadFallback() }) {
                                Text(stringResource(R.string.stops_no_location))
                            }
                        }
                    }
                }
            }

            when {
                state.loading && state.stops.isEmpty() -> LoadingContent()
                state.error -> ErrorContent(onRetry = { if (granted) vm.refresh() else vm.loadFallback() })
                state.stops.isEmpty() && state.usingFallback ->
                    EmptyContent(stringResource(R.string.stops_empty))

                else -> LazyColumn(Modifier.fillMaxSize()) {
                    if (state.usingFallback) {
                        item {
                            Text(
                                text = stringResource(R.string.stops_no_location),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(state.stops, key = { it.stop.stopCode }) { nearby ->
                        val meters = nearby.distanceMeters
                        ListItem(
                            headlineContent = { Text(nearby.stop.descr) },
                            supportingContent = {
                                val parts = buildList {
                                    nearby.stop.street?.let { add(it) }
                                    add(stringResource(R.string.stop_code, nearby.stop.stopCode))
                                }
                                Text(parts.joinToString(" · "))
                            },
                            trailingContent = {
                                Text(
                                    text = if (meters < 1000) {
                                        stringResource(R.string.stops_distance, meters.toInt())
                                    } else {
                                        stringResource(
                                            R.string.stops_distance_km,
                                            meters / 1000f,
                                        )
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                            modifier = Modifier.clickable { onStopClick(nearby.stop.stopCode) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
