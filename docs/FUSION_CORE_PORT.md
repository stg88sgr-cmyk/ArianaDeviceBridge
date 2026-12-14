# Fusion Core Port (ARIANA-X88 PR #60 → ArianaDeviceBridge)

Stand: 2026-12-14. Status: **portiert, nicht verdrahtet, Build/Testlauf ausstehend.**

## Herkunft

- Quelle: `stg88sgr-cmyk/ARIANA-X88` PR #60,
  „feat: ARIANA Fusion Core phase 1 (consent-gated local/cloud routing)",
  Branch `feat/ariana-fusion-router-20261021`, TypeScript
  `x88-core/adapters/fusion.ts` (+ Tests `tests/fusion-router.test.ts`,
  Doku `docs/AI_FUSION_CORE_PHASE1.md`).
- Entscheidungslage: ArianaDeviceBridge ist die führende App-Linie,
  ARIANA-X88 ist Feature-Spender. Wertvoll ist das Consent-Muster,
  nicht ein dritter Router neben Multi-AI-/SmartAiRouter.
- Keine Secrets übernommen; PR #60 enthält keine Schlüssel/Tokens.

## Was der Fusion Core tut

Consent-gated Local/Cloud-Routing, fail-closed:

| Modus | Verhalten |
| --- | --- |
| `LOCAL_ONLY` (Default) | Immer lokaler Adapter, kein Cloud-Fallback. |
| `CLOUD_OPT_IN` | Cloud nur bei `cloudConsent=true` **und** `privacy=STANDARD`, sonst Fehler `FUSION_CLOUD_CONSENT_REQUIRED`. |
| `LOCAL_THEN_CLOUD` | Lokal zuerst; Cloud-Fallback bei lokalem Fehler nur mit derselben ausdrücklichen Zustimmung. |

Keine implizite Zustimmung aus Konnektivität, Fehlerzuständen oder
vorhandenen API-Keys. Die Policy ist unveränderlich (Kotlin: val-only
`data class`; TypeScript-Original fror eine Kopie ein).

## Portierung

- `android/app/src/main/java/de/snowworks/ariana/bridge/FusionCoreAdapter.kt`
  implementiert den bestehenden `AiProviderAdapter`-Vertrag und komponiert
  einen lokalen und einen Cloud-Adapter. `lastProviderId` hält fest,
  welcher Adapter tatsächlich geantwortet hat.
- `android/app/src/test/java/de/snowworks/ariana/bridge/FusionCoreAdapterTest.kt`
  spiegelt die 8 Consent-/Privacy-/Failover-Szenarien des Originals.
- Fehler laufen über `DialogueRouter.ProviderException` mit stabilem Code,
  passend zu den bestehenden Router-Fehlercodes.

## Integration (bewusst noch nicht verdrahtet)

- Der Adapter wird **nicht** automatisch in `DialogueRouter` registriert;
  bestehendes Routing-Verhalten ändert sich mit diesem Port nicht.
- Vorgesehener Anschluss: Orchestrierung registriert einen
  `FusionCoreAdapter(local, cloud, policy)` nur, wenn der Nutzer die
  Cloud-Nutzung sichtbar bestätigt hat (gleiches Muster wie
  `ActionPolicy` CONFIRM / `ArianaGate` Master-Gate). Standard bleibt
  lokal (`LOCAL_ONLY`, `privacy=LOCAL`, `cloudConsent=false`).
- Nächster Schritt danach: Consent-Gate-UI (ARIANA-X88 PR #88 als
  UI-Muster) und erst dann Verdrahtung im DialogueRouter.

## Verifikation

- Code gegen die bestehenden APIs geprüft (`AiProviderAdapter`,
  `DialogueRouter.ProviderException`, Testkonventionen aus
  `DialogueRouterTest`).
- **Build und Testlauf stehen aus**: Auf dem Arbeitsrechner fehlt die
  Android-Toolchain (kein Java/Gradle). Verifikation über CI dieses PRs
  oder nach Toolchain-Installation lokal. Nicht mergen, bevor Build und
  Tests grün sind und Stefan das Okay gibt.
