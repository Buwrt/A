package com.lineflash.pro.usb

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class UsbHelper(private val context: Context) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val _devices = MutableStateFlow<List<UsbDeviceInfo>>(emptyList())
    val devices: StateFlow<List<UsbDeviceInfo>> = _devices.asStateFlow()
    private val _permissionGranted = MutableStateFlow(false)
    val permissionGranted: StateFlow<Boolean> = _permissionGranted.asStateFlow()
    private val _attached = MutableStateFlow(false)
    val attached: StateFlow<Boolean> = _attached.asStateFlow()
    private val _deviceType = MutableStateFlow(DeviceType.UNKNOWN)
    val deviceType: StateFlow<DeviceType> = _deviceType.asStateFlow()

    @Volatile
    private var activeTransport: UsbTransport? = null
    val transport: UsbTransport? get() = activeTransport

    private var currentDevice: UsbDevice? = null
    private var receiver: BroadcastReceiver? = null
    private var lastDeviceKey = ""
    private var lastType = DeviceType.UNKNOWN
    private var refreshing = false

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun start() {
        if (receiver != null) return
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        val newReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED -> refresh()
                    UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                        closeTransport()
                        refresh()
                    }
                    ACTION_USB_PERMISSION -> {
                        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                        _permissionGranted.value = granted
                        if (granted) refresh() else Log.w(TAG, "USB permission denied")
                    }
                }
            }
        }
        receiver = newReceiver
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(newReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(newReceiver, filter)
        }
        refresh()
    }

    fun stop() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        closeTransport()
    }

    @Synchronized
    fun refresh() {
        if (refreshing) return
        refreshing = true
        try {
            val connected = usbManager.deviceList.values.toList()
            _devices.value = connected.map { device ->
                UsbDeviceInfo(
                    vendorId = device.vendorId,
                    productId = device.productId,
                    deviceName = device.deviceName ?: "unknown",
                    type = UsbTransport.classify(device),
                    label = UsbDeviceInfo.vendorLabel(device.vendorId),
                )
            }
            _attached.value = connected.isNotEmpty()

            val newDevice = connected.firstOrNull { UsbTransport.classify(it) != DeviceType.UNKNOWN }
            val newType = newDevice?.let(UsbTransport::classify) ?: DeviceType.UNKNOWN
            val newKey = newDevice?.let { "${it.vendorId}:${it.productId}:${it.deviceName}" } ?: ""
            val changed = newKey != lastDeviceKey || newType != lastType
            _deviceType.value = newType

            if (changed) {
                if (lastType != DeviceType.UNKNOWN || lastDeviceKey.isNotEmpty()) {
                    Log.i(TAG, "Device changed: $lastType -> $newType ($lastDeviceKey -> $newKey)")
                }
                closeTransport()
                currentDevice = newDevice
                lastDeviceKey = newKey
                lastType = newType
                _permissionGranted.value = newDevice?.let(usbManager::hasPermission) == true
                when {
                    newDevice == null -> Unit
                    usbManager.hasPermission(newDevice) -> openTransportFor(newDevice)
                    else -> autoRequestPermission(newDevice)
                }
            } else if (newDevice != null) {
                val granted = usbManager.hasPermission(newDevice)
                _permissionGranted.value = granted
                if (granted && activeTransport == null) openTransportFor(newDevice)
            } else {
                currentDevice = null
                _permissionGranted.value = false
            }
        } catch (error: Exception) {
            Log.e(TAG, "Unable to refresh USB devices", error)
            closeTransport()
            _permissionGranted.value = false
            _deviceType.value = DeviceType.UNKNOWN
        } finally {
            refreshing = false
        }
    }

    fun ensureConnected(): Boolean {
        refresh()
        return activeTransport != null && _deviceType.value != DeviceType.UNKNOWN
    }

    @JvmOverloads
    fun requestPermission(device: UsbDevice? = currentDevice) {
        refresh()
        val target = device ?: currentDevice ?: return
        if (usbManager.hasPermission(target)) {
            _permissionGranted.value = true
            openTransportFor(target)
            return
        }
        val flags = if (Build.VERSION.SDK_INT >= 31) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags,
        )
        usbManager.requestPermission(target, intent)
    }

    private fun autoRequestPermission(device: UsbDevice) {
        if (UsbTransport.classify(device) == DeviceType.UNKNOWN) return
        if (usbManager.hasPermission(device)) {
            _permissionGranted.value = true
            openTransportFor(device)
        } else {
            requestPermission(device)
        }
    }

    @Synchronized
    private fun openTransportFor(device: UsbDevice) {
        closeTransport()
        if (!usbManager.hasPermission(device)) return
        val connection = usbManager.openDevice(device)
        if (connection == null) {
            Log.w(TAG, "openDevice returned null")
            _permissionGranted.value = false
            return
        }
        val opened = UsbTransport.open(connection, device)
        if (opened == null) {
            Log.w(TAG, "No usable bulk interface on ${device.deviceName}")
            runCatching { connection.close() }
            return
        }
        activeTransport = opened
        _permissionGranted.value = true
        Log.i(TAG, "Transport opened for ${device.deviceName} (${UsbTransport.classify(device)})")
    }

    @Synchronized
    fun closeTransport() {
        activeTransport?.close()
        activeTransport = null
    }

    fun currentType(): DeviceType = _deviceType.value

    companion object {
        const val ACTION_USB_PERMISSION = "com.lineflash.pro.USB_PERMISSION"
        private const val TAG = "UsbHelper"
    }
}
