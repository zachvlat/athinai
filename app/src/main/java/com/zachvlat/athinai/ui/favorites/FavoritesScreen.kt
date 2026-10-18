package com.zachvlat.athinai.ui.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.R
import com.zachvlat.athinai.ui.components.EmptyContent
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onLineClick: (String) -> Unit,
    onStopClick: (String) -> Unit,
    vm: FavoritesViewModel = viewModel(factory = FavoritesViewModel.Factory),
) {
    val lines by vm.favoriteLines.collectAsStateWithLifecycle()
    val stops by vm.favoriteStops.collectAsStateWithLifecycle()
    val isEmpty = lines.isEmpty() && stops.isEmpty()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.favorites_title)) }) },
    ) { padding ->
        if (isEmpty) {
            EmptyContent(
                message = stringResource(R.string.empty_favorites),
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
        ) {
            if (lines.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.favorites_lines)) }
                items(lines, key = { "line-" + it.lineCode }) { line ->
                    ListItem(
                        headlineContent = { Text(line.descr, maxLines = 2) },
                        supportingContent = line.descrEng?.let {
                            { Text(it, maxLines = 1) }
                        },
                        leadingContent = { LineBadge(lineId = line.lineId) },
                        trailingContent = {
                            IconButton(onClick = { vm.removeLine(line.lineCode) }) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        modifier = Modifier.clickable { onLineClick(line.lineCode) },
                    )
                    HorizontalDivider()
                }
            }
            if (stops.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.favorites_stops)) }
                items(stops, key = { "stop-" + it.stopCode }) { stop ->
                    ListItem(
                        headlineContent = { Text(stop.descr, maxLines = 2) },
                        supportingContent = {
                            val parts = buildList {
                                stop.street?.let { add(it) }
                                add(stringResource(R.string.stop_code, stop.stopCode))
                            }
                            Text(parts.joinToString(" · "), maxLines = 1)
                        },
                        trailingContent = {
                            IconButton(onClick = { vm.removeStop(stop.stopCode) }) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        modifier = Modifier.clickable { onStopClick(stop.stopCode) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
