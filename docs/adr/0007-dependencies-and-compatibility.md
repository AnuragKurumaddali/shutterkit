# 0007: Dependency allowlist and ABI checks

Date: 2026-12-22 · Status: accepted

## Decision
Runtime dependencies are limited to the list in `config/allowed-dependencies.txt`, checked in CI. The public ABI is dumped with the Kotlin Gradle plugin's built-in ABI validation and checked on every PR. Semantic versioning; from 1.0, deprecate for two minor releases before removing.

## Why
Every dependency a library adds becomes its users' dependency too. An ABI dump makes accidental public API changes impossible to miss in review.

## Consequences
Adding a dependency or changing the public API is always a visible, reviewed change.
