package com.suji.app

import com.suji.app.data.backup.BackupCategory
import com.suji.app.data.backup.BackupTransaction
import com.suji.app.data.backup.BackupValidator
import com.suji.app.data.backup.SuJiBackupPayload
import com.suji.app.data.db.TransactionType
import com.suji.app.data.repository.SuJiRepository
import com.suji.app.util.AmountCalculator
import com.suji.app.util.AmountEvalResult
import com.suji.app.util.DateRangeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class SuJiCoreLogicTest {

    // --- 1. 计算器严格校验 ---
    @Test
    fun calculatorRejectsIncompleteAndOverflowExpressions() {
        assertEquals(AmountEvalResult.IncompleteExpression, AmountCalculator.evaluateStrict("12+"))
        assertEquals(AmountEvalResult.IncompleteExpression, AmountCalculator.evaluateStrict("12-"))
        assertEquals(AmountEvalResult.Overflow, AmountCalculator.evaluateStrict("999999999+1"))
        assertEquals(AmountEvalResult.NegativeOrZero, AmountCalculator.evaluateStrict("10-20"))
        assertEquals(AmountEvalResult.NegativeOrZero, AmountCalculator.evaluateStrict("0"))
        assertEquals(AmountEvalResult.Valid(2000L), AmountCalculator.evaluateStrict("12.5+8-0.5"))
        assertEquals(AmountEvalResult.Valid(1230L), AmountCalculator.evaluateStrict("12.30"))
    }

    @Test
    fun exactMoneySearchParserHandlesDecimalsAndRejectsWildcards() {
        assertEquals(1230L, AmountCalculator.parseExactMoneyToCentsOrNull("12.30"))
        assertEquals(1230L, AmountCalculator.parseExactMoneyToCentsOrNull("12.3"))
        assertEquals(1200L, AmountCalculator.parseExactMoneyToCentsOrNull("12.00"))
        assertEquals(1200L, AmountCalculator.parseExactMoneyToCentsOrNull("¥12"))
        assertNull(AmountCalculator.parseExactMoneyToCentsOrNull("%"))
        assertNull(AmountCalculator.parseExactMoneyToCentsOrNull("_"))
        assertNull(AmountCalculator.parseExactMoneyToCentsOrNull("12.345"))
        assertNull(AmountCalculator.parseExactMoneyToCentsOrNull("星巴克"))
    }

    @Test
    fun wildcardEscapingProtectsLikeQueries() {
        assertEquals("100\\%\\_a\\\\b", SuJiRepository.escapeLikeWildcards("100%_a\\b"))
    }

    // --- 2. 凌晨日期选择器 UTC 转换与原时分保留 ---
    @Test
    fun shanghaiEarlyMorningDatePickerNeverShiftsToPreviousDay() {
        val shanghai = ZoneId.of("Asia/Shanghai")
        val testTimes = listOf(
            LocalDateTime.of(2026, 5, 1, 0, 30, 15),
            LocalDateTime.of(2026, 5, 1, 7, 59, 59),
            LocalDateTime.of(2026, 5, 1, 8, 0, 0),
            LocalDateTime.of(2026, 1, 1, 0, 10, 0),
            LocalDateTime.of(2028, 2, 29, 1, 15, 0)
        )

        for (ldt in testTimes) {
            val origMillis = ldt.atZone(shanghai).toInstant().toEpochMilli()
            val utcMillis = DateRangeUtils.localTimestampToUtcDateMillis(origMillis, shanghai)
            val pickerDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
            assertEquals("DatePicker 应预选同一本地日期: $ldt", ldt.toLocalDate(), pickerDate)

            val unchanged = DateRangeUtils.replaceLocalDatePreservingTime(origMillis, utcMillis, shanghai)
            assertEquals("未改日期应完整保留原时间戳: $ldt", origMillis, unchanged)

            val nextUtcMillis = ldt.toLocalDate().plusDays(1)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val shifted = DateRangeUtils.replaceLocalDatePreservingTime(origMillis, nextUtcMillis, shanghai)
            val shiftedLdt = Instant.ofEpochMilli(shifted).atZone(shanghai).toLocalDateTime()
            assertEquals(ldt.toLocalDate().plusDays(1), shiftedLdt.toLocalDate())
            assertEquals(ldt.toLocalTime(), shiftedLdt.toLocalTime())
        }
    }

    // --- 3. 备份校验、旧版兼容、跨类型拦截与原子恢复点 ---
    private fun validCategories() = listOf(
        BackupCategory("exp_food", "餐饮", TransactionType.EXPENSE, "restaurant", 0xFFE57373),
        BackupCategory("inc_salary", "工资", TransactionType.INCOME, "payments", 0xFF66BB6A)
    )

    @Test
    fun backupValidatorRejectsMalformedAndCrossTypePayloads() {
        val now = 1_777_000_000_000L

        // 未知版本 99
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(99, "素记", now, validCategories(), emptyList())
            )
        }

        // 未知应用名 XYZ
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(1, "XYZ", now, validCategories(), emptyList())
            )
        }

        // 全空备份（无分类也无账单）
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(1, "素记", now, emptyList(), emptyList())
            )
        }

        // 重复交易 ID
        val dupTx = BackupTransaction("tx-1", TransactionType.EXPENSE, "exp_food", 1000L, "午饭", now)
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(1, "素记", now, validCategories(), listOf(dupTx, dupTx))
            )
        }

        // 非法类型 9
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(
                    1, "素记", now, validCategories(),
                    listOf(BackupTransaction("tx-2", 9, "exp_food", 1000L, "", now))
                )
            )
        }

        // 负金额
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(
                    1, "素记", now, validCategories(),
                    listOf(BackupTransaction("tx-3", TransactionType.EXPENSE, "exp_food", -500L, "", now))
                )
            )
        }

        // 不存在的分类 ID
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(
                    1, "素记", now, validCategories(),
                    listOf(BackupTransaction("tx-4", TransactionType.EXPENSE, "not_exist", 500L, "", now))
                )
            )
        }

        // 收入分类错误关联支出账单（必须拦截）
        assertThrows<IllegalArgumentException> {
            BackupValidator.validatePayload(
                SuJiBackupPayload(
                    1, "素记", now, validCategories(),
                    listOf(BackupTransaction("tx-5", TransactionType.EXPENSE, "inc_salary", 500L, "", now))
                )
            )
        }
    }

    @Test
    fun backupValidatorRecoversLegacyBackupsWithAllHiddenOrEmptyCategories() {
        val now = 1_777_000_000_000L

        // 旧版 v1.0.2 中用户将全部支出分类隐藏后导出的备份应能顺利恢复，并自动恢复首个支出分类可见
        val allHiddenExpenseCats = listOf(
            BackupCategory("exp_food", "餐饮", TransactionType.EXPENSE, "restaurant", 0xFFE57373, isHidden = true),
            BackupCategory("inc_salary", "工资", TransactionType.INCOME, "payments", 0xFF66BB6A, isHidden = false)
        )
        val validatedHidden = BackupValidator.validatePayload(
            SuJiBackupPayload(
                1, "素记", now, allHiddenExpenseCats,
                listOf(BackupTransaction("tx-h1", TransactionType.EXPENSE, "exp_food", 2800L, "午饭", now))
            )
        )
        assertEquals(1, validatedHidden.preview.transactionCount)
        assertFalse(validatedHidden.categories.first { it.id == "exp_food" }.isHidden)

        // 旧版空分类但含有效默认分类 ID 交易的备份，应回退默认分类顺利恢复
        val validatedEmptyCats = BackupValidator.validatePayload(
            SuJiBackupPayload(
                1, "素记", now, emptyList(),
                listOf(BackupTransaction("tx-e1", TransactionType.EXPENSE, "exp_food", 1500L, "咖啡", now))
            )
        )
        assertEquals(1, validatedEmptyCats.preview.transactionCount)
        assertTrue(validatedEmptyCats.categories.any { it.id == "exp_food" })
    }

    @Test
    fun streamingParseAndAtomicSnapshotWriterWorkAndFailLoudly() {
        val t1 = LocalDate.of(2026, 5, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val t2 = LocalDate.of(2026, 5, 12).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val payload = SuJiBackupPayload(
            schemaVersion = 1,
            appName = "素记",
            exportedAtMillis = t2,
            categories = validCategories(),
            transactions = listOf(
                BackupTransaction("tx-1", TransactionType.EXPENSE, "exp_food", 2850L, "瑞幸", t1),
                BackupTransaction("tx-2", TransactionType.INCOME, "inc_salary", 100000L, "工资", t2)
            )
        )
        val encoded = BackupValidator.encodePayload(payload)
        val validated = BackupValidator.parseAndValidateStream(
            ByteArrayInputStream(encoded.toByteArray(StandardCharsets.UTF_8))
        )
        assertEquals(2, validated.preview.transactionCount)
        assertEquals(2850L, validated.preview.totalExpenseCents)
        assertEquals(100000L, validated.preview.totalIncomeCents)

        // 验证原子恢复点写入与失败时抛出异常（绝不静默吞错）
        val tempDir = Files.createTempDirectory("suji_test_snap").toFile()
        try {
            val okTarget = File(tempDir, "last_pre_overwrite_backup.json")
            BackupValidator.writePayloadAtomically(okTarget, payload)
            assertTrue(okTarget.exists() && okTarget.length() > 0)

            // 将一个普通文件当作父目录制造写盘失败，验证必须抛出 IllegalStateException
            val blockerFile = File(tempDir, "blocker")
            blockerFile.writeText("x")
            val impossibleTarget = File(blockerFile, "snap.json")
            assertThrows<IllegalStateException> {
                BackupValidator.writePayloadAtomically(impossibleTarget, payload)
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun csvTextSanitizerNeutralizesFormulasWithoutCorruptingNormalText() {
        assertEquals("'=SUM(A1:A2)", BackupValidator.escapeCsvTextCell("=SUM(A1:A2)"))
        assertEquals("'+1+1", BackupValidator.escapeCsvTextCell("+1+1"))
        assertEquals("'-cmd", BackupValidator.escapeCsvTextCell("-cmd"))
        assertEquals("'@HYPERLINK", BackupValidator.escapeCsvTextCell("@HYPERLINK"))
        assertEquals("' =1+2", BackupValidator.escapeCsvTextCell(" =1+2"))
        assertEquals("瑞幸咖啡", BackupValidator.escapeCsvTextCell("瑞幸咖啡"))
        assertEquals("\"牛奶,面包\"", BackupValidator.escapeCsvTextCell("牛奶,面包"))
    }

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) threw = true else throw e
        }
        assertTrue("Expected ${T::class.java.simpleName}", threw)
    }
}
