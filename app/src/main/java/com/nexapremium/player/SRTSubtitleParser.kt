package com.nexapremium.player

import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.BufferedReader
import java.nio.charset.Charset

data class SubtitleCue(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String
)

/** A time-indexed subtitle track for cheap lookups during playback. */
class SubtitleTrack private constructor(
    private val cues: List<SubtitleCue>,
    private val prefixMaxEndTimeMs: LongArray
) {
    fun textAt(positionMs: Long): String? {
        if (cues.isEmpty()) return null

        // Find the first cue that starts after the current playback position.
        var low = 0
        var high = cues.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (cues[middle].startTimeMs <= positionMs) low = middle + 1 else high = middle
        }
        val lastStartedCue = low - 1
        if (lastStartedCue < 0) return null

        // Prefix maxima let overlapping cues be handled without scanning the
        // entire subtitle file on every UI refresh.
        low = 0
        high = lastStartedCue + 1
        while (low < high) {
            val middle = (low + high) ushr 1
            if (prefixMaxEndTimeMs[middle] < positionMs) low = middle + 1 else high = middle
        }

        for (index in lastStartedCue downTo low) {
            if (positionMs <= cues[index].endTimeMs) return cues[index].text
        }
        return null
    }

    companion object {
        val EMPTY = SubtitleTrack(emptyList(), LongArray(0))

        fun fromSorted(cues: List<SubtitleCue>): SubtitleTrack {
            if (cues.isEmpty()) return EMPTY
            val prefixMaxEndTimes = LongArray(cues.size)
            var maxEndTime = Long.MIN_VALUE
            cues.forEachIndexed { index, cue ->
                maxEndTime = maxOf(maxEndTime, cue.endTimeMs)
                prefixMaxEndTimes[index] = maxEndTime
            }
            return SubtitleTrack(cues, prefixMaxEndTimes)
        }
    }
}

object SRTSubtitleParser {
    private const val MAX_SUBTITLE_BYTES = 8L * 1024L * 1024L
    private const val MAX_CUES = 60_000
    private const val MAX_LINES_PER_BLOCK = 128
    private val markupRegex = Regex("""<[^>]*>|\{\\[^}]*\}""")

    /** Parses SRT and WebVTT cues incrementally to avoid duplicating large files in memory. */
    fun parse(inputStream: InputStream): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        val block = ArrayList<String>()
        val reader = BufferedReader(InputStreamReader(BoundedInputStream(inputStream, MAX_SUBTITLE_BYTES), Charsets.UTF_8))

        fun appendBlock() {
            if (block.isEmpty() || cues.size >= MAX_CUES) return

            val timeLineIndex = block.indexOfFirst { it.contains("-->") }
            if (timeLineIndex < 0) return
            val timeParts = block[timeLineIndex].split("-->", limit = 2)
            if (timeParts.size != 2) return

            val startMs = parseTimestamp(timeParts[0].trim().substringAfterLast(' '))
            val endToken = timeParts[1].trim().substringBefore(' ').substringBefore('\t')
            val endMs = parseTimestamp(endToken)
            if (endMs <= startMs) return

            val text = StringBuilder()
            for (index in timeLineIndex + 1 until block.size) {
                val line = markupRegex.replace(block[index], "").trim()
                if (line.isNotBlank()) {
                    if (text.isNotEmpty()) text.append('\n')
                    text.append(line)
                }
            }
            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(startMs, endMs, text.toString()))
            }
        }

        while (cues.size < MAX_CUES) {
            val rawLine = reader.readLine() ?: break
            val line = rawLine.removePrefix("\uFEFF").trimEnd('\r')
            if (line.isBlank()) {
                appendBlock()
                block.clear()
            } else if (block.size < MAX_LINES_PER_BLOCK) {
                block.add(line)
            }
        }
        appendBlock()

        cues.sortBy { it.startTimeMs }
        return cues
    }

    private fun parseTimestamp(timestamp: String): Long {
        return try {
            val cleanTimestamp = timestamp.trim().replace(',', '.')
            val parts = cleanTimestamp.split(':')
            var hours = 0L
            var minutes = 0L
            var seconds = 0L
            var millis = 0L

            when (parts.size) {
                3 -> {
                    hours = parts[0].toLong()
                    minutes = parts[1].toLong()
                    val secondParts = parts[2].split('.')
                    seconds = secondParts[0].toLong()
                    if (secondParts.size > 1) millis = secondParts[1].padEnd(3, '0').take(3).toLong()
                }
                2 -> {
                    minutes = parts[0].toLong()
                    val secondParts = parts[1].split('.')
                    seconds = secondParts[0].toLong()
                    if (secondParts.size > 1) millis = secondParts[1].padEnd(3, '0').take(3).toLong()
                }
                1 -> {
                    val secondParts = parts[0].split('.')
                    seconds = secondParts[0].toLong()
                    if (secondParts.size > 1) millis = secondParts[1].padEnd(3, '0').take(3).toLong()
                }
            }

            (hours * 3600 + minutes * 60 + seconds) * 1000 + millis
        } catch (_: Exception) {
            0L
        }
    }

    private class BoundedInputStream(input: InputStream, private val maxBytes: Long) : FilterInputStream(input) {
        private var bytesRead = 0L

        override fun read(): Int {
            if (bytesRead >= maxBytes) return -1
            val value = super.read()
            if (value >= 0) bytesRead++
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (bytesRead >= maxBytes) return -1
            val allowedLength = minOf(length.toLong(), maxBytes - bytesRead).toInt()
            val count = super.read(buffer, offset, allowedLength)
            if (count > 0) bytesRead += count
            return count
        }
    }
}
