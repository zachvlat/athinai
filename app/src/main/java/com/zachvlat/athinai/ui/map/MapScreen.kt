package com.zachvlat.athinai.ui.map

import android.Manifest
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.R
import com.zachvlat.athinai.data.GeoTime
import com.zachvlat.athinai.data.Stop
import com.zachvlat.athinai.ui.components.LineBadge
import com.zachvlat.athinai.ui.components.LineColors
import com.zachvlat.athinai.ui.components.SectionHeader
import com.zachvlat.athinai.ui.components.ageLabel
import com.zachvlat.athinai.ui.stops.ArrivalRow
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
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

    fun notifyViewport() {
        val box = mapView.boundingBox
        vm.onViewportChanged(
            MapBounds(
                minLat = box.latSouth,
                maxLat = box.latNorth,
                minLng = box.lonWest,
                maxLng = box.lonEast,
            )
        )
    }

    // Recompute the visible stop markers whenever the camera settles.
    val viewportListener = remember(mapView) {
        DelayedMapListener(
            object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    notifyViewport()
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    notifyViewport()
                    return false
                }
            },
            VIEWPORT_DEBOUNCE_MS,
        )
    }

    DisposableEffect(mapView, viewportListener) {
        mapView.addMapListener(viewportListener)
        onDispose { mapView.removeMapListener(viewportListener) }
    }

    // Load every stop once; the viewport listener then keeps the visible set in sync.
    LaunchedEffect(mapView) {
        vm.ensureStopsLoaded()
        // The bounding box is only meaningful once the view has been laid out.
        mapView.post { notifyViewport() }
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

    // Stop markers for the visible map area; tapping one opens its detail screen.
    LaunchedEffect(state.visibleStops, state.showStops) {
        stopsFolder.clearAll()
        if (state.showStops) {
            state.visibleStops.forEach { stop ->
                stopsFolder.add(
                    Marker(mapView).apply {
                        position = GeoPoint(stop.lat, stop.lng)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = stopIcon
                        title = stop.descr
                        subDescription = stop.street ?: stop.stopCode
                        setOnMarkerClickListener { _, _ ->
                            vm.selectStop(stop)
                            true
                        }
                    }
                )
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

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        SmallFloatingActionButton(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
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

/** Delay before the stop layer reacts to camera changes, so panning stays smooth. */
private const val VIEWPORT_DEBOUNCE_MS = 250L
