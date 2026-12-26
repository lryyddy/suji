package com.suji.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suji.app.ui.components.QuickRecordSheetContent
import com.suji.app.ui.screens.HomeScreen
import com.suji.app.ui.screens.SettingsScreen
import com.suji.app.ui.screens.StatsScreen
import com.suji.app.ui.theme.SuJiTheme
import com.suji.app.ui.viewmodel.SuJiViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: SuJiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
            SuJiTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor
            ) {
                SuJiMainScaffold(viewModel = viewModel)
            }
        }
    }
}

private data class NavTab(
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuJiMainScaffold(viewModel: SuJiViewModel) {
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // 恢复前台时自动核对是否跨月/跨年
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCurrentDateIfFollowing()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tabs = remember {
        listOf(
            NavTab("明细", Icons.AutoMirrored.Rounded.ReceiptLong),
            NavTab("统计", Icons.Rounded.PieChart),
            NavTab("设置", Icons.Rounded.Settings)
        )
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val showRecordSheet by viewModel.isRecordSheetVisible.collectAsStateWithLifecycle()
    val editingTransaction by viewModel.editingTransaction.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { viewModel.openNewRecordSheet() },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "记一笔")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        // 按当前页面按需收集数据流，减少后台页面无效计算
        when (selectedTab) {
            0 -> {
                val homeState by viewModel.homeState.collectAsStateWithLifecycle()
                val searchState by viewModel.searchState.collectAsStateWithLifecycle()
                HomeScreen(
                    state = homeState,
                    searchState = searchState,
                    hideAmounts = prefs.hideAmounts,
                    onShiftMonth = viewModel::shiftHomeMonth,
                    onResetMonth = viewModel::resetHomeMonthToNow,
                    onToggleSearch = viewModel::setSearchActive,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onToggleHideAmounts = viewModel::toggleHideAmounts,
                    onEditTransaction = { tx -> viewModel.openEditRecordSheet(tx) },
                    modifier = Modifier.padding(innerPadding)
                )
            }

            1 -> {
                val statsState by viewModel.statsState.collectAsStateWithLifecycle()
                StatsScreen(
                    state = statsState,
                    hideAmounts = prefs.hideAmounts,
                    onPeriodModeChange = viewModel::setStatsPeriodMode,
                    onTypeChange = viewModel::setStatsType,
                    onShiftPeriod = viewModel::shiftStatsPeriod,
                    onEditTransaction = { tx -> viewModel.openEditRecordSheet(tx) },
                    modifier = Modifier.padding(innerPadding)
                )
            }

            2 -> {
                val allCategories by viewModel.allCategories.collectAsStateWithLifecycle()
                SettingsScreen(
                    preferences = prefs,
                    allCategories = allCategories,
                    onThemeModeChange = viewModel::setThemeMode,
                    onDynamicColorChange = viewModel::setDynamicColor,
                    onExportJson = { uri ->
                        viewModel.exportJson(uri) { result ->
                            result.onSuccess { count ->
                                showMessage("已导出全量备份，共 $count 笔账单")
                            }.onFailure { err ->
                                showMessage("导出失败：${err.message ?: "未知错误"}")
                            }
                        }
                    },
                    onInspectBackup = viewModel::inspectBackup,
                    onApplyImport = { backup, mode ->
                        viewModel.applyValidatedImport(backup, mode) { result ->
                            result.onSuccess { res ->
                                val msg = if (res.skippedTransactions > 0) {
                                    "导入完成：新增 ${res.insertedTransactions} 笔，跳过重复 ${res.skippedTransactions} 笔"
                                } else {
                                    "已恢复 ${res.insertedTransactions} 笔账单"
                                }
                                showMessage(msg)
                            }.onFailure { err ->
                                showMessage("导入失败：${err.message ?: "未知错误"}")
                            }
                        }
                    },
                    onExportCsv = { uri ->
                        viewModel.exportCsv(uri) { result ->
                            result.onSuccess { count ->
                                showMessage("已导出 CSV 表格，共 $count 笔账单")
                            }.onFailure { err ->
                                showMessage("导出失败：${err.message ?: "未知错误"}")
                            }
                        }
                    },
                    onShowMessage = ::showMessage,
                    onAddCategory = viewModel::addCategory,
                    onUpdateCategory = viewModel::updateCategory,
                    onMoveCategory = viewModel::moveCategory,
                    onToggleCategoryHidden = { cat ->
                        viewModel.toggleCategoryHidden(cat) {
                            showMessage("至少需要保留一个可见分类")
                        }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }

    if (showRecordSheet) {
        val allCategories by viewModel.allCategories.collectAsStateWithLifecycle()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeRecordSheet() },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            QuickRecordSheetContent(
                allCategories = allCategories,
                editingTransaction = editingTransaction,
                frequentNotesProvider = viewModel::observeFrequentNotes,
                onSave = { existingId, draftId, type, categoryId, amountCents, note, timestampMillis, keepOpenForNext, onComplete ->
                    viewModel.saveTransaction(
                        existingId = existingId,
                        draftId = draftId,
                        type = type,
                        categoryId = categoryId,
                        amountCents = amountCents,
                        note = note,
                        timestampMillis = timestampMillis
                    ) { result ->
                        onComplete(result)
                        result.onSuccess {
                            if (keepOpenForNext) {
                                showMessage("已保存，继续记下一笔")
                            } else {
                                viewModel.closeRecordSheet()
                            }
                        }
                    }
                },
                onDelete = { id ->
                    viewModel.closeRecordSheet()
                    viewModel.deleteTransaction(id) { deleted ->
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val res = snackbarHostState.showSnackbar(
                                message = "已删除该笔账单",
                                actionLabel = "撤销",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.undoDelete(deleted)
                            }
                        }
                    }
                }
            )
        }
    }
}
