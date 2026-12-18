#!/usr/bin/env bash
# Secrets gate (constitution Principle I and Quality Gates).
#
# Scans, for API-key/token patterns and for the literal GOOGLE_AI_API_KEY value:
#   - tracked AND untracked-but-not-ignored files (so it works before `git add`)
#   - frontend/dist (the built bundle)
#   - backend runtime/test logs (backend/target/app.log, backend/target/surefire-reports)
#   - with --history: every commit reachable from any ref, for this project directory
#
# It never prints a matched secret: only the pattern name and, where cheap, the file path.
#
# Usage:
#   scripts/check-secrets.sh                 scan working tree, bundle and logs
#   scripts/check-secrets.sh --history       also scan git history
#   scripts/check-secrets.sh --install-hook  write a git pre-commit hook that runs this script
#                                            (never done automatically; the git root is the parent dir)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

HISTORY=0
for arg in "$@"; do
  case "$arg" in
    --history) HISTORY=1 ;;
    --install-hook)
      GIT_DIR="$(git rev-parse --git-dir)"
      HOOK="$GIT_DIR/hooks/pre-commit"
      if [[ -e "$HOOK" ]]; then
        echo "A pre-commit hook already exists at $HOOK; not overwriting. Add this line to it:" >&2
        echo "  \"$ROOT/scripts/check-secrets.sh\" || exit 1" >&2
        exit 2
      fi
      printf '#!/usr/bin/env bash\n"%s/scripts/check-secrets.sh" || exit 1\n' "$ROOT" > "$HOOK"
      chmod +x "$HOOK"
      echo "Installed pre-commit hook at $HOOK"
      exit 0
      ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

# name:regex
PATTERNS=(
  "google-api-key:AIza[0-9A-Za-z_-]{35}"
  "github-classic-token:ghp_[0-9A-Za-z]{30,}"
  "github-fine-grained-token:github_pat_[0-9A-Za-z_]{20,}"
)

# Literal key value, read without printing it. Passed to grep through a file
# descriptor so it never appears in a process argument list.
KEY="${GOOGLE_AI_API_KEY:-}"
if [[ -z "$KEY" && -f "$ROOT/.env" ]]; then
  KEY="$(grep -E '^GOOGLE_AI_API_KEY=' "$ROOT/.env" | head -1 | cut -d= -f2- | tr -d '\r"'"'" || true)"
fi
if [[ ${#KEY} -lt 8 ]]; then KEY=""; fi   # empty or placeholder: nothing meaningful to look for

HITS=0
report() { echo "SECRET FOUND [$1] in $2" >&2; HITS=$((HITS + 1)); }

scan_paths() {  # args: label, then paths (files or dirs) to scan with grep -r
  local label="$1"; shift
  local existing=()
  for p in "$@"; do [[ -e "$p" ]] && existing+=("$p"); done
  [[ ${#existing[@]} -eq 0 ]] && return 0
  local entry name regex f
  for entry in "${PATTERNS[@]}"; do
    name="${entry%%:*}"; regex="${entry#*:}"
    while IFS= read -r f; do report "$name" "$f ($label)"; done \
      < <(grep -rIlE -- "$regex" "${existing[@]}" 2>/dev/null || true)
  done
  if [[ -n "$KEY" ]]; then
    while IFS= read -r f; do report "literal-GOOGLE_AI_API_KEY" "$f ($label)"; done \
      < <(grep -rIlF -f <(printf '%s\n' "$KEY") "${existing[@]}" 2>/dev/null || true)
  fi
}

# 1. Working tree: tracked + untracked-not-ignored (this script's own pattern list is regex text and does not match itself).
TREE_FILES=()
while IFS= read -r -d '' f; do
  [[ -f "$f" ]] && TREE_FILES+=("$f")
done < <(git ls-files -z --cached --others --exclude-standard -- . 2>/dev/null || true)
if [[ ${#TREE_FILES[@]} -gt 0 ]]; then
  for entry in "${PATTERNS[@]}"; do
    name="${entry%%:*}"; regex="${entry#*:}"
    while IFS= read -r f; do report "$name" "$f (source)"; done \
      < <(grep -IlE -- "$regex" "${TREE_FILES[@]}" 2>/dev/null || true)
  done
  if [[ -n "$KEY" ]]; then
    while IFS= read -r f; do report "literal-GOOGLE_AI_API_KEY" "$f (source)"; done \
      < <(grep -IlF -f <(printf '%s\n' "$KEY") "${TREE_FILES[@]}" 2>/dev/null || true)
  fi
fi

# 2. Built bundle and 3. logs
scan_paths "bundle" "$ROOT/frontend/dist"
scan_paths "log" "$ROOT/backend/target/app.log" "$ROOT/backend/target/surefire-reports"

# 4. History
if [[ $HISTORY -eq 1 ]]; then
  for entry in "${PATTERNS[@]}"; do
    name="${entry%%:*}"; regex="${entry#*:}"
    if git log --all -p --format= -- "$ROOT" 2>/dev/null | grep -qE -- "$regex"; then
      report "$name" "git history"
    fi
  done
  if [[ -n "$KEY" ]]; then
    if git log --all -p --format= -- "$ROOT" 2>/dev/null | grep -qF -f <(printf '%s\n' "$KEY"); then
      report "literal-GOOGLE_AI_API_KEY" "git history"
    fi
  fi
fi

if [[ $HITS -gt 0 ]]; then
  echo "check-secrets: FAILED ($HITS finding(s)). Values are not printed." >&2
  exit 1
fi
SCANNED="tree, logs"
[[ -d "$ROOT/frontend/dist" ]] && SCANNED="$SCANNED, bundle"
[[ $HISTORY -eq 1 ]] && SCANNED="$SCANNED, history"
echo "check-secrets: OK ($SCANNED)"
