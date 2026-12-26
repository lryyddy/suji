package com.suji.app.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PieChartOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.suji.app.data.db.TransactionType
import com.suji.app.data.db.TransactionWithCategory
import com.suji.app.ui.theme.CategoryIcons
import com.suji.app.ui.viewmodel.CategoryStatItem
import com.suji.app.ui.viewmodel.StatsPeriodMode
import com.suji.app.ui.viewmodel.StatsUiState
import com.suji.app.ui.viewmodel.TrendBar
import com.suji.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: StatsUiState,
    hideAmounts: Boolean,
    onPeriodModeChange: (StatsPeriodMode) -> Unit,
    onTypeChange: (Int) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onEditTransaction: (TransactionWithCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    var drillDownCategory by remember { mutableStateOf<CategoryStatItem?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        // 顶部控制栏：按月/按年 + 支出/收入 + 周期切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.width(136.dp)) {
                val periods = listOf(StatsPeriodMode.MONTH to "按月", StatsPeriodMode.YEAR to "按年")
                periods.forEachIndexed { idx, (mode, label) ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(idx, periods.size),
                        selected = state.periodMode == mode,
                        onClick = { onPeriodModeChange(mode) },
                        icon = {}
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.width(136.dp)) {
                val types = listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入")
                types.forEachIndexed { idx, (t, label) ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(idx, types.size),
                        selected = state.selectedType == t,
                        onClick = { onTypeChange(t) },
                        icon = {}
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 周期切换器
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(onClick = { onShiftPeriod(-1) }) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一周期")
            }
            val periodLabel = when (state.periodMode) {
                StatsPeriodMode.MONTH -> "${state.selectedMonth.year}年${state.selectedMonth.monthValue}月"
                StatsPeriodMode.YEAR -> "${state.selectedYear}年"
            }
            Text(
                text = periodLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconButton(onClick = { onShiftPeriod(1) }) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "下一周期")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "stats_summary") {
                StatsSummaryCard(state = state, hideAmounts = hideAmounts)
            }

            if (state.categoryStats.isEmpty()) {
                item(key = "stats_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PieChartOutline,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "该时间段暂无数据",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item(key = "donut_and_ranking") {
                    CategoryBreakdownCard(
                        items = state.categoryStats,
                        totalCents = state.totalCents,
                        hideAmounts = hideAmounts,
                        onCategoryClick = { drillDownCategory = it }
                    )
                }

                item(key = "trend_chart") {
                    TrendBarCard(
                        periodMode = state.periodMode,
                        bars = state.trendBars,
                        hideAmounts = hideAmounts
                    )
                }
            }
        }
    }

    // 分类明细下钻弹窗
    val currentDrillDown = drillDownCategory
    if (currentDrillDown != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { drillDownCategory = null },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${currentDrillDown.categoryName} · ${currentDrillDown.count} 笔",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (hideAmounts) "****" else FormatUtils.formatCurrency(currentDrillDown.totalCents),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(currentDrillDown.transactions, key = { it.id }) { tx ->
                            TransactionRow(
                                item = tx,
                                hideAmounts = hideAmounts,
                                showDate = true,
                                onClick = {
                                    drillDownCategory = null
                                    onEditTransaction(tx)
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsSummaryCard(state: StatsUiState, hideAmounts: Boolean) {
    val labelPrefix = if (state.selectedType == TransactionType.EXPENSE) "支出" else "收入"
    fun fmt(c: Long) = if (hideAmounts) "****" else FormatUtils.formatCurrency(c)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "总$labelPrefix",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = fmt(state.totalCents),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "日均 · 共 ${state.transactionCount} 笔",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = fmt(state.dailyAverageCents),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    items: List<CategoryStatItem>,
    totalCents: Long,
    hideAmounts: Boolean,
    onCategoryClick: (CategoryStatItem) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "分类占比",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(14.dp))

            // 居中环形图
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp),
                contentAlignment = Alignment.Center
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                Canvas(modifier = Modifier.size(152.dp)) {
                    val strokeWidth = 22.dp.toPx()
                    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)

                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke
                    )

                    var startAngle = -90f
                    val gapAngle = if (items.size > 1) 2f else 0f
                    items.forEach { cat ->
                        val sweep = (cat.ratio * 360f - gapAngle).coerceAtLeast(1.5f)
                        drawArc(
                            color = CategoryIcons.colorFromHex(cat.colorHex),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = stroke
                        )
                        startAngle += cat.ratio * 360f
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = items.first().categoryName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(items.first().ratio * 100).toInt()}%",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 排行列表（点击可下钻查看具体明细）
            items.forEachIndexed { index, item ->
                val accent = CategoryIcons.colorFromHex(item.colorHex)
                val percentText = String.format("%.1f%%", item.ratio * 100f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onCategoryClick(item) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CategoryIcons.resolve(item.iconKey),
                                contentDescription = item.categoryName,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.categoryName} (${item.count}笔)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = if (hideAmounts) "****" else FormatUtils.formatCurrency(item.totalCents),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LinearProgressIndicator(
                                    progress = { item.ratio.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = accent,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = percentText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (index < items.lastIndex) {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun TrendBarCard(
    periodMode: StatsPeriodMode,
    bars: List<TrendBar>,
    hideAmounts: Boolean
) {
    val maxVal = bars.maxOfOrNull { it.amountCents }?.coerceAtLeast(1L) ?: 1L
    val peakBar = bars.maxByOrNull { it.amountCents }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (periodMode == StatsPeriodMode.MONTH) "每日趋势" else "月度趋势",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                if (peakBar != null && peakBar.amountCents > 0L) {
                    val peakLabel = if (periodMode == StatsPeriodMode.MONTH) "${peakBar.label}日" else peakBar.label
                    Text(
                        text = "峰值 $peakLabel · ${if (hideAmounts) "****" else FormatUtils.formatCurrency(peakBar.amountCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val barColor = MaterialTheme.colorScheme.primary
            val mutedBarColor = MaterialTheme.colorScheme.surfaceContainerHighest

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
            ) {
                if (bars.isEmpty()) return@Canvas
                val slotWidth = size.width / bars.size.toFloat()
                val barWidth = (slotWidth * 0.58f).coerceAtLeast(4f)
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

                bars.forEachIndexed { i, bar ->
                    val ratio = bar.amountCents.toFloat() / maxVal.toFloat()
                    val h = if (bar.amountCents > 0L) {
                        (ratio * (size.height - 8f)).coerceAtLeast(8f)
                    } else {
                        4f
                    }
                    val left = i * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - h
                    drawRoundRect(
                        color = if (bar.amountCents > 0L) barColor else mutedBarColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, h),
                        cornerRadius = radius
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 简洁 X 轴刻度
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val ticks = if (periodMode == StatsPeriodMode.MONTH) {
                    listOf("1日", "10日", "20日", "${bars.size}日")
                } else {
                    listOf("1月", "4月", "7月", "10月", "12月")
                }
                ticks.forEach { t ->
                    Text(
                        text = t,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
