package com.wiremit.transfers.util

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

object FormatUtils {

    private val currencyFormatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US).apply {
        currency = Currency.getInstance("USD")
        maximumFractionDigits = 2
        minimumFractionDigits = 2
    }

    fun money(value: BigDecimal): String = currencyFormatter.format(value)

    fun relativeTime(isoInstant: String): String {
        val instant = runCatching { Instant.parse(isoInstant) }.getOrNull() ?: return isoInstant
        val now = Instant.now()
        val minutes = ChronoUnit.MINUTES.between(instant, now).coerceAtLeast(0)
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 60 * 24 -> "${minutes / 60} h ago"
            ChronoUnit.DAYS.between(instant, now) == 1L ->
                "Yesterday " + DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC).format(instant)
            ChronoUnit.DAYS.between(instant, now) < 7L ->
                DateTimeFormatter.ofPattern("EEE HH:mm").withZone(ZoneOffset.UTC).format(instant) + " UTC"
            else -> DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneOffset.UTC).format(instant)
        }
    }

    fun initials(fullName: String): String {
        val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
        }
    }
}