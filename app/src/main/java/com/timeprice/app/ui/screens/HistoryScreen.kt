package com.timeprice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.model.HistoryRecord
import com.timeprice.app.ui.MainUiState
import com.timeprice.app.ui.components.CardSurface
import com.timeprice.app.ui.components.ScreenHeader
import com.timeprice.app.ui.components.SecondaryAction
import com.timeprice.app.ui.theme.Accent
import com.timeprice.app.ui.theme.Danger
import com.timeprice.app.ui.theme.Ink
import com.timeprice.app.ui.theme.Line
import com.timeprice.app.ui.theme.Muted
import com.timeprice.app.ui.theme.Paper
import com.timeprice.app.ui.theme.Pine
import com.timeprice.app.ui.theme.Sand
import com.timeprice.app.ui.theme.White
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onHistoryToggle: (Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onClear: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().testTag("history_screen")) {
        ScreenHeader(
            title = "识别记录",
            subtitle = "只保存在本机，不代表实际购买",
            onBack = onBack,
            trailing = if (state.history.isNotEmpty()) {
                {
                    TextButton(onClick = { confirmClear = true }) {
                        Text("清空", color = Danger, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else null
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("保存识别记录", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                if (state.preferences.historyEnabled) "开启中：确认价格后保存在本机"
                                else "默认关闭；关闭期间不会保存新的识别",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = state.preferences.historyEnabled,
                            onCheckedChange = onHistoryToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = White,
                                checkedTrackColor = Pine,
                                uncheckedThumbColor = White,
                                uncheckedTrackColor = Line,
                                uncheckedBorderColor = Line
                            ),
                            modifier = Modifier.testTag("history_switch")
                        )
                    }
                    if (!state.usageAccessPermission) {
                        Text(
                            "使用情况访问未授权：新记录的来源会明确显示“来源未授权”，不影响价格换算。可在设置或识别服务页前往授权。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Accent,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
            }
            if (state.history.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 28.dp).background(Paper, RoundedCornerShape(26.dp))
                            .padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("◷", style = MaterialTheme.typography.headlineLarge, color = Accent.copy(alpha = 0.78f))
                        Spacer(Modifier.height(12.dp))
                        Text("还没有识别记录", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text(
                            if (state.preferences.historyEnabled) "开启自动识别后，确认的价格会保存在这里"
                            else "打开上方开关后，才会保存识别到的价格",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            } else {
                items(state.history, key = { it.id }) { record ->
                    HistoryCard(record, state.settings.dailyWorkHours, onDelete = { onDelete(record.id) })
                }
                item {
                    Text(
                        "折合工时按识别当时的设置保存，修改工资不会改写旧记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部识别记录？") },
            text = { Text("清空后无法恢复，不影响你的工资设置。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("清空", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消", color = Pine) }
            },
            containerColor = Paper,
            shape = RoundedCornerShape(24.dp)
        )
    }
}

@Composable
private fun HistoryCard(record: HistoryRecord, dailyWorkHours: Double, onDelete: () -> Unit) {
    val title = record.productName.ifBlank { "识别到的商品" }
    val workDays = if (dailyWorkHours > 0.0) record.workMinutes / (dailyWorkHours * 60.0) else 0.0
    val stamp = remember(record.recognizedAt) {
        SimpleDateFormat("MM月dd日 HH:mm", Locale.CHINA).format(Date(record.recognizedAt))
    }
    CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 17.dp, vertical = 15.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stamp + " · " + record.sourceApp, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp))
            }
            Text(
                WorkTimeCalculator.formatCurrency(record.price),
                style = MaterialTheme.typography.titleMedium,
                color = Accent,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().background(Sand.copy(alpha = 0.50f), RoundedCornerShape(14.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("需要工作", style = MaterialTheme.typography.labelSmall, color = Muted)
                Text(
                    WorkTimeCalculator.formatDuration(record.workMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    color = Pine,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                Text("相当于", style = MaterialTheme.typography.labelSmall, color = Muted)
                Text(
                    if (workDays > 0.0) WorkTimeCalculator.formatWorkDays(workDays) else "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 7.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("删除这条", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
    }
}
