package com.timeprice.app.data

import android.content.Context
import com.timeprice.app.domain.model.AppPreferences
import com.timeprice.app.domain.model.AppPreferenceMigration
import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.HistoryRecord
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.domain.model.RecognitionUiState
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.domain.model.WorkSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Single in-process source of truth. Settings, preferences and recognition state
 * are persisted locally; screenshots and OCR input are never passed to this class.
 */
class AppRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("timeprice_preferences", Context.MODE_PRIVATE)
    private val database = HistoryDatabase(appContext)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings

    private val _preferences = MutableStateFlow(loadPreferences())
    val preferences: StateFlow<AppPreferences> = _preferences

    private val _recognition = MutableStateFlow(loadRecognition())
    val recognition: StateFlow<RecognitionUiState> = _recognition

    private val _history = MutableStateFlow(database.all())
    val history: StateFlow<List<HistoryRecord>> = _history

    init {
        // A MediaProjection token belongs to one running session. A fresh process must re-authorize.
        if (_recognition.value.status != RecognitionStatus.IDLE) {
            _recognition.value = RecognitionUiState()
            prefs.edit()
                .putString(KEY_RECOGNITION_STATUS, RecognitionStatus.IDLE.name)
                .putString(KEY_RECOGNITION_MESSAGE, "上次识别会话已结束，请重新开启并授权")
                .putBoolean(KEY_OVERLAY_HIDDEN, false)
                .putBoolean(KEY_OVERLAY_ATTACHED, false)
                .putBoolean(KEY_FOREGROUND_ALIVE, false)
                .putBoolean(KEY_AUTO_RECOGNITION, false)
                .apply()
            _preferences.value = _preferences.value.copy(autoRecognition = false)
        }
    }

    fun saveSettings(settings: UserSettings) {
        val saved = settings.copy(onboardingComplete = true, currency = "CNY")
        prefs.edit()
            .putBoolean(KEY_ONBOARDED, true)
            .putString(KEY_CALC_MODE, saved.calculationMode.key)
            .putString(KEY_SALARY, saved.monthlySalary?.toString() ?: "")
            .putString(KEY_HOURLY, saved.hourlyRate.toString())
            .putString(KEY_DAILY_HOURS, saved.dailyWorkHours.toString())
            .putString(KEY_SCHEDULE, saved.workSchedule.key)
            .putString(KEY_MONTHLY_DAYS, saved.monthlyWorkDays.toString())
            .commit()
        _settings.value = saved
    }

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val old = _preferences.value
        val requested = transform(old)
        val clean = requested.copy(
            overlayOpacity = requested.overlayOpacity.coerceIn(MIN_OPACITY, 1.0f),
            recognitionIntervalMs = requested.recognitionIntervalMs.coerceIn(250, 5000)
        )
        prefs.edit()
            .putBoolean(KEY_AUTO_RECOGNITION, clean.autoRecognition)
            .putBoolean(KEY_PREFER_IN_PLACE, clean.preferInPlaceOverlay)
            .putInt(KEY_PREFERENCE_VERSION, AppPreferenceMigration.CURRENT_VERSION)
            .putFloat(KEY_OPACITY, clean.overlayOpacity)
            .putString(KEY_DISPLAY_MODE, clean.displayMode.key)
            .putInt(KEY_INTERVAL, clean.recognitionIntervalMs)
            .putBoolean(KEY_HISTORY_ENABLED, clean.historyEnabled)
            .putInt(KEY_OVERLAY_X, clean.overlayX)
            .putInt(KEY_OVERLAY_Y, clean.overlayY)
            .putInt(KEY_BALL_X, clean.ballX)
            .putInt(KEY_BALL_Y, clean.ballY)
            .putBoolean(KEY_STATUS_BALL_ENABLED, clean.statusBallEnabled)
            .putBoolean(KEY_NOTIFICATION_ASKED, clean.notificationAsked)
            .putBoolean(KEY_PERMISSION_DISCLOSURE_ACCEPTED, clean.permissionDisclosureAccepted)
            .putBoolean(KEY_PRICE_READER_GUIDE_SEEN, clean.priceReaderGuideSeen)
            .apply()
        _preferences.value = clean
    }

    fun setRecognition(state: RecognitionUiState) {
        prefs.edit()
            .putString(KEY_RECOGNITION_STATUS, state.status.name)
            .putString(KEY_RECOGNITION_MESSAGE, state.message)
            .putString(KEY_ACTIVE_PRICE, state.activePrice?.toString() ?: "")
            .putString(KEY_ACTIVE_PRODUCT, state.activeProduct ?: "")
            .putLong(KEY_ACTIVE_MINUTES, state.activeWorkMinutes ?: -1L)
            .putBoolean(KEY_OVERLAY_HIDDEN, state.overlayHidden)
            .putBoolean(KEY_OVERLAY_ATTACHED, state.overlayAttached)
            .putBoolean(KEY_FOREGROUND_ALIVE, state.foregroundAlive)
            .commit()
        _recognition.value = state
    }

    fun updateRecognition(transform: (RecognitionUiState) -> RecognitionUiState) {
        setRecognition(transform(_recognition.value))
    }

    fun addHistory(record: HistoryRecord): Long {
        val id = database.insert(record)
        if (id > 0) _history.value = database.all()
        return id
    }

    fun deleteHistory(id: Long) {
        database.delete(id)
        _history.value = database.all()
    }

    fun updateHistoryProductName(id: Long, productName: String) {
        if (productName.isBlank()) return
        database.updateProductName(id, productName)
        _history.value = database.all()
    }

    fun clearHistory() {
        database.clear()
        _history.value = emptyList()
    }

    private fun loadSettings(): UserSettings {
        if (!prefs.getBoolean(KEY_ONBOARDED, false)) return UserSettings()
        val mode = CalculationMode.fromKey(prefs.getString(KEY_CALC_MODE, null))
        val salary = prefs.getString(KEY_SALARY, null)?.toDoubleOrNull()
        val hourly = prefs.getString(KEY_HOURLY, null)?.toDoubleOrNull() ?: 0.0
        val hours = prefs.getString(KEY_DAILY_HOURS, null)?.toDoubleOrNull() ?: 8.0
        val days = prefs.getString(KEY_MONTHLY_DAYS, null)?.toDoubleOrNull() ?: 22.0
        return UserSettings(
            monthlySalary = salary,
            dailyWorkHours = hours,
            monthlyWorkDays = days,
            hourlyRate = hourly,
            workSchedule = WorkSchedule.fromKey(prefs.getString(KEY_SCHEDULE, null)),
            calculationMode = mode,
            onboardingComplete = true
        )
    }

    private fun loadPreferences(): AppPreferences {
        val storedVersion = prefs.getInt(KEY_PREFERENCE_VERSION, 0)
        val storedInPlace = if (prefs.contains(KEY_PREFER_IN_PLACE)) {
            prefs.getBoolean(KEY_PREFER_IN_PLACE, true)
        } else null
        val migrated = AppPreferenceMigration.migrate(storedVersion, storedInPlace)
        if (storedVersion != migrated.preferenceVersion || storedInPlace != migrated.preferInPlaceOverlay) {
            prefs.edit()
                .putInt(KEY_PREFERENCE_VERSION, migrated.preferenceVersion)
                .putBoolean(KEY_PREFER_IN_PLACE, migrated.preferInPlaceOverlay)
                .apply()
        }
        return AppPreferences(
        autoRecognition = prefs.getBoolean(KEY_AUTO_RECOGNITION, false),
        preferInPlaceOverlay = migrated.preferInPlaceOverlay,
        overlayOpacity = prefs.getFloat(KEY_OPACITY, 0.94f),
        displayMode = DisplayMode.fromKey(prefs.getString(KEY_DISPLAY_MODE, null)),
        recognitionIntervalMs = prefs.getInt(KEY_INTERVAL, 1000),
        historyEnabled = prefs.getBoolean(KEY_HISTORY_ENABLED, false),
        overlayX = prefs.getInt(KEY_OVERLAY_X, -1),
        overlayY = prefs.getInt(KEY_OVERLAY_Y, -1),
        ballX = prefs.getInt(KEY_BALL_X, -1),
        ballY = prefs.getInt(KEY_BALL_Y, -1),
        statusBallEnabled = prefs.getBoolean(KEY_STATUS_BALL_ENABLED, true),
        notificationAsked = prefs.getBoolean(KEY_NOTIFICATION_ASKED, false),
        permissionDisclosureAccepted = prefs.getBoolean(KEY_PERMISSION_DISCLOSURE_ACCEPTED, false),
        priceReaderGuideSeen = prefs.getBoolean(KEY_PRICE_READER_GUIDE_SEEN, false)
        )
    }

    private fun loadRecognition(): RecognitionUiState = RecognitionUiState(
        status = runCatching {
            RecognitionStatus.valueOf(prefs.getString(KEY_RECOGNITION_STATUS, null) ?: RecognitionStatus.IDLE.name)
        }.getOrDefault(RecognitionStatus.IDLE),
        message = prefs.getString(KEY_RECOGNITION_MESSAGE, null) ?: "自动识别尚未开启",
        activePrice = prefs.getString(KEY_ACTIVE_PRICE, null)?.toDoubleOrNull(),
        activeProduct = prefs.getString(KEY_ACTIVE_PRODUCT, null)?.takeIf { it.isNotBlank() },
        activeWorkMinutes = prefs.getLong(KEY_ACTIVE_MINUTES, -1L).takeIf { it >= 0L },
        overlayHidden = prefs.getBoolean(KEY_OVERLAY_HIDDEN, false),
        overlayAttached = prefs.getBoolean(KEY_OVERLAY_ATTACHED, false),
        foregroundAlive = prefs.getBoolean(KEY_FOREGROUND_ALIVE, false)
    )

    companion object {
        const val MIN_OPACITY = 0.35f
        private const val KEY_ONBOARDED = "onboarding_complete"
        private const val KEY_CALC_MODE = "calc_mode"
        private const val KEY_SALARY = "monthly_salary"
        private const val KEY_HOURLY = "hourly_rate"
        private const val KEY_DAILY_HOURS = "daily_hours"
        private const val KEY_SCHEDULE = "work_schedule"
        private const val KEY_MONTHLY_DAYS = "monthly_days"
        private const val KEY_AUTO_RECOGNITION = "auto_recognition"
        private const val KEY_PREFER_IN_PLACE = "prefer_in_place_overlay"
        private const val KEY_PREFERENCE_VERSION = "preference_version"
        private const val KEY_OPACITY = "overlay_opacity"
        private const val KEY_DISPLAY_MODE = "display_mode"
        private const val KEY_INTERVAL = "recognition_interval"
        private const val KEY_HISTORY_ENABLED = "history_enabled"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        private const val KEY_BALL_X = "status_ball_x"
        private const val KEY_BALL_Y = "status_ball_y"
        private const val KEY_STATUS_BALL_ENABLED = "status_ball_enabled"
        private const val KEY_NOTIFICATION_ASKED = "notification_asked"
        private const val KEY_PERMISSION_DISCLOSURE_ACCEPTED = "permission_disclosure_accepted"
        private const val KEY_PRICE_READER_GUIDE_SEEN = "price_reader_guide_seen"
        private const val KEY_RECOGNITION_STATUS = "recognition_status"
        private const val KEY_RECOGNITION_MESSAGE = "recognition_message"
        private const val KEY_ACTIVE_PRICE = "active_price"
        private const val KEY_ACTIVE_PRODUCT = "active_product"
        private const val KEY_ACTIVE_MINUTES = "active_minutes"
        private const val KEY_OVERLAY_HIDDEN = "overlay_hidden"
        private const val KEY_OVERLAY_ATTACHED = "overlay_attached"
        private const val KEY_FOREGROUND_ALIVE = "foreground_alive"
    }
}
