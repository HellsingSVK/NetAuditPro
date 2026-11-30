package com.netaudit.pro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    secondary = Color(0xFF4ADE80),
                    background = Color(0xFF0B1120),
                    surface = Color(0xFF1E293B)
                )
            ) {
                NetAuditApp()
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

    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var radarSubMode by remember { mutableIntStateOf(0) } // 0 = Wi-Fi Radar, 1 = Channel Graph, 2 = BLE Radar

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
            delay(5000)
        }
    }

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = { Text("NetAudit Pro v2", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            wifiList = wifiScanner.triggerScanAndGetResults(currentLocation)
                            connectedInfo = netAnalyzer.inspectConnection()
                            cellularInfo = bleCellManager.readCellularInfo()
                            Toast.makeText(context, "Dáta aktualizované", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Obnoviť")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Radar, null) },
                    label = { Text("Radar") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Map, null) },
                    label = { Text("Heatmap") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Wifi, null) },
                    label = { Text("Sieť & LAN") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Build, null) },
                    label = { Text("Toolbox") }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Assessment, null) },
                    label = { Text("Audit") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> RadarAndChannelsScreen(
                    wifiList = wifiList,
                    bleList = bleList,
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

@Composable
fun RadarAndChannelsScreen(
    wifiList: List<WifiNetworkItem>,
    bleList: List<BleDeviceItem>,
    subMode: Int,
    recommendedChannel24: Int,
    onSelectMode: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = subMode == 0,
                onClick = { onSelectMode(0) },
                label = { Text("Wi-Fi (${wifiList.size})") }
            )
            FilterChip(
                selected = subMode == 1,
                onClick = { onSelectMode(1) },
                label = { Text("Kanály") }
            )
            FilterChip(
                selected = subMode == 2,
                onClick = { onSelectMode(2) },
                label = { Text("BLE (${bleList.size})") }
            )
        }

        if (subMode == 1) {
            // Graf zarušenia kanálov 2.4 GHz
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Zarušenie kanálov 2.4 GHz", fontWeight = FontWeight.Bold)
                    Text("Odporúčaný najčistejší kanál: CH $recommendedChannel24", color = Color(0xFF4ADE80), fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    val ch24Nets = wifiList.filter { it.band == "2.4 GHz" }
                    Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                        val w = size.width
                        val h = size.height - 20f
                        // Os X (kanály 1..13)
                        drawLine(Color.Gray, Offset(0f, h), Offset(w, h), 2f)
                        ch24Nets.forEachIndexed { idx, net ->
                            val centerX = ((net.channel.coerceIn(1, 13) - 1) / 12f) * (w - 60f) + 30f
                            val halfWidth = (w / 13f) * 2.1f
                            val strengthNorm = ((net.rssiDbm + 100) / 70f).coerceIn(0.1f, 1f)
                            val peakY = h - (h * strengthNorm)
                            val color = listOf(Color(0xFF38BDF8), Color(0xFF4ADE80), Color(0xFFF59E0B), Color(0xFFF87171))[idx % 4]

                            val path = Path().apply {
                                moveTo((centerX - halfWidth).coerceAtLeast(0f), h)
                                quadraticBezierTo(centerX, peakY - 25f, (centerX + halfWidth).coerceAtMost(w), h)
                            }
                            drawPath(path, color.copy(alpha = 0.25f))
                            drawPath(path, color, style = Stroke(3f))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        (1..13).forEach { ch ->
                            Text("$ch", fontSize = 10.sp, color = if (ch == recommendedChannel24) Color(0xFF4ADE80) else Color.Gray)
                        }
                    }
                }
            }
        } else {
            // Kruhový Wi-Fi / BLE Radar
            Canvas(modifier = Modifier.fillMaxWidth().height(185.dp).padding(vertical = 6.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val maxR = size.minDimension / 2.1f
                listOf(0.33f, 0.66f, 1f).forEach { factor ->
                    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), maxR * factor, center, style = Stroke(2f))
                }
                drawCircle(Color(0xFF4ADE80), 8f, center)

                if (subMode == 0) {
                    wifiList.take(15).forEachIndexed { idx, wifi ->
                        val angle = (idx * 137.5) * (Math.PI / 180.0)
                        val normDist = (wifi.estimatedDistanceMeters / 40.0).coerceIn(0.1, 1.0).toFloat()
                        val pos = Offset(
                            center.x + (maxR * normDist * cos(angle)).toFloat(),
                            center.y + (maxR * normDist * sin(angle)).toFloat()
                        )
                        val dotColor = if (wifi.isEvilTwinSuspect || wifi.hasWps) Color(0xFFF87171) else Color(0xFF38BDF8)
                        drawCircle(dotColor, 10f, pos)
                    }
                } else {
                    bleList.take(15).forEachIndexed { idx, ble ->
                        val angle = (idx * 97.5) * (Math.PI / 180.0)
                        val normDist = (ble.estimatedDistanceMeters / 25.0).coerceIn(0.1, 1.0).toFloat()
                        val pos = Offset(
                            center.x + (maxR * normDist * cos(angle)).toFloat(),
                            center.y + (maxR * normDist * sin(angle)).toFloat()
                        )
                        val dotColor = if (ble.isTrackerSuspect) Color(0xFFEF4444) else Color(0xFFA78BFA)
                        drawCircle(dotColor, 10f, pos)
                    }
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (subMode != 2) {
                items(wifiList) { w ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(w.ssid, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                Text("${w.rssiDbm} dBm (${w.signalPercent}%)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                            }
                            Text("BSSID: ${w.bssid} | Vzdialenosť: ~${w.estimatedDistanceMeters} m", fontSize = 12.sp, color = Color.LightGray)
                            Text("${w.band} | Kanál ${w.channel} (${w.channelWidthMhz} MHz) | ${w.wifiGeneration}", fontSize = 12.sp)
                            Text("Šifrovanie: ${w.securityType}${if (w.hasWps) " [WPS!]" else ""}${if (w.isMeshNode) " [MESH]" else ""}", fontSize = 12.sp)
                            Text("Výrobca: ${w.vendor}", fontSize = 12.sp, color = Color(0xFF38BDF8))
                            if (w.bestLat != null && w.bestLon != null) {
                                Text("Max signál GPS: ${"%.5f".format(w.bestLat)}, ${"%.5f".format(w.bestLon)}", fontSize = 11.sp, color = Color.Gray)
                            }
                            if (w.isEvilTwinSuspect) {
                                Text("VAROVANIE: Podozrenie na falošnú sieť (Evil Twin)!", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(bleList) { b ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row {
                                Text(b.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("${b.rssiDbm} dBm (~${b.estimatedDistanceMeters} m)", color = Color(0xFFA78BFA))
                            }
                            Text("Typ: ${b.deviceType} | TxPower: ${b.txPower} dBm", fontSize = 12.sp)
                            Text("MAC: ${b.macAddress} | Zachytené GPS zóny: ${b.seenLocationsCount}", fontSize = 12.sp, color = Color.Gray)
                            if (b.isTrackerSuspect) {
                                Text("ALARM: Neznámy sledovač sa pohybuje s tebou!", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HeatmapScreen(connectedInfo: ConnectedNetworkInfo) {
    val context = LocalContext.current
    var floorplanBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val points = remember { mutableStateListOf<HeatmapPoint>() }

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
        Text("Wi-Fi Heatmap (Tepelná mapa signálu)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("Aktuálny signál (${connectedInfo.ssid}): ${connectedInfo.rssiDbm} dBm. Ťukni na plochu nižšie na uloženie bodu.", fontSize = 12.sp, color = Color.LightGray)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { imagePicker.launch("image/*") }) { Text("Nahrať pôdorys") }
            OutlinedButton(onClick = { points.clear() }) { Text("Vymazať body (${points.size})") }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            color = Color(0xFF1E293B),
            shape = RoundedCornerShape(12.dp)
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
                    // Mriežka ak nie je nahraný obrázok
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
                    // Vykreslenie tepelných zón
                    points.forEach { pt ->
                        val center = Offset(pt.xFraction * size.width, pt.yFraction * size.height)
                        val zoneColor = when {
                            pt.rssiDbm >= -60 -> Color(0xFF22C55E) // Zelená - výborný
                            pt.rssiDbm >= -75 -> Color(0xFFEAB308) // Žltá - stredný
                            else -> Color(0xFFEF4444)              // Červená - slabý
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(zoneColor.copy(alpha = 0.65f), Color.Transparent),
                                center = center,
                                radius = 130f
                            ),
                            radius = 130f,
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
                TextButton(onClick = { showQrDialog = false }) { Text("Zavrieť") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Pripojená sieť: ${info.ssid}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("BSSID: ${info.bssid} | Link Speed: ${info.linkSpeedMbps} Mbps", fontSize = 13.sp)
                    Text("Lokálna IP: ${info.localIp} | Maska: ${info.subnetMask}", fontSize = 13.sp)
                    Text("Brána (Router): ${info.gatewayIp}", fontSize = 13.sp)
                    Text("DNS: ${info.dnsServers.joinToString()} -> ${info.dnsCheckDetail}", fontSize = 12.sp, color = if (info.isDnsSpoofed) Color.Red else Color(0xFF4ADE80))
                    if (info.isCaptivePortal) {
                        Text("Detekovaný Captive Portal (prihlasovacia brána)!", color = Color.Yellow, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("Ping Router: ${info.routerPingMs} ms (Jitter ${info.routerJitterMs} ms, Loss ${info.routerLossPercent}%)", fontSize = 13.sp)
                    Text("Ping Internet: ${info.internetPingMs} ms (Jitter ${info.internetJitterMs} ms, Loss ${info.internetLossPercent}%)", fontSize = 13.sp)
                    Text("Verejná IP: ${info.publicIp} (${info.ispName}, ${info.country})", fontSize = 13.sp, color = Color(0xFF38BDF8))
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
                Card(modifier = Modifier.fillMaxWidth()) {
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
            Button(onClick = onScanLan, enabled = !isScanningLan) {
                Text(if (isScanningLan) "Skenujem LAN + mDNS..." else "Skenovať zariadenia v LAN (${lanDevices.size})")
            }
        }

        items(lanDevices) { dev ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row {
                        Text("${dev.ipAddress} – ${dev.hostname}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(dev.serviceTag, fontSize = 11.sp, color = Color(0xFF38BDF8))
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
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Mobilná sieť (${cellular.operatorName})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Typ: ${cellular.networkType} | Pásmo: ${cellular.bandInfo} | Cell ID: ${cellular.cellId}", fontSize = 13.sp)
                    Text("RSRP: ${cellular.rsrpDbm ?: "-"} dBm | RSRQ: ${cellular.rsrqDb ?: "-"} dB | SINR: ${cellular.sinrDb ?: "-"} dB", fontSize = 13.sp, color = Color(0xFF4ADE80))
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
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
                        }) { Text("Porty") }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Kontrolujem SSL/TLS certifikát pre $targetIp..."
                                val res = netAnalyzer.inspectSslCertificate(targetIp)
                                toolOutput = "${res.summary}\nVydavateľ: ${res.issuer}\nPlatnosť: ${res.validFrom} až ${res.validUntil}"
                            }
                        }) { Text("SSL/MITM") }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Traceroute na $targetIp..."
                                toolOutput = netAnalyzer.runTraceroute(targetIp).joinToString("\n")
                            }
                        }) { Text("Trace") }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "WHOIS pre $targetIp..."
                                toolOutput = netAnalyzer.runWhois(targetIp)
                            }
                        }) { Text("WHOIS") }
                    }

                    HorizontalDivider()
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

                    Surface(color = Color(0xFF0F172A), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(toolOutput, modifier = Modifier.padding(10.dp), fontSize = 12.sp, color = Color(0xFF38BDF8))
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
    val issues = remember(connected, wifiList) {
        buildList {
            if (connected.isDnsSpoofed) add("KRITICKÉ: Detekované podvrhnutie DNS odpovedí!")
            if (connected.isCaptivePortal) add("UPOZORNENIE: Sieť vyžaduje prihlásenie cez Captive Portal.")
            if (connected.routerLossPercent > 0) add("NESTABILITA: Strata paketov na lokálny router (${connected.routerLossPercent}%).")
            wifiList.filter { it.isEvilTwinSuspect }.forEach { add("BEZPEČNOSŤ: Podozrenie na Evil Twin pre sieť ${it.ssid} (${it.bssid}).") }
            wifiList.filter { it.hasWps }.forEach { add("SLABINA: Sieť ${it.ssid} má aktívne zraniteľné WPS.") }
            wifiList.filter { it.securityType.contains("Open") || it.securityType.contains("WEP") }.forEach {
                add("NEŠIFROVANÉ: Sieť ${it.ssid} používa ${it.securityType}.")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Bezpečnostný audit & Strážca siete", fontWeight = FontWeight.Bold, fontSize = 18.sp)

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strážca siete na pozadí (Watchdog)", fontWeight = FontWeight.Bold)
                    Text("Upozorní notifikáciou na Evil Twin útoky", fontSize = 12.sp, color = Color.Gray)
                }
                Switch(checked = watchdogRunning, onCheckedChange = onToggleWatchdog)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (issues.isEmpty()) {
                    Text("Neboli zistené žiadne kritické bezpečnostné chyby.", color = Color(0xFF4ADE80))
                } else {
                    issues.forEach { issue ->
                        Text("• $issue", color = Color(0xFFF87171), fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
            }
        }

        Button(
            onClick = { ReportExporter.exportPdfAndShare(context, connected, wifiList, lanDevices) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Exportovať a zdieľať PDF Report")
        }

        OutlinedButton(
            onClick = { ReportExporter.exportHtmlAndShare(context, connected, wifiList, lanDevices, cellular) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Exportovať a zdieľať kompletný HTML Audit")
        }
    }
}
