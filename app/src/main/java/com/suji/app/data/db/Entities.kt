package com.suji.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object TransactionType {
    const val EXPENSE = 0
    const val INCOME = 1
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: Int,
    val iconKey: String,
    val colorHex: Long,
    val placeholder: String,
    val sortOrder: Int,
    val isHidden: Boolean = false
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["categoryId"]),
        Index(value = ["type", "timestampMillis"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: Int,
    val categoryId: String,
    val amountCents: Long,
    val note: String,
    val timestampMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class TransactionWithCategory(
    val id: String,
    val type: Int,
    val categoryId: String,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorHex: Long,
    val amountCents: Long,
    val note: String,
    val timestampMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)
