package com.timeprice.app.domain.calculator

import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.SettingsDraft
import com.timeprice.app.domain.model.SettingsField
import com.timeprice.app.domain.model.WorkSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsValidatorTest {
    private fun draft(
        mode: CalculationMode = CalculationMode.MONTHLY,
        salary: String = "12000",
        hourly: String = "",
        hours: String = "8",
        schedule: WorkSchedule? = WorkSchedule.DOUBLE_WEEKEND,
        days: String = "22"
    ) = SettingsDraft(mode, salary, hourly, hours, schedule, days)

    @Test
    fun emptyFirstRunFieldsAreAllRejected() {
        val result = SettingsValidator.validate(SettingsDraft(CalculationMode.MONTHLY, "", "", "", null, ""))
        assertFalse(result.isValid)
        assertTrue(result.errors.containsKey(SettingsField.MONTHLY_SALARY))
        assertTrue(result.errors.containsKey(SettingsField.DAILY_HOURS))
        assertTrue(result.errors.containsKey(SettingsField.SCHEDULE))
        assertTrue(result.errors.containsKey(SettingsField.MONTHLY_DAYS))
    }

    @Test
    fun zeroNegativeNonNumericAndExcessiveValuesAreRejected() {
        listOf("0", "-1", "abc", "NaN", "Infinity").forEach { bad ->
            assertFalse(SettingsValidator.validate(draft(salary = bad)).isValid)
        }
        assertFalse(SettingsValidator.validate(draft(hours = "0")).isValid)
        assertFalse(SettingsValidator.validate(draft(hours = "-2")).isValid)
        assertFalse(SettingsValidator.validate(draft(hours = "24.1")).isValid)
        assertFalse(SettingsValidator.validate(draft(days = "0")).isValid)
        assertFalse(SettingsValidator.validate(draft(days = "31.1")).isValid)
        assertFalse(SettingsValidator.validate(draft(schedule = null)).isValid)
    }

    @Test
    fun monthlyFieldsSupportDecimalHoursAndIndependentDayOverride() {
        val result = SettingsValidator.validate(
            draft(hours = "7.5", days = "20.5", schedule = WorkSchedule.DOUBLE_WEEKEND)
        )
        assertTrue(result.isValid)
        val settings = result.settings!!
        assertEquals(20.5, settings.monthlyWorkDays, 0.0)
        assertEquals(7.5, settings.dailyWorkHours, 0.0)
        assertEquals(WorkSchedule.DOUBLE_WEEKEND, settings.workSchedule)
        assertEquals(12000.0 / (20.5 * 7.5), settings.hourlyRate, 0.0001)
        assertTrue(settings.onboardingComplete)
        assertEquals("CNY", settings.currency)
    }

    @Test
    fun hourlyModeRequiresRateButNotMonthlySalary() {
        val result = SettingsValidator.validate(
            draft(mode = CalculationMode.HOURLY, salary = "", hourly = "88.5", days = "18")
        )
        assertTrue(result.isValid)
        val settings = result.settings!!
        assertEquals(88.5, settings.hourlyRate, 0.0)
        assertNull(settings.monthlySalary)
        assertEquals(CalculationMode.HOURLY, settings.calculationMode)
        assertEquals(18.0, settings.monthlyWorkDays, 0.0)

        val invalid = SettingsValidator.validate(draft(mode = CalculationMode.HOURLY, salary = "12000", hourly = "0"))
        assertFalse(invalid.isValid)
        assertNotNull(invalid.errors[SettingsField.HOURLY_RATE])

        val missingSchedule = SettingsValidator.validate(
            draft(mode = CalculationMode.HOURLY, salary = "", hourly = "88.5", days = "18", schedule = null)
        )
        assertFalse(missingSchedule.isValid)
        assertNotNull(missingSchedule.errors[SettingsField.SCHEDULE])
    }

    @Test
    fun everyScheduleExposesDistinctPresetExceptCustom() {
        assertEquals(21.75, WorkSchedule.DOUBLE_WEEKEND.suggestedMonthlyDays!!, 0.0)
        assertEquals(26.0, WorkSchedule.SINGLE_DAY_OFF.suggestedMonthlyDays!!, 0.0)
        assertEquals(23.83, WorkSchedule.ALTERNATING_WEEK.suggestedMonthlyDays!!, 0.0)
        assertEquals(17.33, WorkSchedule.FOUR_ON_THREE_OFF.suggestedMonthlyDays!!, 0.0)
        assertNull(WorkSchedule.CUSTOM.suggestedMonthlyDays)
    }
}
