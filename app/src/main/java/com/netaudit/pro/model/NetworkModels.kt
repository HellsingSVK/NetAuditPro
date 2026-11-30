package com.netaudit.pro.model

data class WifiNetworkItem(
    val ssid: String,
    val bssid: String,
    val isHidden: Boolean,
    val rssiDbm: Int,
    val signalPercent: Int,
    val estimatedDistanceMeters: Double,
    val frequencyMhz: Int,
    val band: String,
    val channel: Int,
    val channelWidthMhz: Int,
    val wifiGeneration: String,
    val securityType: String,
    val hasWps: Boolean,
    val isEvilTwinSuspect: Boolean,
    val isMeshNode: Boolean,
    val vendor: String,
    val bestLat: Double? = null,
    val bestLon: Double? = null
)

data class ConnectedNetworkInfo(
    val ssid: String = "Nepripojené",
    val bssid: String = "-",
    val localIp: String = "-",
    val gatewayIp: String = "-",
    val subnetMask: String = "-",
    val dnsServers: List<String> = emptyList(),
    val linkSpeedMbps: Int = 0,
    val frequencyMhz: Int = 0,
    val isCaptivePortal: Boolean = false,
    val isDnsSpoofed: Boolean = false,
    val dnsCheckDetail: String = "Čaká na test",
    val routerPingMs: Double = -1.0,
    val routerJitterMs: Double = 0.0,
    val routerLossPercent: Int = 0,
    val internetPingMs: Double = -1.0,
    val internetJitterMs: Double = 0.0,
    val internetLossPercent: Int = 0,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val publicIp: String = "-",
    val ispName: String = "-",
    val country: String = "-"
)

data class LanDevice(
    val ipAddress: String,
    val macAddress: String,
    val hostname: String,
    val vendor: String,
    val openPorts: List<Pair<Int, String>> = emptyList()
)

data class BleDeviceItem(
    val name: String,
    val macAddress: String,
    val rssiDbm: Int,
    val txPower: Int,
    val estimatedDistanceMeters: Double,
    val deviceType: String,
    val batteryPercent: Int?,
    val isTrackerSuspect: Boolean,
    val seenLocationsCount: Int,
    val lastSeenTimestamp: Long
)

data class CellularInfo(
    val operatorName: String = "-",
    val networkType: String = "Nedostupné",
    val bandInfo: String = "-",
    val cellId: String = "-",
    val rsrpDbm: Int? = null,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null
)

data class RoamingEvent(
    val timestamp: String,
    val ssid: String,
    val fromBssid: String,
    val toBssid: String,
    val signalDbm: Int
)
