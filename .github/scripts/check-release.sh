#!/usr/bin/env bash
# Checks a release tag before anything is built (README.md, "Releases"):
#   vX.Y.Z         final release, must lie on main
#   vX.Y.Z-beta.N  beta, must lie on develop
# The tag has to match versionName in app/build.gradle.kts, and both store
# languages need a changelog for the versionCode in the format that
# changelog.sh checks.
#
# Reads everything from the tagged commit, not from the working tree. Writes
# version, version-code and prerelease as key=value lines to $GITHUB_OUTPUT,
# or to stdout when run outside GitHub Actions.
# Usage: check-release.sh <tag> [<remote>]
set -euo pipefail

tag="${1:?usage: check-release.sh <tag> [<remote>]}"
remote="${2:-origin}"

fail() {
    echo "::error::$1"
    exit 1
}

if [[ ! "$tag" =~ ^v([0-9]+\.[0-9]+\.[0-9]+)(-beta\.[0-9]+)?$ ]]; then
    fail "Tag '$tag' is neither vX.Y.Z nor vX.Y.Z-beta.N."
fi
version="${tag#v}"
if [[ -n "${BASH_REMATCH[2]}" ]]; then
    prerelease=true
    branch=develop
else
    prerelease=false
    branch=main
fi

commit=$(git rev-parse --verify --quiet "refs/tags/$tag^{commit}") || fail "Tag '$tag' does not exist."
git rev-parse --verify --quiet "refs/remotes/$remote/$branch" > /dev/null || fail "Branch $remote/$branch is not available."
git merge-base --is-ancestor "$commit" "refs/remotes/$remote/$branch" || fail "Tag '$tag' is not on $branch."

gradle_file=app/build.gradle.kts
build_script=$(git show "$commit:$gradle_file")
version_name=$(sed -n 's/^ *versionName = "\(.*\)" *$/\1/p' <<< "$build_script")
version_code=$(sed -n 's/^ *versionCode = \([0-9][0-9]*\) *$/\1/p' <<< "$build_script")
[[ "$version_name" == "$version" ]] || fail "versionName in $gradle_file is '$version_name', but the tag is '$tag'."
[[ -n "$version_code" ]] || fail "No versionCode found in $gradle_file."

# Android only installs an update with a higher versionCode: every release,
# beta or final, needs a higher one than all earlier releases, that is the
# release tags in the history of this one (betas on develop are in the
# history of the final release merged into main).
for other in $(git tag --list 'v*'); do
    [[ "$other" != "$tag" && "$other" =~ ^v[0-9]+\.[0-9]+\.[0-9]+(-beta\.[0-9]+)?$ ]] || continue
    git merge-base --is-ancestor "refs/tags/$other^{commit}" "$commit" || continue
    other_code=$(git show "refs/tags/$other:$gradle_file" 2> /dev/null | sed -n 's/^ *versionCode = \([0-9][0-9]*\) *$/\1/p')
    if [[ -n "$other_code" && "$other_code" -ge "$version_code" ]]; then
        fail "versionCode $version_code is not higher than $other_code of the earlier release $other."
    fi
done

for locale in en-US de-DE; do
    changelog="fastlane/metadata/android/$locale/changelogs/$version_code.txt"
    text=$(git show "$commit:$changelog" 2> /dev/null) || fail "Changelog $changelog is missing."
    printf '%s\n' "$text" | bash "$(dirname "$0")/changelog.sh" check "$locale" "$changelog"
done

emit() {
    if [[ -n "${GITHUB_OUTPUT:-}" ]]; then echo "$1" >> "$GITHUB_OUTPUT"; else echo "$1"; fi
}
emit "version=$version"
emit "version-code=$version_code"
emit "prerelease=$prerelease"
