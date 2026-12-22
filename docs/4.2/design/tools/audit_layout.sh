#!/usr/bin/env bash
# Convenience wrapper: single-browser layout overflow audit (232 states).
exec node "$(cd "$(dirname "$0")" && pwd)/audit_layout.mjs" "$@"
