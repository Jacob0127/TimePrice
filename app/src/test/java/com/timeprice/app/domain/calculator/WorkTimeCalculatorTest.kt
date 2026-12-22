package com.timeprice.app.domain.calculator

import com.timeprice.app.domain.model.CalculationMode
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkTimeCalculatorTest {
    private val example = UserSettings(
        monthlySalary = 12000.0,
        dailyWorkHours = 8.0,
        monthlyWorkDays = 22.0,
        hourlyRate = WorkTimeCalculator.computeHourlyRate(
            CalculationMode.MONTHLY, 12000.0, null, 8.0, 22.0
        )
    )

    @Test
    fun monthlyExampleMatchesProductBrief() {
        assertEquals(68.1818, example.hourlyRate, 0.001)
        assertEquals("¥68.18", WorkTimeCalculator.formatHourly(example.hourlyRate))
        val result = WorkTimeCalculator.calculate(680.0, example)
        assertEquals(598.4, result.rawMinutes, 0.001)
        assertEquals(598L, result.roundedMinutes)
        assertEquals("约 9 小时 58 分钟", WorkTimeCalculator.formatDuration(result.roundedMinutes))
        assertEquals("约 1.25 个工作日", WorkTimeCalculator.formatWorkDays(result.workDays))
        assertFalse(result.exceedsOneDay)
    }

    @Test
    fun oneHundredYuanMatchesDocumentedSample() {
        val result = WorkTimeCalculator.calculate(100.0, example)
        assertEquals(88L, result.roundedMinutes)
        assertEquals("约 1 小时 28 分钟", WorkTimeCalculator.formatDuration(result.roundedMinutes))
    }

    @Test
    fun durationFormattingCoversMinuteHourAndDayRules() {
        assertEquals("不足 1 分钟", WorkTimeCalculator.formatDuration(0))
        assertEquals("约 1 分钟", WorkTimeCalculator.formatDuration(1))
        assertEquals("约 59 分钟", WorkTimeCalculator.formatDuration(59))
        assertEquals("约 1 小时", WorkTimeCalculator.formatDuration(60))
        assertEquals("约 1 小时 1 分钟", WorkTimeCalculator.formatDuration(61))
        assertEquals("约 24 小时", WorkTimeCalculator.formatDuration(1440))
        assertEquals("约 24 小时 1 分钟", WorkTimeCalculator.formatDuration(1441))
    }

    @Test
    fun moreThanOneWorkDayFlagsTheResult() {
        val result = WorkTimeCalculator.calculate(2000.0, example)
        assertEquals(1760L, result.roundedMinutes)
        assertEquals("约 29 小时 20 分钟", WorkTimeCalculator.formatDuration(result.roundedMinutes))
        assertTrue(result.exceedsOneDay)
        assertEquals("约 3.67 个工作日", WorkTimeCalculator.formatWorkDays(result.workDays))
    }

    @Test
    fun hourlyModeUsesEnteredRateWithoutMonthlySalary() {
        val settings = UserSettings(
            monthlySalary = null,
            dailyWorkHours = 7.5,
            monthlyWorkDays = 18.0,
            hourlyRate = 50.0,
            calculationMode = CalculationMode.HOURLY
        )
        val result = WorkTimeCalculator.calculate(125.0, settings)
        assertEquals(150L, result.roundedMinutes)
        assertEquals("约 0.33 个工作日", WorkTimeCalculator.formatWorkDays(result.workDays))
        assertEquals("约 2 小时 30 分钟", WorkTimeCalculator.primaryText(result, DisplayMode.WORK_TIME))
        assertEquals("约 0.33 个工作日", WorkTimeCalculator.primaryText(result, DisplayMode.WORK_DAYS))
    }

    @Test
    fun workdaysAreFractionalAndNotCalendarDays() {
        val result = WorkTimeCalculator.calculate(170.4545, example)
        assertEquals(150L, result.roundedMinutes)
        assertEquals("约 0.31 个工作日", WorkTimeCalculator.formatWorkDays(result.workDays))
    }

    @Test
    fun tinyPriceShowsUnderOneMinuteAndLowerBound() {
        assertEquals("不足 1 分钟", WorkTimeCalculator.formatDuration(0.4))
        assertEquals("不足 0.01 个工作日", WorkTimeCalculator.formatWorkDays(0.0001))
    }
}
