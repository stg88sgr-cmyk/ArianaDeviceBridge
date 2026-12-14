package de.snowworks.ariana.bridge

/**
 * Fusion Core: consent-gated local/cloud routing for dialogue providers.
 *
 * Ported 2026-12-14 from ARIANA-X88 PR #60
 * ("feat: ARIANA Fusion Core phase 1 (consent-gated local/cloud routing)",
 * TypeScript `x88-core/adapters/fusion.ts`) into the leading DeviceBridge
 * line. See docs/FUSION_CORE_PORT.md for provenance and integration notes.
 *
 * Privacy is fail-closed: nothing reaches the cloud adapter unless the
 * caller explicitly grants [FusionPolicy.cloudConsent] AND selects
 * [FusionPrivacy.STANDARD]. No implicit consent is inferred from
 * connectivity, error states, or the presence of an API key. The safe
 * default is local-only, matching the DeviceBridge rule that the standard
 * path stays on-device and cloud use needs explicit user confirmation
 * (same spirit as ActionPolicy CONFIRM / ArianaGate master gate).
 *
 * This adapter is intentionally not wired into [DialogueRouter] yet:
 * registering it is an explicit orchestration decision, so existing
 * routing behavior does not change with this port.
 */
enum class FusionMode { LOCAL_ONLY, CLOUD_OPT_IN, LOCAL_THEN_CLOUD }

enum class FusionPrivacy { LOCAL, PRIVATE, STANDARD }

/**
 * Immutable routing policy. As a data class with only val properties it
 * cannot be mutated after construction, so consent cannot be enabled
 * retroactively from outside (the TypeScript original froze a copy).
 */
data class FusionPolicy(
    val mode: FusionMode = FusionMode.LOCAL_ONLY,
    val privacy: FusionPrivacy = FusionPrivacy.LOCAL,
    val cloudConsent: Boolean = false,
) {
    /** Cloud use requires explicit consent AND STANDARD privacy. */
    val cloudAllowed: Boolean
        get() = cloudConsent && privacy == FusionPrivacy.STANDARD

    companion object {
        /** Safe default: local only, no cloud transmission. */
        val DEFAULT = FusionPolicy()
    }
}

class FusionCoreAdapter(
    private val local: AiProviderAdapter,
    private val cloud: AiProviderAdapter,
    private val policy: FusionPolicy = FusionPolicy.DEFAULT,
) : AiProviderAdapter {

    override val id: String = "fusion-core"
    override val timeoutMs: Long = maxOf(local.timeoutMs, cloud.timeoutMs)

    /** Which adapter actually answered last; null before first generate. */
    @Volatile
    var lastProviderId: String? = null
        private set

    override fun generate(text: String): String = when (policy.mode) {
        FusionMode.LOCAL_ONLY -> answer(local, text)
        FusionMode.CLOUD_OPT_IN -> {
            requireCloudConsent()
            answer(cloud, text)
        }
        FusionMode.LOCAL_THEN_CLOUD -> try {
            answer(local, text)
        } catch (localError: Exception) {
            // Never silently transmit locally supplied prompts or conversation.
            if (!policy.cloudAllowed) throw localError
            answer(cloud, text)
        }
    }

    private fun answer(adapter: AiProviderAdapter, text: String): String {
        val reply = adapter.generate(text)
        lastProviderId = adapter.id
        return reply
    }

    private fun requireCloudConsent() {
        if (!policy.cloudAllowed) {
            throw DialogueRouter.ProviderException("FUSION_CLOUD_CONSENT_REQUIRED")
        }
    }
}
