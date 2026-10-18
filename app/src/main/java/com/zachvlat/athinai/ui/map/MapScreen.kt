package com.zachvlat.athinai.ui.map

import android.Manifest
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.R
import com.zachvlat.athinai.data.GeoTime
import com.zachvlat.athinai.data.Stop
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.LineColors
import com.zachvlat.athinai.ui.components.SectionHeader
import com.zachvlat.athinai.ui.components.ageLabel
import com.zachvlat.athinai.ui.lines.searchLines
import com.zachvlat.athinai.ui.stops.ArrivalRow
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    onOpenStop: (stopCode: String) -> Unit,
    onOpenLine: (lineCode: String) -> Unit,
    vm: MapViewModel = viewModel(factory = MapViewModel.Factory),
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as AthinaiApp }
    val state = vm.uiState
    val lifecycleOwner = LocalLifecycleOwner.current
    val densityPx = LocalDensity.current.density
    val stopIcon = remember(context) {
        ContextCompat.getDrawable(context, R.drawable.ic_stop_marker)
    }

    val routesFolder = remember { FolderOverlay() }
    val stopsFolder = remember { FolderOverlay() }
    val busesFolder = remember { FolderOverlay() }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 9.0
            maxZoomLevel = 19.0
            isTilesScaledToDpi = true
            controller.setZoom(vm.cameraZoom)
            controller.setCenter(vm.camera)
        }
    }
    val myLocationOverlay = remember {
        MyLocationNewOverlay(GpsMyLocationProvider(context), mapView)
    }

    DisposableEffect(mapView, routesFolder, stopsFolder, busesFolder, myLocationOverlay) {
        mapView.overlays.add(routesFolder)
        mapView.overlays.add(stopsFolder)
        mapView.overlays.add(busesFolder)
        mapView.overlays.add(myLocationOverlay)
        onDispose { mapView.onDetach() }
    }

    // osmdroid view lifecycle + live polling tied to screen visibility.
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    vm.startPolling()
                    if (app.locationProvider.hasPermission(context)) {
                        myLocationOverlay.enableMyLocation()
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    vm.camera = mapView.mapCenter as GeoPoint
                    vm.cameraZoom = mapView.zoomLevelDouble
                    myLocationOverlay.disableMyLocation()
                    mapView.onPause()
                    vm.stopPolling()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.stopPolling()
        }
    }

    var locationGranted by remember {
        mutableStateOf(app.locationProvider.hasPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        locationGranted = results.values.any { it }
        if (locationGranted) myLocationOverlay.enableMyLocation()
    }

    // Route polylines.
    LaunchedEffect(state.shapes, state.showRoutes) {
        routesFolder.clearAll()
        if (state.showRoutes) {
            state.shapes.forEach { shape ->
                val color = LineColors.forIndex(shape.lineIndex).copy(alpha = 0.75f)
                routesFolder.add(
                    Polyline().apply {
                        setPoints(shape.path.map { GeoPoint(it.lat, it.lng) })
                        outlinePaint.color = color.toArgb()
                        outlinePaint.strokeWidth = 4.5f * densityPx
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                    }
                )
            }
        }
        mapView.invalidate()
    }

    // Stop markers.
    LaunchedEffect(state.shapes, state.showStops) {
        stopsFolder.clearAll()
        if (state.showStops) {
            val seen = HashSet<String>()
            state.shapes.forEach { shape ->
                shape.stops.forEach { stop ->
                    if (!seen.add(stop.stopCode)) return@forEach
                    stopsFolder.add(
                        Marker(mapView).apply {
                            position = GeoPoint(stop.lat, stop.lng)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = stopIcon
                            title = stop.descr
                            subDescription = stop.street
                            setOnMarkerClickListener { _, _ ->
                                vm.selectStop(stop)
                                true
                            }
                        }
                    )
                }
            }
        }
        mapView.invalidate()
    }

    // Bus markers.
    LaunchedEffect(state.buses, state.shapes) {
        busesFolder.clearAll()
        state.buses.forEach { tracked ->
            val color = LineColors.forIndex(
                state.shapes.firstOrNull { it.routeCode == tracked.bus.routeCode }?.lineIndex ?: 0
            )
            val label = tracked.line?.lineId ?: "?"
            val info = createBusIcon(context, label, color, tracked.bus.heading)
            busesFolder.add(
                Marker(mapView).apply {
                    position = GeoPoint(tracked.bus.lat, tracked.bus.lng)
                    icon = info.drawable
                    setAnchor(Marker.ANCHOR_CENTER, info.anchorY)
                    title = context.getString(R.string.map_bus_title, label)
                    subDescription = context.getString(
                        R.string.map_bus_vehicle,
                        tracked.bus.vehNo,
                        tracked.bus.fixTime.orEmpty(),
                    )
                    setOnMarkerClickListener { _, _ ->
                        vm.selectBus(tracked)
                        true
                    }
                }
            )
        }
        mapView.invalidate()
    }

    // Fit the camera to the tracked lines (on first data and on demand).
    val fitPadding = with(LocalDensity.current) { 56.dp.toPx().toInt() }
    LaunchedEffect(state.fitSignal) {
        if (state.fitSignal > 0) {
            val points = state.shapes.flatMap { it.path }.map { GeoPoint(it.lat, it.lng) }
            if (points.isNotEmpty()) {
                mapView.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, fitPadding)
            }
        }
    }

    var showPicker by remember { mutableStateOf(false) }
    var pickerQuery by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Tracked lines + status pill.
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
            shadowElevation = 4.dp,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.map_tracked_lines),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.trackedLines, key = { it.lineCode }) { line ->
                            FilterChip(
                                selected = true,
                                onClick = { onOpenLine(line.lineCode) },
                                label = { Text(line.lineId) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { vm.untrackLine(line.lineCode) },
                                        modifier = Modifier.size(18.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_remove),
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                },
                            )
                        }
                    }
                    IconButton(onClick = { showPicker = true }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.map_add_line),
                        )
                    }
                }
                val age = state.lastUpdatedMs?.let { (System.currentTimeMillis() - it) / 1000 }
                val updated = age?.let { " · " + stringResource(R.string.map_updated_at, ageLabel(it)) }
                    .orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.map_buses_live,
                            state.buses.size,
                            state.trackedLines.size,
                        ) + updated,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.refreshing) {
                        Spacer(Modifier.width(6.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }
        }

        // Map control buttons.
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            SmallFloatingActionButton(
                onClick = {
                    if (locationGranted) {
                        myLocationOverlay.enableFollowLocation()
                        mapView.controller.setZoom(16.0)
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    }
                },
            ) {
                Icon(
                    Icons.Default.MyLocation,
                    contentDescription = stringResource(R.string.map_my_location),
                )
            }
            SmallFloatingActionButton(onClick = vm::requestFit) {
                Icon(
                    Icons.Default.FitScreen,
                    contentDescription = stringResource(R.string.map_fit_lines),
                )
            }
            SmallFloatingActionButton(onClick = vm::refreshBuses) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                )
            }
            SmallFloatingActionButton(
                onClick = vm::toggleStopsLayer,
                containerColor = if (state.showStops) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Icon(
                    Icons.Default.Layers,
                    contentDescription = stringResource(R.string.map_show_stops),
                )
            }
        }

        // Guidance card when nothing is tracked yet.
        if (state.trackedLines.isEmpty() && !state.loading) {
            Card(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Default.DirectionsBus,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = stringResource(R.string.map_no_tracked_lines),
                        modifier = Modifier.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Button(onClick = { showPicker = true }) {
                        Text(stringResource(R.string.map_add_line))
                    }
                }
            }
        }

        // Vehicle info sheet.
        vm.selectedBus?.let { tracked ->
            ModalBottomSheet(onDismissRequest = vm::clearSelection) {
                BusSheetContent(
                    tracked = tracked,
                    onOpenLine = { lineCode ->
                        vm.clearSelection()
                        onOpenLine(lineCode)
                    },
                )
            }
        }

        // Stop info sheet.
        vm.selectedStop?.let { stop ->
            ModalBottomSheet(onDismissRequest = vm::clearSelection) {
                StopSheetContent(
                    stop = stop,
                    arrivals = vm.stopArrivals,
                    arrivalsLoading = vm.stopArrivalsLoading,
                    onOpenStop = { stopCode ->
                        vm.clearSelection()
                        onOpenStop(stopCode)
                    },
                )
            }
        }

        // Line picker sheet.
        if (showPicker) {
            val allLines by vm.allLines.collectAsStateWithLifecycle()
            ModalBottomSheet(onDismissRequest = { showPicker = false }) {
                Column {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        placeholder = { Text(stringResource(R.string.lines_search_hint)) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        singleLine = true,
                    )
                    val results = remember(allLines, pickerQuery) {
                        searchLines(allLines.orEmpty(), pickerQuery)
                    }
                    val trackedCodes = state.trackedLines.map { it.lineCode }.toSet()
                    LazyColumn(Modifier.heightIn(max = 460.dp)) {
                        items(results, key = { it.lineCode }) { line ->
                            val tracked = line.lineCode in trackedCodes
                            ListItem(
                                headlineContent = { Text(line.descr, maxLines = 2) },
                                supportingContent = line.descrEng?.let {
                                    { Text(it, maxLines = 1) }
                                },
                                leadingContent = { LineBadge(lineId = line.lineId) },
                                trailingContent = if (tracked) {
                                    {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else null,
                                modifier = Modifier.clickable {
                                    if (tracked) vm.untrackLine(line.lineCode)
                                    else vm.trackLine(line.lineCode)
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BusSheetContent(
    tracked: TrackedBus,
    onOpenLine: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineBadge(
                lineId = tracked.line?.lineId ?: "?",
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = tracked.line?.descr ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                )
                tracked.routeDescr?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
        }
        Spacer(Modifier.size(10.dp))
        ListItem(
            headlineContent = {
                Text(stringResource(R.string.route_veh, tracked.bus.vehNo))
            },
            supportingContent = {
                val heading = tracked.bus.heading?.let {
                    stringResource(R.string.route_heading, it)
                }.orEmpty()
                val fixAge = GeoTime.busFixAgeSeconds(tracked.bus.fixTime)
                Text(
                    buildList {
                        if (heading.isNotEmpty()) add(heading)
                        add(stringResource(R.string.route_updated, ageLabel(fixAge)))
                    }.joinToString(" · ")
                )
            },
        )
        Spacer(Modifier.size(8.dp))
        tracked.lineCode?.let { lineCode ->
            Button(onClick = { onOpenLine(lineCode) }) {
                Text(stringResource(R.string.map_open_line))
            }
        }
        Spacer(Modifier.size(24.dp))
    }
}

@Composable
private fun StopSheetContent(
    stop: Stop,
    arrivals: List<ArrivalRow>,
    arrivalsLoading: Boolean,
    onOpenStop: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stop.descr,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
        )
        val sub = buildList {
            stop.street?.let { add(it) }
            add(stringResource(R.string.stop_code, stop.stopCode))
        }.joinToString(" · ")
        Text(
            text = sub,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SectionHeader(stringResource(R.string.stop_arrivals))
        when {
            arrivalsLoading && arrivals.isEmpty() -> {
                CircularProgressIndicator(
                    modifier = Modifier.padding(16.dp),
                )
            }

            arrivals.isEmpty() -> {
                Text(
                    text = stringResource(R.string.stop_no_arrivals),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                arrivals.take(6).forEach { row ->
                    ListItem(
                        headlineContent = {
                            Text(
                                row.route?.descr ?: "Route ${row.arrival.routeCode}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = row.arrival.vehNo?.let {
                            { Text(stringResource(R.string.stop_eta, it)) }
                        },
                        leadingContent = { LineBadge(lineId = row.route?.lineId ?: "—") },
                        trailingContent = {
                            Text(
                                text = if (row.arrival.minutes.isNullOrBlank()) "—"
                                else stringResource(R.string.stop_in_minutes, row.arrival.minutes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                    )
                }
            }
        }
        Spacer(Modifier.size(8.dp))
        Button(onClick = { onOpenStop(stop.stopCode) }) {
            Text(stringResource(R.string.map_open_stop))
        }
        Spacer(Modifier.size(24.dp))
    }
}

/** FolderOverlay has no clear API; remove overlays one by one. */
private fun FolderOverlay.clearAll() {
    items.toList().forEach { remove(it) }
}
