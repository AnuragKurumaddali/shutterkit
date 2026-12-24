## What and why

<!-- One or two plain sentences. -->

## Checklist

Tick each line, or say why it doesn't apply. Rules are in `docs/architecture.md`.

- [ ] Decisions (validation, clamping, rounding, mode support, state changes) are in the common engine, not in a platform backend (§3)
- [ ] Public API changes match §4, have KDoc, and the ABI dump in `api/` is updated
- [ ] Public calls don't block, can be called from any thread, and don't throw for runtime failures (§5, §7)
- [ ] Lifecycle: works before `Ready`, after `close()`, and across a lens switch (§6)
- [ ] Any point or frame crossing the API is upright, unmirrored, normalised 0..1 (§8)
- [ ] No new runtime dependency, or an ADR and an allowlist line for it (§10)
- [ ] No allocation or main-thread work per frame (§11)
- [ ] Nothing from images is logged, no network access (§12)
- [ ] Tests added at the right layer (§13), including the required names when they apply
- [ ] Does this change what an existing caller sees without opting in? If so, make it opt-in, or treat it as breaking with an ADR (§14)
- [ ] PRs against `release/*`: a cherry-picked fix that is already on `main`, nothing new, nothing deprecated or removed (§14)
- [ ] If the ABI dump removes or changes a public symbol, this PR names the release that deprecated it. New `@Deprecated` declarations have a `ReplaceWith` or name the replacement (§14)
- [ ] `CHANGELOG.md` updated for user-visible changes, with breaking changes listed under **Breaking** and deprecations under **Deprecated** (§14)
