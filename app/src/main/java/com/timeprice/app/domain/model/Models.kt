package com.timeprice.app.domain.model

enum class CalculationMode(val key: String, val label: String) {
    MONTHLY("monthly", "月薪模式"),
    HOURLY("hourly", "时薪模式");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: MONTHLY
    }
}

enum class WorkSchedule(val key: String, val label: String, val suggestedMonthlyDays: Double?) {
    DOUBLE_WEEKEND("double_weekend", "双休", 21.75),
    SINGLE_DAY_OFF("single_day_off", "单休", 26.0),
    ALTERNATING_WEEK("alternating_week", "大小周", 23.83),
    FOUR_ON_THREE_OFF("four_on_three_off", "上四休三", 17.33),
    CUSTOM("custom", "自定义", null);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: DOUBLE_WEEKEND
    }
}

data class UserSettings(
    val monthlySalary: Double? = null,
    val dailyWorkHours: Double = 8.0,
    val monthlyWorkDays: Double = 22.0,
    val hourlyRate: Double = 0.0,
    val workSchedule: WorkSchedule = WorkSchedule.DOUBLE_WEEKEND,
    val calculationMode: CalculationMode = CalculationMode.MONTHLY,
    val currency: String = "CNY",
    val onboardingComplete: Boolean = false
)

enum class DisplayMode(val key: String) {
    WORK_TIME("work_time"),
    WORK_DAYS("work_days");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: WORK_TIME
    }
}

data class AppPreferences(
    val autoRecognition: Boolean = false,
    /** Default presentation preference; an unavailable accessibility reader always falls back to a side label. */
    val preferInPlaceOverlay: Boolean = true,
    val overlayOpacity: Float = 0.94f,
    val displayMode: DisplayMode = DisplayMode.WORK_TIME,
    val recognitionIntervalMs: Int = 1000,
    val historyEnabled: Boolean = false,
    val overlayX: Int = -1,
    val overlayY: Int = -1,
    val ballX: Int = -1,
    val ballY: Int = -1,
    val statusBallEnabled: Boolean = true,
    val notificationAsked: Boolean = false,
    val permissionDisclosureAccepted: Boolean = false,
    val priceReaderGuideSeen: Boolean = false
)

enum class RecognitionStatus(val label: String) {
    IDLE("未开启"),
    WAITING_PERMISSION("等待授权"),
    STARTING("正在启动"),
    RUNNING("正在识别"),
    PAUSED("已暂停"),
    ERROR("运行异常")
}

data class RecognitionUiState(
    val status: RecognitionStatus = RecognitionStatus.IDLE,
    val message: String = "自动识别尚未开启",
    val activePrice: Double? = null,
    val activeProduct: String? = null,
    val activeWorkMinutes: Long? = null,
    val overlayHidden: Boolean = false,
    val overlayAttached: Boolean = false,
    val foregroundAlive: Boolean = false
)

const val SOURCE_UNAVAILABLE = "来源未授权"

data class HistoryRecord(
    val id: Long = 0,
    val productName: String = "",
    val price: Double,
    val workMinutes: Long,
    val sourceApp: String = SOURCE_UNAVAILABLE,
    val recognizedAt: Long
)

data class SettingsDraft(
    val calculationMode: CalculationMode,
    val monthlySalary: String,
    val hourlyRate: String,
    val dailyWorkHours: String,
    val workSchedule: WorkSchedule?,
    val monthlyWorkDays: String
)

enum class SettingsField {
    MONTHLY_SALARY, HOURLY_RATE, DAILY_HOURS, SCHEDULE, MONTHLY_DAYS
}

data class SettingsValidation(
    val settings: UserSettings? = null,
    val errors: Map<SettingsField, String> = emptyMap()
) {
    val isValid: Boolean get() = settings != null && errors.isEmpty()
}
