package com.netaudit.pro.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import com.netaudit.pro.model.NetworkCategory
import com.netaudit.pro.model.WifiNetworkItem
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

class WifiScannerManager(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val bestSignalMap = mutableMapOf<String, Triple<Int, Double, Double>>()

    @SuppressLint("MissingPermission")
    fun triggerScanAndGetResults(currentLocation: Location?): List<WifiNetworkItem> {
        @Suppress("DEPRECATION")
        wifiManager.startScan()
        val rawResults = wifiManager.scanResults ?: emptyList()

        val bySsid = rawResults.filter { !it.SSID.isNullOrEmpty() }.groupBy { it.SSID }

        return rawResults.map { sr ->
            val ssid = if (sr.SSID.isNullOrEmpty()) "<Skrytá sieť>" else sr.SSID
            val isHidden = sr.SSID.isNullOrEmpty()
            val freq = sr.frequency
            val band = when (freq) {
                in 2400..2500 -> "2.4 GHz"
                in 5150..5895 -> "5 GHz"
                in 5925..7125 -> "6 GHz"
                else -> "Neznáme"
            }
            val channel = frequencyToChannel(freq)
            val widthMhz = when (sr.channelWidth) {
                ScanResult.CHANNEL_WIDTH_20MHZ -> 20
                ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                ScanResult.CHANNEL_WIDTH_80MHZ -> 80
                ScanResult.CHANNEL_WIDTH_160MHZ -> 160
                ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
                else -> if (Build.VERSION.SDK_INT >= 33 && sr.channelWidth == 5) 320 else 20
            }

            val generation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                when (sr.wifiStandard) {
                    ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4"
                    ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5"
                    ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6/6E"
                    ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7"
                    else -> "Legacy"
                }
            } else "Wi-Fi 4/5"

            val security = parseSecurity(sr.capabilities)
            val hasWps = sr.capabilities.contains("WPS", ignoreCase = true)

            val sameSsidGroup = if (!isHidden) bySsid[sr.SSID].orEmpty() else emptyList()
            val isMesh = sameSsidGroup.size > 1 && sameSsidGroup.map { parseSecurity(it.capabilities) }.distinct().size == 1
            val isEvilTwin = sameSsidGroup.size > 1 && sameSsidGroup.map { parseSecurity(it.capabilities) }.distinct().size > 1

            val isFreeWifi = security.startsWith("Open")
            val isMobileHotspot = detectMobileHotspot(ssid, sr.BSSID, isMesh)

            val category = when {
                isEvilTwin || hasWps || security.startsWith("WEP") -> NetworkCategory.SECURITY_RISK
                isFreeWifi -> NetworkCategory.FREE_WIFI
                isMobileHotspot -> NetworkCategory.MOBILE_HOTSPOT
                else -> NetworkCategory.SECURE_WIFI
            }

            val exp = (27.55 - (20.0 * log10(freq.toDouble())) + abs(sr.level)) / 20.0
            val dist = (10.0.pow(exp) * 10.0).roundToInt() / 10.0

            if (currentLocation != null) {
                val prev = bestSignalMap[sr.BSSID]
                if (prev == null || sr.level > prev.first) {
                    bestSignalMap[sr.BSSID] = Triple(sr.level, currentLocation.latitude, currentLocation.longitude)
                }
            }
            val bestGps = bestSignalMap[sr.BSSID]

            WifiNetworkItem(
                ssid = ssid,
                bssid = sr.BSSID ?: "00:00:00:00:00:00",
                isHidden = isHidden,
                rssiDbm = sr.level,
                signalPercent = ((sr.level + 100) * 2).coerceIn(0, 100),
                estimatedDistanceMeters = dist.coerceIn(0.2, 500.0),
                frequencyMhz = freq,
                band = band,
                channel = channel,
                channelWidthMhz = widthMhz,
                wifiGeneration = generation,
                securityType = security,
                hasWps = hasWps,
                isEvilTwinSuspect = isEvilTwin,
                isMeshNode = isMesh,
                isFreeWifi = isFreeWifi,
                isMobileHotspot = isMobileHotspot,
                category = category,
                vendor = OuiLookup.getVendor(sr.BSSID),
                bestLat = bestGps?.second,
                bestLon = bestGps?.third
            )
        }.sortedByDescending { it.rssiDbm }
    }

    private fun detectMobileHotspot(ssid: String, bssid: String?, isMesh: Boolean): Boolean {
        if (isMesh) return false
        val lower = ssid.lowercase()
        val hotspotKeywords = listOf(
            "iphone", "ipad", "galaxy", "samsung", "xiaomi", "redmi", "poco",
            "huawei", "honor", "pixel", "oneplus", "realme", "oppo", "vivo",
            "hotspot", "androidap", "mi ", "motorola", "sony xperia"
        )
        if (hotspotKeywords.any { lower.contains(it) }) return true
        // Android a iOS pri zdieľaní hotspotu používajú lokálne administrovanú MAC adresu (2., 6., A, E na druhom znaku)
        return OuiLookup.isLocallyAdministeredMac(bssid)
    }

    fun recommendBest24GhzChannel(networks: List<WifiNetworkItem>): Int {
        val candidates = listOf(1, 6, 11)
        val ch24 = networks.filter { it.band == "2.4 GHz" }
        return candidates.minByOrNull { cand ->
            ch24.sumOf { net ->
                val diff = abs(net.channel - cand)
                if (diff <= 2) (100 + net.rssiDbm).coerceAtLeast(1) * (3 - diff) else 0
            }
        } ?: 1
    }

    private fun parseSecurity(cap: String): String {
        return when {
            cap.contains("SAE") || cap.contains("WPA3") -> "WPA3"
            cap.contains("WPA2") -> "WPA2"
            cap.contains("WPA") -> "WPA"
            cap.contains("WEP") -> "WEP (Zastarané!)"
            else -> "Open (Nešifrované!)"
        }
    }

    private fun frequencyToChannel(freq: Int): Int {
        return when {
            freq == 2484 -> 14
            freq in 2412..2472 -> (freq - 2407) / 5
            freq in 5180..5885 -> (freq - 5000) / 5
            freq in 5955..7115 -> (freq - 5950) / 5
            else -> 0
        }
    }
}
