# 0013: Removing or changing public API goes through deprecation

Date: 2026-12-24 · Status: accepted

## Decision
- **No unannounced removal or change.** A public API is removed or changed only after it was deprecated. Before 1.0 it is deprecated in one minor release and removed in a later one, listed under **Breaking**. From 1.0 it goes `WARNING`, then `ERROR`, then removal, one minor release apart.
- **Every deprecation names its replacement.** `@Deprecated` carries a `ReplaceWith`, or a message naming the replacement, and gets a **Deprecated** line in the changelog.
- **Patch releases never deprecate or remove anything.**
- **Removals point to their deprecation.** If the ABI dump diff in a PR removes or changes a public symbol, the PR names the release that deprecated it, or it is rejected.

## Why
ADR 0012 says "same API" for improvements that keep a contract, and §14 already allowed breaking changes in any minor release before 1.0. Read together, that left room to drop or reshape an API between two minors with no warning. Apps upgrading for a fix would then find their build broken with nothing telling them what to use instead. A deprecation one release ahead, with a `ReplaceWith`, gives them a release to move over and an IDE quick fix to do it.

## Consequences
Removing an API takes at least two minor releases, and the old and new APIs live side by side in between. The ABI dump already makes removals visible in review, so the check costs reviewers one lookup in the changelog.
