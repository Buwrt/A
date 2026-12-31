package com.lineflash.pro.usb

data class UsbDeviceInfo(
    val vendorId: Int,
    val productId: Int,
    val deviceName: String,
    val type: DeviceType,
    val label: String,
) {
    companion object {
        val OPPO_VENDOR_IDS: Set<Int> = setOf(0x22D9, 0x2A70)

        fun vendorLabel(vendorId: Int): String = when (vendorId) {
            0x04E8 -> "Samsung"
            0x05C6 -> "Qualcomm"
            0x18D1 -> "Google"
            0x22D9, 0x2A70 -> "OPPO / realme / OnePlus"
            0x2717 -> "Xiaomi"
            else -> "Unknown(0x${vendorId.toString(16)})"
        }
    }
}
