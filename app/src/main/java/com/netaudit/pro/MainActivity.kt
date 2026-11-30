package com.netaudit.pro

import android.Manifest
import android.annotation.SuppressLint
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.location.LocationServices
import com.netaudit.pro.data.*
import com.netaudit.pro.model.*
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
    var radarModeBle by remember { mutableStateOf(false) }

    var wifiList by remember { mutableStateOf<List<WifiNetworkItem>>(emptyList()) }
    var bleList by remember { mutableStateOf<List<BleDeviceItem>>(emptyList()) }
    var connectedInfo by remember { mutableStateOf(ConnectedNetworkInfo()) }
    var lanDevices by remember { mutableStateOf<List<LanDevice>>(emptyList()) }
    var cellularInfo by remember { mutableStateOf(CellularInfo()) }
    var speedStatus by remember { mutableStateOf("Pripravený") }
    var isScanningLan by remember { mutableStateOf(false) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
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
                title = { Text("NetAudit Pro", fontWeight = FontWeight.Bold) },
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
                    icon = { Icon(Icons.Default.Wifi, null) },
                    label = { Text("Sieť & LAN") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Build, null) },
                    label = { Text("Toolbox & 5G") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Assessment, null) },
                    label = { Text("Audit") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> RadarScreen(
                    wifiList = wifiList,
                    bleList = bleList,
                    radarModeBle = radarModeBle,
                    onToggleMode = { radarModeBle = it }
                )
                1 -> ConnectedNetworkScreen(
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
                2 -> ToolboxAndCellularScreen(
                    cellular = cellularInfo,
                    lanDevices = lanDevices,
                    netAnalyzer = netAnalyzer
                )
                3 -> AuditExportScreen(
                    connected = connectedInfo,
                    wifiList = wifiList,
                    lanDevices = lanDevices,
                    cellular = cellularInfo
                )
            }
        }
    }
}

@Composable
fun RadarScreen(
    wifiList: List<WifiNetworkItem>,
    bleList: List<BleDeviceItem>,
    radarModeBle: Boolean,
    onToggleMode: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !radarModeBle,
                onClick = { onToggleMode(false) },
                label = { Text("Wi-Fi (${wifiList.size})") }
            )
            FilterChip(
                selected = radarModeBle,
                onClick = { onToggleMode(true) },
                label = { Text("Bluetooth BLE (${bleList.size})") }
            )
        }

        // Vizuálny kruhový radar
        Canvas(modifier = Modifier.fillMaxWidth().height(190.dp).padding(vertical = 8.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val maxR = size.minDimension / 2.1f
            listOf(0.33f, 0.66f, 1f).forEach { factor ->
                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), maxR * factor, center, style = Stroke(2f))
            }
            drawCircle(Color(0xFF4ADE80), 8f, center)

            if (!radarModeBle) {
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

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!radarModeBle) {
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
fun ConnectedNetworkScreen(
    info: ConnectedNetworkInfo,
    lanDevices: List<LanDevice>,
    roamingEvents: List<RoamingEvent>,
    speedStatus: String,
    isScanningLan: Boolean,
    onRunSpeedTest: () -> Unit,
    onScanLan: () -> Unit
) {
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = onRunSpeedTest) { Text("Speedtest") }
                        Text("↓ ${info.downloadMbps} Mbps  ↑ ${info.uploadMbps} Mbps ($speedStatus)", fontSize = 13.sp)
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onScanLan, enabled = !isScanningLan) {
                    Text(if (isScanningLan) "Skenujem LAN..." else "Skenovať zariadenia v LAN (${lanDevices.size})")
                }
            }
        }

        items(lanDevices) { dev ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("${dev.ipAddress} – ${dev.hostname}", fontWeight = FontWeight.Bold)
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
                    Text("Sieťový Toolbox", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = targetIp,
                        onValueChange = { targetIp = it },
                        label = { Text("Cieľová IP alebo doména") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (lanDevices.isNotEmpty()) {
                        Text("Rýchly výber z LAN:", fontSize = 12.sp, color = Color.Gray)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            lanDevices.take(3).forEach { dev ->
                                AssistChip(onClick = { targetIp = dev.ipAddress }, label = { Text(dev.ipAddress) })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Skenujem porty na $targetIp..."
                                val open = netAnalyzer.scanPorts(targetIp)
                                toolOutput = if (open.isEmpty()) "Žiadne rizikové porty na $targetIp nie sú otvorené."
                                else open.joinToString("\n") { "Port ${it.first}: ${it.second}" }
                            }
                        }) { Text("Port Scan") }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "Spúšťam Traceroute na $targetIp..."
                                toolOutput = netAnalyzer.runTraceroute(targetIp).joinToString("\n")
                            }
                        }) { Text("Traceroute") }

                        Button(onClick = {
                            scope.launch {
                                toolOutput = "WHOIS dopyt pre $targetIp..."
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
    cellular: CellularInfo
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
        Text("Bezpečnostný a technický audit", fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
