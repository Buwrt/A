package com.lineflash.pro.viewmodel

import android.net.Uri
import com.lineflash.pro.flash.LogEntry
import com.lineflash.pro.flash.PartitionImage
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.usb.UsbDeviceInfo

data class UiState(
    val devices: List<UsbDeviceInfo> = emptyList(),
    val deviceType: DeviceType = DeviceType.UNKNOWN,
    val attached: Boolean = false,
    val permissionGranted: Boolean = false,
    val busy: Boolean = false,
    val progress: Float = 0f,
    val logs: List<LogEntry> = emptyList(),
    val deviceInfo: Map<String, String> = emptyMap(),
    val packageImages: List<PartitionImage> = emptyList(),
    val packageFolderUri: Uri? = null,
    val skipDataPartitions: Boolean = true,
    val currentPartition: String = "",
    val currentPartitionIndex: Int = 0,
    val totalPartitions: Int = 0,
)
