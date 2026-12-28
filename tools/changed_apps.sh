#!/usr/bin/env bash
# Which app's checks does a change need? Lattice is the repository's root, hangr is the folder hangr/,
# and nano/ and the Gradle build are both apps'.
#   bash tools/changed_apps.sh <base> <head>   what changed between two commits
#   bash tools/changed_apps.sh                 both apps
# Prints lattice=true|false and hangr=true|false, the form $GITHUB_OUTPUT takes.
# When in doubt an app's checks run: a file that isn't clearly hangr's counts as Lattice's.
set -euo pipefail

lattice=false
hangr=false
if [ $# -eq 0 ]; then
  lattice=true
  hangr=true
else
  # --no-renames: a file moved from one app to the other counts for both.
  # A plain assignment, so that a failing git stops the script.
  files=$(git diff --name-only --no-renames "$1" "$2" --)
  while IFS= read -r file; do
    file=${file#\"} # git quotes a name with unusual characters
    case $file in
      hangr/* | .github/workflows/hangr*) hangr=true ;;
      nano/* | settings.gradle.kts | build.gradle.kts | gradle.properties | gradle/* | gradlew* | .github/workflows/changes.yml | tools/changed_apps.sh | '') lattice=true hangr=true ;;
      *) lattice=true ;;
    esac
  done <<<"$files"
fi

echo "lattice=$lattice"
echo "hangr=$hangr"
