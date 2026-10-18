package com.zachvlat.athinai.ui.lines

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.R
import com.zachvlat.athinai.ui.components.EmptyContent
import com.zachvlat.athinai.ui.components.ErrorContent
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.LoadingContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinesScreen(
    onLineClick: (String) -> Unit,
    vm: LinesViewModel = viewModel(factory = LinesViewModel.Factory),
) {
    val lines by vm.lines.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val query = vm.query

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.lines_title)) }) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.lines_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                },
                singleLine = true,
            )

            val allLines = lines
            when {
                allLines == null -> LoadingContent()
                allLines.isEmpty() -> ErrorContent(onRetry = vm::load)
                else -> {
                    val results = remember(allLines, query) { searchLines(allLines, query) }
                    if (results.isEmpty()) {
                        EmptyContent(stringResource(R.string.lines_no_results))
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(results, key = { it.lineCode }) { line ->
                                ListItem(
                                    headlineContent = {
                                        Text(line.descr, maxLines = 2)
                                    },
                                    supportingContent = line.descrEng?.let {
                                        { Text(it, maxLines = 1) }
                                    },
                                    leadingContent = {
                                        LineBadge(lineId = line.lineId)
                                    },
                                    trailingContent = {
                                        IconButton(
                                            onClick = { vm.toggleFavorite(line.lineCode) },
                                        ) {
                                            val fav = line.lineCode in favorites
                                            Icon(
                                                if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = stringResource(R.string.line_favorite),
                                                tint = if (fav) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    modifier = Modifier.clickable { onLineClick(line.lineCode) },
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}
