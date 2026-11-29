package com.netroretic.app.ui.util

import com.netroretic.app.data.model.NetroSchedule
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object NetroTimeUtils {

    private val isoUtcFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    private val displayTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val friendlyDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

    fun parseUtcInstant(raw: String): Instant? {
        if (raw.isBlank()) return null
        val cleaned = raw.trim().removeSuffix("Z")
        return runCatching {
            LocalDateTime.parse(cleaned, isoUtcFormatter).toInstant(ZoneOffset.UTC)
        }.getOrNull()
    }

    fun formatLocalLastActive(rawUtc: String): String {
        val instant = parseUtcInstant(rawUtc) ?: return rawUtc.ifBlank { "Unknown" }
        val now = Instant.now()
        val diff = Duration.between(instant, now)
        val minutes = diff.toMinutes()
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 24 * 60 -> {
                val local = instant.atZone(ZoneId.systemDefault())
                "Today at ${local.format(displayTimeFormatter)}"
            }
            else -> {
                val local = instant.atZone(ZoneId.systemDefault())
                "${local.format(shortDateFormatter)}, ${local.format(displayTimeFormatter)}"
            }
        }
    }

    fun formatShortTime(hhmmss: String): String {
        return runCatching {
            LocalTime.parse(hhmmss).format(displayTimeFormatter)
        }.getOrElse {
            hhmmss.take(5)
        }
    }

    fun durationMinutes(schedule: NetroSchedule): Long {
        val startInstant = parseUtcInstant(schedule.startTime)
        val endInstant = parseUtcInstant(schedule.endTime)
        if (startInstant != null && endInstant != null) {
            return Duration.between(startInstant, endInstant).toMinutes().coerceAtLeast(1)
        }
        return runCatching {
            val s = LocalTime.parse(schedule.localStartTime)
            val e = LocalTime.parse(schedule.localEndTime)
            Duration.between(s, e).toMinutes().coerceAtLeast(1)
        }.getOrDefault(0)
    }

    fun remainingSeconds(schedule: NetroSchedule, nowEpochSeconds: Long): Long {
        val endInstant = parseUtcInstant(schedule.endTime) ?: return 0L
        return (endInstant.epochSecond - nowEpochSeconds).coerceAtLeast(0L)
    }

    fun progressFraction(schedule: NetroSchedule, nowEpochSeconds: Long): Float {
        val start = parseUtcInstant(schedule.startTime)?.epochSecond ?: return 0f
        val end = parseUtcInstant(schedule.endTime)?.epochSecond ?: return 0f
        val total = (end - start).coerceAtLeast(1L)
        val elapsed = (nowEpochSeconds - start).coerceIn(0L, total)
        return elapsed.toFloat() / total.toFloat()
    }

    fun formatCountdown(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun friendlyDateHeader(isoDate: String): String {
        val parsed = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return isoDate
        val today = LocalDate.now()
        return when (parsed) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> parsed.format(friendlyDateFormatter)
        }
    }

    fun shortDayLabel(isoDate: String): String {
        val parsed = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return isoDate.takeLast(2)
        return parsed.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    }
}
