package com.timeprice.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.timeprice.app.BuildConfig
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.model.AppPreferences
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.ui.MainUiState
import com.timeprice.app.ui.components.CardSurface
import com.timeprice.app.ui.components.PrimaryAction
import com.timeprice.app.ui.components.ScreenHeader
import com.timeprice.app.ui.components.SecondaryAction
import com.timeprice.app.ui.components.SectionTitle
import com.timeprice.app.ui.components.SelectPill
import com.timeprice.app.ui.components.StatusPill
import com.timeprice.app.ui.components.ThinDivider
import com.timeprice.app.ui.theme.Accent
import com.timeprice.app.ui.theme.Danger
import com.timeprice.app.ui.theme.Forest
import com.timeprice.app.ui.theme.Gold
import com.timeprice.app.ui.theme.GoldSoft
import com.timeprice.app.ui.theme.GoodSoft
import com.timeprice.app.ui.theme.Ink
import com.timeprice.app.ui.theme.Line
import com.timeprice.app.ui.theme.Muted
import com.timeprice.app.ui.theme.Paper
import com.timeprice.app.ui.theme.Pine
import com.timeprice.app.ui.theme.Sand
import com.timeprice.app.ui.theme.White

@Composable
fun SettingsScreen(
    state: MainUiState,
    onEditSalary: () -> Unit,
    onOpenService: () -> Unit,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit
) {
    val prefs = state.preferences
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).testTag("settings_screen")
    ) {
        Spacer(Modifier.height(18.dp))
        Text("设置", style = MaterialTheme.typography.headlineMedium, color = Ink)
        Text("调整工资、标注与识别节奏", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 3.dp))
        Spacer(Modifier.height(22.dp))

        SectionTitle("工资与排班")
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("我的时间单价", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        WorkTimeCalculator.formatHourly(state.settings.hourlyRate) + " / 小时 · " + state.settings.workSchedule.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                SecondaryAction(text = "修改", onClick = onEditSalary)
            }
        }
        Spacer(Modifier.height(22.dp))

        SectionTitle("金额标注与状态球")
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("原位覆盖原金额（默认）", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        if (state.priceReadPermission) {
                            "已开启价格读取：默认在金额原位显示贴合原价样式的工时，并在变化时继续识别。"
                        } else {
                            "默认优先原位覆盖；未授权“时价价格读取”时自动回退为不遮挡原价的旁注。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = prefs.preferInPlaceOverlay,
                    onCheckedChange = { checked -> onUpdatePreferences { it.copy(preferInPlaceOverlay = checked) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = White,
                        checkedTrackColor = Pine,
                        uncheckedThumbColor = White,
                        uncheckedTrackColor = Line,
                        uncheckedBorderColor = Line
                    ),
                    modifier = Modifier.testTag("in_place_overlay_switch")
                )
            }
            Spacer(Modifier.height(14.dp))
            ThinDivider()
            Spacer(Modifier.height(15.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("显示状态悬浮球", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text("小圆角球显示“正在识别 / 已转换 / 未识别到价格”，可拖动。系统共享胶囊由 Android 控制，可能仍会显示。", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp))
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = prefs.statusBallEnabled,
                    onCheckedChange = { checked -> onUpdatePreferences { it.copy(statusBallEnabled = checked) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = White,
                        checkedTrackColor = Pine,
                        uncheckedThumbColor = White,
                        uncheckedTrackColor = Line,
                        uncheckedBorderColor = Line
                    ),
                    modifier = Modifier.testTag("status_ball_switch")
                )
            }
            Spacer(Modifier.height(14.dp))
            ThinDivider()
            Spacer(Modifier.height(15.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("透明度", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
                Text(
                    (prefs.overlayOpacity * 100f).toInt().toString() + "%",
                    style = MaterialTheme.typography.labelLarge,
                    color = Accent,
                    modifier = Modifier.testTag("opacity_value")
                )
            }
            Slider(
                value = prefs.overlayOpacity,
                onValueChange = { value ->
                    onUpdatePreferences { it.copy(overlayOpacity = value) }
                },
                valueRange = 0.35f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Accent,
                    activeTrackColor = Pine,
                    inactiveTrackColor = Sand
                ),
                modifier = Modifier.fillMaxWidth().testTag("opacity_slider")
            )
            Text("调低后工时标注与状态球更通透；范围 35% 到 100%。", style = MaterialTheme.typography.bodySmall, color = Muted)
            Spacer(Modifier.height(16.dp))
            ThinDivider()
            Spacer(Modifier.height(15.dp))
            Text("默认显示方式", style = MaterialTheme.typography.titleMedium, color = Ink)
            Text("在金额标注的详情里也可以一键切换。", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectPill(
                    text = "工作多久",
                    selected = prefs.displayMode == DisplayMode.WORK_TIME,
                    onClick = { onUpdatePreferences { it.copy(displayMode = DisplayMode.WORK_TIME) } },
                    modifier = Modifier.weight(1f).testTag("display_time")
                )
                SelectPill(
                    text = "相当于几天班",
                    selected = prefs.displayMode == DisplayMode.WORK_DAYS,
                    onClick = { onUpdatePreferences { it.copy(displayMode = DisplayMode.WORK_DAYS) } },
                    modifier = Modifier.weight(1f).testTag("display_days")
                )
            }
        }
        Spacer(Modifier.height(22.dp))

        SectionTitle("识别节奏")
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            Text("画面检查间隔", style = MaterialTheme.typography.titleMedium, color = Ink)
            Text("这是基础节奏。画面变化时自动加快；可信售价先在小区域复读，一致才走缓存，连续命中 3 次后整屏复核。", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp, bottom = 11.dp))
            val options = listOf(500 to "0.5 秒", 1000 to "1 秒", 2000 to "2 秒", 3000 to "3 秒")
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                options.forEach { (ms, label) ->
                    SelectPill(
                        text = label,
                        selected = prefs.recognitionIntervalMs == ms,
                        onClick = { onUpdatePreferences { it.copy(recognitionIntervalMs = ms) } },
                        modifier = Modifier.weight(1f).testTag("interval_" + ms)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            ThinDivider()
            Spacer(Modifier.height(13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("保存识别记录", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text("开启后，只在价格确认时保存一条本地记录。", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = prefs.historyEnabled,
                    onCheckedChange = { checked -> onUpdatePreferences { it.copy(historyEnabled = checked) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = White,
                        checkedTrackColor = Pine,
                        uncheckedThumbColor = White,
                        uncheckedTrackColor = Line,
                        uncheckedBorderColor = Line
                    ),
                    modifier = Modifier.testTag("settings_history_switch")
                )
            }
            Spacer(Modifier.height(15.dp))
            ThinDivider()
            Spacer(Modifier.height(13.dp))
            Text("历史来源应用", style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(
                if (state.usageAccessPermission) {
                    "已允许使用情况访问。开启识别记录后，仅在价格确认写入历史时读取当前前台应用名，例如“淘宝”“京东”或应用包名；其他时间不查询。"
                } else {
                    "未允许使用情况访问。这不影响识别和换算；开启历史时来源会如实显示“来源未授权”，不会编造应用名。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (state.usageAccessPermission) Muted else Accent,
                modifier = Modifier.padding(top = 3.dp, bottom = 10.dp)
            )
            SecondaryAction(
                text = "前往系统授权来源应用访问",
                onClick = { openUsageAccessSettings(context) },
                modifier = Modifier.fillMaxWidth().testTag("settings_usage_access")
            )
            Spacer(Modifier.height(15.dp))
            SecondaryAction(text = "管理识别服务与权限", onClick = onOpenService, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(state.recognition.status, modifier = Modifier.weight(1f))
                Text(
                    if (state.recognition.overlayAttached) "卡片显示中" else "卡片未显示",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
        }
        Spacer(Modifier.height(22.dp))

        SectionTitle("隐私与关于")
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text("私", style = MaterialTheme.typography.labelLarge, color = Pine, modifier = Modifier
                    .background(Pine.copy(alpha = 0.09f), RoundedCornerShape(10.dp)).padding(8.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("本地优先，不上传屏幕", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        "不需要账号。画面只在本机内存中用于识别，不保存完整截图；应用没有网络权限，只保存你填写的数据和主动开启的识别记录。来源应用名称只来自你授权的系统使用情况访问，且仅在本机用于历史显示。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            ThinDivider()
            Spacer(Modifier.height(13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("时价 TIMEPRICE", style = MaterialTheme.typography.labelLarge, color = Ink, modifier = Modifier.weight(1f))
                Text("v" + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Text("第一版仅支持人民币换算，不使用汇率，不读取购物应用内部数据。", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(26.dp))
    }
}

@Composable
fun ServiceScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onEnableRecognition: () -> Unit,
    onStopRecognition: () -> Unit,
    onPauseRecognition: () -> Unit,
    onResumeRecognition: () -> Unit,
    onHideOverlay: () -> Unit,
    onShowOverlay: () -> Unit,
    onOpenPriceReadSettings: () -> Unit
) {
    val recognition = state.recognition
    val active = state.serviceActive
    val context = LocalContext.current
    val paused = recognition.status == RecognitionStatus.PAUSED
    val running = recognition.status == RecognitionStatus.RUNNING
    val currentPrice = recognition.activePrice
    val currentMinutes = recognition.activeWorkMinutes

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).testTag("service_screen")
    ) {
        ScreenHeader(title = "识别服务", subtitle = "权限、当前状态与卡片控制都在这里", onBack = onBack)
        Spacer(Modifier.height(6.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Pine,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, Forest)
        ) {
            Column(modifier = Modifier.padding(21.dp)) {
                StatusPill(recognition.status, modifier = Modifier.testTag("service_status"))
                Spacer(Modifier.height(14.dp))
                Text(
                    when {
                        currentPrice != null && currentMinutes != null -> WorkTimeCalculator.formatDuration(currentMinutes)
                        running -> "等待一个清晰价格"
                        paused -> "识别已暂停"
                        else -> recognition.status.label
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = White
                )
                Text(
                    if (currentPrice != null) "商品标价 " + WorkTimeCalculator.formatCurrency(currentPrice) + " · " + recognition.message
                    else recognition.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC9DDD2),
                    modifier = Modifier.padding(top = 5.dp)
                )
                if (currentPrice != null && currentMinutes != null) {
                    val calc = WorkTimeCalculator.calculate(currentPrice, state.settings)
                    Text(
                        "按 " + WorkTimeCalculator.formatHourly(state.settings.hourlyRate) + " / 小时 · " + WorkTimeCalculator.formatWorkDays(calc.workDays),
                        style = MaterialTheme.typography.labelSmall,
                        color = Gold,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        SectionTitle("权限与服务")
        CardSurface(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            PermissionRow(
                label = "显示在其他应用上层",
                detail = "用于显示可拖动的状态球和金额处工时标注；状态提示可在应用内关闭",
                granted = state.overlayPermission,
                grantedText = "已允许"
            )
            ThinDivider()
            PermissionRow(
                label = "捕获屏幕",
                detail = "由系统弹窗按次授权，只用于本地识别",
                granted = running || paused,
                grantedText = "本次已授权",
                deniedText = "未授权"
            )
            ThinDivider()
            PermissionRow(
                label = "通知",
                detail = "显示正在识别、已转换或未识别到价格，并提供暂停、隐藏、停止操作",
                granted = state.notificationPermission,
                grantedText = "已允许",
                deniedText = "未允许"
            )
            ThinDivider()
            PermissionRow(
                label = "使用情况访问（记录来源）",
                detail = "仅在写入本地历史时读取当前前台应用名；不是读取屏幕的前提",
                granted = state.usageAccessPermission,
                grantedText = "已允许",
                deniedText = "未授权"
            )
            ThinDivider()
            PermissionRow(
                label = "时价价格读取（原位覆盖所需）",
                detail = "由你在系统设置主动开启；仅读取公开价格文字，用来在工时盖住原价后继续发现 680→100 等变化；不读取输入、密码或聊天，不点击页面。",
                granted = state.priceReadPermission,
                grantedText = "已开启",
                deniedText = "未开启"
            )
            ThinDivider()
            Row(modifier = Modifier.fillMaxWidth().padding(top = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("前台识别服务", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        when {
                            recognition.status == RecognitionStatus.ERROR && recognition.foregroundAlive -> "警示服务仍在运行；屏幕捕获与 OCR 已停止"
                            running && recognition.overlayHidden -> "服务正在运行，悬浮窗已隐藏"
                            running -> "服务正在运行"
                            paused -> "服务仍在，识别暂停"
                            recognition.status == RecognitionStatus.STARTING -> "正在启动服务"
                            else -> "服务未运行"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Text(
                    if (active) "运行中" else "未运行",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) com.timeprice.app.ui.theme.Good else Muted
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SecondaryAction(
            text = if (state.usageAccessPermission) "管理来源应用访问" else "前往授权来源应用访问",
            onClick = { openUsageAccessSettings(context) },
            modifier = Modifier.fillMaxWidth().testTag("service_usage_access")
        )
        Text(
            if (state.usageAccessPermission) {
                "来源权限已授予：新识别记录会保存当前应用名称或包名。"
            } else {
                "来源权限未授予：新识别记录的来源会写“来源未授权”。此权限独立于截屏和悬浮窗，不授权也能正常换算。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (state.usageAccessPermission) Muted else Accent,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        SecondaryAction(
            text = if (state.priceReadPermission) "管理系统“时价价格读取”" else "前往开启“时价价格读取”，启用原位覆盖",
            onClick = onOpenPriceReadSettings,
            modifier = Modifier.fillMaxWidth().testTag("service_price_read")
        )
        Text(
            if (state.priceReadPermission) {
                "原位覆盖已启用：优先把工时写在原金额位置，并读取页面已公开的价格文字来更新；可在系统设置随时关闭。"
            } else {
                "未开启时，自动识别仍可用，但会如实回退为工时旁注，不遮挡原价。开启系统“时价价格读取”后，才会在原金额处显示并持续检测变化。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (state.priceReadPermission) Muted else Accent,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
        )
        Spacer(Modifier.height(18.dp))

        if (!active) {
            PrimaryAction(
                text = if (recognition.status == RecognitionStatus.WAITING_PERMISSION) "继续授权并开启" else "开启自动识别",
                onClick = onEnableRecognition,
                modifier = Modifier.fillMaxWidth().testTag("service_enable")
            )
            if (recognition.status == RecognitionStatus.WAITING_PERMISSION || recognition.status == RecognitionStatus.ERROR) {
                Spacer(Modifier.height(9.dp))
                SecondaryAction(text = "停止并清除当前状态", onClick = onStopRecognition, modifier = Modifier.fillMaxWidth())
            }
        } else if (recognition.status == RecognitionStatus.ERROR) {
            PrimaryAction(
                text = "重新开启识别",
                onClick = onEnableRecognition,
                modifier = Modifier.fillMaxWidth().testTag("service_reenable")
            )
            Spacer(Modifier.height(10.dp))
            SecondaryAction(
                text = "停止并关闭警示卡片",
                onClick = onStopRecognition,
                modifier = Modifier.fillMaxWidth().testTag("service_stop"),
                contentColor = Danger
            )
        } else {
            PrimaryAction(
                text = if (paused) "继续识别" else "暂停识别",
                onClick = if (paused) onResumeRecognition else onPauseRecognition,
                modifier = Modifier.fillMaxWidth().testTag("service_pause_toggle")
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryAction(
                    text = if (recognition.overlayHidden) "重新显示卡片" else "暂时隐藏卡片",
                    onClick = if (recognition.overlayHidden) onShowOverlay else onHideOverlay,
                    modifier = Modifier.weight(1f).testTag("service_hide_toggle")
                )
                SecondaryAction(
                    text = "停止识别",
                    onClick = onStopRecognition,
                    modifier = Modifier.weight(1f).testTag("service_stop"),
                    contentColor = Danger
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        CardSurface(
            color = GoldSoft.copy(alpha = 0.55f),
            borderColor = Gold.copy(alpha = 0.32f),
            corner = 20.dp,
            contentPadding = PaddingValues(17.dp)
        ) {
            Text("关于截屏、价格读取与隐私", style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(
                "只有你主动开启并由系统确认后，应用才读取屏幕。画面在内存中识别，不保存截图、不上传。可选的价格读取服务只处理页面公开的价格文字，不执行点击，不采集输入、密码或聊天；只在本机使用，可随时在系统设置关闭。停止或会话被系统结束时，会释放捕获与悬浮窗；再次使用需要重新授权。",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
        Spacer(Modifier.height(15.dp))
        Text(
            "遇到禁止截屏的页面，应用会停止识别并提示，不尝试绕过系统保护。自动识别无法保证每个购物页面都能找到价格。",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        Text(
            "屏幕顶部的共享/录屏胶囊和时长由 Android 系统控制，可能仍会显示；时价的状态在悬浮球和本应用通知里。",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp).testTag("screen_cast_limitation")
        )
        Spacer(Modifier.height(26.dp))
    }
}

/** Opens the standard Android special-access screen; no privileged method is bundled. */
private fun openUsageAccessSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    } catch (_: RuntimeException) {
        Toast.makeText(context, "无法打开使用情况访问设置，请到系统设置中手动授权", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun PermissionRow(
    label: String,
    detail: String,
    granted: Boolean,
    grantedText: String,
    deniedText: String = "未授权"
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 1.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (granted) grantedText else deniedText,
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) com.timeprice.app.ui.theme.Good else Danger,
            modifier = Modifier
                .background(if (granted) GoodSoft else Color(0xFFFFE9E3), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
