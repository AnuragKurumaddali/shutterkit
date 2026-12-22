#!/usr/bin/env bash
# Copyright 2026 Anurag Kurumaddali
# SPDX-License-Identifier: Apache-2.0
#
# Checks the structural rules in docs/architecture.md (§2, §3, §10, §15).
# Run from the repo root. Prints every violation and exits non-zero if there is any.
set -uo pipefail

fail=0
report() { echo "::error::$1"; fail=1; }

published="shutterkit-core shutterkit-compose shutterkit-testing"

# §2: only these modules may exist.
while read -r inc; do
  case "$inc" in
    :shutterkit-core|:shutterkit-compose|:shutterkit-testing|:sample:*) ;;
    *) report "settings.gradle.kts includes $inc, which isn't one of the modules in docs/architecture.md §2" ;;
  esac
done < <(grep -oE 'include\("[^"]+"\)' settings.gradle.kts | sed -E 's/include\("([^"]+)"\)/\1/')

# §2: core has no Compose dependency.
if [ -f shutterkit-core/build.gradle.kts ] && grep -vE '^\s*//' shutterkit-core/build.gradle.kts | grep -qi 'compose'; then
  report "shutterkit-core/build.gradle.kts mentions Compose; core must not depend on it (§2)"
fi

# §10: runtime dependencies must be version-catalog entries on the allowlist. Anything else
# (a "group:name:version" string, the Compose plugin's compose.* accessors, files(...)) is an error.
# Test source sets are skipped.
for m in $published; do
  f="$m/build.gradle.kts"
  [ -f "$f" ] || continue
  awk '
    /^[[:space:]]*\/\// { next }
    /[A-Za-z]+(\.dependencies)?[[:space:]]*\{/ {
      match($0, /[A-Za-z]+(\.dependencies)?[[:space:]]*\{/); blk = substr($0, RSTART, RLENGTH)
      if (blk ~ /dependencies/) { inTest = (blk ~ /[Tt]est/) }
    }
    {
      if (inTest) next
      line = $0
      while (match(line, /(implementation|api|compileOnly|runtimeOnly)[[:space:]]*\(/)) {
        line = substr(line, RSTART + RLENGTH)
        arg = line; sub(/\).*/, "", arg); sub(/^[[:space:]]*(enforcedPlatform|platform)\(/, "", arg); gsub(/[[:space:]]/, "", arg)
        if (arg ~ /^(libs|projects)\.[A-Za-z0-9.]+$/) { sub(/^libs\./, "", arg); sub(/\.get$/, "", arg); print "OK " arg }
        else print "BAD " arg
      }
    }' "$f" | sort -u | while read -r kind dep; do
      if [ "$kind" = BAD ]; then
        echo "::error::$m declares \"$dep\"; runtime dependencies must be libs.* or projects.* entries (§10)"; echo x >> /tmp/arch-fail.$$
      elif ! grep -qE "^$m[[:space:]]+${dep//./\\.}\$" config/allowed-dependencies.txt; then
        echo "::error::$m depends on $dep, which isn't in config/allowed-dependencies.txt (§10)"; echo x >> /tmp/arch-fail.$$
      fi
    done
done
[ -f /tmp/arch-fail.$$ ] && { fail=1; rm -f /tmp/arch-fail.$$; }

# §3, §15: platform source sets hold only .internal code and actual declarations.
for m in $published; do
  for set in androidMain iosMain; do
    [ -d "$m/src/$set/kotlin" ] || continue
    while IFS= read -r file; do
      base=$(basename "$file")
      pkg=$(grep -m1 -E '^package ' "$file" | awk '{print $2}')
      case "$base" in *.android.kt|*.ios.kt) continue ;; esac
      case "$pkg" in *.internal|*.internal.*) ;; *) report "$file is in $set outside .internal; only *.android.kt / *.ios.kt actual files may be (§3)" ;; esac
    done < <(find "$m/src/$set/kotlin" -name '*.kt')
  done
done

# §4, §15: top-level public declarations under .internal must be marked @InternalShutterKitApi.
for m in $published; do
  [ -d "$m/src" ] || continue
  while IFS= read -r file; do
    grep -qE '^package .*\.internal(\.|$)' "$file" || continue
    awk -v f="$file" '
      /^@InternalShutterKitApi/ { marked = 1; next }
      /^public / { if (!marked) { printf "::error::%s:%d public declaration under .internal without @InternalShutterKitApi (§4)\n", f, NR; bad = 1 } }
      /^[^@[:space:]]/ { marked = 0 }
      END { exit bad }' "$file" || fail=1
  done < <(find "$m/src" -path '*Main/kotlin/*' -name '*.kt')
done

# §15: banned calls in main sources.
banned='!!|GlobalScope|runBlocking|Thread\.sleep|println\(|android\.util\.Log|NSLog'
for m in $published; do
  [ -d "$m/src" ] || continue
  while IFS= read -r hit; do
    report "banned call (§15): $hit"
  done < <(grep -rnE "$banned" --include='*.kt' "$m/src" 2>/dev/null | grep -E '/src/[A-Za-z]*Main/' | grep -vE ':[0-9]+:\s*(\*|//)')
done

if [ "$fail" -eq 0 ]; then echo "Architecture checks passed."; fi
exit "$fail"
