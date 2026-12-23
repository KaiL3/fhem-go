#!/usr/bin/env bash
# The store changelogs fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt
# (docs/09-maintenance.md, 9.4). F-Droid shows them as plain text, at most
# 500 bytes, so they are written in sections: a line with the name of the
# section and a colon, then one line per item, starting with "- ". The
# sections come in a fixed order; each is optional, but none is empty.
#
#   changelog.sh check <locale> [<name>]   checks the changelog read from stdin
#   changelog.sh notes <versionCode> <sha256>
#                                          writes the release notes in Markdown
#                                          to stdout: both changelogs, the
#                                          section lines as headings, and the
#                                          checksum of the APK
set -euo pipefail

readonly MAX_BYTES=500

fail() {
    echo "::error::$1" >&2
    exit 1
}

# The sections of a locale, in their order.
sections() {
    case "$1" in
        en-US) echo "Important New Improved Fixed" ;;
        de-DE) echo "Wichtig Neu Verbessert Behoben" ;;
        *) fail "Unknown locale '$1'." ;;
    esac
}

check() {
    local locale="${1:?usage: changelog.sh check <locale> [<name>]}"
    local name="${2:-changelog}"
    local list
    local -a allowed
    list=$(sections "$locale")
    read -ra allowed <<< "$list"
    local text bytes
    text=$(cat)
    bytes=$(printf '%s' "$text" | wc -c)
    [[ -n "$text" ]] || fail "$name is empty."
    [[ "$text" != *$'\r'* ]] || fail "$name has Windows line endings; use LF."
    (( bytes <= MAX_BYTES )) || fail "$name has $bytes bytes; F-Droid shows at most $MAX_BYTES."

    local line index found last=-1 current="" items=0
    while IFS= read -r line; do
        [[ -n "$line" ]] || continue
        if [[ "$line" == "- "?* ]]; then
            [[ -n "$current" ]] || fail "$name: the item '$line' comes before the first section."
            items=$((items + 1))
            continue
        fi
        found=-1
        for index in "${!allowed[@]}"; do
            [[ "$line" == "${allowed[$index]}:" ]] && found=$index
        done
        (( found >= 0 )) ||
            fail "$name: '$line' is neither a section (${allowed[*]}, with a colon) nor an item ('- ')."
        (( found > last )) ||
            fail "$name: the section '$line' is repeated or out of order; the order is ${allowed[*]}."
        [[ -z "$current" ]] || (( items > 0 )) || fail "$name: the section '$current' has no items."
        last=$found
        current=$line
        items=0
    done <<< "$text"
    [[ -n "$current" ]] || fail "$name has no section."
    (( items > 0 )) || fail "$name: the section '$current' has no items."
}

notes() {
    local code="${1:?usage: changelog.sh notes <versionCode> <sha256>}"
    local sha256="${2:?usage: changelog.sh notes <versionCode> <sha256>}"
    local locale title pattern
    for locale in en-US de-DE; do
        if [[ "$locale" == en-US ]]; then title=English; else title=Deutsch; fi
        pattern=$(sections "$locale" | tr ' ' '|')
        echo "## $title"
        echo
        # Changelogs written before the sections stay as they are.
        sed -E "s/^($pattern):\$/### \\1/" "fastlane/metadata/android/$locale/changelogs/$code.txt"
        echo
    done
    echo "SHA-256: \`$sha256\`"
}

command="${1:-}"
shift || true
case "$command" in
    check) check "$@" ;;
    notes) notes "$@" ;;
    *) fail "usage: changelog.sh check <locale> [<name>] | notes <versionCode> <sha256>" ;;
esac
