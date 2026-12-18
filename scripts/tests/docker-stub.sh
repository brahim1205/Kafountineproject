#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$STUB_LOG"
case " $* " in
  *' config --services '*) printf 'postgres\nredis\nbackend\n%s\n' "${STUB_FRONT:-frontend}" ;;
  *'pg_dump '*)
    printf 'test archive\n'
    [[ "${STUB_FAIL:-}" != dump ]]
    ;;
  *'pg_restore --list '*)
    cat >/dev/null
    [[ "${STUB_FAIL:-}" != archive ]]
    ;;
  *' tar -C /app/uploads '*)
    [[ "${STUB_FAIL:-}" != uploads ]]
    dir=$(mktemp -d); printf 'photo\n' > "$dir/upload-1.jpg"; tar -C "$dir" -czf - . ; rm -rf "$dir"
    ;;
  *' psql '*)
    cat >/dev/null
    printf 'RESUME|12|1|1|1\nFICHE|1|id-a|2025-01-02|t|3|0|0|0|0\nFICHE|1|id-b|2026-03-04|t|0|0|0|0|0\n'
    ;;
  *' backend migrer '*) [[ "${STUB_FAIL:-}" != migration ]] ;;
  *'/ready'*) [[ "${STUB_FAIL:-}" != readiness ]] ;;
  *' logs '*)
    [[ "${STUB_FAIL:-}" != logs ]]
    printf '%s\n' "${STUB_LOGS:-}"
    ;;
esac
