package com.lineflash.pro.flash

import android.net.Uri

data class PartitionImage(
    val partition: String,
    val name: String,
    val size: Long,
    val uri: Uri,
)
