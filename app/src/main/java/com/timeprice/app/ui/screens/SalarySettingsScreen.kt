package com.timeprice.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeprice.app.domain.calculator.SettingsValidator
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.SettingsDraft
import com.timeprice.app.domain.model.SettingsField
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.domain.model.WorkSchedule
import com.timeprice.app.ui.components.CardSurface
import com.timeprice.app.ui.components.PrimaryAction
import com.timeprice.app.ui.components.ScreenHeader
import com.timeprice.app.ui.components.SectionTitle
import com.timeprice.app.ui.components.SelectPill
import com.timeprice.app.ui.components.TimePriceLogo
import com.timeprice.app.ui.theme.Danger
import com.timeprice.app.ui.theme.Ink
import com.timeprice.app.ui.theme.Leaf
import com.timeprice.app.ui.theme.Line
import com.timeprice.app.ui.theme.Muted
import com.timeprice.app.ui.theme.Paper
import com.timeprice.app.ui.theme.Pine
import com.timeprice.app.ui.theme.Sand

@Composable
fun SettingsForm(
    initialSettings: UserSettings?,
    submitLabel: String,
    onSave: (UserSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember(initialSettings) {
        mutableStateOf(initialSettings?.calculationMode ?: CalculationMode.MONTHLY)
    }
    var salary by remember(initialSettings) {
        mutableStateOf(initialSettings?.monthlySalary?.let(WorkTimeCalculator::formatAmount).orEmpty())
    }
    var hourly by remember(initialSettings) {
        mutableStateOf(
            if (initialSettings?.calculationMode == CalculationMode.HOURLY) {
                initialSettings.hourlyRate.takeIf { it > 0.0 }?.let(WorkTimeCalculator::formatAmount).orEmpty()
            } else ""
        )
    }
    var dailyHours by remember(initialSettings) {
        mutableStateOf(initialSettings?.dailyWorkHours?.let(WorkTimeCalculator::formatAmount).orEmpty())
    }
    var monthlyDays by remember(initialSettings) {
        mutableStateOf(initialSettings?.monthlyWorkDays?.let(WorkTimeCalculator::formatAmount).orEmpty())
    }
    var schedule by remember(initialSettings) { mutableStateOf(initialSettings?.workSchedule) }
    var errors by remember(initialSettings) { mutableStateOf(emptyMap<SettingsField, String>()) }

    Column(modifier = modifier.fillMaxWidth()) {
        SectionTitle("计算方式")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SelectPill(
                text = "按月薪换算",
                selected = mode == CalculationMode.MONTHLY,
                onClick = {
                    mode = CalculationMode.MONTHLY
                    errors = emptyMap()
                },
                modifier = Modifier.weight(1f).testTag("mode_monthly")
            )
            SelectPill(
                text = "直接填时薪",
                selected = mode == CalculationMode.HOURLY,
                onClick = {
                    mode = CalculationMode.HOURLY
                    errors = emptyMap()
                },
                modifier = Modifier.weight(1f).testTag("mode_hourly")
            )
        }
        Spacer(Modifier.height(18.dp))

        if (mode == CalculationMode.MONTHLY) {
            MoneyField(
                label = "月收入",
                value = salary,
                onValueChange = { salary = it; errors = errors - SettingsField.MONTHLY_SALARY },
                suffix = "元 / 月",
                error = errors[SettingsField.MONTHLY_SALARY],
                tag = "monthly_salary"
            )
            Spacer(Modifier.height(12.dp))
        } else {
            MoneyField(
                label = "你的时薪",
                value = hourly,
                onValueChange = { hourly = it; errors = errors - SettingsField.HOURLY_RATE },
                suffix = "元 / 小时",
                error = errors[SettingsField.HOURLY_RATE],
                tag = "hourly_rate"
            )
            Spacer(Modifier.height(12.dp))
        }

        MoneyField(
            label = "每天实际工作多久",
            value = dailyHours,
            onValueChange = { dailyHours = it; errors = errors - SettingsField.DAILY_HOURS },
            suffix = "小时 / 天",
            error = errors[SettingsField.DAILY_HOURS],
            tag = "daily_hours"
        )
        Spacer(Modifier.height(20.dp))

        SectionTitle("工作制度")
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkSchedule.entries.take(3).forEach { option ->
                    SelectPill(
                        text = option.label,
                        selected = schedule == option,
                        onClick = {
                            schedule = option
                            errors = errors - SettingsField.SCHEDULE
                            option.suggestedMonthlyDays?.let { monthlyDays = WorkTimeCalculator.formatAmount(it) }
                        },
                        modifier = Modifier.weight(1f).testTag("schedule_" + option.key)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkSchedule.entries.drop(3).forEach { option ->
                    SelectPill(
                        text = option.label,
                        selected = schedule == option,
                        onClick = {
                            schedule = option
                            errors = errors - SettingsField.SCHEDULE
                            option.suggestedMonthlyDays?.let { monthlyDays = WorkTimeCalculator.formatAmount(it) }
                        },
                        modifier = Modifier.weight(1f).testTag("schedule_" + option.key)
                    )
                }
            }
        }
        Text(
            text = if (schedule == null) "请选择最接近你的排班。平均月工作天数会自动填入，也可以直接修改。"
            else "已选「" + schedule!!.label + "」。下面的平均天数沿用预设值，也可以改成你的实际排班。",
            style = MaterialTheme.typography.bodySmall,
            color = if (errors.containsKey(SettingsField.SCHEDULE)) Danger else Muted,
            modifier = Modifier.padding(top = 9.dp, start = 4.dp, end = 4.dp)
        )
        errors[SettingsField.SCHEDULE]?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Danger, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
        }
        Spacer(Modifier.height(16.dp))

        MoneyField(
            label = "平均每月工作天数",
            value = monthlyDays,
            onValueChange = { monthlyDays = it; errors = errors - SettingsField.MONTHLY_DAYS },
            suffix = "天 / 月",
            error = errors[SettingsField.MONTHLY_DAYS],
            tag = "monthly_days"
        )
        Spacer(Modifier.height(16.dp))

        CardSurface(color = Sand.copy(alpha = 0.58f), borderColor = Color.Transparent, corner = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("币种", style = MaterialTheme.typography.labelMedium, color = Muted)
                    Text("人民币 CNY", style = MaterialTheme.typography.titleMedium, color = Ink)
                }
                Text("¥", style = MaterialTheme.typography.headlineMedium, color = Pine, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            "第一版只换算人民币，不做汇率转换。所有数据保存在本机。",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(24.dp))
        PrimaryAction(
            text = submitLabel,
            onClick = {
                val result = SettingsValidator.validate(
                    SettingsDraft(
                        calculationMode = mode,
                        monthlySalary = salary,
                        hourlyRate = hourly,
                        dailyWorkHours = dailyHours,
                        workSchedule = schedule,
                        monthlyWorkDays = monthlyDays
                    ),
                    initialSettings
                )
                errors = result.errors
                result.settings?.let(onSave)
            },
            modifier = Modifier.fillMaxWidth().testTag("save_settings")
        )
    }
}

@Composable
private fun MoneyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String,
    error: String?,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            val filtered = input.filter { it.isDigit() || it == '.' || it == ',' || it == '，' }.take(18)
            onValueChange(filtered)
        },
        modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        placeholder = { Text("必填", color = Line) },
        suffix = { Text(suffix, style = MaterialTheme.typography.bodySmall, color = Muted) },
        prefix = { Text("¥ ", color = Muted, fontWeight = FontWeight.Medium) },
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) {
            { Text(error, color = Danger) }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(17.dp),
        textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pine,
            unfocusedBorderColor = Line,
            disabledBorderColor = Line,
            errorBorderColor = Danger,
            focusedContainerColor = Paper,
            unfocusedContainerColor = Paper,
            errorContainerColor = Paper,
            focusedLabelColor = Pine,
            unfocusedLabelColor = Muted,
            cursorColor = Pine
        )
    )
}

@Composable
fun OnboardingScreen(onSave: (UserSettings) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimePriceLogo(size = 42.dp)
            Spacer(Modifier.width(11.dp))
            Column {
                Text("时价", style = MaterialTheme.typography.titleLarge, color = Ink)
                Text("TIMEPRICE", style = MaterialTheme.typography.labelSmall, color = Leaf, letterSpacing = 1.8.sp)
            }
        }
        Spacer(Modifier.height(30.dp))
        Text(
            "先认识一下\n你的时间。",
            style = MaterialTheme.typography.headlineLarge,
            color = Ink,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "填好工资与排班，时价会把商品标价换成一件事：买下它，你要工作多久。",
            style = MaterialTheme.typography.bodyLarge,
            color = Muted
        )
        Spacer(Modifier.height(26.dp))
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
            Text("关于你", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text(
                "以下都是必填项，之后随时可以修改。",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(top = 3.dp, bottom = 18.dp)
            )
            SettingsForm(initialSettings = null, submitLabel = "保存并开始使用", onSave = onSave)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "无需注册 · 数据仅保存在本机 · 不读取购物账号",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SalarySettingsScreen(
    current: UserSettings,
    onBack: () -> Unit,
    onSave: (UserSettings) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(title = "工资与排班", subtitle = "保存后，下一次换算立即使用新设置", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            CardSurface(modifier = Modifier.fillMaxWidth()) {
                SettingsForm(initialSettings = current, submitLabel = "保存设置", onSave = onSave)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "月薪模式下，时薪 = 月收入 ÷（月工作天数 × 每日工时）。工作日仅表示还要上几天班，与自然日不同。",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
            )
        }
    }
}
