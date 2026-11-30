package com.netaudit.pro.data

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.netaudit.pro.model.ConnectedNetworkInfo
import com.netaudit.pro.model.LanDevice
import com.netaudit.pro.model.RoamingEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

class ConnectedNetworkAnalyzer(private val context: Context) {

    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private var lastConnectedBssid: String? = null
    val roamingHistory = mutableListOf<RoamingEvent>()
    val ssid = wifiInfo?.ssid?.removeSurrounding("\"") ?: "Wi-Fi"
    @SuppressLint("MissingPermission")
    suspend fun inspectConnection(): ConnectedNetworkInfo = withContext(Dispatchers.IO) {
        val network = connectivityManager.activeNetwork ?: return@withContext ConnectedNetworkInfo()
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return@withContext ConnectedNetworkInfo()
        val linkProps: LinkProperties = connectivityManager.getLinkProperties(network) ?: return@withContext ConnectedNetworkInfo()

        @Suppress("DEPRECATION")
        val wifiInfo = wifiManager.connectionInfo
        val ssid = wifiInfo?.ssid?.removeSurrounding(""") ?: "Wi-Fi"
        val bssid = wifiInfo?.bssid ?: "-"
        val rssi = wifiInfo?.rssi ?: -100

        // Detekcia Roamingu (prechod medzi BSSID na rovnakom SSID)
        if (bssid != "-" && lastConnectedBssid != null && lastConnectedBssid != bssid) {
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            roamingHistory.add(0, RoamingEvent(time, ssid, lastConnectedBssid!!, bssid, rssi))
        }
        if (bssid != "-") lastConnectedBssid = bssid

        val ipv4Addr = linkProps.linkAddresses.firstOrNull { it.address is Inet4Address }
        val localIp = ipv4Addr?.address?.hostAddress ?: "-"
        val prefixLen = ipv4Addr?.prefixLength ?: 24
        val subnetMask = prefixToMask(prefixLen)

        val gatewayIp = linkProps.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress ?: "-"
        val dnsList = linkProps.dnsServers.mapNotNull { it.hostAddress }
        val isCaptive = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)

        // Ping na router a internet
        val routerStats = if (gatewayIp != "-") measurePingAndJitter(gatewayIp, 4) else Triple(-1.0, 0.0, 100)
        val internetStats = measurePingAndJitter("1.1.1.1", 4)

        // Kontrola DNS proti spoofingu (porovnanie systémového DNS s DoH Cloudflare)
        val (isSpoofed, dnsDetail) = checkDnsIntegrity()

        // Verejná IP + ISP
        val (pubIp, isp, country) = fetchPublicIpInfo()

        ConnectedNetworkInfo(
            ssid = ssid,
            bssid = bssid,
            localIp = localIp,
            gatewayIp = gatewayIp,
            subnetMask = subnetMask,
            dnsServers = dnsList,
            linkSpeedMbps = wifiInfo?.linkSpeed ?: 0,
            frequencyMhz = wifiInfo?.frequency ?: 0,
            isCaptivePortal = isCaptive,
            isDnsSpoofed = isSpoofed,
            dnsCheckDetail = dnsDetail,
            routerPingMs = routerStats.first,
            routerJitterMs = routerStats.second,
            routerLossPercent = routerStats.third,
            internetPingMs = internetStats.first,
            internetJitterMs = internetStats.second,
            internetLossPercent = internetStats.third,
            publicIp = pubIp,
            ispName = isp,
            country = country
        )
    }

    private fun prefixToMask(prefix: Int): String {
        val mask = -0x1 shl (32 - prefix)
        return "${(mask ushr 24) and 0xff}.${(mask ushr 16) and 0xff}.${(mask ushr 8) and 0xff}.${mask and 0xff}"
    }

    private fun measurePingAndJitter(host: String, count: Int): Triple<Double, Double, Int> {
        val times = mutableListOf<Double>()
        var lost = 0
        for (i in 0 until count) {
            val start = System.nanoTime()
            val reachable = try {
                InetAddress.getByName(host).isReachable(1000)
            } catch (_: Exception) {
                false
            }
            if (reachable) {
                val ms = (System.nanoTime() - start) / 1_000_000.0
                times.add(ms)
            } else {
                lost++
            }
        }
        if (times.isEmpty()) return Triple(-1.0, 0.0, 100)
        val avg = times.average()
        val variance = times.map { (it - avg) * (it - avg) }.average()
        val jitter = sqrt(variance)
        val lossPct = (lost * 100) / count
        return Triple(
            (avg * 10).toInt() / 10.0,
            (jitter * 10).toInt() / 10.0,
            lossPct
        )
    }

    private fun checkDnsIntegrity(): Pair<Boolean, String> {
        return try {
            val sysIp = InetAddress.getByName("example.com").hostAddress ?: ""
            val url = URL("https://cloudflare-dns.com/dns-query?name=example.com&type=A")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/dns-json")
                connectTimeout = 2500
                readTimeout = 2500
            }
            val body = conn.inputStream.bufferedReader().readText()
            val json = JSONObject(body)
            val answers = json.optJSONArray("Answer")
            val dohIps = mutableListOf<String>()
            if (answers != null) {
                for (i in 0 until answers.length()) {
                    dohIps.add(answers.getJSONObject(i).optString("data"))
                }
            }
            if (dohIps.isNotEmpty() && !dohIps.contains(sysIp)) {
                true to "POZOR: Systémové DNS ($sysIp) nesedí s DoH (${dohIps.first()})"
            } else {
                false to "Overené (Zhoda s DoH: $sysIp)"
            }
        } catch (_: Exception) {
            false to "DoH nedostupné (offline)"
        }
    }

    private fun fetchPublicIpInfo(): Triple<String, String, String> {
        return try {
            val conn = (URL("http://ip-api.com/json/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
            }
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            Triple(
                json.optString("query", "-"),
                json.optString("isp", "-"),
                json.optString("country", "-")
            )
        } catch (_: Exception) {
            Triple("Nedostupné", "-", "-")
        }
    }

    suspend fun runSpeedTest(onProgress: (String) -> Unit): Pair<Double, Double> = withContext(Dispatchers.IO) {
        onProgress("Testujem Download...")
        val downMbps = try {
            val url = URL("https://speed.cloudflare.com/__down?bytes=10000000")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 10000
            val start = System.nanoTime()
            val stream = conn.inputStream
            val buffer = ByteArray(8192)
            var totalBytes = 0L
            var read: Int
            while (stream.read(buffer).also { read = it } != -1) {
                totalBytes += read
            }
            stream.close()
            val seconds = (System.nanoTime() - start) / 1_000_000_000.0
            ((totalBytes * 8.0) / seconds / 1_000_000.0 * 10).toInt() / 10.0
        } catch (_: Exception) {
            0.0
        }

        onProgress("Testujem Upload...")
        val upMbps = try {
            val payload = ByteArray(2_000_000) { 0x41 }
            val url = URL("https://speed.cloudflare.com/__up")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 10000
            }
            val start = System.nanoTime()
            conn.outputStream.use { it.write(payload) }
            conn.responseCode
            val seconds = (System.nanoTime() - start) / 1_000_000_000.0
            ((payload.size * 8.0) / seconds / 1_000_000.0 * 10).toInt() / 10.0
        } catch (_: Exception) {
            0.0
        }
        onProgress("Hotovo")
        downMbps to upMbps
    }

    suspend fun scanLanDevices(localIp: String): List<LanDevice> = withContext(Dispatchers.IO) {
        if (!localIp.contains(".")) return@withContext emptyList()
        val prefix = localIp.substringBeforeLast(".")
        val activeIps = coroutineScope {
            (1..254).map { host ->
                async {
                    val ip = "$prefix.$host"
                    val alive = try {
                        InetAddress.getByName(ip).isReachable(180)
                    } catch (_: Exception) {
                        false
                    }
                    if (alive) ip else null
                }
            }.awaitAll().filterNotNull()
        }

        val arpMap = readArpTable()
        activeIps.map { ip ->
            val mac = arpMap[ip] ?: "Neznáma MAC (Android 10+ ochrana)"
            val hostName = try {
                val hn = InetAddress.getByName(ip).canonicalHostName
                if (hn == ip) "Zariadenie $ip" else hn
            } catch (_: Exception) {
                "Zariadenie $ip"
            }
            LanDevice(
                ipAddress = ip,
                macAddress = mac,
                hostname = hostName,
                vendor = OuiLookup.getVendor(mac)
            )
        }
    }

    private fun readArpTable(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            val file = File("/proc/net/arp")
            if (file.exists() && file.canRead()) {
                file.forEachLine { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4 && parts[0].contains(".")) {
                        result[parts[0]] = parts[3].uppercase()
                    }
                }
            }
        } catch (_: Exception) { }
        return result
    }

    suspend fun scanPorts(ip: String): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        val ports = mapOf(
            21 to "FTP (Nešifrovaný prenos súborov)",
            22 to "SSH (Vzdialený terminál)",
            23 to "Telnet (KRITICKÉ RIZIKO!)",
            53 to "DNS Server",
            80 to "HTTP Web Rozhranie",
            443 to "HTTPS Web Rozhranie",
            445 to "SMB (Zdieľanie súborov Windows)",
            554 to "RTSP (Stream IP kamery)",
            3389 to "RDP (Vzdialená plocha)",
            8080 to "HTTP Proxy / Admin"
        )
        ports.mapNotNull { (port, desc) ->
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 250)
                    port to desc
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun sendWakeOnLan(macAddress: String) = withContext(Dispatchers.IO) {
        val clean = macAddress.replace("-", ":")
        val hexParts = clean.split(":")
        if (hexParts.size != 6) throw IllegalArgumentException("Neplatná MAC adresa")
        val macBytes = hexParts.map { it.toInt(16).toByte() }.toByteArray()
        val packetBytes = ByteArray(6 + 16 * 6)
        for (i in 0..5) packetBytes[i] = 0xFF.toByte()
        for (i in 6 until packetBytes.size step 6) {
            System.arraycopy(macBytes, 0, packetBytes, i, 6)
        }
        DatagramSocket().use { socket ->
            socket.broadcast = true
            val packet = DatagramPacket(packetBytes, packetBytes.size, InetAddress.getByName("255.255.255.255"), 9)
            socket.send(packet)
        }
    }

    suspend fun runTraceroute(targetHost: String): List<String> = withContext(Dispatchers.IO) {
        val hops = mutableListOf<String>()
        for (ttl in 1..15) {
            try {
                val proc = Runtime.getRuntime().exec("ping -c 1 -t $ttl -W 1 $targetHost")
                val reader = BufferedReader(InputStreamReader(proc.inputStream))
                val output = reader.readText()
                val fromLine = output.lines().firstOrNull { it.contains("From ", ignoreCase = true) || it.contains("bytes from", ignoreCase = true) }
                hops.add("Hop $ttl: ${fromLine ?: "*"}")
                if (output.contains("bytes from", ignoreCase = true)) break
            } catch (e: Exception) {
                hops.add("Hop $ttl: Chyba (${e.message})")
                break
            }
        }
        hops
    }

    suspend fun runWhois(domainOrIp: String): String = withContext(Dispatchers.IO) {
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("whois.iana.org", 43), 3000)
                socket.getOutputStream().write("$domainOrIp\r\n".toByteArray())
                socket.getInputStream().bufferedReader().readText().take(1500)
            }
        } catch (e: Exception) {
            "WHOIS dopyt zlyhal: ${e.message}"
        }
    }
}
