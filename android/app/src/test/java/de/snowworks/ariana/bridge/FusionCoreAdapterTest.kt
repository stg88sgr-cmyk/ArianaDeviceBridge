package de.snowworks.ariana.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Consent/privacy/failover regression tests for the Fusion Core port.
 * Mirrors the 8 scenarios of ARIANA-X88 PR #60
 * (tests/fusion-router.test.ts), adapted to the Kotlin adapter contract.
 */
class FusionCoreAdapterTest {

    private class FakeAdapter(
        override val id: String,
        private val respond: (String) -> String,
    ) : AiProviderAdapter {
        override val timeoutMs: Long = DialogueRouter.PROVIDER_TIMEOUT_MS
        var calls = 0
        override fun generate(text: String): String {
            calls++
            return respond(text)
        }
    }

    private fun localOk() = FakeAdapter("local-ai:test") { "local-Antwort" }
    private fun cloudOk() = FakeAdapter("https-ai:test") { "cloud-Antwort" }
    private fun localBroken() = FakeAdapter("local-ai:test") {
        throw DialogueRouter.ProviderException("LOCAL_MODEL_UNAVAILABLE")
    }

    @Test
    fun safeDefaultIsLocalOnlyWithoutCloudTransmission() {
        val local = localOk(); val cloud = cloudOk()
        val router = FusionCoreAdapter(local, cloud)

        assertEquals(FusionMode.LOCAL_ONLY, FusionPolicy.DEFAULT.mode)
        assertEquals(FusionPrivacy.LOCAL, FusionPolicy.DEFAULT.privacy)
        assertFalse(FusionPolicy.DEFAULT.cloudConsent)
        assertEquals("local-Antwort", router.generate("Privater Test"))
        assertEquals(1, local.calls)
        assertEquals(0, cloud.calls)
        assertEquals("local-ai:test", router.lastProviderId)
    }

    @Test
    fun policyCannotEnableCloudRetroactively() {
        // FusionPolicy is immutable (val-only data class); a changed copy is
        // a new policy and does not affect an already constructed adapter.
        val local = localOk(); val cloud = cloudOk()
        val policy = FusionPolicy(FusionMode.CLOUD_OPT_IN, FusionPrivacy.STANDARD, cloudConsent = false)
        val router = FusionCoreAdapter(local, cloud, policy)
        @Suppress("UNUSED_VARIABLE") val changed = policy.copy(cloudConsent = true)

        try {
            router.generate("Test"); fail("consent error expected")
        } catch (e: DialogueRouter.ProviderException) {
            assertEquals("FUSION_CLOUD_CONSENT_REQUIRED", e.code)
        }
        assertEquals(0, cloud.calls)
    }

    @Test
    fun cloudOptInRequiresStandardPrivacyEvenWithConsent() {
        val local = localOk(); val cloud = cloudOk()
        val router = FusionCoreAdapter(
            local, cloud,
            FusionPolicy(FusionMode.CLOUD_OPT_IN, FusionPrivacy.LOCAL, cloudConsent = true),
        )

        try {
            router.generate("Test"); fail("consent error expected")
        } catch (e: DialogueRouter.ProviderException) {
            assertEquals("FUSION_CLOUD_CONSENT_REQUIRED", e.code)
        }
        assertEquals(0, local.calls)
        assertEquals(0, cloud.calls)
    }

    @Test
    fun cloudOptInWithConsentAndStandardUsesCloud() {
        val local = localOk(); val cloud = cloudOk()
        val router = FusionCoreAdapter(
            local, cloud,
            FusionPolicy(FusionMode.CLOUD_OPT_IN, FusionPrivacy.STANDARD, cloudConsent = true),
        )

        assertEquals("cloud-Antwort", router.generate("Test"))
        assertEquals(0, local.calls)
        assertEquals(1, cloud.calls)
        assertEquals("https-ai:test", router.lastProviderId)
    }

    @Test
    fun noCloudFallbackWithoutConsent() {
        val local = localBroken(); val cloud = cloudOk()
        val router = FusionCoreAdapter(
            local, cloud,
            FusionPolicy(FusionMode.LOCAL_THEN_CLOUD, FusionPrivacy.STANDARD, cloudConsent = false),
        )

        try {
            router.generate("Test"); fail("local error expected")
        } catch (e: DialogueRouter.ProviderException) {
            assertEquals("LOCAL_MODEL_UNAVAILABLE", e.code)
        }
        assertEquals(0, cloud.calls)
    }

    @Test
    fun noCloudFallbackWithPrivatePrivacy() {
        val local = localBroken(); val cloud = cloudOk()
        val router = FusionCoreAdapter(
            local, cloud,
            FusionPolicy(FusionMode.LOCAL_THEN_CLOUD, FusionPrivacy.PRIVATE, cloudConsent = true),
        )

        try {
            router.generate("Test"); fail("local error expected")
        } catch (e: DialogueRouter.ProviderException) {
            assertEquals("LOCAL_MODEL_UNAVAILABLE", e.code)
        }
        assertEquals(0, cloud.calls)
    }

    @Test
    fun allowedFallbackUsesCloudOnlyWhenLocalFails() {
        val local = localBroken(); val cloud = cloudOk()
        val router = FusionCoreAdapter(
            local, cloud,
            FusionPolicy(FusionMode.LOCAL_THEN_CLOUD, FusionPrivacy.STANDARD, cloudConsent = true),
        )

        assertEquals("cloud-Antwort", router.generate("Test"))
        assertEquals(1, local.calls)
        assertEquals(1, cloud.calls)
        assertTrue(router.lastProviderId == "https-ai:test")
    }

    @Test
    fun localSuccessNeverTouchesCloud() {
        val local = localOk(); val cloud = cloudOk()
        val router = FusionCoreAdapter(
            local, cloud,
            FusionPolicy(FusionMode.LOCAL_THEN_CLOUD, FusionPrivacy.STANDARD, cloudConsent = true),
        )

        assertEquals("local-Antwort", router.generate("Test"))
        assertEquals(1, local.calls)
        assertEquals(0, cloud.calls)
    }
}
