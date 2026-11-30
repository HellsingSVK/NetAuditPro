package com.netaudit.pro.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.location.Location
import android.os.Build
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import com.netaudit.pro.model.BleDeviceItem
import com.netaudit.pro.model.CellularInfo
import kotlin.math.pow
import kotlin.math.roundToInt

class BleAndCellularManager(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    private val bleDevices = mutableMapOf<String, BleDeviceItem>()
    private val trackerLocations = mutableMapOf<String, MutableList<Pair<Double, Double>>>()
    private var scanCallback: ScanCallback? = null

    @SuppressLint("MissingPermission")
    fun startBleScan(getLocation: () -> Location?, onUpdate: (List<BleDeviceItem>) -> Unit) {
        val scanner = bluetoothManager?.adapter?.bluetoothLeScanner ?: return
        stopBleScan()

        scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val mac = device.address ?: return
                val record = result.scanRecord
                val name = record?.deviceName ?: device.name ?: "Neznáme BLE zariadenie"
                val txPower = if (result.txPower != ScanResult.TX_POWER_NOT_PRESENT) result.txPower else -59

                // Výpočet vzdialenosti podľa RSSI a TxPower
                val ratio = (txPower - result.rssi) / 20.0
                val dist = (10.0.pow(ratio) * 10.0).roundToInt() / 10.0

                // Identifikácia typu zariadenia a trackerov (Apple AirTag / Samsung SmartTag / Tile)
                val mfgData = record?.manufacturerSpecificData
                val isAppleTracker = mfgData?.get(0x004C) != null && name == "Neznáme BLE zariadenie"
                val isSamsungTracker = mfgData?.get(0x0075) != null && name == "Neznáme BLE zariadenie"
                val isTile = record?.serviceUuids?.any { it.toString().contains("FEED", ignoreCase = true) } == true

                val deviceType = when {
                    isAppleTracker -> "Apple FindMy / AirTag"
                    isSamsungTracker -> "Samsung SmartTag"
                    isTile -> "Tile Tracker"
                    name.contains("Watch", true) || name.contains("Band", true) -> "Smart Hodinky / Náramok"
                    name.contains("Buds", true) || name.contains("Pods", true) || name.contains("Head", true) -> "Slúchadlá"
                    name.contains("TV", true) -> "Smart TV"
                    else -> "BLE Príslušenstvo"
                }

                // Sledovanie pohybu neznámeho trackera cez GPS zóny (>300m od seba)
                val loc = getLocation()
                if (loc != null && (isAppleTracker || isSamsungTracker || isTile)) {
                    val list = trackerLocations.getOrPut(mac) { mutableListOf() }
                    val isNewZone = list.none { (lat, lon) ->
                        val res = FloatArray(1)
                        Location.distanceBetween(lat, lon, loc.latitude, loc.longitude, res)
                        res[0] < 300f
                    }
                    if (isNewZone) {
                        list.add(loc.latitude to loc.longitude)
                    }
                }
                val zonesCount = trackerLocations[mac]?.size ?: 0
                val isStalkingSuspect = zonesCount >= 3

                bleDevices[mac] = BleDeviceItem(
                    name = name,
                    macAddress = mac,
                    rssiDbm = result.rssi,
                    txPower = txPower,
                    estimatedDistanceMeters = dist.coerceIn(0.1, 100.0),
                    deviceType = deviceType,
                    batteryPercent = null,
                    isTrackerSuspect = isStalkingSuspect,
                    seenLocationsCount = zonesCount,
                    lastSeenTimestamp = System.currentTimeMillis()
                )
                onUpdate(bleDevices.values.sortedByDescending { it.rssiDbm })
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, scanCallback)
    }

    @SuppressLint("MissingPermission")
    fun stopBleScan() {
        scanCallback?.let {
            bluetoothManager?.adapter?.bluetoothLeScanner?.stopScan(it)
        }
        scanCallback = null
    }

    @SuppressLint("MissingPermission")
    fun readCellularInfo(): CellularInfo {
        return try {
            val opName = telephonyManager.networkOperatorName.ifEmpty { "Neznámy operátor" }
            val allCells = telephonyManager.allCellInfo ?: emptyList()
            val registered = allCells.firstOrNull { it.isRegistered }

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && registered is CellInfoNr -> {
                    val ss = registered.cellSignalStrength as CellSignalStrengthNr
                    val id = registered.cellIdentity as android.telephony.CellIdentityNr
                    val bands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        id.bands.joinToString(",") { "N$it" }
                    } else "5G NR"
                    CellularInfo(
                        operatorName = opName,
                        networkType = "5G NR",
                        bandInfo = bands.ifEmpty { "5G" },
                        cellId = id.nci.toString(),
                        rsrpDbm = ss.ssRsrp,
                        rsrqDb = ss.ssRsrq,
                        sinrDb = ss.ssSinr
                    )
                }
                registered is CellInfoLte -> {
                    val ss: CellSignalStrengthLte = registered.cellSignalStrength
                    val id = registered.cellIdentity
                    val bands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        id.bands.joinToString(",") { "B$it" }
                    } else "LTE"
                    CellularInfo(
                        operatorName = opName,
                        networkType = "4G LTE",
                        bandInfo = bands.ifEmpty { "LTE" },
                        cellId = id.ci.toString(),
                        rsrpDbm = ss.rsrp,
                        rsrqDb = ss.rsrq,
                        sinrDb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ss.rssnr else null
                    )
                }
                else -> CellularInfo(operatorName = opName, networkType = "4G/5G (Čaká na CellInfo)")
            }
        } catch (_: Exception) {
            CellularInfo(networkType = "Vyžaduje povolenie Polohy a Telefónu")
        }
    }
}
