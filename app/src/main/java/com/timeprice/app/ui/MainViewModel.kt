package com.timeprice.app.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.timeprice.app.TimePriceApplication
import com.timeprice.app.domain.model.AppPreferences
import com.timeprice.app.domain.model.HistoryRecord
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.domain.model.RecognitionUiState
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.recognition.SourceAppResolver
import com.timeprice.app.recognition.PriceAccessibilityReader
import com.timeprice.app.service.ScreenCaptureService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val preferences: AppPreferences = AppPreferences(),
    val recognition: RecognitionUiState = RecognitionUiState(),
    val history: List<HistoryRecord> = emptyList(),
    val overlayPermission: Boolean = false,
    val notificationPermission: Boolean = false,
    val usageAccessPermission: Boolean = false,
    val priceReadPermission: Boolean = false
) {
    val serviceActive: Boolean
        get() = recognition.foregroundAlive ||
            recognition.status == RecognitionStatus.RUNNING ||
            recognition.status == RecognitionStatus.PAUSED ||
            recognition.status == RecognitionStatus.STARTING
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TimePriceApplication
    private val repository = app.repository
    private val permissionRevision = MutableStateFlow(0)

    val uiState: StateFlow<MainUiState> = combine(
        repository.settings,
        repository.preferences,
        repository.recognition,
        repository.history,
        permissionRevision
    ) { settings, preferences, recognition, history, _ ->
        MainUiState(
            settings = settings,
            preferences = preferences,
            recognition = recognition,
            history = history,
            overlayPermission = Settings.canDrawOverlays(app),
            notificationPermission = notificationsAllowed(),
            usageAccessPermission = SourceAppResolver.hasUsageAccess(app),
            priceReadPermission = PriceAccessibilityReader.isEnabled(app) || PriceAccessibilityReader.isConnected()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MainUiState(
            settings = repository.settings.value,
            preferences = repository.preferences.value,
            recognition = repository.recognition.value,
            history = repository.history.value,
            overlayPermission = Settings.canDrawOverlays(app),
            notificationPermission = notificationsAllowed(),
            usageAccessPermission = SourceAppResolver.hasUsageAccess(app),
            priceReadPermission = PriceAccessibilityReader.isEnabled(app) || PriceAccessibilityReader.isConnected()
        )
    )

    fun refreshPermissions() {
        permissionRevision.value += 1
    }

    fun saveSettings(settings: UserSettings) {
        repository.saveSettings(settings)
    }

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        repository.updatePreferences(transform)
    }

    fun markWaiting(message: String) {
        repository.updatePreferences { it.copy(autoRecognition = true) }
        repository.setRecognition(
            RecognitionUiState(status = RecognitionStatus.WAITING_PERMISSION, message = message)
        )
    }

    fun onAuthorizationCancelled(message: String) {
        repository.updatePreferences { it.copy(autoRecognition = false) }
        repository.setRecognition(
            RecognitionUiState(status = RecognitionStatus.WAITING_PERMISSION, message = message)
        )
    }

    fun startCapture(resultCode: Int, data: Intent) {
        if (repository.recognition.value.status in setOf(RecognitionStatus.STARTING, RecognitionStatus.RUNNING, RecognitionStatus.PAUSED)) {
            return
        }
        repository.updatePreferences { it.copy(autoRecognition = true, notificationAsked = true) }
        repository.setRecognition(
            RecognitionUiState(status = RecognitionStatus.STARTING, message = "正在启动屏幕捕获服务…")
        )
        try {
            ContextCompat.startForegroundService(app, ScreenCaptureService.startIntent(app, resultCode, data))
        } catch (error: RuntimeException) {
            repository.updatePreferences { it.copy(autoRecognition = false) }
            repository.setRecognition(
                RecognitionUiState(
                    status = RecognitionStatus.ERROR,
                    message = "无法启动识别服务，请回到应用页面后重试"
                )
            )
        }
    }

    fun pauseRecognition() {
        if (repository.recognition.value.status == RecognitionStatus.RUNNING) {
            ScreenCaptureService.dispatchCommand(app, ScreenCaptureService.ACTION_PAUSE)
        }
    }

    fun resumeRecognition() {
        if (repository.recognition.value.status == RecognitionStatus.PAUSED) {
            ScreenCaptureService.dispatchCommand(app, ScreenCaptureService.ACTION_RESUME)
        }
    }

    fun hideOverlay() {
        val status = repository.recognition.value.status
        if (status == RecognitionStatus.RUNNING || status == RecognitionStatus.PAUSED) {
            ScreenCaptureService.dispatchCommand(app, ScreenCaptureService.ACTION_HIDE)
        }
    }

    fun showOverlay() {
        val status = repository.recognition.value.status
        if (status == RecognitionStatus.RUNNING || status == RecognitionStatus.PAUSED) {
            ScreenCaptureService.dispatchCommand(app, ScreenCaptureService.ACTION_SHOW)
        }
    }

    fun stopRecognition() {
        val status = repository.recognition.value.status
        if (status == RecognitionStatus.STARTING || status == RecognitionStatus.RUNNING ||
            status == RecognitionStatus.PAUSED || status == RecognitionStatus.ERROR
        ) {
            ScreenCaptureService.dispatchCommand(app, ScreenCaptureService.ACTION_STOP)
        } else {
            repository.updatePreferences { it.copy(autoRecognition = false) }
            repository.setRecognition(RecognitionUiState(message = "自动识别已停止"))
        }
    }

    fun toggleDisplayMode() {
        repository.updatePreferences {
            it.copy(
                displayMode = if (it.displayMode == com.timeprice.app.domain.model.DisplayMode.WORK_TIME)
                    com.timeprice.app.domain.model.DisplayMode.WORK_DAYS
                else com.timeprice.app.domain.model.DisplayMode.WORK_TIME
            )
        }
    }

    fun deleteHistory(id: Long) = repository.deleteHistory(id)

    fun clearHistory() = repository.clearHistory()

    /** Price-reader access is a standard Android accessibility toggle, never granted in-app. */
    fun openPriceAccessSettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { app.startActivity(intent) }
    }

    private fun notificationsAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MainViewModel::class.java)) return MainViewModel(application) as T
            throw IllegalArgumentException("Unknown ViewModel: " + modelClass.name)
        }
    }
}
