package com.timeprice.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column as ColumnLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeprice.app.domain.model.AppPreferences
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.ui.screens.HistoryScreen
import com.timeprice.app.ui.screens.HomeScreen
import com.timeprice.app.ui.screens.OnboardingScreen
import com.timeprice.app.ui.screens.SalarySettingsScreen
import com.timeprice.app.ui.screens.ServiceScreen
import com.timeprice.app.ui.screens.SettingsScreen
import com.timeprice.app.ui.theme.Cream
import com.timeprice.app.ui.theme.Ink
import com.timeprice.app.ui.theme.Muted
import com.timeprice.app.ui.theme.Paper
import com.timeprice.app.ui.theme.Pine

private enum class AppScreen { HOME, HISTORY, SETTINGS, SALARY, SERVICE }
private enum class MainTab { HOME, HISTORY, SETTINGS }

@Composable
fun TimePriceApp(
    state: MainUiState,
    onSaveSettings: (UserSettings) -> Unit,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit,
    onEnableRecognition: () -> Unit,
    onStopRecognition: () -> Unit,
    onPauseRecognition: () -> Unit,
    onResumeRecognition: () -> Unit,
    onHideOverlay: () -> Unit,
    onShowOverlay: () -> Unit,
    onOpenPriceReadSettings: () -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    showPermissionDisclosure: Boolean,
    showPriceReaderGuide: Boolean,
    onConfirmPermissionDisclosure: () -> Unit,
    onCancelPermissionDisclosure: () -> Unit,
    onOpenPriceReaderSettings: () -> Unit,
    onSkipPriceReader: () -> Unit
) {
    var screen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
    var salaryReturn by rememberSaveable { mutableStateOf(AppScreen.HOME) }
    var serviceReturn by rememberSaveable { mutableStateOf(AppScreen.HOME) }

    if (!state.settings.onboardingComplete) {
        Surface(modifier = Modifier.fillMaxSize(), color = Cream) {
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                OnboardingScreen(onSave = { saved ->
                    onSaveSettings(saved)
                    screen = AppScreen.HOME
                })
            }
        }
        return
    }

    BackHandler(enabled = screen != AppScreen.HOME) {
        screen = when (screen) {
            AppScreen.SALARY -> salaryReturn
            AppScreen.SERVICE -> serviceReturn
            else -> AppScreen.HOME
        }
    }

    val selectedTab = when (screen) {
        AppScreen.HISTORY -> MainTab.HISTORY
        AppScreen.SETTINGS -> MainTab.SETTINGS
        else -> MainTab.HOME
    }
    val showBottomBar = screen == AppScreen.HOME || screen == AppScreen.HISTORY || screen == AppScreen.SETTINGS
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Cream,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                MainBottomBar(selected = selectedTab, onSelect = { tab ->
                    screen = when (tab) {
                        MainTab.HOME -> AppScreen.HOME
                        MainTab.HISTORY -> AppScreen.HISTORY
                        MainTab.SETTINGS -> AppScreen.SETTINGS
                    }
                })
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (screen) {
                AppScreen.HOME -> HomeScreen(
                    state = state,
                    onEnableRecognition = onEnableRecognition,
                    onStopRecognition = onStopRecognition,
                    onEditSalary = {
                        salaryReturn = AppScreen.HOME
                        screen = AppScreen.SALARY
                    },
                    onOpenService = {
                        serviceReturn = AppScreen.HOME
                        screen = AppScreen.SERVICE
                    },
                    onOpenHistory = { screen = AppScreen.HISTORY }
                )
                AppScreen.HISTORY -> HistoryScreen(
                    state = state,
                    onBack = { screen = AppScreen.HOME },
                    onHistoryToggle = { checked -> onUpdatePreferences { it.copy(historyEnabled = checked) } },
                    onDelete = onDeleteHistory,
                    onClear = onClearHistory
                )
                AppScreen.SETTINGS -> SettingsScreen(
                    state = state,
                    onEditSalary = {
                        salaryReturn = AppScreen.SETTINGS
                        screen = AppScreen.SALARY
                    },
                    onOpenService = {
                        serviceReturn = AppScreen.SETTINGS
                        screen = AppScreen.SERVICE
                    },
                    onUpdatePreferences = onUpdatePreferences
                )
                AppScreen.SALARY -> SalarySettingsScreen(
                    current = state.settings,
                    onBack = { screen = salaryReturn },
                    onSave = { saved ->
                        onSaveSettings(saved)
                        screen = salaryReturn
                    }
                )
                AppScreen.SERVICE -> ServiceScreen(
                    state = state,
                    onBack = { screen = serviceReturn },
                    onEnableRecognition = onEnableRecognition,
                    onStopRecognition = onStopRecognition,
                    onPauseRecognition = onPauseRecognition,
                    onResumeRecognition = onResumeRecognition,
                    onHideOverlay = onHideOverlay,
                    onShowOverlay = onShowOverlay,
                    onOpenPriceReadSettings = onOpenPriceReadSettings
                )
            }
        }
    }
    if (showPermissionDisclosure) {
        PermissionDisclosureDialog(
            onConfirm = onConfirmPermissionDisclosure,
            onCancel = onCancelPermissionDisclosure
        )
    }
    if (showPriceReaderGuide) {
        PriceReaderGuideDialog(
            onOpenSettings = onOpenPriceReaderSettings,
            onUseSideLabel = onSkipPriceReader
        )
    }
}

@Composable
private fun PermissionDisclosureDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.testTag("permission_disclosure_dialog"),
        containerColor = Paper,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text("开启自动识别前，请先了解", style = MaterialTheme.typography.titleLarge, color = Ink)
        },
        text = {
            ColumnLayout {
                Text(
                    "继续后，时价会先请求以下系统权限；只有你同意，才会进入对应的授权页面。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink
                )
                Text(
                    "• 原位覆盖（默认优先）：会先用贴合原价的工时标注盖住商品金额。为在遮住 ¥680 等原金额后仍能继续发现 680→100 变化，需要在系统设置由你主动开启“时价价格读取”无障碍服务。时价不会自行授予或绕过系统确认。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    "• 价格读取的范围：只读取页面公开显示的价格文字，不点击页面，不读取输入内容、密码或聊天，只在本机使用，可随时在系统设置关闭。未开启时自动回退为不遮挡原价的旁注。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "• 悬浮窗与状态球：显示可拖动的识别状态和工时标注；系统共享/录屏胶囊由 Android 管理。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "• 屏幕捕获：仅用于本机 OCR 识别商品售价。只有你在随后系统弹窗中允许后才会读取屏幕，画面在内存中处理，不保存截图、不上传。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "• 通知：显示“正在识别 / 已转换 / 未识别到价格”等本应用状态，并提供暂停、隐藏和停止操作。Android 14+ 的前台服务通知必须保留。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "你可以选择“暂不开启”。不授权任何权限，仍可正常设置工资、排班和使用手动价格试算。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("disclosure_continue")
            ) {
                Text("了解，继续", color = Pine)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("disclosure_cancel")
            ) {
                Text("暂不开启", color = Muted)
            }
        }
    )
}

@Composable
private fun PriceReaderGuideDialog(onOpenSettings: () -> Unit, onUseSideLabel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onUseSideLabel,
        modifier = Modifier.testTag("price_reader_guide_dialog"),
        containerColor = Paper,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text("让原位覆盖持续识别新价格", style = MaterialTheme.typography.titleLarge, color = Ink)
        },
        text = {
            ColumnLayout {
                Text(
                    "时价默认优先把工时写在原金额位置。一旦工时把 ¥680 这类数字盖住，普通截图 OCR 就看不到底下的金额，因此无法可靠继续发现 ¥680→¥100 或反向变化。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink
                )
                Text(
                    "解决办法是你在系统设置中主动开启“时价价格读取”。它只读取页面公开显示的价格文字来确认变化和重算工时；不点击页面，不读取输入、密码或聊天，不保存截图，也不上传。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    "如果暂时不开启，时价会自动使用不遮挡原价的旁注；稍后仍可在“识别服务”页进入系统设置开启。应用不会自行授予无障碍权限。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings, modifier = Modifier.testTag("price_reader_open_settings")) {
                Text("去系统开启", color = Pine)
            }
        },
        dismissButton = {
            TextButton(onClick = onUseSideLabel, modifier = Modifier.testTag("price_reader_use_side_label")) {
                Text("先用旁注", color = Muted)
            }
        }
    )
}

@Composable
private fun MainBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Paper,
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomItem(
                label = "首页",
                glyph = "⌂",
                selected = selected == MainTab.HOME,
                onClick = { onSelect(MainTab.HOME) },
                modifier = Modifier.weight(1f).testTag("nav_home")
            )
            BottomItem(
                label = "记录",
                glyph = "◷",
                selected = selected == MainTab.HISTORY,
                onClick = { onSelect(MainTab.HISTORY) },
                modifier = Modifier.weight(1f).testTag("nav_history")
            )
            BottomItem(
                label = "设置",
                glyph = "≡",
                selected = selected == MainTab.SETTINGS,
                onClick = { onSelect(MainTab.SETTINGS) },
                modifier = Modifier.weight(1f).testTag("nav_settings")
            )
        }
    }
}

@Composable
private fun BottomItem(
    label: String,
    glyph: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(18.dp))
            .background(if (selected) Pine.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            glyph,
            fontSize = if (label == "首页") 25.sp else 23.sp,
            color = if (selected) Pine else Muted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            lineHeight = 26.sp
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Pine else Muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
