package com.lineflash.pro.ui.screens

import android.net.Uri
import java.util.Locale

internal fun displayName(uri: Uri?, placeholder: String): String {
    val segment = uri?.lastPathSegment ?: return placeholder
    return segment.substringAfterLast("%2F").substringAfterLast('/').ifEmpty { placeholder }
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1073741824.0)
    bytes >= 1024L * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1048576.0)
    bytes >= 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
