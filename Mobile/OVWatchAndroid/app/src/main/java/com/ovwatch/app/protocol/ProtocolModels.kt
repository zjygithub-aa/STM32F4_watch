package com.ovwatch.app.protocol

data class WatchData(
    val timestamp: String,
    val battery: Int,
    val temperature: Int,
    val humidity: Int,
    val heartRate: Int,
    val spo2: Int,
    val steps: Int,
    val wrist: Int,
    val fall: Int,
    val fallEnabled: Int
)

data class FallEvent(
    val timestamp: String,
    val steps: Int
)

sealed interface ParsedFrame {
    data class Data(val value: WatchData) : ParsedFrame
    data class Fall(val value: FallEvent) : ParsedFrame
    data class Text(val line: String) : ParsedFrame
    data class Unknown(val line: String) : ParsedFrame
}
