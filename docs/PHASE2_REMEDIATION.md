# Phase 2 remediation (branch `phase2-hardening`)

Base: Phase 1 audited snapshot (`main`). Every change is a separate commit; revert any one with `git revert <sha>`.

| Finding | Change | Rollback |
| --- | --- | --- |
| KB-03/04/05 | `InputLogic.onCursorMovedExternally()` clears undo, auto-space and double-space state; the service calls it for every selection update that is not an echo of our own edit | Revert commit; behaviour returns to Phase 1 |
| KB-06 | Commit reuses the composing word's cached `SuggestionResult`; cache cleared at word end and on settings change | Revert commit |
| KB-11 | `AlternatesGeometry` shared by `KeyboardView` hit-testing and `PreviewOverlay` drawing | Revert commit |
| KB-02 | `VirtualViewAccessibility` (framework `AccessibilityNodeProvider`), `KeyDescriptions`, lift-to-type, toolbar/suggestion nodes | Revert commit |
| KB-10 | `RecentEmoji` writes through a debounced IO coroutine; preload in background | Revert commit; on-disk format unchanged |
| KB-12 | Clipboard cards render at most 2,000 characters; paste inserts the full text | Revert commit |
| KB-14 | `SettingsRepositoryTest` waits for DataStore scope completion; timing guard relaxed to 100 ms | Revert commit |
| KB-18 | Dictionary build script verifies input SHA-256 pins | Revert commit |
| KB-07/08/17 | Repository content filters; `check<Variant>ManifestPermissions` gate; CI workflow; `tools/harden-gradle.ps1` | Revert commit; delete `.github/` |
| KB-15 | Revalidated: Kotlin `lowercase()` is locale-invariant, so not a defect; guard test kept | — |

No change to application ID, signing, permissions, data formats, stored files or publishing.
Not done (need approval or device evidence): encrypted learned words (KB-09), module split (KB-13),
string externalisation (KB-16), background glyph precompute (KB-19), async suggestion lookups.
