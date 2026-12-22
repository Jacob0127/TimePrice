package com.timeprice.app.domain.calculator

import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.UserSettings
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

data class WorkTimeResult(
    val hourlyRate: Double,
    val rawMinutes: Double,
    val roundedMinutes: Long,
    val workDays: Double
) {
    val exceedsOneDay: Boolean get() = roundedMinutes > WorkTimeCalculator.MINUTES_PER_DAY
}

/**
 * Pure salary and time calculations. The stored hourly rate is the single source
 * for conversions, so switching modes and saving settings takes effect at once.
 */
object WorkTimeCalculator {
    const val MINUTES_PER_HOUR = 60L
    const val MINUTES_PER_DAY = 24L * 60L
    private val math = MathContext.DECIMAL128

    fun computeHourlyRate(
        mode: CalculationMode,
        monthlySalary: Double?,
        hourlyRate: Double?,
        dailyWorkHours: Double,
        monthlyWorkDays: Double
    ): Double {
        return if (mode == CalculationMode.HOURLY) {
            hourlyRate ?: 0.0
        } else {
            val monthly = monthlySalary ?: return 0.0
            val monthlyHours = BigDecimal.valueOf(monthlyWorkDays)
                .multiply(BigDecimal.valueOf(dailyWorkHours), math)
            if (monthlyHours.signum() <= 0) return 0.0
            BigDecimal.valueOf(monthly).divide(monthlyHours, math).toDouble()
        }
    }

    fun calculate(price: Double, settings: UserSettings): WorkTimeResult {
        require(price.isFinite() && price >= 0.0) { "price must be finite and non-negative" }
        require(settings.hourlyRate.isFinite() && settings.hourlyRate > 0.0) { "hourly rate must be positive" }
        val rawMinutes = BigDecimal.valueOf(price)
            .divide(BigDecimal.valueOf(settings.hourlyRate), math)
            .multiply(BigDecimal.valueOf(MINUTES_PER_HOUR), math)
        val rounded = rawMinutes.setScale(0, RoundingMode.HALF_UP)
            .coerceAtMost(BigDecimal.valueOf(Long.MAX_VALUE))
            .longValueExact()
        val workDays = rawMinutes
            .divide(BigDecimal.valueOf(settings.dailyWorkHours).multiply(BigDecimal.valueOf(MINUTES_PER_HOUR), math), math)
            .toDouble()
        return WorkTimeResult(
            hourlyRate = settings.hourlyRate,
            rawMinutes = rawMinutes.toDouble(),
            roundedMinutes = rounded,
            workDays = workDays
        )
    }

    /** Rounds to the nearest minute, so display and stored values never disagree. */
    fun formatDuration(roundedMinutes: Long): String {
        if (roundedMinutes <= 0L) return "不足 1 分钟"
        if (roundedMinutes < MINUTES_PER_HOUR) return "约 $roundedMinutes 分钟"
        val hours = roundedMinutes / MINUTES_PER_HOUR
        val minutes = roundedMinutes % MINUTES_PER_HOUR
        return if (minutes == 0L) "约 $hours 小时" else "约 $hours 小时 $minutes 分钟"
    }

    fun formatDuration(minutes: Double): String = formatDuration(minutes.toLong())

    fun formatWorkDays(days: Double): String {
        if (!days.isFinite() || days <= 0.0) return "不足 0.01 个工作日"
        val rounded = BigDecimal.valueOf(days).setScale(2, RoundingMode.HALF_UP)
        if (rounded.signum() == 0) return "不足 0.01 个工作日"
        return "约 ${rounded.stripTrailingZeros().toPlainString()} 个工作日"
    }

    fun primaryText(result: WorkTimeResult, mode: DisplayMode): String {
        return if (mode == DisplayMode.WORK_DAYS) formatWorkDays(result.workDays)
        else formatDuration(result.roundedMinutes)
    }

    fun formatAmount(value: Double): String {
        if (!value.isFinite()) return "—"
        return BigDecimal.valueOf(value)
            .setScale(2, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    fun formatCurrency(value: Double?): String =
        if (value == null || !value.isFinite()) "—" else "¥${formatAmount(value)}"

    fun formatHourly(value: Double): String =
        if (!value.isFinite() || value <= 0.0) "—"
        else "¥${BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString()}"
}
