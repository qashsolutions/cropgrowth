#!/usr/bin/env bash
# Fails if tracked files look like they hold secrets. Run in CI and before pushing.
set -euo pipefail
fail=0
# 1. Files that must never be tracked
bad_files=$(git ls-files | grep -E '(^|/)\.env($|\.)|\.(pem|p12|jks|keystore|key)$|google-services\.json$|service-account.*\.json$|local\.properties$' | grep -v '\.env\.example$' || true)
if [ -n "$bad_files" ]; then echo "Secret files are tracked:"; echo "$bad_files"; fail=1; fi
# 2. Values that look like keys or tokens
patterns='eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{20,}|sb_secret_[A-Za-z0-9_-]{10,}|sbp_[A-Za-z0-9]{20,}|-----BEGIN [A-Z ]*PRIVATE KEY-----|postgres(ql)?://[^[:space:]:]+:[^[:space:]@]+@|gh[pousr]_[A-Za-z0-9]{30,}|AKIA[0-9A-Z]{16}'
hits=$(git grep -nIE "$patterns" -- . ':!scripts/check_secrets.sh' || true)
if [ -n "$hits" ]; then echo "Possible secrets in tracked files:"; echo "$hits" | cut -c1-160; fail=1; fi
# 3. .env.example must have empty values
filled=$(grep -nE '^[A-Z_]+=.+' .env.example || true)
if [ -n "$filled" ]; then echo ".env.example has values filled in:"; echo "$filled"; fail=1; fi
[ "$fail" -eq 0 ] && echo "No secrets found."
exit $fail
