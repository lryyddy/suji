package com.suji.app.util

import java.text.DecimalFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object FormatUtils {
    private val moneyFormatter = DecimalFormat("#,##0.00")

    fun formatCurrency(cents: Long, showSymbol: Boolean = true): String {
        val negative = cents < 0
        val absVal = kotlin.math.abs(cents) / 100.0
        val num = moneyFormatter.format(absVal)
        val prefix = when {
            negative && showSymbol -> "-¥"
            negative -> "-"
            showSymbol -> "¥"
            else -> ""
        }
        return "$prefix$num"
    }

    fun formatPlainAmount(cents: Long): String {
        val negative = cents < 0
        val abs = kotlin.math.abs(cents)
        val yuan = abs / 100
        val fen = abs % 100
        return "${if (negative) "-" else ""}$yuan.${fen.toString().padStart(2, '0')}"
    }

    fun formatDayHeader(date: LocalDate): String {
        val today = LocalDate.now()
        val week = chineseDayOfWeek(date.dayOfWeek)
        val prefix = when (date) {
            today -> "今天 · "
            today.minusDays(1) -> "昨天 · "
            else -> ""
        }
        val datePart = if (date.year == today.year) {
            "${date.monthValue}月${date.dayOfMonth}日"
        } else {
            "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        }
        return "$prefix$datePart $week"
    }

    fun formatDateChip(timestampMillis: Long): String {
        val date = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val today = LocalDate.now()
        return when (date) {
            today -> "今天"
            today.minusDays(1) -> "昨天"
            else -> if (date.year == today.year) {
                "${date.monthValue}月${date.dayOfMonth}日"
            } else {
                "${date.year}/${date.monthValue}/${date.dayOfMonth}"
            }
        }
    }

    fun formatTime(timestampMillis: Long): String {
        val time = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault()).toLocalTime()
        return time.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    fun formatBackupTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "尚未备份"
        val dt = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault())
        return dt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }

    fun formatDateRange(startMillis: Long?, endMillis: Long?): String {
        if (startMillis == null || endMillis == null) return "无账单"
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val s = Instant.ofEpochMilli(startMillis).atZone(zone).format(fmt)
        val e = Instant.ofEpochMilli(endMillis).atZone(zone).format(fmt)
        return if (s == e) s else "$s 至 $e"
    }

    fun formatBackupFileName(ext: String): String {
        val dt = Instant.now().atZone(ZoneId.systemDefault())
        return "素记备份_${dt.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))}.$ext"
    }

    private fun chineseDayOfWeek(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
}

object DateRangeUtils {
    fun todayRangeMillis(zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun monthRangeMillis(yearMonth: YearMonth, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = yearMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun yearRangeMillis(year: Int, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun toLocalDate(timestampMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDate()

    /**
     * 将本地时间戳转换为 Material 3 DatePicker 所需的「同一日历日的 UTC 零点」
     * 解决东八区 00:00~07:59 预选到前一天的问题
     */
    fun localTimestampToUtcDateMillis(
        timestampMillis: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDate()
        return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    /**
     * 用户在 Material 3 DatePicker 确认日期后，仅替换日历日并保留原记录的本地时分秒；
     * 若日历日未变化，直接返回原时间戳，不修改任何毫秒值。
     */
    fun replaceLocalDatePreservingTime(
        originalTimestampMillis: Long,
        pickedUtcDateMillis: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Long {
        val originalZdt = Instant.ofEpochMilli(originalTimestampMillis).atZone(zone)
        val pickedDate = Instant.ofEpochMilli(pickedUtcDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
        if (pickedDate == originalZdt.toLocalDate()) {
            return originalTimestampMillis
        }
        return pickedDate
            .atTime(originalZdt.toLocalTime())
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }
}
