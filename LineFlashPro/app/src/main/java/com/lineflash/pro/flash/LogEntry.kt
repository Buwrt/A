package com.lineflash.pro.flash

data class LogEntry(
    val text: String,
    val level: Level = Level.INFO,
    val timestamp: Long = System.currentTimeMillis(),
) {
    enum class Level {
        INFO,
        SUCCESS,
        WARN,
        ERROR,
        COMMAND,
    }
}
