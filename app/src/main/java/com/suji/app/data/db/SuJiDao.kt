package com.suji.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SuJiDao {

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCategoryCount(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE type = :type AND isHidden = 0")
    suspend fun countVisibleCategoriesByType(type: Int): Int

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getTransactionCount(): Int

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isHidden = 0 ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeVisibleCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    suspend fun getAllCategoriesSnapshot(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>): List<Long>

    @Query(
        """
        SELECT
            t.id,
            t.type,
            t.categoryId,
            COALESCE(c.name, '未分类') AS categoryName,
            COALESCE(c.iconKey, 'more_horiz') AS categoryIconKey,
            COALESCE(c.colorHex, 4287669422) AS categoryColorHex,
            t.amountCents,
            t.note,
            t.timestampMillis,
            t.createdAtMillis,
            t.updatedAtMillis
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.timestampMillis >= :startMillis AND t.timestampMillis < :endMillis
        ORDER BY t.timestampMillis DESC, t.createdAtMillis DESC
        """
    )
    fun observeTransactionsInRange(
        startMillis: Long,
        endMillis: Long
    ): Flow<List<TransactionWithCategory>>

    @Query(
        """
        SELECT
            t.id,
            t.type,
            t.categoryId,
            COALESCE(c.name, '未分类') AS categoryName,
            COALESCE(c.iconKey, 'more_horiz') AS categoryIconKey,
            COALESCE(c.colorHex, 4287669422) AS categoryColorHex,
            t.amountCents,
            t.note,
            t.timestampMillis,
            t.createdAtMillis,
            t.updatedAtMillis
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.note LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR c.name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR (:exactCents IS NOT NULL AND t.amountCents = :exactCents)
        ORDER BY t.timestampMillis DESC, t.createdAtMillis DESC
        LIMIT :limit
        """
    )
    fun searchTransactions(
        escapedQuery: String,
        exactCents: Long?,
        limit: Int = 200
    ): Flow<List<TransactionWithCategory>>

    @Query(
        """
        SELECT COUNT(*)
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.note LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR c.name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR (:exactCents IS NOT NULL AND t.amountCents = :exactCents)
        """
    )
    fun countSearchTransactions(
        escapedQuery: String,
        exactCents: Long?
    ): Flow<Int>

    @Query(
        """
        SELECT
            t.id,
            t.type,
            t.categoryId,
            COALESCE(c.name, '未分类') AS categoryName,
            COALESCE(c.iconKey, 'more_horiz') AS categoryIconKey,
            COALESCE(c.colorHex, 4287669422) AS categoryColorHex,
            t.amountCents,
            t.note,
            t.timestampMillis,
            t.createdAtMillis,
            t.updatedAtMillis
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        ORDER BY t.timestampMillis DESC, t.createdAtMillis DESC
        """
    )
    suspend fun getAllTransactionsWithCategorySnapshot(): List<TransactionWithCategory>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC")
    suspend fun getAllTransactionsSnapshot(): List<TransactionEntity>

    @Transaction
    suspend fun getFullBackupSnapshot(): Pair<List<CategoryEntity>, List<TransactionEntity>> {
        val categories = getAllCategoriesSnapshot()
        val transactions = getAllTransactionsSnapshot()
        return categories to transactions
    }

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Query(
        """
        SELECT note
        FROM transactions
        WHERE categoryId = :categoryId AND TRIM(note) != ''
        GROUP BY note
        ORDER BY COUNT(*) DESC, MAX(timestampMillis) DESC
        LIMIT :limit
        """
    )
    fun observeFrequentNotes(categoryId: String, limit: Int = 8): Flow<List<String>>

    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0)
        FROM transactions
        WHERE type = 0 AND timestampMillis >= :startMillis AND timestampMillis < :endMillis
        """
    )
    suspend fun getExpenseSumInRange(startMillis: Long, endMillis: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionsIgnore(transactions: List<TransactionEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionsReplace(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Transaction
    suspend fun replaceAllData(
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>
    ): Int {
        clearTransactions()
        clearCategories()
        upsertCategories(categories)
        insertTransactionsReplace(transactions)
        return getTransactionCount()
    }

    @Transaction
    suspend fun mergeAllData(
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>
    ): Triple<Int, Int, Int> {
        val catResults = insertCategoriesIgnore(categories)
        val insertedCategories = catResults.count { it != -1L }
        val txResults = insertTransactionsIgnore(transactions)
        val insertedTx = txResults.count { it != -1L }
        val skippedTx = txResults.size - insertedTx
        return Triple(insertedTx, skippedTx, insertedCategories)
    }
}
