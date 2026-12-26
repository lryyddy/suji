package com.suji.app.data.backup

import android.content.Context
import android.net.Uri
import com.suji.app.data.db.CategoryEntity
import com.suji.app.data.db.DefaultCategories
import com.suji.app.data.db.LedgerWriteGuard
import com.suji.app.data.db.SuJiDao
import com.suji.app.data.db.TransactionEntity
import com.suji.app.data.db.TransactionType
import com.suji.app.data.prefs.PreferencesStore
import com.suji.app.util.AmountCalculator
import com.suji.app.util.FormatUtils
import com.suji.app.widget.SuJiWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable
data class BackupCategory(
    val id: String,
    val name: String,
    val type: Int,
    val iconKey: String,
    val colorHex: Long,
    val placeholder: String = "",
    val sortOrder: Int = 0,
    val isHidden: Boolean = false
)

@Serializable
data class BackupTransaction(
    val id: String,
    val type: Int,
    val categoryId: String,
    val amountCents: Long,
    val note: String = "",
    val timestampMillis: Long,
    val createdAtMillis: Long = timestampMillis,
    val updatedAtMillis: Long = timestampMillis
)

@Serializable
data class SuJiBackupPayload(
    val schemaVersion: Int = 1,
    val appName: String = "素记",
    val exportedAtMillis: Long,
    val categories: List<BackupCategory>,
    val transactions: List<BackupTransaction>
)

enum class ImportMode {
    MERGE,
    OVERWRITE
}

data class BackupPreview(
    val exportedAtMillis: Long,
    val categoryCount: Int,
    val transactionCount: Int,
    val earliestMillis: Long?,
    val latestMillis: Long?,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long
)

data class ValidatedBackup(
    val preview: BackupPreview,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    internal val previewRevision: Long? = null
)

data class ImportResult(
    val insertedTransactions: Int,
    val skippedTransactions: Int,
    val totalCategories: Int
)

/**
 * 纯逻辑备份校验与 CSV 公式注入防护（便于本地 JVM 单元测试）
 */
@OptIn(ExperimentalSerializationApi::class)
object BackupValidator {
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val EXPECTED_APP_NAME = "素记"
    private const val MIN_VALID_TIMESTAMP = 0L // 1970-01-01
    private const val MAX_VALID_TIMESTAMP = 4_102_444_800_000L // 2100-01-01

    internal val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun parseAndValidate(rawJson: String): ValidatedBackup {
        val payload = runCatching {
            json.decodeFromString<SuJiBackupPayload>(rawJson)
        }.getOrElse {
            throw IllegalArgumentException("JSON 格式无效，无法解析备份文件")
        }
        return validatePayload(payload)
    }

    fun parseAndValidateStream(input: InputStream): ValidatedBackup {
        val payload = runCatching {
            json.decodeFromStream<SuJiBackupPayload>(input)
        }.getOrElse {
            throw IllegalArgumentException("JSON 格式无效，无法解析备份文件")
        }
        return validatePayload(payload)
    }

    fun validatePayload(payload: SuJiBackupPayload): ValidatedBackup {
        if (payload.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw IllegalArgumentException("不支持的备份版本（v${payload.schemaVersion}），当前仅支持 v$SUPPORTED_SCHEMA_VERSION")
        }
        if (payload.appName != EXPECTED_APP_NAME) {
            throw IllegalArgumentException("该文件不是素记导出的备份（来源：${payload.appName}）")
        }

        // 兼容旧版备份：若旧备份分类数组为空且存在交易，回退到默认分类集合；完全为空文件则拒绝
        val sourceCategories = if (payload.categories.isEmpty()) {
            if (payload.transactions.isEmpty()) {
                throw IllegalArgumentException("备份缺少分类与账单数据，已阻止导入")
            }
            DefaultCategories.all.map {
                BackupCategory(
                    id = it.id,
                    name = it.name,
                    type = it.type,
                    iconKey = it.iconKey,
                    colorHex = it.colorHex,
                    placeholder = it.placeholder,
                    sortOrder = it.sortOrder,
                    isHidden = it.isHidden
                )
            }
        } else {
            payload.categories
        }

        val categoryTypeById = HashMap<String, Int>(sourceCategories.size)
        val parsedCategories = sourceCategories.map { cat ->
            val id = cat.id.trim()
            val name = cat.name.trim()
            if (id.isEmpty() || name.isEmpty()) {
                throw IllegalArgumentException("备份中存在空的分类 ID 或名称")
            }
            if (categoryTypeById.put(id, cat.type) != null) {
                throw IllegalArgumentException("备份中存在重复的分类 ID：$id")
            }
            if (cat.type != TransactionType.EXPENSE && cat.type != TransactionType.INCOME) {
                throw IllegalArgumentException("分类「$name」包含非法收支类型：${cat.type}")
            }
            CategoryEntity(
                id = id,
                name = name,
                type = cat.type,
                iconKey = cat.iconKey.ifBlank { "more_horiz" },
                colorHex = cat.colorHex,
                placeholder = cat.placeholder.ifBlank { "记录具体消费明细" },
                sortOrder = cat.sortOrder,
                isHidden = cat.isHidden
            )
        }.toMutableList()

        // 兼容 v1.0.0~v1.0.2 旧备份：旧版允许将某类收支的所有分类全部隐藏，
        // 恢复时自动解除该类首个分类的隐藏（或补入兜底默认分类），避免合法旧备份无法导入
        ensureVisibleCategoryForType(parsedCategories, categoryTypeById, TransactionType.EXPENSE)
        ensureVisibleCategoryForType(parsedCategories, categoryTypeById, TransactionType.INCOME)

        val seenTxIds = HashSet<String>(payload.transactions.size)
        var totalExpense = 0L
        var totalIncome = 0L
        var earliest: Long? = null
        var latest: Long? = null

        val transactions = payload.transactions.map { tx ->
            val id = tx.id.trim()
            if (id.isEmpty()) {
                throw IllegalArgumentException("备份中存在空账单 ID")
            }
            if (!seenTxIds.add(id)) {
                throw IllegalArgumentException("备份中存在重复的账单 ID：$id")
            }
            if (tx.type != TransactionType.EXPENSE && tx.type != TransactionType.INCOME) {
                throw IllegalArgumentException("账单包含非法收支类型：${tx.type}")
            }
            if (tx.amountCents <= 0L || tx.amountCents > AmountCalculator.MAX_CENTS) {
                throw IllegalArgumentException("账单金额超出合理范围（分：${tx.amountCents}）")
            }
            if (tx.timestampMillis < MIN_VALID_TIMESTAMP || tx.timestampMillis > MAX_VALID_TIMESTAMP) {
                throw IllegalArgumentException("账单时间戳异常：${tx.timestampMillis}")
            }
            val categoryType = categoryTypeById[tx.categoryId]
                ?: throw IllegalArgumentException("账单引用了不存在的分类 ID：${tx.categoryId}")
            if (categoryType != tx.type) {
                throw IllegalArgumentException("账单收支类型与所属分类不匹配（分类 ID：${tx.categoryId}）")
            }

            if (tx.type == TransactionType.EXPENSE) {
                totalExpense = safeAdd(totalExpense, tx.amountCents)
            } else {
                totalIncome = safeAdd(totalIncome, tx.amountCents)
            }
            earliest = earliest?.let { minOf(it, tx.timestampMillis) } ?: tx.timestampMillis
            latest = latest?.let { maxOf(it, tx.timestampMillis) } ?: tx.timestampMillis

            TransactionEntity(
                id = id,
                type = tx.type,
                categoryId = tx.categoryId,
                amountCents = tx.amountCents,
                note = tx.note,
                timestampMillis = tx.timestampMillis,
                createdAtMillis = tx.createdAtMillis,
                updatedAtMillis = tx.updatedAtMillis
            )
        }

        val preview = BackupPreview(
            exportedAtMillis = payload.exportedAtMillis,
            categoryCount = parsedCategories.size,
            transactionCount = transactions.size,
            earliestMillis = earliest,
            latestMillis = latest,
            totalExpenseCents = totalExpense,
            totalIncomeCents = totalIncome
        )

        return ValidatedBackup(
            preview = preview,
            categories = parsedCategories,
            transactions = transactions
        )
    }

    private fun ensureVisibleCategoryForType(
        categories: MutableList<CategoryEntity>,
        categoryTypeById: MutableMap<String, Int>,
        type: Int
    ) {
        if (categories.any { it.type == type && !it.isHidden }) return
        val firstIndex = categories.indexOfFirst { it.type == type }
        if (firstIndex >= 0) {
            categories[firstIndex] = categories[firstIndex].copy(isHidden = false)
            return
        }
        val fallback = DefaultCategories.all.first { it.type == type }
        val uniqueFallback = if (categoryTypeById.containsKey(fallback.id)) {
            fallback.copy(id = "${fallback.id}_fallback")
        } else {
            fallback
        }
        categories.add(uniqueFallback)
        categoryTypeById[uniqueFallback.id] = uniqueFallback.type
    }

    fun encodePayload(payload: SuJiBackupPayload): String = json.encodeToString(payload)

    /**
     * 原子写入备份文件（先写临时文件并刷盘，再替换目标文件）；失败时直接抛出异常，绝不静默吞错
     */
    fun writePayloadAtomically(targetFile: File, payload: SuJiBackupPayload) {
        val parent = targetFile.parentFile
            ?: throw IllegalStateException("无效的恢复点路径")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("无法创建恢复点目录")
        }
        val tmpFile = File(parent, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tmpFile).use { fos ->
                json.encodeToStream(payload, fos)
                fos.flush()
                fos.fd.sync()
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } catch (e: Exception) {
            tmpFile.delete()
            throw IllegalStateException("保存覆盖前本地恢复点失败，已中止覆盖：${e.message ?: "磁盘写入异常"}", e)
        }
    }

    /**
     * 仅对 CSV 文本列防公式注入（Excel/WPS 将 = + - @ 开头的单元格解释为公式），金额列保持纯数值
     */
    fun escapeCsvTextCell(value: String): String {
        val trimmedLeading = value.trimStart()
        val dangerousPrefix = value.isNotEmpty() && (
            value[0] in charArrayOf('=', '+', '-', '@', '\t', '\r') ||
                (trimmedLeading.isNotEmpty() && trimmedLeading[0] in charArrayOf('=', '+', '-', '@'))
            )
        val safe = if (dangerousPrefix) "'$value" else value
        return escapeCsvRaw(safe)
    }

    fun escapeCsvRaw(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun safeAdd(a: Long, b: Long): Long {
        if (Long.MAX_VALUE - a < b) {
            throw IllegalArgumentException("备份账单总金额溢出，已阻止导入")
        }
        return a + b
    }
}

@OptIn(ExperimentalSerializationApi::class)
class BackupManager(
    private val context: Context,
    private val dao: SuJiDao,
    private val preferences: PreferencesStore,
    private val writes: LedgerWriteGuard
) {
    suspend fun exportJson(uri: Uri): Int = withContext(Dispatchers.IO) {
        val revisionAtStart = preferences.getDataRevision()
        val (categories, transactions) = dao.getFullBackupSnapshot()
        val payload = buildPayload(categories, transactions)

        context.contentResolver.openOutputStream(uri)?.use { stream ->
            BackupValidator.json.encodeToStream(payload, stream)
            stream.flush()
        } ?: error("无法写入所选文件")

        preferences.markBackedUpAtRevision(
            exportedRevision = revisionAtStart,
            timestampMillis = payload.exportedAtMillis
        )
        transactions.size
    }

    /**
     * 第一步：流式读取 + 严格校验 + 生成预览摘要（不触碰数据库，导入与导出无容量剪刀差）
     */
    suspend fun inspectBackup(uri: Uri): ValidatedBackup = withContext(Dispatchers.IO) {
        val revision = writes.revision
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("无法读取所选备份文件")
        stream.use { input ->
            BackupValidator.parseAndValidateStream(input).copy(previewRevision = revision)
        }
    }

    /**
     * 第二步：用户确认预览后再执行合并或覆盖；覆盖前必须成功原子保存本地恢复点，失败则中止覆盖
     */
    suspend fun applyValidatedImport(
        backup: ValidatedBackup,
        mode: ImportMode
    ): ImportResult = withContext(Dispatchers.IO) {
        if (mode == ImportMode.OVERWRITE && backup.transactions.isEmpty()) {
            throw IllegalArgumentException("该备份不含任何账单记录，已阻止清空覆盖当前账本")
        }

        var dataActuallyChanged = false
        val result = when (mode) {
            ImportMode.OVERWRITE -> {
                val actualWritten = writes.overwrite(
                    expectedRevision = backup.previewRevision ?: writes.revision,
                    saveSnapshot = ::savePreOverwriteSafetySnapshotOrThrow
                ) {
                    dao.replaceAllData(backup.categories, backup.transactions)
                }
                dataActuallyChanged = true
                ImportResult(
                    insertedTransactions = actualWritten,
                    skippedTransactions = 0,
                    totalCategories = backup.categories.size
                )
            }
            ImportMode.MERGE -> {
                val (insertedTx, skippedTx, insertedCats) = writes.write {
                    dao.mergeAllData(backup.categories, backup.transactions)
                }
                dataActuallyChanged = insertedTx > 0 || insertedCats > 0
                ImportResult(
                    insertedTransactions = insertedTx,
                    skippedTransactions = skippedTx,
                    totalCategories = backup.categories.size
                )
            }
        }

        if (dataActuallyChanged) {
            runCatching { preferences.bumpDataRevision() }
            runCatching { SuJiWidgetProvider.requestUpdate(context) }
        }
        result
    }

    suspend fun exportCsv(uri: Uri): Int = withContext(Dispatchers.IO) {
        val records = dao.getAllTransactionsWithCategorySnapshot()
        val zone = ZoneId.systemDefault()
        val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

        context.contentResolver.openOutputStream(uri)?.use { stream ->
            OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                writer.write("\uFEFF")
                writer.write("日期,时间,类型,分类,金额,消费明细,ID\n")
                for (row in records) {
                    val dt = Instant.ofEpochMilli(row.timestampMillis).atZone(zone)
                    val typeLabel = if (row.type == TransactionType.EXPENSE) "支出" else "收入"
                    val amountText = FormatUtils.formatPlainAmount(row.amountCents)
                    val line = listOf(
                        BackupValidator.escapeCsvRaw(dt.format(dateFmt)),
                        BackupValidator.escapeCsvRaw(dt.format(timeFmt)),
                        BackupValidator.escapeCsvRaw(typeLabel),
                        BackupValidator.escapeCsvTextCell(row.categoryName),
                        BackupValidator.escapeCsvRaw(amountText),
                        BackupValidator.escapeCsvTextCell(row.note),
                        BackupValidator.escapeCsvTextCell(row.id)
                    ).joinToString(",")
                    writer.write(line)
                    writer.write("\n")
                }
            }
        } ?: error("无法写入所选表格文件")

        records.size
    }

    private suspend fun savePreOverwriteSafetySnapshotOrThrow() {
        val (categories, transactions) = dao.getFullBackupSnapshot()
        if (transactions.isEmpty()) return
        val payload = buildPayload(categories, transactions)
        val safetyFile = File(context.filesDir, "last_pre_overwrite_backup.json")
        BackupValidator.writePayloadAtomically(safetyFile, payload)
    }

    private fun buildPayload(
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>
    ): SuJiBackupPayload {
        return SuJiBackupPayload(
            schemaVersion = BackupValidator.SUPPORTED_SCHEMA_VERSION,
            appName = BackupValidator.EXPECTED_APP_NAME,
            exportedAtMillis = System.currentTimeMillis(),
            categories = categories.map {
                BackupCategory(
                    id = it.id,
                    name = it.name,
                    type = it.type,
                    iconKey = it.iconKey,
                    colorHex = it.colorHex,
                    placeholder = it.placeholder,
                    sortOrder = it.sortOrder,
                    isHidden = it.isHidden
                )
            },
            transactions = transactions.map {
                BackupTransaction(
                    id = it.id,
                    type = it.type,
                    categoryId = it.categoryId,
                    amountCents = it.amountCents,
                    note = it.note,
                    timestampMillis = it.timestampMillis,
                    createdAtMillis = it.createdAtMillis,
                    updatedAtMillis = it.updatedAtMillis
                )
            }
        )
    }
}
