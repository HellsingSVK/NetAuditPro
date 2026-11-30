package com.netaudit.pro.data

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.netaudit.pro.model.CellularInfo
import com.netaudit.pro.model.ConnectedNetworkInfo
import com.netaudit.pro.model.LanDevice
import com.netaudit.pro.model.WifiNetworkItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    fun exportHtmlAndShare(
        context: Context,
        connected: ConnectedNetworkInfo,
        wifiList: List<WifiNetworkItem>,
        lanDevices: List<LanDevice>,
        cellular: CellularInfo
    ) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val html = buildString {
            append("<!DOCTYPE html><html><head><meta charset='UTF-8'><style>")
            append("body{font-family:sans-serif;background:#0f172a;color:#e2e8f0;padding:24px;}")
            append("h1,h2{color:#38bdf8;} table{width:100%;border-collapse:collapse;margin-bottom:24px;}")
            append("th,td{border:1px solid #334155;padding:8px;text-align:left;} th{background:#1e293b;}")
            append(".warn{color:#f87171;font-weight:bold;} .ok{color:#4ade80;}")
            append("</style></head><body>")
            append("<h1>NetAudit Pro v3 – Technický Audit Siete</h1><p>Vygenerované: $dateStr</p>")

            append("<h2>1. Pripojená Wi-Fi a Internet</h2><ul>")
            append("<li><b>SSID / BSSID:</b> ${connected.ssid} (${connected.bssid})</li>")
            append("<li><b>Lokálna IP / Brána / Maska:</b> ${connected.localIp} / ${connected.gatewayIp} / ${connected.subnetMask}</li>")
            append("<li><b>DNS servery:</b> ${connected.dnsServers.joinToString()} (${connected.dnsCheckDetail})</li>")
            append("<li><b>Rýchlosť:</b> Download ${connected.downloadMbps} Mbps | Upload ${connected.uploadMbps} Mbps | Link ${connected.linkSpeedMbps} Mbps</li>")
            append("<li><b>Odozva Router:</b> ${connected.routerPingMs} ms (Jitter ${connected.routerJitterMs} ms, Strata ${connected.routerLossPercent}%)</li>")
            append("<li><b>Odozva Internet:</b> ${connected.internetPingMs} ms (Jitter ${connected.internetJitterMs} ms, Strata ${connected.internetLossPercent}%)</li>")
            append("<li><b>Verejná IP / ISP:</b> ${connected.publicIp} (${connected.ispName}, ${connected.country})</li>")
            append("</ul>")

            append("<h2>2. Okolité Wi-Fi siete (${wifiList.size})</h2><table><tr><th>SSID</th><th>Typ</th><th>Pásmo/Kanál</th><th>Signál</th><th>Štandard</th><th>Bezpečnosť</th><th>Výrobca</th></tr>")
            wifiList.forEach { w ->
                val secClass = if (w.isEvilTwinSuspect || w.hasWps || w.isFreeWifi) "warn" else "ok"
                append("<tr><td>${w.ssid}</td><td>${w.category.shortBadge}</td><td>${w.band} (CH ${w.channel} / ${w.channelWidthMhz}MHz)</td><td>${w.rssiDbm} dBm (${w.estimatedDistanceMeters}m)</td><td>${w.wifiGeneration}</td><td class='$secClass'>${w.securityType}${if (w.hasWps) " + WPS" else ""}${if (w.isEvilTwinSuspect) " [EVIL TWIN!]" else ""}</td><td>${w.vendor}</td></tr>")
            }
            append("</table>")

            append("<h2>3. Zariadenia v lokálnej sieti LAN (${lanDevices.size})</h2><table><tr><th>IP Adresa</th><th>Názov</th><th>Služba</th><th>MAC</th><th>Výrobca</th></tr>")
            lanDevices.forEach { d ->
                append("<tr><td>${d.ipAddress}</td><td>${d.hostname}</td><td>${d.serviceTag}</td><td>${d.macAddress}</td><td>${d.vendor}</td></tr>")
            }
            append("</table>")

            append("<h2>4. Mobilná sieť (${cellular.operatorName})</h2>")
            append("<p>Typ: ${cellular.networkType} | Pásmo: ${cellular.bandInfo} | RSRP: ${cellular.rsrpDbm} dBm | RSRQ: ${cellular.rsrqDb} dB | SINR: ${cellular.sinrDb} dB</p>")
            append("</body></html>")
        }

        val file = File(context.cacheDir, "NetAudit_Report_v3.html")
        file.writeText(html)
        shareFile(context, file, "text/html")
    }

    fun exportPdfAndShare(
        context: Context,
        connected: ConnectedNetworkInfo,
        wifiList: List<WifiNetworkItem>,
        lanDevices: List<LanDevice>
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        val paint = Paint().apply { textSize = 11f }
        val titlePaint = Paint().apply { textSize = 16f; isFakeBoldText = true }

        var y = 40f
        canvas.drawText("NetAudit Pro v3 - Diagnostický PDF Report", 30f, y, titlePaint); y += 25f
        canvas.drawText("Pripojená sieť: ${connected.ssid} (${connected.bssid})", 30f, y, paint); y += 18f
        canvas.drawText("IP: ${connected.localIp} | Brána: ${connected.gatewayIp} | Verejná IP: ${connected.publicIp} (${connected.ispName})", 30f, y, paint); y += 18f
        canvas.drawText("Download: ${connected.downloadMbps} Mbps | Upload: ${connected.uploadMbps} Mbps | Ping Internet: ${connected.internetPingMs} ms", 30f, y, paint); y += 18f
        canvas.drawText("DNS Check: ${connected.dnsCheckDetail}", 30f, y, paint); y += 28f

        canvas.drawText("Nájdené Wi-Fi siete (${wifiList.size}):", 30f, y, titlePaint); y += 20f
        wifiList.take(15).forEach { w ->
            canvas.drawText("${w.ssid} [${w.category.shortBadge}] | ${w.band} CH${w.channel} | ${w.rssiDbm} dBm | ${w.securityType}", 30f, y, paint)
            y += 15f
        }
        y += 15f
        canvas.drawText("Zariadenia v LAN (${lanDevices.size}):", 30f, y, titlePaint); y += 20f
        lanDevices.take(12).forEach { d ->
            canvas.drawText("${d.ipAddress} | ${d.hostname} (${d.serviceTag}) | ${d.vendor}", 30f, y, paint)
            y += 15f
        }

        doc.finishPage(page)
        val file = File(context.cacheDir, "NetAudit_Report_v3.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf")
    }

    private fun shareFile(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Zdieľať NetAudit Report"))
    }
}
