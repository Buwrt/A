package com.lineflash.pro.fastboot

sealed class FbResult {
    data class Ok(val msg: String = "") : FbResult()
    data class Fail(val reason: String) : FbResult()
}
