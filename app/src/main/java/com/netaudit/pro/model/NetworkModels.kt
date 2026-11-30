package com.netaudit.pro.model

enum class NetworkCategory(
    val title: String,
    val shortBadge: String,
    val explanation: String
) {
    SECURE_WIFI(
        title = "Šifrovaná Wi-Fi",
        shortBadge = "Šifrovaná Wi-Fi",
        explanation = "Štandardný domáci alebo firemný Wi-Fi router chránený heslom (WPA2/WPA3). Komunikácia je šifrovaná a bezpečná."
    ),
    FREE_WIFI(
        title = "Free Wi-Fi (Otvorená)",
        shortBadge = "FREE Wi-Fi",
        explanation = "Otvorená verejná sieť bez hesla (Open). Dáta prenášané cez túto sieť nie sú šifrované na úrovni Wi-Fi – ktokoľvek v okolí ich môže zachytiť. Odporúčame používať VPN."
    ),
    MOBILE_HOTSPOT(
        title = "Mobilný Hotspot",
        shortBadge = "HOTSPOT",
        explanation = "Zdieľaný internet zo smartfónu (iPhone, Samsung, Xiaomi, Android) alebo prenosného LTE/5G modemu. Rozpoznané podľa názvu zariadenia alebo lokálne administratívnej MAC adresy."
    ),
    SECURITY_RISK(
        title = "Hrozba / Evil Twin / WPS",
        shortBadge = "RIZIKO",
        explanation = "Sieť vykazuje bezpečnostnú anomáliu: podozrenie na falošný klon siete (Evil Twin), aktívne zraniteľné WPS tlačidlo alebo zastarané šifrovanie WEP."
    )
}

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
    val isFreeWifi: Boolean,
    val isMobileHotspot: Boolean,
    val category: NetworkCategory,
    val vendor: String,
    val bestLat: Double? = null,
    val bestLon: Double? = null
)

data class ConnectedNetworkInfo(
    val ssid: String = "Nepripojené",
    val bssid: String = "-",
    val rssiDbm: Int = -100,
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
    val serviceTag: String,
    val vendor: String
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

data class HeatmapPoint(
    val xFraction: Float,
    val yFraction: Float,
    val rssiDbm: Int,
    val label: String
)

data class SslAuditResult(
    val host: String,
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validUntil: String,
    val isValidNow: Boolean,
    val isSuspectMitm: Boolean,
    val summary: String
)

data class AuditFinding(
    val title: String,
    val severity: String,
    val description: String,
    val recommendation: String
)
