# 0012: Opt-in behaviour changes and maintenance releases

Date: 2026-12-24 · Status: accepted

## Decision
- **Upgrading doesn't change behaviour.** A new feature that would change what an existing feature does ships off by default, and apps turn it on through the public API. Improvements that keep an existing contract (same API, same defaults, same documented results) are allowed. A behaviour change that can't be opt-in is breaking: it needs an ADR, a **Breaking** changelog entry and a minor bump before 1.0, a major one after.
- **Fixes can be backported.** Every fix lands on `main` first. When an app pinned to an older release needs one, a `release/X.Y` branch is cut from `vX.Y.0`, the fix is cherry-picked into it through a PR, and `vX.Y.Z` is tagged from that branch. Release branches take fixes only and have the same protection as `main`.

## Why
A camera library sits close to what the user sees: a different default mode, exposure or timing shows up in every photo an app takes. Apps need to be able to take a new release for its fixes without re-testing every screen. Semantic versioning covers the API shape, which the ABI dump already checks; it says nothing about behaviour behind an unchanged API, so that needs its own rule.

Before 1.0 a minor release may still break things, so an app pinned to an older minor would otherwise have to choose between a fix and an upgrade it isn't ready for. Release branches let it have the fix alone. Cutting them only on demand keeps the maintenance work to the lines someone actually uses.

## Consequences
Some new features carry a switch that defaults to off, and the docs say how to turn it on. Reviewers check every PR for changes an existing caller would notice without opting in. Before 1.0 the maintained lines are the latest minor release plus any older one a known app is pinned to; that list is revisited at 1.0.
