package com.netaudit.pro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.netaudit.pro.data.*
import com.netaudit.pro.model.*
import com.netaudit.pro.service.NetworkWatchdogService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Exkluzívna farebná paleta
val BgDeepSpace = Color(0xFF060B19)
val CardGlass = Color(0xFF111C33)
val CardGlassBorder = Color(0xFF1E325C)
val NeonCyan = Color(0xFF38BDF8)      // Šifrovaná Wi-Fi
val NeonEmerald = Color(0xFF10B981)   // Free Wi-Fi (Otvorená)
val NeonAmber = Color(0xFFF59E0B)     // Mobilný Hotspot
val NeonCrimson = Color(0xFFEF4444)   // Riziko / Evil Twin
val NeonViolet = Color(0xFFA855F7)    // Bluetooth BLE

fun categoryColor(cat: NetworkCategory): Color = when (cat) {
    NetworkCategory.SECURE_WIFI -> NeonCyan
    NetworkCategory.FREE_WIFI -> NeonEmerald
    NetworkCategory.MOBILE_HOTSPOT -> NeonAmber
    NetworkCategory.SECURITY_RISK -> NeonCrimson
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = NeonCyan,
                    secondary = NeonEmerald,
                    background = BgDeepSpace,
                    surface = CardGlass
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDeepSpace) {
                    NetAuditApp()
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun NetAuditApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val wifiScanner = remember { WifiScannerManager(context) }
    val netAnalyzer = remember { ConnectedNetworkAnalyzer(context) }
    val bleCellManager = remember { BleAndCellularManager(context) }
    val fusedLocation = remember { LocationServices.getFusedLocationProviderClient(context) }
    val compassAzimuth by rememberCompassAzimuth()

    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var radarSubMode by remember { mutableIntStateOf(0) } // 0 = Všetko/Wi-Fi, 1 = Free & Hotspot, 2 = Kanály, 3 = BLE

    var wifiList by remember { mutableStateOf<List<WifiNetworkItem>>(emptyList()) }
    var bleList by remember { mutableStateOf<List<BleDeviceItem>>(emptyList()) }
    var connectedInfo by remember { mutableStateOf(ConnectedNetworkInfo()) }
    var lanDevices by remember { mutableStateOf<List<LanDevice>>(emptyList()) }
    var cellularInfo by remember { mutableStateOf(CellularInfo()) }
    var speedStatus by remember { mutableStateOf("Pripravený") }
    var isScanningLan by remember { mutableStateOf(false) }
    var watchdogRunning by remember { mutableStateOf(false) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            bleCellManager.startBleScan({ currentLocation }) { bleList = it }
        }
    }

    LaunchedEffect(Unit) {
        permLauncher.launch(permissions)
        while (true) {
            fusedLocation.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) currentLocation = loc
            }
            wifiList = wifiScanner.triggerScanAndGetResults(currentLocation)
            cellularInfo = bleCellManager.readCellularInfo()
            connectedInfo = netAnalyzer.inspectConnection()
            delay(4500)
        }
    }

    Scaffold(
        containerColor = BgDeepSpace,
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDeepSpace),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(NeonEmerald)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("NetAudit Pro", fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = NeonCyan.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "v3.0",
                                color = NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                actions = {
                    Text(
                        "${compassAzimuth.roundToInt()}° ${azimuthToCardinal(compassAzimuth)}",
                        color = NeonCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    IconButton(onClick = {
                        scope.launch {
                            wifiList = wifiScanner.triggerScanAndGetResults(currentLocation)
                            connectedInfo = netAnalyzer.inspectConnection()
                            cellularInfo = bleCellManager.readCellularInfo()
                            Toast.makeText(context, "Radar a dáta aktualizované", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Obnoviť", tint = NeonCyan)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A1224)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Radar, null) },
                    label = { Text("Radar", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Map, null) },
                    label = { Text("Heatmap", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Wifi, null) },
                    label = { Text("Sieť & LAN", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Build, null) },
                    label = { Text("Toolbox", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Shield, null) },
                    label = { Text("Audit", fontSize = 11.sp) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> ExclusiveRadarScreen(
                    wifiList = wifiList,
                    bleList = bleList,
                    azimuth = compassAzimuth,
                    subMode = radarSubMode,
                    recommendedChannel24 = wifiScanner.recommendBest24GhzChannel(wifiList),
                    onSelectMode = { radarSubMode = it }
                )
                1 -> HeatmapScreen(connectedInfo = connectedInfo)
                2 -> ConnectedNetworkScreen(
                    info = connectedInfo,
                    lanDevices = lanDevices,
                    roamingEvents = netAnalyzer.roamingHistory,
                    speedStatus = speedStatus,
                    isScanningLan = isScanningLan,
                    onRunSpeedTest = {
                        scope.launch {
                            val (down, up) = netAnalyzer.runSpeedTest { speedStatus = it }
                            connectedInfo = connectedInfo.copy(downloadMbps = down, uploadMbps = up)
                        }
                    },
                    onScanLan = {
                        scope.launch {
                            isScanningLan = true
                            lanDevices = netAnalyzer.scanLanDevices(connectedInfo.localIp)
                            isScanningLan = false
                        }
                    }
                )
                3 -> ToolboxAndCellularScreen(
                    cellular = cellularInfo,
                    lanDevices = lanDevices,
                    netAnalyzer = netAnalyzer
                )
                4 -> AuditExportScreen(
                    connected = connectedInfo,
                    wifiList = wifiList,
                    lanDevices = lanDevices,
                    cellular = cellularInfo,
                    watchdogRunning = watchdogRunning,
                    onToggleWatchdog = { enable ->
                        val intent = Intent(context, NetworkWatchdogService::class.java)
                        if (enable) {
                            ContextCompat.startForegroundService(context, intent)
                        } else {
                            context.stopService(intent)
                        }
                        watchdogRunning = enable
                    }
                )
            }
        }
    }
}

fun azimuthToCardinal(deg: Float): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = (((deg + 22.5f) % 360f) / 45f).toInt()
    return dirs[idx.coerceIn(0, 7)]
}

@Composable
fun ExclusiveRadarScreen(
    wifiList: List<WifiNetworkItem>,
    bleList: List<BleDeviceItem>,
    azimuth: Float,
    subMode: Int,
    recommendedChannel24: Int,
    onSelectMode: (Int) -> Unit
) {
    var selectedExplanationWifi by remember { mutableStateOf<WifiNetworkItem?>(null) }
    var showLegendGuide by remember { mutableStateOf(false) }

    // Plynulá rotácia radarového lúča (sweep) a pulzujúci sonar
    val infiniteTransition = rememberInfiniteTransition(label = "radarAnim")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.1f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    // Dialóg s detailným vysvetlením konkrétneho nálezu
    if (selectedExplanationWifi != null) {
        val item = selectedExplanationWifi!!
        val badgeColor = categoryColor(item.category)
        AlertDialog(
            containerColor = CardGlass,
            onDismissRequest = { selectedExplanationWifi = null },
            title = {
                Column {
                    Text(item.ssid, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(item.category.title, color = badgeColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Čo toto zobrazenie znamená:", fontWeight = FontWeight.Bold, color = NeonCyan)
                    Text(item.category.explanation, fontSize = 13.sp, color = Color.LightGray)
                    HorizontalDivider(color = CardGlassBorder)
                    Text("Technické detaily:", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    Text("• Vzdialenosť a signál: ~${item.estimatedDistanceMeters} m (${item.rssiDbm} dBm / ${item.signalPercent}%)", fontSize = 12.sp)
                    Text("• Pásmo a kanál: ${item.band}, Kanál ${item.channel} (${item.channelWidthMhz} MHz), ${item.wifiGeneration}", fontSize = 12.sp)
                    Text("• Zabezpečenie: ${item.securityType}${if (item.hasWps) " + aktívne WPS!" else ""}", fontSize = 12.sp)
                    Text("• Výrobca zariadenia: ${item.vendor}", fontSize = 12.sp)
                    if (item.isEvilTwinSuspect) {
                        Text(
                            "KRITICKÉ UPOZORNENIE: V okolí vysielajú dve siete s rovnakým názvom '${item.ssid}', ale odlišným zabezpečením! Ide o typický znak útoku Evil Twin (falošný prístupový bod).",
                            color = NeonCrimson,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedExplanationWifi = null }) { Text("Rozumiem", color = NeonCyan) }
            }
        )
    }

    // Dialóg s vysvetlivkami celej legendy
    if (showLegendGuide) {
        AlertDialog(
            containerColor = CardGlass,
            onDismissRequest = { showLegendGuide = false },
            title = { Text("Vysvetlivky radaru a farieb", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NetworkCategory.entries.forEach { cat ->
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(categoryColor(cat))
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(cat.title, fontWeight = FontWeight.Bold, color = categoryColor(cat), fontSize = 13.sp)
                                Text(cat.explanation, fontSize = 12.sp, color = Color.LightGray)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(NeonViolet)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Bluetooth BLE / Sledovač", fontWeight = FontWeight.Bold, color = NeonViolet, fontSize = 13.sp)
                            Text("Okolité Bluetooth Low Energy zariadenia (hodinky, slúchadlá, AirTag, SmartTag).", fontSize = 12.sp, color = Color.LightGray)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLegendGuide = false }) { Text("Zavrieť", color = NeonCyan) }
            }
        )
    }

    val freeCount = wifiList.count { it.isFreeWifi }
    val hotspotCount = wifiList.count { it.isMobileHotspot }
    val displayedWifi = remember(wifiList, subMode) {
        if (subMode == 1) wifiList.filter { it.isFreeWifi || it.isMobileHotspot } else wifiList
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            // Prepínacie čipy režimov
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = subMode == 0,
                    onClick = { onSelectMode(0) },
                    label = { Text("Všetko (${wifiList.size})", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = subMode == 1,
                    onClick = { onSelectMode(1) },
                    label = { Text("Free/Hotspot (${freeCount + hotspotCount})", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = subMode == 2,
                    onClick = { onSelectMode(2) },
                    label = { Text("Kanály", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = subMode == 3,
                    onClick = { onSelectMode(3) },
                    label = { Text("BLE (${bleList.size})", fontSize = 11.sp) }
                )
            }
        }

        if (subMode == 2) {
            item {
                // Graf zarušenia kanálov 2.4 GHz
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, CardGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Spektrálny graf kanálov 2.4 GHz", fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            "Odporúčaný najvoľnejší kanál: CH $recommendedChannel24",
                            color = NeonEmerald,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        val ch24Nets = wifiList.filter { it.band == "2.4 GHz" }
                        Canvas(modifier = Modifier.fillMaxWidth().height(175.dp)) {
                            val w = size.width
                            val h = size.height - 20f
                            drawLine(Color.Gray.copy(alpha = 0.5f), Offset(0f, h), Offset(w, h), 2f)
                            ch24Nets.forEach { net ->
                                val centerX = ((net.channel.coerceIn(1, 13) - 1) / 12f) * (w - 60f) + 30f
                                val halfWidth = (w / 13f) * 2.1f
                                val strengthNorm = ((net.rssiDbm + 100) / 70f).coerceIn(0.1f, 1f)
                                val peakY = h - (h * strengthNorm)
                                val c = categoryColor(net.category)

                                val path = Path().apply {
                                    moveTo((centerX - halfWidth).coerceAtLeast(0f), h)
                                    quadraticBezierTo(centerX, peakY - 25f, (centerX + halfWidth).coerceAtMost(w), h)
                                }
                                drawPath(path, c.copy(alpha = 0.22f))
                                drawPath(path, c, style = Stroke(3f))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            (1..13).forEach { ch ->
                                Text(
                                    "$ch",
                                    fontSize = 10.sp,
                                    fontWeight = if (ch == recommendedChannel24) FontWeight.Bold else FontWeight.Normal,
                                    color = if (ch == recommendedChannel24) NeonEmerald else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item {
                // EXKLUZÍVNY POHYBLIVÝ KOMPASOVÝ RADAR S EFEKTAMI
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, CardGlassBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.fillMaxWidth().height(235.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val maxR = size.minDimension / 2.25f

                                // 1. Vonkajší žiarivý prstenec
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(NeonCyan.copy(alpha = 0.14f), Color.Transparent),
                                        center = center,
                                        radius = maxR * 1.15f
                                    ),
                                    radius = maxR * 1.15f,
                                    center = center
                                )

                                // 2. Pulzujúca sonarová vlna zo stredu
                                drawCircle(
                                    color = NeonCyan.copy(alpha = (1f - pulseScale) * 0.45f),
                                    radius = maxR * pulseScale,
                                    center = center,
                                    style = Stroke(width = 3f)
                                )

                                // 3. Koncentrické kružnice vzdialenosti (10m, 25m, 40m)
                                listOf(0.33f, 0.66f, 1.0f).forEach { factor ->
                                    drawCircle(
                                        color = NeonCyan.copy(alpha = 0.28f),
                                        radius = maxR * factor,
                                        center = center,
                                        style = Stroke(width = 1.5f)
                                    )
                                }

                                // 4. Rotujúci kompasový ružicový ciferník (reaguje na otáčanie telefónu)
                                rotate(degrees = -azimuth, pivot = center) {
                                    // Krížové osi N-S a E-W
                                    drawLine(
                                        NeonCyan.copy(alpha = 0.25f),
                                        Offset(center.x, center.y - maxR),
                                        Offset(center.x, center.y + maxR),
                                        1.5f
                                    )
                                    drawLine(
                                        NeonCyan.copy(alpha = 0.25f),
                                        Offset(center.x - maxR, center.y),
                                        Offset(center.x + maxR, center.y),
                                        1.5f
                                    )
                                    // Stupnica po 30°
                                    for (deg in 0 until 360 step 30) {
                                        val rad = Math.toRadians((deg - 90).toDouble())
                                        val inner = if (deg % 90 == 0) maxR - 14f else maxR - 7f
                                        val startPt = Offset(
                                            center.x + (inner * cos(rad)).toFloat(),
                                            center.y + (inner * sin(rad)).toFloat()
                                        )
                                        val endPt = Offset(
                                            center.x + (maxR * cos(rad)).toFloat(),
                                            center.y + (maxR * sin(rad)).toFloat()
                                        )
                                        drawLine(
                                            color = if (deg == 0) NeonCrimson else NeonCyan.copy(alpha = 0.6f),
                                            start = startPt,
                                            end = endPt,
                                            strokeWidth = if (deg == 0) 4f else 2f
                                        )
                                    }

                                    // Označenie severu (N) červeným trojuholníkom
                                    val northTip = Offset(center.x, center.y - maxR - 14f)
                                    val northPath = Path().apply {
                                        moveTo(northTip.x, northTip.y)
                                        lineTo(northTip.x - 8f, northTip.y + 12f)
                                        lineTo(northTip.x + 8f, northTip.y + 12f)
                                        close()
                                    }
                                    drawPath(northPath, NeonCrimson)
                                }

                                // 5. Animovaný rotujúci radarový lúč (Sweep kužeľ + ostrá hrana)
                                rotate(degrees = sweepAngle, pivot = center) {
                                    drawArc(
                                        brush = Brush.sweepGradient(
                                            0.0f to Color.Transparent,
                                            0.75f to Color.Transparent,
                                            1.0f to NeonCyan.copy(alpha = 0.38f),
                                            center = center
                                        ),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = true,
                                        topLeft = Offset(center.x - maxR, center.y - maxR),
                                        size = Size(maxR * 2f, maxR * 2f)
                                    )
                                    drawLine(
                                        color = NeonCyan,
                                        start = center,
                                        end = Offset(center.x + maxR, center.y),
                                        strokeWidth = 3f
                                    )
                                }

                                // 6. Vykreslenie bodov sietí (reagujú na otočenie kompasu!)
                                if (subMode != 3) {
                                    displayedWifi.take(18).forEach { wifi ->
                                        // Stabilný azimut odvodený z MAC adresy + kompenzácia otáčania telefónu
                                        val baseBearing = (wifi.bssid.hashCode() and 0x7FFFFFFF) % 360
                                        val relativeAngleRad = Math.toRadians((baseBearing - azimuth - 90).toDouble())
                                        val normDist = (wifi.estimatedDistanceMeters / 40.0).coerceIn(0.12, 0.95).toFloat()
                                        val pos = Offset(
                                            center.x + (maxR * normDist * cos(relativeAngleRad)).toFloat(),
                                            center.y + (maxR * normDist * sin(relativeAngleRad)).toFloat()
                                        )
                                        val dotColor = categoryColor(wifi.category)
                                        // Glow aura okolo bodu
                                        drawCircle(dotColor.copy(alpha = 0.30f), 18f, pos)
                                        drawCircle(dotColor, 8.5f, pos)
                                        drawCircle(Color.White, 3f, pos)
                                    }
                                } else {
                                    bleList.take(18).forEach { ble ->
                                        val baseBearing = (ble.macAddress.hashCode() and 0x7FFFFFFF) % 360
                                        val relativeAngleRad = Math.toRadians((baseBearing - azimuth - 90).toDouble())
                                        val normDist = (ble.estimatedDistanceMeters / 25.0).coerceIn(0.12, 0.95).toFloat()
                                        val pos = Offset(
                                            center.x + (maxR * normDist * cos(relativeAngleRad)).toFloat(),
                                            center.y + (maxR * normDist * sin(relativeAngleRad)).toFloat()
                                        )
                                        val dotColor = if (ble.isTrackerSuspect) NeonCrimson else NeonViolet
                                        drawCircle(dotColor.copy(alpha = 0.30f), 18f, pos)
                                        drawCircle(dotColor, 8.5f, pos)
                                    }
                                }

                                // 7. Stredový bod (Tvoja poloha)
                                drawCircle(NeonEmerald.copy(alpha = 0.35f), 14f, center)
                                drawCircle(NeonEmerald, 6f, center)
                            }
                        }

                        // FAREBNÁ LEGENDA PRIAMO POD RADAROM
                        HorizontalDivider(color = CardGlassBorder, modifier = Modifier.padding(vertical = 6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(color = NeonCyan, label = "Wi-Fi")
                            LegendDot(color = NeonEmerald, label = "Free Wi-Fi")
                            LegendDot(color = NeonAmber, label = "Hotspot")
                            LegendDot(color = NeonCrimson, label = "Riziko")
                            LegendDot(color = NeonViolet, label = "BLE")
                            IconButton(
                                onClick = { showLegendGuide = true },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.HelpOutline, contentDescription = "Vysvetlivky", tint = NeonCyan)
                            }
                        }
                    }
                }
            }
        }

        // Zoznam nájdených sietí / BLE s klikateľným vysvetlením
        if (subMode != 3) {
            items(displayedWifi) { w ->
                val catColor = categoryColor(w.category)
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, catColor.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedExplanationWifi = w }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(catColor)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                w.ssid,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = catColor.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    w.category.shortBadge,
                                    color = catColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("${w.rssiDbm} dBm", color = NeonEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Vzdialenosť: ~${w.estimatedDistanceMeters} m (${w.signalPercent}%) | ${w.band} CH ${w.channel} (${w.channelWidthMhz} MHz) | ${w.wifiGeneration}",
                            fontSize = 12.sp,
                            color = Color.LightGray
                        )
                        Text(
                            "Zabezpečenie: ${w.securityType}${if (w.hasWps) " [WPS!]" else ""} | Výrobca: ${w.vendor}",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                        Text(
                            "Ťukni pre vysvetlenie významu tejto siete →",
                            fontSize = 11.sp,
                            color = NeonCyan,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }
        } else {
            items(bleList) { b ->
                val bleColor = if (b.isTrackerSuspect) NeonCrimson else NeonViolet
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, bleColor.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row {
                            Text(b.name, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                            Text("${b.rssiDbm} dBm (~${b.estimatedDistanceMeters} m)", color = bleColor, fontWeight = FontWeight.Bold)
                        }
                        Text("Typ: ${b.deviceType} | MAC: ${b.macAddress}", fontSize = 12.sp, color = Color.LightGray)
                        Text(
                            if (b.isTrackerSuspect)
                                "Vysvetlenie: Neznámy lokalizátor bol zachytený na ${b.seenLocationsCount} rôznych GPS miestach spolu s tebou – môže ísť o nechcené sledovanie!"
                            else
                                "Vysvetlenie: Bežné Bluetooth Low Energy zariadenie v dosahu.",
                            fontSize = 11.sp,
                            color = if (b.isTrackerSuspect) NeonCrimson else Color.Gray
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 10.sp, color = Color.LightGray)
    }
}

@Composable
fun HeatmapScreen(connectedInfo: ConnectedNetworkInfo) {
    val context = LocalContext.current
    var floorplanBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val points = remember { mutableStateListOf<HeatmapPoint>() }
    var showGuide by remember { mutableStateOf(true) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            floorplanBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Wi-Fi Heatmap (Mapa pokrytia)", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { showGuide = !showGuide }) {
                Text(if (showGuide) "Skryť návod" else "Ako používať?", color = NeonCyan, fontSize = 12.sp)
            }
        }

        if (showGuide) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardGlass),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Čo je Heatmap a ako ju použiť:", fontWeight = FontWeight.Bold, color = NeonCyan, fontSize = 13.sp)
                    Text("1. Nahraj obrázok pôdorysu bytu/domu (alebo použi predvolenú mriežku).", fontSize = 12.sp, color = Color.LightGray)
                    Text("2. Prejdi sa s mobilom do konkrétnej izby a ťukni prstom na príslušné miesto na mape.", fontSize = 12.sp, color = Color.LightGray)
                    Text("3. Aplikácia uloží aktuálnu silu signálu (${connectedInfo.rssiDbm} dBm) a vykreslí farebnú zónu:", fontSize = 12.sp, color = Color.LightGray)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 2.dp)) {
                        LegendDot(Color(0xFF22C55E), "Zelená: Výborný (≥ -60 dBm)")
                        LegendDot(Color(0xFFEAB308), "Žltá: Stredný (-61 až -75)")
                        LegendDot(Color(0xFFEF4444), "Červená: Slabý (< -75)")
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { imagePicker.launch("image/*") }) { Text("Nahrať pôdorys") }
            OutlinedButton(onClick = { points.clear() }) { Text("Vymazať (${points.size})") }
            Text("${connectedInfo.rssiDbm} dBm", color = NeonEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            color = CardGlass,
            border = BorderStroke(1.dp, CardGlassBorder),
            shape = RoundedCornerShape(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(connectedInfo.rssiDbm) {
                        detectTapGestures { offset ->
                            val xf = (offset.x / size.width).coerceIn(0f, 1f)
                            val yf = (offset.y / size.height).coerceIn(0f, 1f)
                            points.add(HeatmapPoint(xf, yf, connectedInfo.rssiDbm, "${connectedInfo.rssiDbm} dBm"))
                        }
                    }
            ) {
                if (floorplanBitmap != null) {
                    Image(
                        bitmap = floorplanBitmap!!.asImageBitmap(),
                        contentDescription = "Pôdorys",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (floorplanBitmap == null) {
                        val step = 60f
                        var x = step
                        while (x < size.width) {
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(x, 0f), Offset(x, size.height), 1f)
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, y), Offset(size.width, y), 1f)
                            y += step
                        }
                    }
                    points.forEach { pt ->
                        val center = Offset(pt.xFraction * size.width, pt.yFraction * size.height)
                        val zoneColor = when {
                            pt.rssiDbm >= -60 -> Color(0xFF22C55E)
                            pt.rssiDbm >= -75 -> Color(0xFFEAB308)
                            else -> Color(0xFFEF4444)
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(zoneColor.copy(alpha = 0.65f), Color.Transparent),
                                center = center,
                                radius = 135f
                            ),
                            radius = 135f,
                            center = center
                        )
                        drawCircle(Color.White, 6f, center)
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectedNetworkScreen(
    info: ConnectedNetworkInfo,
    lanDevices: List<LanDevice>,
    roamingEvents: List<RoamingEvent>,
    speedStatus: String,
    isScanningLan: Boolean,
    onRunSpeedTest: () -> Unit,
    onScanLan: () -> Unit
) {
    val context = LocalContext.current
    var showQrDialog by remember { mutableStateOf(false) }
    var wifiPassword by remember { mutableStateOf("") }

    if (showQrDialog) {
        AlertDialog(
            containerColor = CardGlass,
            onDismissRequest = { showQrDialog = false },
            title = { Text("Zdieľať Wi-Fi cez QR kód") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sieť: ${info.ssid}", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = wifiPassword,
                        onValueChange = { wifiPassword = it },
                        label = { Text("Zadaj heslo k Wi-Fi") }
                    )
                    val qrBmp = remember(info.ssid, wifiPassword) {
                        QrGenerator.generateWifiQrBitmap(info.ssid, wifiPassword)
                    }
                    if (qrBmp != null) {
                        Image(bitmap = qrBmp.asImageBitmap(), contentDescription = "WiFi QR", modifier = Modifier.size(200.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) { Text("Zavrieť", color = NeonCyan) }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardGlass),
                border = BorderStroke(1.dp, CardGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Pripojená sieť: ${info.ssid}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                    Text("BSSID: ${info.bssid} | Link Speed: ${info.linkSpeedMbps} Mbps", fontSize = 13.sp, color = Color.LightGray)
                    Text("Lokálna IP: ${info.localIp} | Maska: ${info.subnetMask}", fontSize = 13.sp)
                    Text("Brána (Router): ${info.gatewayIp}", fontSize = 13.sp)
                    Text("DNS: ${info.dnsServers.joinToString()} -> ${info.dnsCheckDetail}", fontSize = 12.sp, color = if (info.isDnsSpoofed) NeonCrimson else NeonEmerald)
                    if (info.isCaptivePortal) {
                        Text("Detekovaný Captive Portal (prihlasovacia brána)!", color = NeonAmber, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(color = CardGlassBorder, modifier = Modifier.padding(vertical = 8.dp))
                    Text("Ping Router: ${info.routerPingMs} ms (Jitter ${info.routerJitterMs} ms, Loss ${info.routerLossPercent}%)", fontSize = 13.sp)
                    Text("Ping Internet: ${info.internetPingMs} ms (Jitter ${info.internetJitterMs} ms, Loss ${info.internetLossPercent}%)", fontSize = 13.sp)
                    Text("Verejná IP: ${info.publicIp} (${info.ispName}, ${info.country})", fontSize = 13.sp, color = NeonCyan)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRunSpeedTest) { Text("Speedtest") }
                        Text("↓ ${info.downloadMbps}  ↑ ${info.uploadMbps} Mbps ($speedStatus)", fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            if (info.gatewayIp.contains(".")) {
                                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("http://${info.gatewayIp}"))
                                context.startActivity(browserIntent)
                            }
                        }) { Text("Admin routera") }
                        OutlinedButton(onClick = { showQrDialog = true }) { Text("QR kód Wi-Fi") }
                    }
                }
            }
        }

        if (roamingEvents.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, CardGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Roaming Monitor (Prepínanie AP)", fontWeight = FontWeight.Bold)
                        roamingEvents.take(5).forEach { ev ->
                            Text("${ev.timestamp}: ${ev.fromBssid} -> ${ev.toBssid} (${ev.signalDbm} dBm)", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Button(onClick = onScanLan, enabled = !isScanningLan, modifier = Modifier.fillMaxWidth()) {
                Text(if (isScanningLan) "Skenujem LAN + mDNS..." else "Skenovať zariadenia v LAN (${lanDevices.size})")
            }
        }

        items(lanDevices) { dev ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardGlass),
                border = BorderStroke(1.dp, CardGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row {
                        Text("${dev.ipAddress} – ${dev.hostname}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(dev.serviceTag, fontSize = 11.sp, color = NeonCyan)
                    }
                    Text("MAC: ${dev.macAddress} | ${dev.vendor}", fontSize = 12.sp, color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
fun ToolboxAndCellularScreen(
    cellular: CellularInfo,
    lanDevices: List<LanDevice>,
    netAnalyzer: ConnectedNetworkAnalyzer
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var targetIp by remember { mutableStateOf("192.168.1.1") }
    var wolMac by remember { mutableStateOf("00:11:22:33:44:55") }
    var toolOutput by remember { mutableStateOf("Výstup nástrojov sa zobrazí tu...") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardGlass),
                border = BorderStroke(1.dp, CardGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Mobilná sieť (${cellular.operatorName})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Typ: ${cellular.networkType} | Pásmo: ${cellular.bandInfo} | Cell ID: ${cellular.cellId}", fontSize = 13.sp)
                    Text("RSRP: ${cellular.rsrpDbm ?: "-"} dBm | RSRQ: ${cellular.rsrqDb ?: "-"} dB | SINR: ${cellular.sinrDb ?: "-"} dB", fontSize = 13.sp, color = NeonEmerald)
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardGlass),
                border = BorderStroke(1.dp, CardGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sieťový Toolbox & SSL Inšpektor", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = targetIp,
                        onValueChange = { targetIp = it },
                        label = { Text("Cieľová IP alebo doména") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (lanDevices.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            lanDevices.take(3).forEach { dev ->
                                AssistChip(onClick = { targetIp = dev.ipAddress }, label = { Text(dev.ipAddress) })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Skenujem porty na $targetIp..."
                                val open = netAnalyzer.scanPorts(targetIp)
                                toolOutput = if (open.isEmpty()) "Žiadne rizikové porty na $targetIp nie sú otvorené."
                                else open.joinToString("\n") { "Port ${it.first}: ${it.second}" }
                            }
                        }) { Text("Porty", fontSize = 12.sp) }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Kontrolujem SSL/TLS certifikát pre $targetIp..."
                                val res = netAnalyzer.inspectSslCertificate(targetIp)
                                toolOutput = "${res.summary}\nVydavateľ: ${res.issuer}\nPlatnosť: ${res.validFrom} až ${res.validUntil}"
                            }
                        }) { Text("SSL/MITM", fontSize = 12.sp) }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Traceroute na $targetIp..."
                                toolOutput = netAnalyzer.runTraceroute(targetIp).joinToString("\n")
                            }
                        }) { Text("Trace", fontSize = 12.sp) }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "WHOIS pre $targetIp..."
                                toolOutput = netAnalyzer.runWhois(targetIp)
                            }
                        }) { Text("WHOIS", fontSize = 12.sp) }
                    }

                    HorizontalDivider(color = CardGlassBorder)
                    OutlinedTextField(
                        value = wolMac,
                        onValueChange = { wolMac = it },
                        label = { Text("Wake-on-LAN MAC adresa") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        scope.launch {
                            try {
                                netAnalyzer.sendWakeOnLan(wolMac)
                                Toast.makeText(context, "Magic Packet odoslaný na $wolMac", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Chyba: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text("Odoslať Wake-on-LAN") }

                    Surface(color = BgDeepSpace, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(toolOutput, modifier = Modifier.padding(10.dp), fontSize = 12.sp, color = NeonCyan)
                    }
                }
            }
        }
    }
}

@Composable
fun AuditExportScreen(
    connected: ConnectedNetworkInfo,
    wifiList: List<WifiNetworkItem>,
    lanDevices: List<LanDevice>,
    cellular: CellularInfo,
    watchdogRunning: Boolean,
    onToggleWatchdog: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val findings = remember(connected, wifiList) {
        buildList {
            if (connected.isDnsSpoofed) {
                add(
                    AuditFinding(
                        title = "Podvrhnutie DNS odpovedí (DNS Spoofing)",
                        severity = "KRITICKÉ RIZIKO",
                        description = "Systémový DNS server vracia inú IP adresu než overený šifrovaný DNS-over-HTTPS (DoH). Útočník môže presmerovať bankové alebo prihlasovacie stránky na falošný server.",
                        recommendation = "Zapni v nastaveniach Androidu 'Súkromný DNS' (napr. one.one.one.one alebo dns.google) alebo použi VPN."
                    )
                )
            }
            if (connected.isCaptivePortal) {
                add(
                    AuditFinding(
                        title = "Prihlasovacia brána (Captive Portal)",
                        severity = "UPOZORNENIE",
                        description = "Sieť zachytáva internetovú prevádzku a vyžaduje prihlásenie cez webový formulár (typické pre hotely, kaviarne a letiská).",
                        recommendation = "Po prihlásení do siete odporúčame okamžite zapnúť VPN."
                    )
                )
            }
            if (connected.routerLossPercent > 0) {
                add(
                    AuditFinding(
                        title = "Strata paketov na lokálny router (${connected.routerLossPercent}%)",
                        severity = "NESTABILITA",
                        description = "Časť dátových paketov sa stráca už medzi mobilom a Wi-Fi routerom. Spôsobuje to sekanie videohovorov, hier a pomalé načítanie stránok.",
                        recommendation = "Skontroluj graf kanálov v záložke Radar a prepni router na menej zarušený kanál alebo 5 GHz pásmo."
                    )
                )
            }
            wifiList.filter { it.isEvilTwinSuspect }.forEach {
                add(
                    AuditFinding(
                        title = "Podozrenie na Evil Twin útok: '${it.ssid}'",
                        severity = "VYSOKÉ RIZIKO",
                        description = "V dosahu sa nachádzajú viaceré prístupové body s rovnakým názvom '${it.ssid}', ale s odlišným zabezpečením (napr. jeden s heslom a druhý otvorený). Útočník sa snaží nalákať zariadenia na falošný klon siete.",
                        recommendation = "Nepripájaj sa k otvorenej verzii tejto siete a over BSSID (MAC adresu) originálneho routera."
                    )
                )
            }
            wifiList.filter { it.hasWps }.forEach {
                add(
                    AuditFinding(
                        title = "Aktívne zraniteľné WPS: '${it.ssid}'",
                        severity = "STREDNÉ RIZIKO",
                        description = "Funkcia WPS (pripojenie pomocou 8-miestneho PIN kódu) obsahuje známu kryptografickú slabinu, ktorá umožňuje prelomenie hesla k Wi-Fi útokom hrubou silou (Pixie Dust / Reaver).",
                        recommendation = "V administrácii routera vypni WPS a ponechaj iba WPA2-AES alebo WPA3."
                    )
                )
            }
            wifiList.filter { it.isFreeWifi || it.securityType.contains("WEP") }.forEach {
                add(
                    AuditFinding(
                        title = "Nešifrovaná alebo zastaraná sieť: '${it.ssid}' (${it.securityType})",
                        severity = "RIZIKO ODPOSLUCHU",
                        description = "Sieť nepoužíva moderné šifrovanie. Akákoľvek nešifrovaná komunikácia (HTTP, DNS dopyty) môže byť v okolí pasívne zachytená.",
                        recommendation = "Na verejnej Free Wi-Fi nezadávaj citlivé heslá bez aktívnej VPN."
                    )
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Bezpečnostný audit & Vysvetlenie slabín", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardGlass),
                border = BorderStroke(1.dp, CardGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Strážca siete na pozadí (Watchdog)", fontWeight = FontWeight.Bold, color = Color.White)
                        Text("Nepretržite sleduje okolie a upozorní notifikáciou na Evil Twin útoky", fontSize = 12.sp, color = Color.LightGray)
                    }
                    Switch(checked = watchdogRunning, onCheckedChange = onToggleWatchdog)
                }
            }
        }

        if (findings.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Výborný stav: Neboli zistené žiadne kritické bezpečnostné chyby ani slabiny.",
                        color = NeonEmerald,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(findings) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardGlass),
                    border = BorderStroke(1.dp, NeonCrimson.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Surface(color = NeonCrimson.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                                Text(item.severity, color = NeonCrimson, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Text("Čo to znamená: ${item.description}", fontSize = 12.sp, color = Color.LightGray)
                        Text("Odporúčanie: ${item.recommendation}", fontSize = 12.sp, color = NeonEmerald, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item {
            Button(
                onClick = { ReportExporter.exportPdfAndShare(context, connected, wifiList, lanDevices) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Exportovať a zdieľať PDF Report")
            }
        }

        item {
            OutlinedButton(
                onClick = { ReportExporter.exportHtmlAndShare(context, connected, wifiList, lanDevices, cellular) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Exportovať a zdieľať kompletný HTML Audit")
            }
        }
    }
}
