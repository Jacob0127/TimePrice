package com.timeprice.app.domain.model

data class MigratedOverlayPreference(
    val preferenceVersion: Int,
    val preferInPlaceOverlay: Boolean
)

/**
 * v0.3 had no presentation preference; its reader was framed as optional. v0.4
 * makes in-place replacement the preferred default for both fresh installs and
 * upgrades, while an explicit choice made after migration remains respected.
 */
object AppPreferenceMigration {
    const val CURRENT_VERSION = 4

    fun migrate(storedVersion: Int, storedPreferInPlaceOverlay: Boolean?): MigratedOverlayPreference {
        if (storedVersion < CURRENT_VERSION) {
            return MigratedOverlayPreference(CURRENT_VERSION, preferInPlaceOverlay = true)
        }
        return MigratedOverlayPreference(
            preferenceVersion = CURRENT_VERSION,
            preferInPlaceOverlay = storedPreferInPlaceOverlay ?: true
        )
    }
}
