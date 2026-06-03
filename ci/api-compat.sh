#!/bin/bash
#
# Checks the runelite-api jar built from this checkout for binary/source incompatible changes
# against the previous runelite-api release published to repo.runelite.net.
#
# usage: ci/api-compat.sh <path to new runelite-api jar> <report output directory>
#
# By default incompatible changes are only reported. Set API_COMPAT_ENFORCE=true to fail on them.

set -euo pipefail

if [ "$#" -ne 2 ]; then
  echo "usage: $0 <new runelite-api jar> <report output directory>" >&2
  exit 2
fi

NEW_JAR="$1"
OUT_DIR="$2"
ENFORCE="${API_COMPAT_ENFORCE:-false}"

JAPICMP_VERSION='0.28.0'
JAPICMP_SHA256='4ec8f0396eaf6669bbbcb0418e17862ef29e81c0f174c5f59ecd11a887988f19'
JAPICMP_URL="https://repo1.maven.org/maven2/com/github/siom79/japicmp/japicmp/${JAPICMP_VERSION}/japicmp-${JAPICMP_VERSION}-jar-with-dependencies.jar"
API_REPO='https://repo.runelite.net/net/runelite/runelite-api'

CACHEDIR="$HOME/.cache/runelite"
mkdir -p "$CACHEDIR" "$OUT_DIR"

# japicmp, verified against a pinned checksum
JAPICMP_JAR="${CACHEDIR}/japicmp-${JAPICMP_VERSION}.jar"
if [ ! -f "${JAPICMP_JAR}" ] || ! echo "${JAPICMP_SHA256}  ${JAPICMP_JAR}" | sha256sum -c --status -; then
  curl -fsSL -o "${JAPICMP_JAR}" "${JAPICMP_URL}"
  echo "${JAPICMP_SHA256}  ${JAPICMP_JAR}" | sha256sum -c -
fi

# the baseline is the newest release strictly older than the version being built
CURRENT_VERSION="$(sed -n 's/^project.build.version=//p' "$(dirname "$0")/../gradle.properties")"
CURRENT_BASE="${CURRENT_VERSION%-SNAPSHOT}"
RELEASES="$(curl -fsSL "${API_REPO}/maven-metadata.xml" | grep -o '<version>[^<]*' | sed 's/<version>//' | grep -v -- '-SNAPSHOT$')"
BASELINE="$(printf '%s\n' "${CURRENT_BASE}" "${RELEASES}" | sort -uV | awk -v current="${CURRENT_BASE}" '$0 == current { print previous; exit } { previous = $0 }')"
if [ -z "${BASELINE}" ]; then
  echo "could not find a runelite-api release older than ${CURRENT_VERSION}" >&2
  exit 1
fi
echo "Comparing runelite-api ${CURRENT_VERSION} against release ${BASELINE}"

BASELINE_JAR="${CACHEDIR}/runelite-api-${BASELINE}.jar"
BASELINE_URL="${API_REPO}/${BASELINE}/runelite-api-${BASELINE}.jar"
curl -fsSL -o "${BASELINE_JAR}" "${BASELINE_URL}"
echo "$(curl -fsSL "${BASELINE_URL}.sha1" | cut -c1-40)  ${BASELINE_JAR}" | sha1sum -c -

JAPICMP=(java -jar "${JAPICMP_JAR}" --old "${BASELINE_JAR}" --new "${NEW_JAR}" --ignore-missing-classes)

# full report of every modification, for the uploaded artifact
"${JAPICMP[@]}" --only-modified --html-file "${OUT_DIR}/api-compat.html" > /dev/null
# every incompatible change in markdown, also for the artifact
"${JAPICMP[@]}" --only-incompatible --markdown > "${OUT_DIR}/api-compat-incompatible.md"

# japicmp exits non-zero when told to error on incompatibilities and finds some
incompatible=false
if ! "${JAPICMP[@]}" --only-incompatible --report-only-summary \
    --error-on-binary-incompatibility --error-on-source-incompatibility > /dev/null 2>&1; then
  incompatible=true
fi

if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### runelite-api compatibility: ${CURRENT_VERSION} vs ${BASELINE}"
    echo
    if [ "${incompatible}" = true ]; then
      echo "Incompatible changes found in these classes:"
      echo
      # japicmp's per-class overview table, with its reference-style links and badges turned into plain text
      awk '/^\| Status/ { table = 1 } table && /^\|/ { print; rows++ } table && !/^\|/ && rows > 0 { exit }' \
        "${OUT_DIR}/api-compat-incompatible.md" \
        | sed -e 's/!\[\([^]]*\)\]/\1/g' -e 's/\[\([^]]*\)\]/\1/g'
    else
      echo "No binary or source incompatible changes."
    fi
    echo
    echo "The full report is in the \`api-compat-report\` artifact."
  } >> "${GITHUB_STEP_SUMMARY}"
fi

if [ "${incompatible}" = true ]; then
  message="runelite-api has binary or source incompatible changes compared to ${BASELINE}; see ${OUT_DIR}/api-compat.html"
  if [ "${ENFORCE}" = true ]; then
    echo "::error::${message}"
    exit 1
  fi
  echo "::warning::${message}"
else
  echo "No incompatible changes compared to ${BASELINE}"
fi
