#!/usr/bin/env bash
# Fails if any tracked Kotlin, Gradle Kotlin script or Swift file doesn't start with the licence header.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"

expected=$'// Copyright 2026 Anurag Kurumaddali\n// SPDX-License-Identifier: Apache-2.0'
missing=0

while IFS= read -r -d '' file; do
  if [ "$(head -n 2 "$file")" != "$expected" ]; then
    echo "Missing licence header: $file"
    missing=1
  fi
done < <(git ls-files -z -- '*.kt' '*.kts' '*.swift')

if [ "$missing" -ne 0 ]; then
  echo
  echo "Every source file must start with:"
  echo "$expected"
  exit 1
fi
