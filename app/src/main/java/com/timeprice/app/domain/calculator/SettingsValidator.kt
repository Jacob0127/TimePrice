package com.timeprice.app.domain.calculator

import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.SettingsDraft
import com.timeprice.app.domain.model.SettingsField
import com.timeprice.app.domain.model.SettingsValidation
import com.timeprice.app.domain.model.UserSettings

object SettingsValidator {
    fun validate(draft: SettingsDraft, base: UserSettings? = null): SettingsValidation {
        val errors = linkedMapOf<SettingsField, String>()
        val cleanHours = draft.dailyWorkHours.trim()
        val hours = cleanHours.toFiniteNumber()
        if (cleanHours.isEmpty()) {
            errors[SettingsField.DAILY_HOURS] = "请填写每日工作时间"
        } else if (hours == null) {
            errors[SettingsField.DAILY_HOURS] = "请输入有效的数字"
        } else if (hours <= 0.0) {
            errors[SettingsField.DAILY_HOURS] = "每日工作时间必须大于 0"
        } else if (hours > 24.0) {
            errors[SettingsField.DAILY_HOURS] = "每日工作时间不能超过 24 小时"
        }

        val cleanDays = draft.monthlyWorkDays.trim()
        val days = cleanDays.toFiniteNumber()
        if (cleanDays.isEmpty()) {
            errors[SettingsField.MONTHLY_DAYS] = "请填写平均每月工作天数"
        } else if (days == null) {
            errors[SettingsField.MONTHLY_DAYS] = "请输入有效的数字"
        } else if (days <= 0.0) {
            errors[SettingsField.MONTHLY_DAYS] = "每月工作天数必须大于 0"
        } else if (days > 31.0) {
            errors[SettingsField.MONTHLY_DAYS] = "每月工作天数不能超过 31 天"
        }

        val salaryText = draft.monthlySalary.trim()
        val monthlySalary = salaryText.toFiniteNumber()
        if (draft.calculationMode == CalculationMode.MONTHLY) {
            if (salaryText.isEmpty()) {
                errors[SettingsField.MONTHLY_SALARY] = "请填写月收入"
            } else if (monthlySalary == null) {
                errors[SettingsField.MONTHLY_SALARY] = "请输入有效的数字"
            } else if (monthlySalary <= 0.0) {
                errors[SettingsField.MONTHLY_SALARY] = "月收入必须大于 0"
            }
        }

        val rateText = draft.hourlyRate.trim()
        val requestedHourly = rateText.toFiniteNumber()
        if (draft.calculationMode == CalculationMode.HOURLY) {
            if (rateText.isEmpty()) {
                errors[SettingsField.HOURLY_RATE] = "请填写时薪"
            } else if (requestedHourly == null) {
                errors[SettingsField.HOURLY_RATE] = "请输入有效的数字"
            } else if (requestedHourly <= 0.0) {
                errors[SettingsField.HOURLY_RATE] = "时薪必须大于 0"
            }
        }

        if (draft.workSchedule == null) errors[SettingsField.SCHEDULE] = "请选择工作制度"

        if (errors.isNotEmpty()) return SettingsValidation(errors = errors)

        val validSalary = monthlySalary?.takeIf { it > 0.0 }
        val hourly = WorkTimeCalculator.computeHourlyRate(
            mode = draft.calculationMode,
            monthlySalary = validSalary,
            hourlyRate = requestedHourly,
            dailyWorkHours = hours!!,
            monthlyWorkDays = days!!
        )
        if (!hourly.isFinite() || hourly <= 0.0) {
            return SettingsValidation(errors = mapOf(SettingsField.HOURLY_RATE to "无法根据当前输入计算时薪"))
        }
        return SettingsValidation(
            settings = UserSettings(
                monthlySalary = validSalary,
                dailyWorkHours = hours,
                monthlyWorkDays = days,
                hourlyRate = hourly,
                workSchedule = draft.workSchedule!!,
                calculationMode = draft.calculationMode,
                currency = "CNY",
                onboardingComplete = true
            )
        )
    }

    private fun String.toFiniteNumber(): Double? =
        trim().replace('，', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}
