package com.suji.app.util

import java.math.BigDecimal
import java.math.RoundingMode

sealed interface AmountEvalResult {
    data class Valid(val cents: Long) : AmountEvalResult
    data object EmptyOrZero : AmountEvalResult
    data object IncompleteExpression : AmountEvalResult
    data object NegativeOrZero : AmountEvalResult
    data object Overflow : AmountEvalResult
}

/**
 * 极简计算器金额表达式处理（支持 + / - 连续运算，最多保留两位小数，严格校验未完成表达式与上限）
 */
object AmountCalculator {

    private const val MAX_LENGTH = 28
    const val MAX_CENTS: Long = 999_999_999_99L // 最大 999,999,999.99 元
    private val MAX_CENTS_BD = BigDecimal.valueOf(MAX_CENTS)

    fun appendDigit(expr: String, digit: Char): String {
        if (expr.length >= MAX_LENGTH) return expr
        val currentToken = currentNumberToken(expr)
        val dotIdx = currentToken.indexOf('.')
        if (dotIdx >= 0 && currentToken.length - dotIdx - 1 >= 2) {
            return expr
        }
        if (dotIdx < 0 && currentToken.length >= 9) {
            return expr
        }
        if (expr == "0") return digit.toString()
        if (currentToken == "0") {
            return expr.dropLast(1) + digit
        }
        return expr + digit
    }

    fun appendDot(expr: String): String {
        if (expr.length >= MAX_LENGTH) return expr
        if (expr.isEmpty()) return "0."
        val last = expr.last()
        if (last == '+' || last == '-') return "${expr}0."
        val currentToken = currentNumberToken(expr)
        if (currentToken.contains('.')) return expr
        return "$expr."
    }

    fun appendOperator(expr: String, op: Char): String {
        if (expr.isEmpty()) return expr
        val last = expr.last()
        if (last == '+' || last == '-') {
            return expr.dropLast(1) + op
        }
        if (last == '.') {
            return expr.dropLast(1) + op
        }
        if (expr.length >= MAX_LENGTH) return expr
        return expr + op
    }

    fun backspace(expr: String): String {
        if (expr.isEmpty()) return ""
        return expr.dropLast(1)
    }

    fun hasPendingOperator(expr: String): Boolean {
        if (expr.isEmpty()) return false
        val body = if (expr.startsWith('-')) expr.drop(1) else expr
        return body.contains('+') || body.contains('-')
    }

    fun hasTrailingOperator(expr: String): Boolean {
        if (expr.isEmpty()) return false
        val last = expr.last()
        return last == '+' || last == '-'
    }

    /**
     * 严格求值：用于“保存 / 再记 / =”按钮，绝不静默截断或忽略末尾运算符
     */
    fun evaluateStrict(expr: String): AmountEvalResult {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return AmountEvalResult.EmptyOrZero
        if (hasTrailingOperator(trimmed)) return AmountEvalResult.IncompleteExpression

        val normalized = if (trimmed.endsWith('.')) trimmed.dropLast(1) else trimmed
        if (normalized.isEmpty()) return AmountEvalResult.EmptyOrZero

        var total = BigDecimal.ZERO
        var sign = 1
        var index = 0
        val len = normalized.length
        var tokenCount = 0

        while (index < len) {
            val ch = normalized[index]
            if (ch == '+') {
                sign = 1
                index++
                continue
            } else if (ch == '-') {
                sign = -1
                index++
                continue
            }

            val start = index
            while (index < len && (normalized[index].isDigit() || normalized[index] == '.')) {
                index++
            }
            if (start == index) return AmountEvalResult.IncompleteExpression

            val token = normalized.substring(start, index)
            val num = token.toBigDecimalOrNull() ?: return AmountEvalResult.IncompleteExpression
            tokenCount++
            total = if (sign >= 0) total.add(num) else total.subtract(num)
        }

        if (tokenCount == 0) return AmountEvalResult.EmptyOrZero

        val centsBd = total.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        if (centsBd > MAX_CENTS_BD) return AmountEvalResult.Overflow
        if (centsBd <= BigDecimal.ZERO) return AmountEvalResult.NegativeOrZero

        return AmountEvalResult.Valid(centsBd.toLong())
    }

    fun formatCentsForEditor(cents: Long): String {
        if (cents <= 0L) return ""
        val yuan = cents / 100
        val rem = cents % 100
        return when {
            rem == 0L -> yuan.toString()
            rem % 10L == 0L -> "$yuan.${rem / 10}"
            else -> "$yuan.${rem.toString().padStart(2, '0')}"
        }
    }

    /**
     * 将搜索框输入的合法金额（如 "12", "12.3", "12.30", "¥12.00"）精确解析为整数分；非法返回 null
     */
    fun parseExactMoneyToCentsOrNull(input: String): Long? {
        val cleaned = input.trim().removePrefix("¥").removePrefix("￥").replace(",", "")
        if (cleaned.isEmpty()) return null
        if (!Regex("^\\d+(\\.\\d{1,2})?$").matches(cleaned)) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        val centsBd = bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        if (centsBd <= BigDecimal.ZERO || centsBd > MAX_CENTS_BD) return null
        return centsBd.toLong()
    }

    private fun currentNumberToken(expr: String): String {
        val lastOp = maxOf(expr.lastIndexOf('+'), expr.lastIndexOf('-'))
        return if (lastOp >= 0) expr.substring(lastOp + 1) else expr
    }
}
