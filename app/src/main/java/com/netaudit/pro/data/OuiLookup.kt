package com.netaudit.pro.data

object OuiLookup {
    private val ouiMap = mapOf(
        "00:1A:2B" to "Cisco Systems",
        "00:50:56" to "VMware",
        "04:D9:F5" to "ASUSTek Computer",
        "08:00:27" to "Oracle VirtualBox",
        "10:FE:ED" to "TP-Link Technologies",
        "14:CC:20" to "TP-Link Technologies",
        "18:E8:29" to "Ubiquiti Networks",
        "24:5A:4C" to "Ubiquiti Networks",
        "28:6C:07" to "Xiaomi Communications",
        "30:B5:C2" to "TP-Link Technologies",
        "34:CE:00" to "Xiaomi Communications",
        "3C:5A:B4" to "Google / Nest",
        "44:D9:E7" to "Ubiquiti Networks",
        "48:22:54" to "TP-Link Technologies",
        "50:C7:BF" to "TP-Link Technologies",
        "54:AF:97" to "TP-Link Technologies",
        "58:EF:68" to "Belkin / Linksys",
        "60:32:B1" to "TP-Link Technologies",
        "64:70:02" to "TP-Link Technologies",
        "68:FF:7B" to "TP-Link Technologies",
        "70:4F:57" to "TP-Link Technologies",
        "74:DA:88" to "Edimax Technology",
        "78:8A:20" to "Ubiquiti Networks",
        "80:2A:A8" to "Ubiquiti Networks",
        "84:16:F9" to "TP-Link Technologies",
        "88:71:B1" to "ARRIS / CommScope",
        "90:9A:4A" to "TP-Link Technologies",
        "94:83:C4" to "GL.iNet",
        "98:DA:C4" to "TP-Link Technologies",
        "A0:F3:C1" to "TP-Link Technologies",
        "AC:84:C6" to "TP-Link Technologies",
        "B0:95:75" to "TP-Link Technologies",
        "B4:FB:E4" to "Ubiquiti Networks",
        "B8:27:EB" to "Raspberry Pi Foundation",
        "BC:24:11" to "Proxmox Server",
        "C0:06:C3" to "TP-Link Technologies",
        "C4:E9:84" to "TP-Link Technologies",
        "CC:2D:E0" to "MikroTik (Routerboard)",
        "D4:CA:6D" to "MikroTik (Routerboard)",
        "D8:07:B6" to "TP-Link Technologies",
        "DC:A6:32" to "Raspberry Pi Trading",
        "E4:8D:8C" to "MikroTik (Routerboard)",
        "E8:48:B8" to "TP-Link Technologies",
        "EC:08:6B" to "TP-Link Technologies",
        "F0:9F:C2" to "Ubiquiti Networks",
        "F4:F2:6D" to "TP-Link Technologies",
        "FC:EC:DA" to "Ubiquiti Networks",
        "00:17:F2" to "Apple, Inc.",
        "28:CF:E9" to "Apple, Inc.",
        "3C:22:FB" to "Apple, Inc.",
        "24:F5:AA" to "Samsung Electronics",
        "50:01:BB" to "Samsung Electronics",
        "8C:F5:A3" to "Samsung Electronics",
        "00:E0:4C" to "Realtek Semiconductor",
        "00:1B:21" to "Intel Corporate",
        "3C:97:0E" to "Huawei Technologies",
        "48:46:FB" to "Huawei Technologies"
    )

    fun isLocallyAdministeredMac(mac: String?): Boolean {
        if (mac.isNullOrBlank() || mac.length < 2) return false
        val secondChar = mac.uppercase()[1]
        return secondChar in listOf('2', '6', 'A', 'E')
    }

    fun getVendor(mac: String?): String {
        if (mac.isNullOrBlank() || mac == "02:00:00:00:00:00") return "Lokálna / Mobilný Hotspot MAC"
        val clean = mac.uppercase().replace("-", ":")
        if (clean.length < 8) return "Neznámy výrobca"
        val prefix = clean.substring(0, 8)
        return ouiMap[prefix] ?: if (isLocallyAdministeredMac(clean)) "Mobilný Hotspot / Randomizovaná MAC" else "Neznámy výrobca ($prefix)"
    }
}
