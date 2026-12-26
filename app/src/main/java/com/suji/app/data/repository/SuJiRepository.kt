package com.suji.app.data.repository

import android.content.Context
import com.suji.app.data.db.CategoryEntity
import com.suji.app.data.db.DefaultCategories
import com.suji.app.data.db.LedgerWriteGuard
import com.suji.app.data.db.SuJiDao
import com.suji.app.data.db.TransactionEntity
import com.suji.app.data.db.TransactionWithCategory
import com.suji.app.data.prefs.PreferencesStore
import com.suji.app.util.AmountCalculator
import com.suji.app.util.DateRangeUtils
import com.suji.app.widget.SuJiWidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.YearMonth
import java.util.UUID

data class SearchPageResult(
    val items: List<TransactionWithCategory>,
    val totalCount: Int
)

class SuJiRepository(
    private val context: Context,
    private val dao: SuJiDao,
    private val preferences: PreferencesStore,
    private val writes: LedgerWriteGuard
) {
    suspend fun ensureDefaultCategories() {
        if (dao.getCategoryCount() != 0) return
        writes.write {
            if (dao.getCategoryCount() == 0) {
                dao.upsertCategories(DefaultCategories.all)
            }
        }
    }

    fun observeVisibleCategories(): Flow<List<CategoryEntity>> = dao.observeVisibleCategories()

    fun observeAllCategories(): Flow<List<CategoryEntity>> = dao.observeAllCategories()

    fun observeTransactionsInMonth(yearMonth: YearMonth): Flow<List<TransactionWithCategory>> {
        val (start, end) = DateRangeUtils.monthRangeMillis(yearMonth)
        return dao.observeTransactionsInRange(start, end)
    }

    fun observeTransactionsInYear(year: Int): Flow<List<TransactionWithCategory>> {
        val (start, end) = DateRangeUtils.yearRangeMillis(year)
        return dao.observeTransactionsInRange(start, end)
    }

    fun searchTransactions(query: String, limit: Int = 200): Flow<SearchPageResult> {
        val trimmed = query.trim()
        val escaped = escapeLikeWildcards(trimmed)
        val exactCents = AmountCalculator.parseExactMoneyToCentsOrNull(trimmed)
        return combine(
            dao.searchTransactions(escaped, exactCents, limit),
            dao.countSearchTransactions(escaped, exactCents)
        ) { items, total ->
            SearchPageResult(items = items, totalCount = total)
        }
    }

    fun observeFrequentNotes(categoryId: String, limit: Int = 8): Flow<List<String>> =
        dao.observeFrequentNotes(categoryId, limit)

    suspend fun saveTransaction(
        existingId: String? = null,
        draftId: String? = null,
        type: Int,
        categoryId: String,
        amountCents: Long,
        note: String,
        timestampMillis: Long
    ): TransactionEntity {
        val now = System.currentTimeMillis()
        val targetId = existingId ?: draftId ?: UUID.randomUUID().toString()
        val entity = writes.write {
            val existing = dao.getTransactionById(targetId)
            val record = TransactionEntity(
                id = targetId,
                type = type,
                categoryId = categoryId,
                amountCents = amountCents,
                note = note.trim(),
                timestampMillis = timestampMillis,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
            dao.upsertTransaction(record)
            record
        }
        // 辅助状态更新与数据库主写入隔离，避免已入库后因刷新异常影响保存结果
        runCatching { preferences.bumpDataRevision() }
        runCatching { SuJiWidgetProvider.requestUpdate(context) }
        return entity
    }

    suspend fun restoreDeletedTransaction(entity: TransactionEntity) {
        writes.write { dao.upsertTransaction(entity) }
        runCatching { preferences.bumpDataRevision() }
        runCatching { SuJiWidgetProvider.requestUpdate(context) }
    }

    suspend fun deleteTransaction(id: String): TransactionEntity? {
        val existing = writes.write {
            dao.getTransactionById(id)?.also { dao.deleteTransactionById(id) }
        } ?: return null
        runCatching { preferences.bumpDataRevision() }
        runCatching { SuJiWidgetProvider.requestUpdate(context) }
        return existing
    }

    suspend fun saveCategory(category: CategoryEntity) {
        writes.write { dao.upsertCategory(category) }
        runCatching { preferences.bumpDataRevision() }
    }

    suspend fun addCustomCategory(
        name: String,
        type: Int,
        iconKey: String,
        colorHex: Long,
        placeholder: String
    ) {
        val all = dao.getAllCategoriesSnapshot().filter { it.type == type }
        val nextSort = (all.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val entity = CategoryEntity(
            id = "cat_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            type = type,
            iconKey = iconKey,
            colorHex = colorHex,
            placeholder = placeholder.trim().ifBlank { "记录具体消费明细" },
            sortOrder = nextSort,
            isHidden = false
        )
        writes.write { dao.upsertCategory(entity) }
        runCatching { preferences.bumpDataRevision() }
    }

    suspend fun swapCategoryOrder(first: CategoryEntity, second: CategoryEntity) {
        writes.write {
            dao.upsertCategories(
                listOf(
                    first.copy(sortOrder = second.sortOrder),
                    second.copy(sortOrder = first.sortOrder)
                )
            )
        }
        runCatching { preferences.bumpDataRevision() }
    }

    /**
     * 禁止隐藏同收支类型的最后一个可见分类，返回 false 表示被阻止
     */
    suspend fun toggleCategoryHidden(category: CategoryEntity): Boolean {
        if (!category.isHidden) {
            val visibleCount = dao.countVisibleCategoriesByType(category.type)
            if (visibleCount <= 1) {
                return false
            }
        }
        writes.write { dao.upsertCategory(category.copy(isHidden = !category.isHidden)) }
        runCatching { preferences.bumpDataRevision() }
        return true
    }

    suspend fun getCurrentMonthExpenseCents(): Long {
        val (start, end) = DateRangeUtils.monthRangeMillis(YearMonth.now())
        return dao.getExpenseSumInRange(start, end)
    }

    suspend fun getTodayExpenseCents(): Long {
        val (start, end) = DateRangeUtils.todayRangeMillis()
        return dao.getExpenseSumInRange(start, end)
    }

    suspend fun getCurrentTransactionCount(): Int = dao.getTransactionCount()

    companion object {
        fun escapeLikeWildcards(input: String): String {
            return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
        }
    }
}
