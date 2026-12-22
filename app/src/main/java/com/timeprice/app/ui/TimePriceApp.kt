package com.timeprice.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit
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
                    onShowOverlay = onShowOverlay
                )
            }
        }
    }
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
