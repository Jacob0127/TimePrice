package com.timeprice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.ui.MainUiState
import com.timeprice.app.ui.components.CardSurface
import com.timeprice.app.ui.components.PrimaryAction
import com.timeprice.app.ui.components.SecondaryAction
import com.timeprice.app.ui.components.SectionTitle
import com.timeprice.app.ui.components.StatusPill
import com.timeprice.app.ui.components.TimePriceLogo
import com.timeprice.app.ui.theme.Accent
import com.timeprice.app.ui.theme.Cream
import com.timeprice.app.ui.theme.Forest
import com.timeprice.app.ui.theme.Gold
import com.timeprice.app.ui.theme.Ink
import com.timeprice.app.ui.theme.Leaf
import com.timeprice.app.ui.theme.Line
import com.timeprice.app.ui.theme.Muted
import com.timeprice.app.ui.theme.Paper
import com.timeprice.app.ui.theme.Pine
import com.timeprice.app.ui.theme.Sand
import com.timeprice.app.ui.theme.White

@Composable
fun HomeScreen(
    state: MainUiState,
    onEnableRecognition: () -> Unit,
    onStopRecognition: () -> Unit,
    onEditSalary: () -> Unit,
    onOpenService: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val settings = state.settings
    val recognition = state.recognition
    val overlayPlacement = when {
        !state.preferences.preferInPlaceOverlay -> "旁注模式"
        state.priceReadPermission -> "原位覆盖（默认）"
        else -> "旁注回退（价格读取未授权）"
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .testTag("home_screen")
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimePriceLogo(size = 44.dp)
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("时价", style = MaterialTheme.typography.titleLarge, color = Ink)
                Text("TIMEPRICE", style = MaterialTheme.typography.labelSmall, color = Leaf, letterSpacing = 1.8.sp)
            }
            Surface(
                onClick = onEditSalary,
                shape = RoundedCornerShape(50),
                color = Paper,
                border = androidx.compose.foundation.BorderStroke(1.dp, Line)
            ) {
                Text(
                    "改工资",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = Pine
                )
            }
        }
        Spacer(Modifier.height(22.dp))

        // The rate is the emotional anchor of the app, so it gets one calm hero panel.
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF143A33), Color(0xFF28584B))))
        ) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 20.dp)
                    .size(94.dp).border(1.dp, Gold.copy(alpha = 0.20f), CircleShape)
            )
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 68.dp)
                    .size(10.dp).background(Accent, CircleShape)
            )
            Column(modifier = Modifier.padding(horizontal = 23.dp, vertical = 23.dp)) {
                Text(
                    "你的时间单价",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFBED4C9),
                    letterSpacing = 0.6.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        WorkTimeCalculator.formatHourly(settings.hourlyRate),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color(0xFFFFF8E8),
                        modifier = Modifier.testTag("home_hourly_rate")
                    )
                    Text(
                        " / 小时",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD1E0D8),
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "每次消费，都在花掉你生命里的一段上班时间。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD1E0D8)
                )
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(22.dp).height(2.dp).background(Gold, RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        if (settings.calculationMode == CalculationMode.MONTHLY) "按月薪与排班实时计算" else "直接使用你填写的时薪",
                        style = MaterialTheme.typography.labelSmall,
                        color = Gold
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))

        SectionTitle("换算一下")
        QuickCalculator(settings)
        Spacer(Modifier.height(22.dp))

        SectionTitle("自动识别")
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(recognition.status, modifier = Modifier.testTag("home_service_status"))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        recognition.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = state.serviceActive || (recognition.status == RecognitionStatus.WAITING_PERMISSION && state.preferences.autoRecognition),
                    onCheckedChange = { wanted ->
                        if (wanted) onEnableRecognition() else onStopRecognition()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = White,
                        checkedTrackColor = Pine,
                        uncheckedThumbColor = White,
                        uncheckedTrackColor = Line,
                        uncheckedBorderColor = Line
                    ),
                    modifier = Modifier.testTag("recognition_switch")
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("金额标注 · $overlayPlacement", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.weight(1f))
                Text(
                    when {
                        recognition.overlayAttached && !recognition.overlayHidden -> "已显示"
                        recognition.overlayHidden -> "已隐藏"
                        else -> "未显示"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (recognition.overlayAttached && !recognition.overlayHidden) Forest else Muted
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryAction(
                    text = if (recognition.status == RecognitionStatus.RUNNING) "管理识别服务" else "查看识别服务",
                    onClick = onOpenService,
                    modifier = Modifier.weight(1f)
                )
                SecondaryAction(
                    text = "识别记录",
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(22.dp))

        SectionTitle("你的排班")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "当前月收入",
                value = if (settings.calculationMode == CalculationMode.MONTHLY) WorkTimeCalculator.formatCurrency(settings.monthlySalary) else "直接时薪",
                modifier = Modifier.weight(1f).testTag("home_salary")
            )
            StatCard(
                label = "每日工作时间",
                value = WorkTimeCalculator.formatAmount(settings.dailyWorkHours) + " 小时",
                modifier = Modifier.weight(1f).testTag("home_daily_hours")
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "每月工作天数",
                value = WorkTimeCalculator.formatAmount(settings.monthlyWorkDays) + " 天",
                modifier = Modifier.weight(1f).testTag("home_monthly_days")
            )
            StatCard(
                label = "每月工作时间",
                value = WorkTimeCalculator.formatAmount(settings.monthlyWorkHours()) + " 小时",
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))
        Surface(
            onClick = onEditSalary,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Sand.copy(alpha = 0.55f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Line.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(settings.workSchedule.label + " · " + settings.calculationMode.label, style = MaterialTheme.typography.labelLarge, color = Ink)
                    Text("工资、排班有变化时，随时在这里修改", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Text("修改 ›", style = MaterialTheme.typography.labelMedium, color = Accent)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun com.timeprice.app.domain.model.UserSettings.monthlyWorkHours(): Double =
    monthlyWorkDays * dailyWorkHours

@Composable
private fun QuickCalculator(settings: com.timeprice.app.domain.model.UserSettings) {
    var raw by rememberSaveable { mutableStateOf("") }
    val price = raw.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val result = price?.let { runCatching { WorkTimeCalculator.calculate(it, settings) }.getOrNull() }
    CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("这件东西，要上多久班？", style = MaterialTheme.typography.titleMedium, color = Ink)
                Text("输入价格，立刻换算", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp))
            }
            Text("试算", style = MaterialTheme.typography.labelSmall, color = Accent, modifier = Modifier
                .background(Accent.copy(alpha = 0.10f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 5.dp))
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = raw,
            onValueChange = { input ->
                raw = input.filter { it.isDigit() || it == '.' }.take(12)
            },
            modifier = Modifier.fillMaxWidth().testTag("manual_price_input"),
            placeholder = { Text("输入商品价格，比如 680", color = Muted.copy(alpha = 0.7f)) },
            prefix = { Text("¥ ", color = Pine, fontWeight = FontWeight.SemiBold) },
            suffix = { Text("人民币", style = MaterialTheme.typography.bodySmall, color = Muted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(17.dp),
            textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Pine,
                unfocusedBorderColor = Line,
                focusedContainerColor = Cream.copy(alpha = 0.65f),
                unfocusedContainerColor = Cream.copy(alpha = 0.65f),
                cursorColor = Pine
            )
        )
        if (result != null) {
            Spacer(Modifier.height(15.dp))
            Column(
                modifier = Modifier.fillMaxWidth().background(Pine.copy(alpha = 0.055f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 15.dp)
            ) {
                Text("需要工作", style = MaterialTheme.typography.labelSmall, color = Muted)
                Text(
                    WorkTimeCalculator.formatDuration(result.roundedMinutes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Pine,
                    modifier = Modifier.padding(top = 2.dp).testTag("manual_time_result")
                )
                Text(
                    "相当于 " + WorkTimeCalculator.formatWorkDays(result.workDays) + "。按你的时薪 " + WorkTimeCalculator.formatHourly(settings.hourlyRate) + " 计算。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else if (raw.isNotEmpty() && price == null) {
            Text(
                "请输入大于 0 的商品价格",
                style = MaterialTheme.typography.bodySmall,
                color = Accent,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp)
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(Paper, RoundedCornerShape(21.dp))
            .border(1.dp, Line, RoundedCornerShape(21.dp))
            .padding(horizontal = 15.dp, vertical = 15.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
