package de.hhn.umgebungsscanner.scanner

import android.Manifest
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.hhn.umgebungsscanner.data.LocationRepository
import de.hhn.umgebungsscanner.data.LocationResult
import de.hhn.umgebungsscanner.data.PermissionLogger
import de.hhn.umgebungsscanner.ui.components.FeatureCard
import de.hhn.umgebungsscanner.ui.components.IconBubble
import de.hhn.umgebungsscanner.ui.components.NoticeCard
import de.hhn.umgebungsscanner.ui.components.SoftCard
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * Teil A: Umgebungsscanner.
 *
 * Standort anzeigen, Foto aufnehmen, Permissions zur Laufzeit anfragen und alle Fehlerfälle
 * mit einer verständlichen Meldung behandeln.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    matrikel: String,
    onOpenChallenge: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locationRepository = remember { LocationRepository(context) }
    val viewModel: ScannerViewModel = viewModel()

    // Zustand des Scanners. Achtung: remember überlebt das Drehen des Geräts nicht (siehe Bonus).
    val location by viewModel.location.collectAsStateWithLifecycle()
    var loadingLocation by remember { mutableStateOf(false) }
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    var locationNotice by remember { mutableStateOf<Notice?>(null) }
    var cameraNotice by remember { mutableStateOf<Notice?>(null) }
    var scanPending by remember { mutableStateOf(false) }
    val activity = LocalActivity.current
    val logger = remember { PermissionLogger(context) }
    val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun fetchLocation() {
        if (loadingLocation) return
        loadingLocation = true
        locationNotice = null
        scope.launch {
            val result = locationRepository.currentLocation()
            viewModel.onLocation(result)
            loadingLocation = false
            locationNotice = when (result) {
                is LocationResult.Success -> null
                LocationResult.NoPermission -> Notice(
                    "Kein Standortrecht", "Ohne Standortrecht kann die App deinen Standort nicht anzeigen.",
                    NoticeAction.REQUEST_LOCATION_PERMISSION, "Erneut fragen",
                )
                LocationResult.ServicesDisabled -> Notice(
                    "Standort ist aus", "Bitte schalte die Standortdienste ein.",
                    NoticeAction.OPEN_LOCATION_SETTINGS, "Standort einschalten",
                )
                LocationResult.NoFix -> Notice(
                    "Kein Standort gefunden", "Innerhalb von 5 Sekunden kam keine Position.",
                    NoticeAction.RETRY_LOCATION, "Erneut versuchen",
                )
                is LocationResult.Failure -> Notice(
                    "Fehler beim Standort", result.reason,
                    NoticeAction.RETRY_LOCATION, "Erneut versuchen",
                )
            }
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result: Map<String, Boolean> ->
        val granted = result.values.any { it }
        val permanently = !granted && activity.isPermanentlyDenied(*locationPermissions)

        result.forEach { (permission, ok) ->
            logger.log(permission, when {
                ok -> "ERTEILT"
                permanently -> "DAUERHAFT_VERWEIGERT"
                else -> "VERWEIGERT"
            })
        }

        locationNotice = when {
            granted -> { fetchLocation(); null }
            permanently -> Notice(
                "Standortrecht dauerhaft verweigert", "Du kannst es in den App-Einstellungen erlauben.",
                NoticeAction.OPEN_APP_SETTINGS, "Einstellungen öffnen",
            )
            else -> Notice(
                "Standortrecht verweigert", "Ohne Standortrecht kann die App deinen Standort nicht anzeigen.",
                NoticeAction.REQUEST_LOCATION_PERMISSION, "Erneut fragen",
            )
        }
        if (!granted) scanPending = false

    }

    fun requestLocationPermission() {
        locationPermissions.forEach { logger.log(it, "ANGEFRAGT") }
        locationLauncher.launch(locationPermissions)
    }

    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.onPhotoTaken(bitmap)
            cameraNotice = null
        } else {
            cameraNotice = Notice(
                "Aufnahme abgebrochen", "Es wurde kein Foto aufgenommen.",
                NoticeAction.RETRY_CAMERA, "Erneut versuchen",
            )
        }
    }

    fun launchCamera() {
        if (!context.hasCameraHardware()) {
            cameraNotice = Notice("Keine Kamera", "Dieses Gerät hat keine Kamera.")
            return
        }
        try {
            camera.launch(null)
        } catch (e: ActivityNotFoundException) {
            cameraNotice = Notice("Keine Kamera App", "Auf diesem Gerät wurde keine Kamera App gefunden.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val permanently = !granted && activity.isPermanentlyDenied(Manifest.permission.CAMERA)
        logger.log(Manifest.permission.CAMERA, when {
            granted -> "ERTEILT"
            permanently -> "DAUERHAFT_VERWEIGERT"
            else -> "VERWEIGERT"
        })
        if (granted) {
            cameraNotice = null
            launchCamera()
        } else if (permanently) {
            cameraNotice = Notice(
                "Kamerarecht dauerhaft verweigert", "Du kannst es in den App Einstellungen erlauben.",
                NoticeAction.OPEN_APP_SETTINGS, "Einstellungen öffnen",
            )
        } else {
            cameraNotice = Notice(
                "Kamerarecht verweigert", "Ohne Kamerarecht kann kein Foto aufgenommen werden.",
                NoticeAction.REQUEST_CAMERA_PERMISSION, "Erneut fragen",
            )
        }
    }

    fun requestCameraPermission() {
        logger.log(Manifest.permission.CAMERA, "ANGEFRAGT")
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun startLocationFlow() {
        if (context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            context.isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            fetchLocation()
        } else {
            requestLocationPermission()
        }
    }

    fun startCameraFlow() {
        if (context.isGranted(Manifest.permission.CAMERA)) launchCamera() else requestCameraPermission()
    }

    fun handleAction(action: NoticeAction?) {
        when (action) {
            NoticeAction.REQUEST_LOCATION_PERMISSION -> requestLocationPermission()
            NoticeAction.RETRY_LOCATION -> fetchLocation()
            NoticeAction.OPEN_LOCATION_SETTINGS -> context.openLocationSettings()
            NoticeAction.REQUEST_CAMERA_PERMISSION -> requestCameraPermission()
            NoticeAction.RETRY_CAMERA -> startCameraFlow()
            NoticeAction.OPEN_APP_SETTINGS -> {
                if (locationNotice?.action == NoticeAction.OPEN_APP_SETTINGS) {
                    locationPermissions.forEach { logger.log(it, "EINSTELLUNGEN_GEOEFFNET") }
                }
                if (cameraNotice?.action == NoticeAction.OPEN_APP_SETTINGS) {
                    logger.log(Manifest.permission.CAMERA, "EINSTELLUNGEN_GEOEFFNET")
                }
                context.openAppSettings()
            }
            null -> {}
        }
    }
    LaunchedEffect(scanPending, loadingLocation, location) {
        if (scanPending && !loadingLocation && location != null) {
            scanPending = false
            startCameraFlow()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconBubble(
                        icon = Icons.Outlined.ViewInAr,
                        size = 46,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                    )
                },
                title = {
                    Column {
                        Text("Umgebungsscanner", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Matr.-Nr. $matrikel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Einstellungen", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    scanPending = true
                    viewModel.onLocation(null)
                    startLocationFlow()
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                text = { Text("Scan starten") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Erfasse Informationen über deine aktuelle Umgebung.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp, end = 24.dp),
            )

            FeatureCard(
                icon = Icons.Outlined.LocationOn,
                title = "Standort",
                subtitle = "Aktuellen Standort abrufen",
                loading = loadingLocation,
                onClick = { startLocationFlow() },
            )
            locationNotice?.let { notice ->
                NoticeCard(notice, onAction = { handleAction(notice.action) }, onDismiss = { locationNotice = null })
            }

            FeatureCard(
                icon = Icons.Outlined.PhotoCamera,
                title = "Kamera",
                subtitle = "Foto aufnehmen",
                onClick = { startCameraFlow() },
            )
            cameraNotice?.let { notice ->
                NoticeCard(notice, onAction = { handleAction(notice.action) }, onDismiss = { cameraNotice = null })
            }

            FeatureCard(
                icon = Icons.Outlined.SportsEsports,
                title = "Sensor Challenge",
                subtitle = "Balance Challenge mit dem Gyroskop",
                highlighted = true,
                onClick = onOpenChallenge,
            )

            CurrentDataCard(
                location = location,
                loadingLocation = loadingLocation,
                photo = photo,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun CurrentDataCard(
    location: LocationResult?,
    loadingLocation: Boolean,
    photo: Bitmap?,
    modifier: Modifier = Modifier,
) {
    SoftCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Text("Aktuelle Daten", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.size(14.dp))

            DataRow(Icons.Outlined.LocationOn, "Standort") {
                when {
                    loadingLocation -> DataValue("Wird ermittelt …")
                    location == null -> DataValue("Noch nicht erfasst")
                    location is LocationResult.Success -> Column {
                        DataValue(formatCoordinates(location.latitude, location.longitude), strong = true)
                        val accuracy = location.accuracyMeters?.let { "Genauigkeit ±${it.toInt()} m" } ?: "Genauigkeit unbekannt"
                        DataValue(if (location.approximate) "$accuracy · ungefähr" else accuracy)
                    }
                    location is LocationResult.Failure -> DataValue(location.reason, isError = true)
                    else -> DataValue("Kein Standort", isError = true)
                }
            }
            DataRow(Icons.Outlined.PhotoCamera, "Foto") {
                DataValue(if (photo != null) "Aufgenommen" else "Kein Foto", strong = photo != null)
            }

            photo?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "Aufgenommenes Foto",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}

@Composable
private fun DataRow(icon: ImageVector, label: String, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(110.dp),
        )
        Column(Modifier.weight(1f)) { value() }
    }
}

@Composable
private fun DataValue(text: String, isError: Boolean = false, strong: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal,
        color = when {
            isError -> MaterialTheme.colorScheme.error
            strong -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.padding(top = 2.dp),
    )
}

private fun formatCoordinates(latitude: Double, longitude: Double): String {
    val lat = String.format(Locale.GERMANY, "%.5f° %s", abs(latitude), if (latitude >= 0) "N" else "S")
    val lon = String.format(Locale.GERMANY, "%.5f° %s", abs(longitude), if (longitude >= 0) "O" else "W")
    return "$lat, $lon"
}
