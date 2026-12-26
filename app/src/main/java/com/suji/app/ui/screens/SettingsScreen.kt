package com.suji.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.suji.app.BuildConfig
import com.suji.app.data.backup.ImportMode
import com.suji.app.data.backup.ValidatedBackup
import com.suji.app.data.db.CategoryEntity
import com.suji.app.data.db.TransactionType
import com.suji.app.data.prefs.ThemeMode
import com.suji.app.data.prefs.UserPreferences
import com.suji.app.ui.theme.CategoryIcons
import com.suji.app.ui.viewmodel.BackupInspectBundle
import com.suji.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    allCategories: List<CategoryEntity>,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onExportJson: (Uri) -> Unit,
    onInspectBackup: (Uri, (Result<BackupInspectBundle>) -> Unit) -> Unit,
    onApplyImport: (ValidatedBackup, ImportMode) -> Unit,
    onExportCsv: (Uri) -> Unit,
    onShowMessage: (String) -> Unit,
    onAddCategory: (name: String, type: Int, iconKey: String, colorHex: Long, placeholder: String) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onMoveCategory: (List<CategoryEntity>, Int, Int) -> Unit,
    onToggleCategoryHidden: (CategoryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingBackupBundle by remember { mutableStateOf<BackupInspectBundle?>(null) }
    var showCategorySheet by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJson(uri)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectBackup(uri) { result ->
                result.onSuccess { bundle ->
                    pendingBackupBundle = bundle
                }.onFailure { err ->
                    onShowMessage("备份校验未通过：${err.message ?: "文件格式无效"}")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportCsv(uri)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "设置与数据",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        // 1. 数据备份与换机迁移
        item(key = "backup_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Backup,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "本地备份与换机迁移",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            val backupSub = buildString {
                                append("上次备份：${FormatUtils.formatBackupTime(preferences.lastBackupMillis)}")
                                if (preferences.recordsSinceBackup > 0) {
                                    append(" · 新增变动 ${preferences.recordsSinceBackup} 次")
                                }
                            }
                            Text(
                                text = backupSub,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (preferences.recordsSinceBackup >= 20) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                exportJsonLauncher.launch(FormatUtils.formatBackupFileName("json"))
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("导出备份")
                        }

                        FilledTonalButton(
                            onClick = {
                                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("导入恢复")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            exportCsvLauncher.launch(FormatUtils.formatBackupFileName("csv"))
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导出表格（.csv，支持 Excel 直接打开）")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "提示：导出的 JSON 与 CSV 为明文文件，换机传输后请妥善保管。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    )
                }
            }
        }

        // 2. 分类管理入口
        item(key = "category_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = { showCategorySheet = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Category,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "分类管理",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = "自定义分类、排序、明细提示语或隐藏分类",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 3. 外观与 Material You 设置
        item(key = "appearance_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "外观与主题",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                icon = {}
                            ) {
                                Text(mode.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "壁纸动态取色（Material You）",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "自动提取手机壁纸主色生成界面配色",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.dynamicColor,
                            onCheckedChange = onDynamicColorChange
                        )
                    }
                }
            }
        }

        // 4. 离线隐私说明卡片
        item(key = "about_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "素记 v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "零联网权限 · 关闭系统云备份 · 数据 100% 存储在本地",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // 备份预览与导入确认对话框
    val bundle = pendingBackupBundle
    if (bundle != null) {
        val preview = bundle.validated.preview
        val canOverwrite = preview.transactionCount > 0
        AlertDialog(
            onDismissRequest = { pendingBackupBundle = null },
            title = { Text("确认导入备份") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "备份内容预览：",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("• 账单笔数：${preview.transactionCount} 笔（分类 ${preview.categoryCount} 个）")
                    Text("• 日期范围：${FormatUtils.formatDateRange(preview.earliestMillis, preview.latestMillis)}")
                    Text("• 支出合计：${if (preferences.hideAmounts) "****" else FormatUtils.formatCurrency(preview.totalExpenseCents)}")
                    Text("• 收入合计：${if (preferences.hideAmounts) "****" else FormatUtils.formatCurrency(preview.totalIncomeCents)}")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (canOverwrite) {
                            "当前账本已有 ${bundle.currentTransactionCount} 笔记录。「合并去重」将保留现有记录并跳过同 ID 账单；「覆盖恢复」会先在本地留存恢复点再替换为该备份。"
                        } else {
                            "该备份不含任何账单记录，已禁用「覆盖恢复」以防清空当前 ${bundle.currentTransactionCount} 笔账单。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBackupBundle = null
                        onApplyImport(bundle.validated, ImportMode.MERGE)
                    }
                ) {
                    Text("合并去重")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingBackupBundle = null }) {
                        Text("取消")
                    }
                    TextButton(
                        enabled = canOverwrite,
                        onClick = {
                            pendingBackupBundle = null
                            onApplyImport(bundle.validated, ImportMode.OVERWRITE)
                        }
                    ) {
                        Text(
                            text = "覆盖恢复",
                            color = if (canOverwrite) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    }
                }
            }
        )
    }

    // 分类管理 BottomSheet
    if (showCategorySheet) {
        CategoryManagementSheet(
            allCategories = allCategories,
            onDismiss = { showCategorySheet = false },
            onAddCategory = onAddCategory,
            onUpdateCategory = onUpdateCategory,
            onMoveCategory = onMoveCategory,
            onToggleHidden = onToggleCategoryHidden
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryManagementSheet(
    allCategories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onAddCategory: (name: String, type: Int, iconKey: String, colorHex: Long, placeholder: String) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onMoveCategory: (List<CategoryEntity>, Int, Int) -> Unit,
    onToggleHidden: (CategoryEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableIntStateOf(TransactionType.EXPENSE) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(allCategories, selectedType) {
        allCategories.filter { it.type == selectedType }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.width(150.dp)) {
                    val types = listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入")
                    types.forEachIndexed { idx, (t, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, types.size),
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            icon = {}
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新增分类")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { index, cat ->
                    val accent = CategoryIcons.colorFromHex(cat.colorHex)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (cat.isHidden) 0.08f else 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = CategoryIcons.resolve(cat.iconKey),
                                    contentDescription = cat.name,
                                    tint = if (cat.isHidden) MaterialTheme.colorScheme.outline else accent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (cat.isHidden) "${cat.name}（已隐藏）" else cat.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (cat.isHidden) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = cat.placeholder,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { onMoveCategory(filtered, index, -1) },
                                enabled = index > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onMoveCategory(filtered, index, 1) },
                                enabled = index < filtered.lastIndex,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { editingCategory = cat },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onToggleHidden(cat) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (cat.isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "隐藏或显示",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CategoryEditDialog(
            title = "新增${if (selectedType == TransactionType.EXPENSE) "支出" else "收入"}分类",
            initialName = "",
            initialPlaceholder = "",
            initialIconKey = "more_horiz",
            initialColorHex = CategoryIcons.paletteHex.first(),
            onDismiss = { showAddDialog = false },
            onConfirm = { name, iconKey, colorHex, placeholder ->
                onAddCategory(name, selectedType, iconKey, colorHex, placeholder)
                showAddDialog = false
            }
        )
    }

    val target = editingCategory
    if (target != null) {
        CategoryEditDialog(
            title = "编辑分类",
            initialName = target.name,
            initialPlaceholder = target.placeholder,
            initialIconKey = target.iconKey,
            initialColorHex = target.colorHex,
            onDismiss = { editingCategory = null },
            onConfirm = { name, iconKey, colorHex, placeholder ->
                onUpdateCategory(
                    target.copy(
                        name = name.trim(),
                        iconKey = iconKey,
                        colorHex = colorHex,
                        placeholder = placeholder.trim().ifBlank { "记录具体消费明细" }
                    )
                )
                editingCategory = null
            }
        )
    }
}

@Composable
private fun CategoryEditDialog(
    title: String,
    initialName: String,
    initialPlaceholder: String,
    initialIconKey: String,
    initialColorHex: Long,
    onDismiss: () -> Unit,
    onConfirm: (name: String, iconKey: String, colorHex: Long, placeholder: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var placeholder by remember { mutableStateOf(initialPlaceholder) }
    var iconKey by remember { mutableStateOf(initialIconKey) }
    var colorHex by remember { mutableLongStateOf(initialColorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 10) name = it },
                    label = { Text("分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = placeholder,
                    onValueChange = { if (it.length <= 24) placeholder = it },
                    label = { Text("明细提示语（可选）") },
                    placeholder = { Text("例如：在哪吃的、买了什么？") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("选择图标", style = MaterialTheme.typography.labelMedium)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(CategoryIcons.options, key = { it.key }) { opt ->
                        val selected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(if (selected) 12.dp else 20.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.vector,
                                contentDescription = opt.label,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Text("分类色标", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIcons.paletteHex.take(8).forEach { hex ->
                        val c = CategoryIcons.colorFromHex(hex)
                        val selected = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(if (selected) 26.dp else 22.dp)
                                .clip(CircleShape)
                                .background(c)
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, iconKey, colorHex, placeholder) },
                enabled = name.isNotBlank()
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
