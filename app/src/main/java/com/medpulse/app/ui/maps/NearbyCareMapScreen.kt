package com.medpulse.app.ui.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.medpulse.app.data.maps.CarePlaceType
import com.medpulse.app.data.maps.NearbyCarePlace
import com.medpulse.app.data.maps.NearbyCareRepository
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.ui.theme.CoralAlert
import com.medpulse.app.ui.theme.TealPrimary
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

@Composable
fun NearbyCareMapScreen(
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasLocationPermission by remember {
        mutableStateOf(hasAnyLocationPermission(context))
    }

    var centerLat by remember { mutableDoubleStateOf(12.9716) }
    var centerLon by remember { mutableDoubleStateOf(77.5946) }
    var areaLabel by remember { mutableStateOf("Bengaluru") }
    var searchAreaQuery by remember { mutableStateOf("") }

    var places by remember { mutableStateOf<List<NearbyCarePlace>>(emptyList()) }
    var selectedTypeFilter by remember { mutableStateOf<CarePlaceType?>(null) }
    var selectedPlace by remember { mutableStateOf<NearbyCarePlace?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var isMapExpanded by remember { mutableStateOf(false) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun loadPlacesFor(lat: Double, lon: Double, resolveName: Boolean = false) {
        activeJob?.cancel()
        activeJob = scope.launch {
            isLoading = true
            statusError = null
            try {
                if (resolveName) {
                    val rev = NearbyCareRepository.reverseGeocodeArea(lat, lon)
                    if (!rev.isNullOrBlank()) areaLabel = rev
                }
                val res = NearbyCareRepository.fetchNearbyPlaces(lat, lon)
                res.onSuccess { fetched ->
                    places = fetched
                    selectedPlace = null
                    if (fetched.isEmpty()) {
                        statusError = strings.noPlacesFound
                    }
                }.onFailure { err ->
                    statusError = "Could not load nearby places (${err.message})."
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun triggerSearchArea() {
        val q = searchAreaQuery.trim()
        if (q.isBlank()) return
        activeJob?.cancel()
        activeJob = scope.launch {
            isLoading = true
            statusError = null
            try {
                val geoRes = NearbyCareRepository.geocodeArea(q)
                geoRes.onSuccess { geo ->
                    centerLat = geo.latitude
                    centerLon = geo.longitude
                    areaLabel = geo.label
                    selectedPlace = null
                    mapViewRef?.controller?.setZoom(14.5)
                    mapViewRef?.controller?.animateTo(GeoPoint(centerLat, centerLon))
                    val placesRes = NearbyCareRepository.fetchNearbyPlaces(centerLat, centerLon)
                    placesRes.onSuccess { fetched ->
                        places = fetched
                        if (fetched.isEmpty()) statusError = strings.noPlacesFound
                    }.onFailure { err ->
                        statusError = err.message
                    }
                }.onFailure { err ->
                    statusError = err.message
                }
            } finally {
                isLoading = false
            }
        }
    }

    fun focusOnLiveGps(preferCached: Boolean = false) {
        activeJob?.cancel()
        activeJob = scope.launch {
            isLoading = true
            statusError = null
            try {
                val loc = acquireLocationWithTimeout(context, preferCached = preferCached)
                if (loc != null) {
                    centerLat = loc.latitude
                    centerLon = loc.longitude
                    areaLabel = NearbyCareRepository.reverseGeocodeArea(centerLat, centerLon)
                        ?: "${String.format(Locale.US, "%.3f", centerLat)}, ${String.format(Locale.US, "%.3f", centerLon)}"
                    mapViewRef?.controller?.setZoom(15.0)
                    mapViewRef?.controller?.animateTo(GeoPoint(centerLat, centerLon))
                } else {
                    statusError = "Turn on phone GPS/Location or search your city above."
                }
                val res = NearbyCareRepository.fetchNearbyPlaces(centerLat, centerLon)
                res.onSuccess { fetched ->
                    places = fetched
                    selectedPlace = null
                    if (fetched.isEmpty()) statusError = strings.noPlacesFound
                }.onFailure { err ->
                    statusError = err.message
                }
            } finally {
                isLoading = false
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.any { it }
        hasLocationPermission = granted
        if (granted) {
            focusOnLiveGps(preferCached = true)
        } else {
            loadPlacesFor(centerLat, centerLon)
        }
    }

    LaunchedEffect(Unit) {
        val osmBase = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        val osmTiles = File(osmBase, "tiles").apply { mkdirs() }
        Configuration.getInstance().apply {
            osmdroidBasePath = osmBase
            osmdroidTileCache = osmTiles
            userAgentValue = "MediConnectAndroid/1.0 (${context.packageName})"
        }
        if (hasLocationPermission) {
            focusOnLiveGps(preferCached = true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val filteredPlaces = remember(places, selectedTypeFilter) {
        if (selectedTypeFilter == null) places
        else places.filter { it.type == selectedTypeFilter }
    }

    LaunchedEffect(centerLat, centerLon, filteredPlaces) {
        val mapView = mapViewRef ?: return@LaunchedEffect
        updateMapMarkers(
            context = context,
            mapView = mapView,
            centerLat = centerLat,
            centerLon = centerLon,
            centerLabel = areaLabel,
            places = filteredPlaces,
            onMarkerTapped = { tapped -> selectedPlace = tapped }
        )
        if (filteredPlaces.isNotEmpty()) {
            val points = listOf(GeoPoint(centerLat, centerLon)) +
                filteredPlaces.take(14).map { GeoPoint(it.latitude, it.longitude) }
            val box = BoundingBox.fromGeoPoints(points)
            runCatching {
                mapView.post {
                    mapView.zoomToBoundingBox(box, true, 72)
                }
            }
        } else {
            mapView.controller.setCenter(GeoPoint(centerLat, centerLon))
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewRef?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            activeJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef?.onDetach()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Location & Search Header Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = areaLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${filteredPlaces.size} ${strings.nearbyCareTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            if (hasLocationPermission) {
                                focusOnLiveGps(preferCached = false)
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (hasLocationPermission) strings.useMyLocation else strings.allowLocation)
                    }
                }

                OutlinedTextField(
                    value = searchAreaQuery,
                    onValueChange = { searchAreaQuery = it },
                    placeholder = { Text(strings.searchLocationHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        IconButton(onClick = { triggerSearchArea() }) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                    },
                    trailingIcon = {
                        Row {
                            if (searchAreaQuery.isNotEmpty()) {
                                IconButton(onClick = { searchAreaQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { triggerSearchArea() }),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Filter Chips + Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedTypeFilter == null,
                onClick = { selectedTypeFilter = null },
                label = { Text("${strings.allCategories} (${places.size})") }
            )
            FilterChip(
                selected = selectedTypeFilter == CarePlaceType.MEDICAL_SHOP,
                onClick = {
                    selectedTypeFilter = if (selectedTypeFilter == CarePlaceType.MEDICAL_SHOP) null
                    else CarePlaceType.MEDICAL_SHOP
                },
                leadingIcon = { Icon(Icons.Default.LocalPharmacy, null, Modifier.size(16.dp)) },
                label = {
                    Text("${strings.filterMedicalShops} (${places.count { it.type == CarePlaceType.MEDICAL_SHOP }})")
                }
            )
            FilterChip(
                selected = selectedTypeFilter == CarePlaceType.HOSPITAL,
                onClick = {
                    selectedTypeFilter = if (selectedTypeFilter == CarePlaceType.HOSPITAL) null
                    else CarePlaceType.HOSPITAL
                },
                leadingIcon = { Icon(Icons.Default.LocalHospital, null, Modifier.size(16.dp)) },
                label = {
                    Text("${strings.filterHospitals} (${places.count { it.type == CarePlaceType.HOSPITAL }})")
                }
            )
            IconButton(onClick = { loadPlacesFor(centerLat, centerLon) }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh map")
            }
        }

        // Interactive Map Card
        Card(
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isMapExpanded) 410.dp else 270.dp)
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        MapView(ctx).apply {
                            setTileSource(TileSourceFactory.MAPNIK)
                            setMultiTouchControls(true)
                            setUseDataConnection(true)
                            controller.setZoom(14.5)
                            controller.setCenter(GeoPoint(centerLat, centerLon))
                            onResume()
                            mapViewRef = this
                        }
                    },
                    update = { view ->
                        mapViewRef = view
                    }
                )

                // Top-Left Legend Pill
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(color = Color(0xFF1D4ED8), label = "You")
                        LegendDot(color = TealPrimary, label = strings.filterMedicalShops)
                        LegendDot(color = CoralAlert, label = strings.filterHospitals)
                    }
                }

                // Top-Right Expand & Map Controls
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { isMapExpanded = !isMapExpanded },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isMapExpanded) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = "Expand map",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { mapViewRef?.controller?.zoomIn() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalIconButton(
                        onClick = { mapViewRef?.controller?.zoomOut() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalIconButton(
                        onClick = {
                            val mapCenter = mapViewRef?.mapCenter
                            if (mapCenter != null) {
                                centerLat = mapCenter.latitude
                                centerLon = mapCenter.longitude
                                loadPlacesFor(centerLat, centerLon, resolveName = true)
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search this area", modifier = Modifier.size(18.dp))
                    }
                }

                // Selected Marker Floating Preview inside the Map
                selectedPlace?.let { sel ->
                    val badgeColor = if (sel.type == CarePlaceType.MEDICAL_SHOP) TealPrimary else CoralAlert
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (sel.type == CarePlaceType.MEDICAL_SHOP) {
                                        Icons.Default.LocalPharmacy
                                    } else {
                                        Icons.Default.LocalHospital
                                    },
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sel.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", sel.distanceKm)} ${strings.kmAway} • ${sel.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Button(
                                onClick = { openDirections(context, sel) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Directions, contentDescription = null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.directions, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                if (isLoading) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.loadingPlaces, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (statusError != null) {
            Text(
                text = statusError!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // In-App Nearby Places List
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredPlaces, key = { it.id }) { place ->
                val isSelected = selectedPlace?.id == place.id
                val badgeColor = if (place.type == CarePlaceType.MEDICAL_SHOP) TealPrimary else CoralAlert

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedPlace = place
                            mapViewRef?.controller?.animateTo(GeoPoint(place.latitude, place.longitude))
                            mapViewRef?.controller?.setZoom(16.5)
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(badgeColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (place.type == CarePlaceType.MEDICAL_SHOP) {
                                    Icons.Default.LocalPharmacy
                                } else {
                                    Icons.Default.LocalHospital
                                },
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Surface(
                                    color = badgeColor.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", place.distanceKm)} ${strings.kmAway}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = place.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!place.openingHours.isNullOrBlank()) {
                                Text(
                                    text = place.openingHours,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealPrimary
                                )
                            }
                        }

                        if (!place.phone.isNullOrBlank()) {
                            IconButton(onClick = {
                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${place.phone}"))
                                runCatching { context.startActivity(dialIntent) }
                            }) {
                                Icon(Icons.Default.Call, contentDescription = "Call", tint = TealPrimary)
                            }
                        }

                        FilledTonalButton(
                            onClick = { openDirections(context, place) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Directions, contentDescription = null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.directions, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

private fun updateMapMarkers(
    context: Context,
    mapView: MapView,
    centerLat: Double,
    centerLon: Double,
    centerLabel: String,
    places: List<NearbyCarePlace>,
    onMarkerTapped: (NearbyCarePlace) -> Unit
) {
    mapView.overlays.clear()

    val userMarker = Marker(mapView).apply {
        position = GeoPoint(centerLat, centerLon)
        title = centerLabel
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        icon = createPinDrawable(context, Color(0xFF1D4ED8).toArgb(), 34)
    }
    mapView.overlays.add(userMarker)

    for (place in places) {
        val colorInt = if (place.type == CarePlaceType.MEDICAL_SHOP) {
            TealPrimary.toArgb()
        } else {
            CoralAlert.toArgb()
        }
        val marker = Marker(mapView).apply {
            position = GeoPoint(place.latitude, place.longitude)
            title = place.name
            snippet = "${String.format(Locale.US, "%.1f", place.distanceKm)} km • ${place.address}"
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = createPinDrawable(context, colorInt, 30)
            setOnMarkerClickListener { m, _ ->
                m.showInfoWindow()
                onMarkerTapped(place)
                true
            }
        }
        mapView.overlays.add(marker)
    }

    mapView.invalidate()
}

private fun createPinDrawable(context: Context, colorArgb: Int, sizeDp: Int): GradientDrawable {
    val density = context.resources.displayMetrics.density
    val px = (sizeDp * density / 2f).toInt().coerceAtLeast(20)
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(colorArgb)
        setStroke((2 * density).toInt().coerceAtLeast(2), android.graphics.Color.WHITE)
        setSize(px, px)
    }
}

private fun hasAnyLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

@SuppressLint("MissingPermission")
private suspend fun acquireLocationWithTimeout(
    context: Context,
    preferCached: Boolean
): Location? {
    if (!hasAnyLocationPermission(context)) return null
    val lm = context.getSystemService(LocationManager::class.java) ?: return null

    val lastKnown = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    ).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }

    if (preferCached && lastKnown != null && System.currentTimeMillis() - lastKnown.time < 30 * 60_000L) {
        return lastKnown
    }

    val activeProvider = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
            LocationManager.FUSED_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
            LocationManager.NETWORK_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
            LocationManager.GPS_PROVIDER
        else -> null
    } ?: return lastKnown

    val fresh = withTimeoutOrNull(5_500L) {
        suspendCancellableCoroutine<Location?> { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cancelSignal = CancellationSignal()
                cont.invokeOnCancellation { cancelSignal.cancel() }
                runCatching {
                    lm.getCurrentLocation(
                        activeProvider,
                        cancelSignal,
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        runCatching { lm.removeUpdates(this) }
                        if (cont.isActive) cont.resume(location)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
                runCatching {
                    lm.requestLocationUpdates(activeProvider, 0L, 0f, listener, Looper.getMainLooper())
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
    return fresh ?: lastKnown
}

private fun openDirections(context: Context, place: NearbyCarePlace) {
    val encodedName = Uri.encode(place.name)
    val geoUri = Uri.parse("geo:${place.latitude},${place.longitude}?q=${place.latitude},${place.longitude}($encodedName)")
    val intent = Intent(Intent.ACTION_VIEW, geoUri)
    runCatching { context.startActivity(intent) }.onFailure {
        val webUri = Uri.parse("https://www.openstreetmap.org/?mlat=${place.latitude}&mlon=${place.longitude}#map=17/${place.latitude}/${place.longitude}")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, webUri)) }
    }
}
