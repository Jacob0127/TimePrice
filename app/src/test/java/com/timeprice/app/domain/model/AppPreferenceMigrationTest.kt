package com.timeprice.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPreferenceMigrationTest {
    @Test fun freshInstallPrefersInPlaceOverlayByDefault() {
        val migrated = AppPreferenceMigration.migrate(storedVersion = 0, storedPreferInPlaceOverlay = null)
        assertTrue(migrated.preferInPlaceOverlay)
        assertTrue(AppPreferences().preferInPlaceOverlay)
        assertTrue(migrated.preferenceVersion == AppPreferenceMigration.CURRENT_VERSION)
    }

    @Test fun legacyV03PreferenceMigratesToInPlaceEvenWhenReaderWasOptional() {
        val migrated = AppPreferenceMigration.migrate(storedVersion = 3, storedPreferInPlaceOverlay = false)
        assertTrue(migrated.preferInPlaceOverlay)
        assertTrue(migrated.preferenceVersion == 4)
    }

    @Test fun explicitCurrentPreferenceSurvivesRestart() {
        val current = AppPreferenceMigration.migrate(storedVersion = 4, storedPreferInPlaceOverlay = false)
        assertFalse(current.preferInPlaceOverlay)
        assertTrue(AppPreferenceMigration.migrate(4, null).preferInPlaceOverlay)
    }

    @Test fun repositoryPersistsMigrationAndServiceHonorsPreferencePlusReaderAuthorization() {
        val repository = java.io.File("src/main/java/com/timeprice/app/data/AppRepository.kt").readText()
        assertTrue(repository.contains("AppPreferenceMigration.migrate(storedVersion, storedInPlace)"))
        assertTrue(repository.contains("KEY_PREFER_IN_PLACE = \"prefer_in_place_overlay\""))
        assertTrue(repository.contains("preferInPlaceOverlay = migrated.preferInPlaceOverlay"))
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        assertTrue(service.contains("overlay.setCoverMode(preferInPlace && (hasExposedPrice || keepAllocatedCover))"))
        assertTrue(service.contains("accessible == null && PriceAccessibilityReader.isConnected()"))
        assertTrue(service.contains("coverJustWithdrawn"))
    }

    @Test fun firstEnableGuideExplainsReasonAndLeadsOnlyToSystemSettings() {
        val activity = java.io.File("src/main/java/com/timeprice/app/MainActivity.kt").readText()
        val app = java.io.File("src/main/java/com/timeprice/app/ui/TimePriceApp.kt").readText()
        val viewModel = java.io.File("src/main/java/com/timeprice/app/ui/MainViewModel.kt").readText()
        val settings = java.io.File("src/main/java/com/timeprice/app/ui/screens/SettingsAndServiceScreens.kt").readText()
        assertTrue(activity.contains("showPriceReaderGuide = true"))
        assertTrue(activity.contains("viewModel.openPriceAccessSettings()"))
        assertTrue(activity.contains("未开启价格读取，将自动回退为不遮挡原价的旁注"))
        assertTrue(app.contains("遮住 ¥680 等原金额后仍能继续发现 680→100 变化"))
        assertTrue(app.contains("时价不会自行授予或绕过系统确认"))
        assertTrue(viewModel.contains("Settings.ACTION_ACCESSIBILITY_SETTINGS"))
        assertTrue(settings.contains("原位覆盖原金额（默认）"))
        assertTrue(settings.contains("in_place_overlay_switch"))
        assertFalse(activity.contains("WRITE_SECURE_SETTINGS"))
        assertFalse(viewModel.contains("WRITE_SECURE_SETTINGS"))
    }
}
