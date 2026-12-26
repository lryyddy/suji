package com.suji.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suji.app.data.db.CategoryEntity
import com.suji.app.data.db.TransactionType
import com.suji.app.data.db.TransactionWithCategory
import com.suji.app.ui.theme.CategoryIcons
import com.suji.app.util.AmountCalculator
import com.suji.app.util.AmountEvalResult
import com.suji.app.util.DateRangeUtils
import com.suji.app.util.FormatUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickRecordSheetContent(
    allCategories: List<CategoryEntity>,
    editingTransaction: TransactionWithCategory? = null,
    frequentNotesProvider: (String) -> Flow<List<String>>,
    onSave: (
        existingId: String?,
        draftId: String,
        type: Int,
        categoryId: String,
        amountCents: Long,
        note: String,
        timestampMillis: Long,
        keepOpenForNext: Boolean,
        onComplete: (Result<Unit>) -> Unit
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val initialKey = editingTransaction?.id ?: "new"

    // 若用户点击「再记同款」，则从编辑态转为新建草稿（保留分类/金额/明细，日期设为现在，生成新 UUID）
    var isDuplicatedNewDraft by rememberSaveable(initialKey) { mutableStateOf(false) }
    val activeExistingId = if (isDuplicatedNewDraft) null else editingTransaction?.id
    val isEditing = activeExistingId != null

    // 每个新草稿固定唯一 UUID，防连点或重试重复入库
    var draftId by rememberSaveable(initialKey) {
        mutableStateOf(editingTransaction?.id ?: UUID.randomUUID().toString())
    }

    var selectedType by rememberSaveable(initialKey) {
        mutableIntStateOf(editingTransaction?.type ?: TransactionType.EXPENSE)
    }

    var selectedCategoryId by rememberSaveable(initialKey) {
        mutableStateOf(editingTransaction?.categoryId ?: "")
    }

    // 编辑旧账时保留其原分类（即使已被隐藏），避免只改备注时分类被静默改掉
    val preservedHiddenCategoryId = editingTransaction?.categoryId
    val filteredCategories = remember(allCategories, selectedType, preservedHiddenCategoryId) {
        allCategories.filter { cat ->
            cat.type == selectedType && (!cat.isHidden || cat.id == preservedHiddenCategoryId)
        }
    }

    LaunchedEffect(filteredCategories, selectedType) {
        if (filteredCategories.isNotEmpty() && filteredCategories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = filteredCategories.first().id
        }
    }

    val selectedCategory = remember(filteredCategories, selectedCategoryId) {
        filteredCategories.firstOrNull { it.id == selectedCategoryId }
    }

    var amountExpr by rememberSaveable(initialKey) {
        mutableStateOf(
            editingTransaction?.let { AmountCalculator.formatCentsForEditor(it.amountCents) } ?: ""
        )
    }

    var noteText by rememberSaveable(initialKey) {
        mutableStateOf(editingTransaction?.note ?: "")
    }

    var timestampMillis by rememberSaveable(initialKey) {
        mutableLongStateOf(editingTransaction?.timestampMillis ?: System.currentTimeMillis())
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val frequentNotesFlow = remember(selectedCategoryId) {
        if (selectedCategoryId.isNotBlank()) frequentNotesProvider(selectedCategoryId) else flowOf(emptyList())
    }
    val frequentNotes by frequentNotesFlow.collectAsState(initial = emptyList())

    val hasPendingOp = AmountCalculator.hasPendingOperator(amountExpr)

    fun triggerSave(keepOpenForNext: Boolean) {
        if (isSaving) return
        val cat = selectedCategory
        if (cat == null) {
            errorMessage = "当前收支类型暂无可用分类，请先在分类管理中开启"
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }

        when (val eval = AmountCalculator.evaluateStrict(amountExpr)) {
            AmountEvalResult.EmptyOrZero, AmountEvalResult.NegativeOrZero -> {
                errorMessage = "请输入大于 0 的金额"
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                return
            }
            AmountEvalResult.IncompleteExpression -> {
                errorMessage = "表达式未完成，请补全数字或删除末尾运算符号"
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                return
            }
            AmountEvalResult.Overflow -> {
                errorMessage = "金额超出支持上限（最大 9.99 亿元）"
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                return
            }
            is AmountEvalResult.Valid -> {
                errorMessage = null
                isSaving = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSave(
                    activeExistingId,
                    draftId,
                    selectedType,
                    cat.id,
                    eval.cents,
                    noteText,
                    timestampMillis,
                    keepOpenForNext
                ) { result ->
                    isSaving = false
                    result.onSuccess {
                        if (keepOpenForNext) {
                            // 仅在数据库写入成功后再重置草稿并分配新 UUID；
                            // 注意：若当前来自「再记同款」，必须保持 isDuplicatedNewDraft = true，防止恢复编辑原账单
                            amountExpr = ""
                            noteText = ""
                            errorMessage = null
                            draftId = UUID.randomUUID().toString()
                        }
                    }.onFailure { err ->
                        errorMessage = "保存失败：${err.message ?: "请重试"}"
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp)
    ) {
        // 1. 顶部栏：支出/收入胶囊分段切换 + 日期标签 + (编辑模式：记同款 / 删除)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.width(148.dp)
            ) {
                val options = listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入")
                options.forEachIndexed { index, (typeVal, label) ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        onClick = {
                            if (!isSaving && selectedType != typeVal) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedType = typeVal
                                errorMessage = null
                            }
                        },
                        selected = selectedType == typeVal,
                        icon = {}
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = { if (!isSaving) showDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "选择日期",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = FormatUtils.formatDateChip(timestampMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (activeExistingId != null) {
                    Spacer(modifier = Modifier.width(2.dp))
                    IconButton(
                        onClick = {
                            if (!isSaving) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isDuplicatedNewDraft = true
                                draftId = UUID.randomUUID().toString()
                                timestampMillis = System.currentTimeMillis()
                                errorMessage = "已复制为新账单（日期已设为今天），确认后保存"
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "再记一笔同款",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    if (onDelete != null) {
                        IconButton(
                            onClick = { if (!isSaving) onDelete(activeExistingId) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. 分类网格（Material 3 Expressive 形状形变反馈）
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 82.dp, max = 166.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(filteredCategories, key = { it.id }) { cat ->
                val selected = cat.id == selectedCategory?.id
                CategoryGridItem(
                    category = cat,
                    selected = selected,
                    onClick = {
                        if (!isSaving) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedCategoryId = cat.id
                            errorMessage = null
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 3. 方式 A：历史高频明细快捷联想胶囊
        if (frequentNotes.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(frequentNotes, key = { it }) { suggestion ->
                    val isCurrent = noteText == suggestion
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        onClick = {
                            if (!isSaving) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                noteText = suggestion
                            }
                        }
                    ) {
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 4. 明细输入框（按分类动态提示语） + 醒目大号金额显示
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (noteText.isEmpty()) {
                        Text(
                            text = selectedCategory?.placeholder ?: "添加消费明细或商家…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = noteText,
                        onValueChange = { if (!isSaving && it.length <= 60) noteText = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                val displayAmount = if (amountExpr.isEmpty()) "0.00" else amountExpr
                val isErrorStyle = errorMessage != null && !isDuplicatedNewDraft
                val amountColor = when {
                    isErrorStyle -> MaterialTheme.colorScheme.error
                    amountExpr.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    selectedType == TransactionType.INCOME -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Text(
                    text = "¥$displayAmount",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = if (displayAmount.length > 9) 19.sp else 24.sp
                    ),
                    color = amountColor,
                    maxLines = 1
                )
            }
        }

        // 内联校验或提示条
        AnimatedVisibility(visible = errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isDuplicatedNewDraft && errorMessage?.startsWith("已复制") == true) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.padding(start = 6.dp, top = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 5. Pixel 计算器风格大圆角数字键盘
        PixelStyleKeypad(
            isEditing = isEditing,
            isSaving = isSaving,
            hasPendingOperator = hasPendingOp,
            onDigit = { d ->
                errorMessage = null
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                amountExpr = AmountCalculator.appendDigit(amountExpr, d)
            },
            onDot = {
                errorMessage = null
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                amountExpr = AmountCalculator.appendDot(amountExpr)
            },
            onOperator = { op ->
                errorMessage = null
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                amountExpr = AmountCalculator.appendOperator(amountExpr, op)
            },
            onBackspace = {
                errorMessage = null
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                amountExpr = AmountCalculator.backspace(amountExpr)
            },
            onClear = {
                errorMessage = null
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                amountExpr = ""
            },
            onSaveAndNext = {
                triggerSave(keepOpenForNext = true)
            },
            onPrimaryAction = {
                if (hasPendingOp) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    when (val eval = AmountCalculator.evaluateStrict(amountExpr)) {
                        is AmountEvalResult.Valid -> {
                            errorMessage = null
                            amountExpr = AmountCalculator.formatCentsForEditor(eval.cents)
                        }
                        AmountEvalResult.IncompleteExpression -> {
                            errorMessage = "表达式未完成，请补全数字或删除末尾运算符号"
                        }
                        AmountEvalResult.Overflow -> {
                            errorMessage = "计算结果超出上限（最大 9.99 亿元）"
                        }
                        AmountEvalResult.EmptyOrZero, AmountEvalResult.NegativeOrZero -> {
                            errorMessage = "计算结果需大于 0"
                        }
                    }
                } else {
                    triggerSave(keepOpenForNext = false)
                }
            }
        )
    }

    if (showDatePicker) {
        // 传入本地日历日对应的 UTC 零点，解决东八区凌晨 00:00~07:59 预选到前一天的问题
        val initialUtcMillis = remember(timestampMillis) {
            DateRangeUtils.localTimestampToUtcDateMillis(timestampMillis)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            timestampMillis = DateRangeUtils.replaceLocalDatePreservingTime(
                                originalTimestampMillis = timestampMillis,
                                pickedUtcDateMillis = pickedUtc
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun CategoryGridItem(
    category: CategoryEntity,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 14.dp else 24.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "catCorner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "catBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "catTint"
    )

    val displayName = if (category.isHidden) "${category.name}(隐)" else category.name

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = CategoryIcons.resolve(category.iconKey),
                contentDescription = displayName,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = displayName,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PixelStyleKeypad(
    isEditing: Boolean,
    isSaving: Boolean,
    hasPendingOperator: Boolean,
    onDigit: (Char) -> Unit,
    onDot: () -> Unit,
    onOperator: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSaveAndNext: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val gap = 8.dp
    val keyHeight = 52.dp

    Column(
        verticalArrangement = Arrangement.spacedBy(gap),
        modifier = Modifier.alpha(if (isSaving) 0.65f else 1f)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
            KeypadButton("7", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('7') }
            KeypadButton("8", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('8') }
            KeypadButton("9", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('9') }
            KeypadIconButton(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f).height(keyHeight),
                enabled = !isSaving,
                onClick = onBackspace
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "退格",
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
            KeypadButton("4", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('4') }
            KeypadButton("5", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('5') }
            KeypadButton("6", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('6') }
            KeypadButton(
                text = "+",
                modifier = Modifier.weight(1f).height(keyHeight),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                enabled = !isSaving
            ) { onOperator('+') }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
            KeypadButton("1", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('1') }
            KeypadButton("2", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('2') }
            KeypadButton("3", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('3') }
            KeypadButton(
                text = "−",
                modifier = Modifier.weight(1f).height(keyHeight),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                enabled = !isSaving
            ) { onOperator('-') }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
            if (isEditing) {
                KeypadButton(
                    text = "清空",
                    modifier = Modifier.weight(1f).height(keyHeight),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    isCompactLabel = true,
                    enabled = !isSaving
                ) { onClear() }
            } else {
                KeypadButton(
                    text = "再记",
                    modifier = Modifier.weight(1f).height(keyHeight),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    isCompactLabel = true,
                    enabled = !isSaving
                ) { onSaveAndNext() }
            }

            KeypadButton("0", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDigit('0') }
            KeypadButton(".", Modifier.weight(1f).height(keyHeight), enabled = !isSaving) { onDot() }

            KeypadIconButton(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.weight(1f).height(keyHeight),
                enabled = !isSaving,
                onClick = onPrimaryAction
            ) {
                if (hasPendingOperator) {
                    Text(
                        text = "=",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "保存",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isSaving) "保存中" else "保存",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    isCompactLabel: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 26.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "keyCorner"
    )

    Surface(
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
        enabled = enabled,
        interactionSource = interactionSource,
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = if (isCompactLabel) {
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium)
                }
            )
        }
    }
}

@Composable
private fun KeypadIconButton(
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 26.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "keyIconCorner"
    )

    Surface(
        shape = RoundedCornerShape(corner),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
        enabled = enabled,
        interactionSource = interactionSource,
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
