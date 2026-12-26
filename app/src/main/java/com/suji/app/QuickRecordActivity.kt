package com.suji.app

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suji.app.ui.components.QuickRecordSheetContent
import com.suji.app.ui.theme.SuJiTheme
import com.suji.app.ui.viewmodel.SuJiViewModel

/**
 * 方案 A：桌面小组件一键呼出的半屏悬浮记账弹窗
 * 背景透明可见手机桌面，记完保存后自动关闭退回桌面，不打断当前操作
 */
class QuickRecordActivity : ComponentActivity() {

    private val viewModel: SuJiViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
            val allCategories by viewModel.allCategories.collectAsStateWithLifecycle()

            SuJiTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor
            ) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

                LaunchedEffect(Unit) {
                    (application as SuJiApp).repository.ensureDefaultCategories()
                }

                ModalBottomSheet(
                    onDismissRequest = { finishQuietly() },
                    sheetState = sheetState,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                ) {
                    QuickRecordSheetContent(
                        allCategories = allCategories,
                        editingTransaction = null,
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
                                runOnUiThread {
                                    onComplete(result)
                                    result.onSuccess {
                                        if (keepOpenForNext) {
                                            Toast.makeText(this@QuickRecordActivity, "已记一笔，继续记录", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(this@QuickRecordActivity, "已记一笔", Toast.LENGTH_SHORT).show()
                                            finishQuietly()
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    private fun finishQuietly() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }
}
