package com.suji.app.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.suji.app.SuJiApp
import com.suji.app.data.backup.ImportMode
import com.suji.app.data.backup.ImportResult
import com.suji.app.data.backup.ValidatedBackup
import com.suji.app.data.db.CategoryEntity
import com.suji.app.data.db.TransactionEntity
import com.suji.app.data.db.TransactionType
import com.suji.app.data.db.TransactionWithCategory
import com.suji.app.data.prefs.ThemeMode
import com.suji.app.data.prefs.UserPreferences
import com.suji.app.data.repository.SearchPageResult
import com.suji.app.util.DateRangeUtils
import com.suji.app.widget.SuJiWidgetProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class DayGroup(
    val date: LocalDate,
    val expenseCents: Long,
    val incomeCents: Long,
    val items: List<TransactionWithCategory>
)

data class HomeUiState(
    val currentMonth: YearMonth = YearMonth.now(),
    val monthExpenseCents: Long = 0L,
    val monthIncomeCents: Long = 0L,
    val dayGroups: List<DayGroup> = emptyList()
)

data class SearchUiState(
    val isSearchActive: Boolean = false,
    val query: String = "",
    val results: List<TransactionWithCategory> = emptyList(),
    val totalCount: Int = 0
)

enum class StatsPeriodMode {
    MONTH,
    YEAR
}

data class CategoryStatItem(
    val categoryId: String,
    val categoryName: String,
    val iconKey: String,
    val colorHex: Long,
    val totalCents: Long,
    val count: Int,
    val ratio: Float,
    val transactions: List<TransactionWithCategory>
)

data class TrendBar(
    val label: String,
    val amountCents: Long
)

data class StatsUiState(
    val periodMode: StatsPeriodMode = StatsPeriodMode.MONTH,
    val selectedType: Int = TransactionType.EXPENSE,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedYear: Int = LocalDate.now().year,
    val totalCents: Long = 0L,
    val dailyAverageCents: Long = 0L,
    val transactionCount: Int = 0,
    val categoryStats: List<CategoryStatItem> = emptyList(),
    val trendBars: List<TrendBar> = emptyList()
)

private data class StatsQueryKey(
    val mode: StatsPeriodMode,
    val month: YearMonth,
    val year: Int
)

private data class StatsQueryResult(
    val key: StatsQueryKey,
    val rows: List<TransactionWithCategory>
)

data class BackupInspectBundle(
    val validated: ValidatedBackup,
    val currentTransactionCount: Int
)

@OptIn(ExperimentalCoroutinesApi::class)
class SuJiViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SuJiApp
    private val repository = app.repository
    private val preferences = app.preferences
    private val backupManager = app.backupManager

    val userPreferences: StateFlow<UserPreferences> = preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val allCategories: StateFlow<List<CategoryEntity>> = repository.observeAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Quick Record Sheet State（托管在 ViewModel 中，旋转屏幕不关闭弹窗、不丢失草稿） ---
    private val _isRecordSheetVisible = MutableStateFlow(false)
    val isRecordSheetVisible: StateFlow<Boolean> = _isRecordSheetVisible

    private val _editingTransaction = MutableStateFlow<TransactionWithCategory?>(null)
    val editingTransaction: StateFlow<TransactionWithCategory?> = _editingTransaction

    fun openNewRecordSheet() {
        _editingTransaction.value = null
        _isRecordSheetVisible.value = true
    }

    fun openEditRecordSheet(transaction: TransactionWithCategory) {
        _editingTransaction.value = transaction
        _isRecordSheetVisible.value = true
    }

    fun closeRecordSheet() {
        _isRecordSheetVisible.value = false
        _editingTransaction.value = null
    }

    // --- Home State（与搜索流彻底拆开，避免输入搜索词触发整月重新分组） ---
    private var followCurrentHomeMonth: Boolean = true
    private val _homeMonth = MutableStateFlow(YearMonth.now())

    val homeState: StateFlow<HomeUiState> = _homeMonth.flatMapLatest { month ->
        repository.observeTransactionsInMonth(month).map { transactions ->
            val monthExpense = transactions
                .filter { it.type == TransactionType.EXPENSE }
                .sumOf { it.amountCents }
            val monthIncome = transactions
                .filter { it.type == TransactionType.INCOME }
                .sumOf { it.amountCents }

            val groups = transactions
                .groupBy { DateRangeUtils.toLocalDate(it.timestampMillis) }
                .entries
                .sortedByDescending { it.key }
                .map { (date, items) ->
                    DayGroup(
                        date = date,
                        expenseCents = items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents },
                        incomeCents = items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents },
                        items = items
                    )
                }

            HomeUiState(
                currentMonth = month,
                monthExpenseCents = monthExpense,
                monthIncomeCents = monthIncome,
                dayGroups = groups
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    // --- Search State ---
    private val _isSearchActive = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")

    private val searchResultsFlow: Flow<SearchPageResult> = _searchQuery.flatMapLatest { query ->
        if (query.isBlank()) {
            flowOf(SearchPageResult(emptyList(), 0))
        } else {
            repository.searchTransactions(query, limit = 200)
        }
    }

    val searchState: StateFlow<SearchUiState> = combine(
        _isSearchActive,
        _searchQuery,
        searchResultsFlow
    ) { active, query, page ->
        SearchUiState(
            isSearchActive = active,
            query = query,
            results = page.items,
            totalCount = page.totalCount
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchUiState())

    // --- Stats State（将周期键与查询结果打包在同一流中，消除切换周期时的短暂数据错配） ---
    private var followCurrentStatsPeriod: Boolean = true
    private val _statsPeriodMode = MutableStateFlow(StatsPeriodMode.MONTH)
    private val _statsType = MutableStateFlow(TransactionType.EXPENSE)
    private val _statsMonth = MutableStateFlow(YearMonth.now())
    private val _statsYear = MutableStateFlow(LocalDate.now().year)

    private val statsQueryResultFlow: Flow<StatsQueryResult> = combine(
        _statsPeriodMode,
        _statsMonth,
        _statsYear
    ) { mode, month, year ->
        StatsQueryKey(mode, month, year)
    }.flatMapLatest { key ->
        val rowsFlow = when (key.mode) {
            StatsPeriodMode.MONTH -> repository.observeTransactionsInMonth(key.month)
            StatsPeriodMode.YEAR -> repository.observeTransactionsInYear(key.year)
        }
        rowsFlow.map { rows -> StatsQueryResult(key, rows) }
    }

    val statsState: StateFlow<StatsUiState> = combine(
        _statsType,
        statsQueryResultFlow
    ) { type, result ->
        val key = result.key
        val filtered = result.rows.filter { it.type == type }
        val total = filtered.sumOf { it.amountCents }
        val today = LocalDate.now()

        val daysElapsed = when (key.mode) {
            StatsPeriodMode.MONTH -> when {
                key.month == YearMonth.from(today) -> today.dayOfMonth.coerceAtLeast(1)
                key.month.isAfter(YearMonth.from(today)) -> 1
                else -> key.month.lengthOfMonth()
            }
            StatsPeriodMode.YEAR -> when {
                key.year == today.year -> today.dayOfYear.coerceAtLeast(1)
                key.year > today.year -> 1
                else -> if (LocalDate.of(key.year, 1, 1).isLeapYear) 366 else 365
            }
        }

        val categoryStats = filtered
            .groupBy { it.categoryId }
            .values
            .map { rows ->
                val first = rows.first()
                val sum = rows.sumOf { it.amountCents }
                CategoryStatItem(
                    categoryId = first.categoryId,
                    categoryName = first.categoryName,
                    iconKey = first.categoryIconKey,
                    colorHex = first.categoryColorHex,
                    totalCents = sum,
                    count = rows.size,
                    ratio = if (total > 0L) sum.toFloat() / total.toFloat() else 0f,
                    transactions = rows
                )
            }
            .sortedByDescending { it.totalCents }

        val trendBars = when (key.mode) {
            StatsPeriodMode.MONTH -> {
                val byDay = filtered.groupBy { DateRangeUtils.toLocalDate(it.timestampMillis).dayOfMonth }
                (1..key.month.lengthOfMonth()).map { day ->
                    TrendBar(
                        label = day.toString(),
                        amountCents = byDay[day]?.sumOf { it.amountCents } ?: 0L
                    )
                }
            }
            StatsPeriodMode.YEAR -> {
                val byMonth = filtered.groupBy { DateRangeUtils.toLocalDate(it.timestampMillis).monthValue }
                (1..12).map { m ->
                    TrendBar(
                        label = "${m}月",
                        amountCents = byMonth[m]?.sumOf { it.amountCents } ?: 0L
                    )
                }
            }
        }

        StatsUiState(
            periodMode = key.mode,
            selectedType = type,
            selectedMonth = key.month,
            selectedYear = key.year,
            totalCents = total,
            dailyAverageCents = if (total > 0L) total / daysElapsed else 0L,
            transactionCount = filtered.size,
            categoryStats = categoryStats,
            trendBars = trendBars
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StatsUiState())

    // --- 跨月回前台自动校准 ---
    fun refreshCurrentDateIfFollowing() {
        val nowMonth = YearMonth.now()
        val nowYear = LocalDate.now().year
        if (followCurrentHomeMonth && _homeMonth.value != nowMonth) {
            _homeMonth.value = nowMonth
        }
        if (followCurrentStatsPeriod) {
            if (_statsMonth.value != nowMonth) _statsMonth.value = nowMonth
            if (_statsYear.value != nowYear) _statsYear.value = nowYear
        }
    }

    // --- Frequent Notes for Quick Record (方式 A) ---
    fun observeFrequentNotes(categoryId: String): Flow<List<String>> =
        repository.observeFrequentNotes(categoryId, limit = 8)

    // --- Home Actions ---
    fun shiftHomeMonth(delta: Long) {
        val next = _homeMonth.value.plusMonths(delta)
        _homeMonth.value = next
        followCurrentHomeMonth = (next == YearMonth.now())
    }

    fun resetHomeMonthToNow() {
        followCurrentHomeMonth = true
        _homeMonth.value = YearMonth.now()
    }

    fun setSearchActive(active: Boolean) {
        _isSearchActive.value = active
        if (!active) _searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // --- Stats Actions ---
    fun setStatsPeriodMode(mode: StatsPeriodMode) {
        _statsPeriodMode.value = mode
    }

    fun setStatsType(type: Int) {
        _statsType.value = type
    }

    fun shiftStatsPeriod(delta: Int) {
        when (_statsPeriodMode.value) {
            StatsPeriodMode.MONTH -> {
                val next = _statsMonth.value.plusMonths(delta.toLong())
                _statsMonth.value = next
                followCurrentStatsPeriod = (next == YearMonth.now())
            }
            StatsPeriodMode.YEAR -> {
                val next = _statsYear.value + delta
                _statsYear.value = next
                followCurrentStatsPeriod = (next == LocalDate.now().year)
            }
        }
    }

    // --- Transaction CRUD（带确定性草稿 ID 与失败返回保护） ---
    fun saveTransaction(
        existingId: String? = null,
        draftId: String? = null,
        type: Int,
        categoryId: String,
        amountCents: Long,
        note: String,
        timestampMillis: Long,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = runCatching {
                repository.ensureDefaultCategories()
                repository.saveTransaction(
                    existingId = existingId,
                    draftId = draftId,
                    type = type,
                    categoryId = categoryId,
                    amountCents = amountCents,
                    note = note,
                    timestampMillis = timestampMillis
                )
                Unit
            }
            onResult(result)
        }
    }

    fun deleteTransaction(id: String, onDeleted: (TransactionEntity) -> Unit) {
        viewModelScope.launch {
            val deleted = repository.deleteTransaction(id)
            if (deleted != null) {
                onDeleted(deleted)
            }
        }
    }

    fun undoDelete(entity: TransactionEntity) {
        viewModelScope.launch {
            repository.restoreDeletedTransaction(entity)
        }
    }

    // --- Category Management ---
    fun addCategory(name: String, type: Int, iconKey: String, colorHex: Long, placeholder: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCustomCategory(name, type, iconKey, colorHex, placeholder)
        }
    }

    fun updateCategory(category: CategoryEntity) {
        if (category.name.isBlank()) return
        viewModelScope.launch {
            repository.saveCategory(category)
        }
    }

    fun moveCategory(list: List<CategoryEntity>, index: Int, direction: Int) {
        val targetIndex = index + direction
        if (targetIndex !in list.indices) return
        viewModelScope.launch {
            repository.swapCategoryOrder(list[index], list[targetIndex])
        }
    }

    fun toggleCategoryHidden(category: CategoryEntity, onBlocked: () -> Unit = {}) {
        viewModelScope.launch {
            val changed = repository.toggleCategoryHidden(category)
            if (!changed) {
                onBlocked()
            }
        }
    }

    // --- Preferences ---
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }

    fun toggleHideAmounts() {
        viewModelScope.launch {
            preferences.setHideAmounts(!userPreferences.value.hideAmounts)
            SuJiWidgetProvider.requestUpdate(app)
        }
    }

    // --- Backup & Export ---
    fun exportJson(uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { backupManager.exportJson(uri) }
            onResult(result)
        }
    }

    fun inspectBackup(uri: Uri, onResult: (Result<BackupInspectBundle>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val validated = backupManager.inspectBackup(uri)
                val currentCount = repository.getCurrentTransactionCount()
                BackupInspectBundle(validated, currentCount)
            }
            onResult(result)
        }
    }

    fun applyValidatedImport(
        backup: ValidatedBackup,
        mode: ImportMode,
        onResult: (Result<ImportResult>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching { backupManager.applyValidatedImport(backup, mode) }
            onResult(result)
        }
    }

    fun exportCsv(uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { backupManager.exportCsv(uri) }
            onResult(result)
        }
    }
}
