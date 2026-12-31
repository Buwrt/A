package com.lineflash.pro.fastboot

object OppoQuirks {
    val safePartitions: Set<String> = setOf(
        Partition.BOOT,
        Partition.INIT_BOOT,
        Partition.RECOVERY,
        Partition.VBMETA,
        Partition.VBMETA_SYSTEM,
        Partition.DTBO,
        Partition.VENDOR_BOOT,
    )

    fun isOppoFamily(vendorId: Int): Boolean = vendorId == 0x22D9 || vendorId == 0x2A70
}
