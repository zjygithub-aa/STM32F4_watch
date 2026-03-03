package com.ovwatch.app.protocol

class ProtocolParser {
    private val dataRegex = Regex(
        pattern = "^OV\\+DATA=(\\d{14}),BAT=(-?\\d+),T=(-?\\d+),H=(-?\\d+),HR=(\\d+),SPO2=(\\d+),STEP=(\\d+),WRIST=(\\d+),FALL=(\\d+),FEN=(\\d+)$"
    )

    private val fallRegex = Regex(
        pattern = "^OV\\+FALL=(\\d{14}),STEP=(\\d+)$"
    )

    fun parse(rawLine: String): ParsedFrame {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            return ParsedFrame.Unknown(rawLine)
        }

        dataRegex.matchEntire(line)?.let { match ->
            val watchData = WatchData(
                timestamp = match.groupValues[1],
                battery = match.groupValues[2].toIntOrNull() ?: 0,
                temperature = match.groupValues[3].toIntOrNull() ?: 0,
                humidity = match.groupValues[4].toIntOrNull() ?: 0,
                heartRate = match.groupValues[5].toIntOrNull() ?: 0,
                spo2 = match.groupValues[6].toIntOrNull() ?: 0,
                steps = match.groupValues[7].toIntOrNull() ?: 0,
                wrist = match.groupValues[8].toIntOrNull() ?: 0,
                fall = match.groupValues[9].toIntOrNull() ?: 0,
                fallEnabled = match.groupValues[10].toIntOrNull() ?: 0
            )
            return ParsedFrame.Data(watchData)
        }

        fallRegex.matchEntire(line)?.let { match ->
            val fallEvent = FallEvent(
                timestamp = match.groupValues[1],
                steps = match.groupValues[2].toIntOrNull() ?: 0
            )
            return ParsedFrame.Fall(fallEvent)
        }

        if (line.startsWith("OV+") || line.startsWith("VERSION=") || line.startsWith("ERR") || line.startsWith("RecStr:")) {
            return ParsedFrame.Text(line)
        }

        return ParsedFrame.Unknown(line)
    }
}
