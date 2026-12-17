package com.lib.ads.data.config

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.lib.adsimp.domain.model.AdUnitConfig
import com.lib.adsimp.domain.model.AdsConfig

/** Maps raw Firebase Remote Config values into the SDK-agnostic [AdsConfig] model. */
object AdsConfigMapper {

    fun fromRemoteConfig(rc: FirebaseRemoteConfig): AdsConfig {
        val default = AdsConfig.DEFAULT

        // A key with no remote value and no registered default reads as false/""/0 (STATIC).
        // setDefaultsAsync may not have finished yet, so fall back to AdsConfig.DEFAULT
        // instead of silently switching ads off on cold start.
        fun hasValue(key: String) =
            rc.getValue(key).source != FirebaseRemoteConfig.VALUE_SOURCE_STATIC

        fun bool(key: String, fallback: Boolean) =
            if (hasValue(key)) rc.getBoolean(key) else fallback

        fun string(key: String, fallback: String) =
            rc.getString(key).takeIf { hasValue(key) && it.isNotBlank() } ?: fallback

        val testMode = bool(AdsRemoteConfigKeys.TEST_MODE, default.testMode)

        // Test mode forces Google's test ad units, so it's safe to flip on for any build.
        fun unitId(key: String, testId: String, fallback: String) =
            if (testMode) testId else string(key, fallback)

        return AdsConfig(
            masterEnabled = bool(AdsRemoteConfigKeys.MASTER_ENABLED, default.masterEnabled),
            applicationId = string(AdsRemoteConfigKeys.APPLICATION_ID, default.applicationId),
            nativeMedium = AdUnitConfig(
                adUnitId = unitId(
                    AdsRemoteConfigKeys.NATIVE_MEDIUM_UNIT_ID,
                    AdsConfig.TEST_NATIVE_ID,
                    default.nativeMedium.adUnitId,
                ),
                enabled = bool(AdsRemoteConfigKeys.NATIVE_MEDIUM_ENABLED, default.nativeMedium.enabled),
            ),
            interstitial = AdUnitConfig(
                adUnitId = unitId(
                    AdsRemoteConfigKeys.INTERSTITIAL_UNIT_ID,
                    AdsConfig.TEST_INTERSTITIAL_ID,
                    default.interstitial.adUnitId,
                ),
                enabled = bool(AdsRemoteConfigKeys.INTERSTITIAL_ENABLED, default.interstitial.enabled),
            ),
            interstitialIntervalSeconds = rc.getLong(AdsRemoteConfigKeys.INTERSTITIAL_INTERVAL_SECONDS)
                .takeIf { hasValue(AdsRemoteConfigKeys.INTERSTITIAL_INTERVAL_SECONDS) && it > 0 }
                ?: default.interstitialIntervalSeconds,
            testMode = testMode,
        )
    }
}
