#!/usr/bin/env bash
# Generates the Arduino code (.ino) of ArduinoML programs, written with either DSL.
#
# Usage (from anywhere):
#   scenarios/generate.sh [--build] [file ...]
#
#   --build   builds the kernel and both DSLs first (needed after any change in their code)
#   file      .arduinoml (external DSL) or .groovy (internal DSL) files to generate.
#             Without files, every program found is generated:
#               externals/antlr/src/main/resources/*.arduinoml
#               embeddeds/groovy/GroovuinoML/scripts/*.groovy
#
# Each .ino is written in a folder of the same name, as required by the Arduino IDE:
#   scenarios/external/<name>/<name>.ino   for <name>.arduinoml
#   scenarios/internal/<name>/<name>.ino   for <name>.groovy
#
# A program that does not compile is reported, no .ino is written for it, and the others are still generated.
# The exit code is 1 if at least one program failed.

set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$ROOT/scenarios"
ANTLR="$ROOT/externals/antlr"
GROOVY="$ROOT/embeddeds/groovy/GroovuinoML"
GROOVY_JAR="$GROOVY/target/dsl-groovy-1.0-jar-with-dependencies.jar"

if [[ "${1:-}" == "--build" ]]; then
  shift
  (cd "$ROOT" && mvn -B -q -ntp install -DskipTests -pl kernels/jvm,externals/antlr -am) || exit 1
  (cd "$GROOVY" && mvn -B -q -ntp compile assembly:single) || exit 1
fi

files=()
if [[ $# -gt 0 ]]; then
  for file in "$@"; do
    files+=("$(cd "$(dirname "$file")" && pwd)/$(basename "$file")")   # absolute path
  done
else
  shopt -s nullglob
  files=("$ANTLR"/src/main/resources/*.arduinoml "$GROOVY"/scripts/*.groovy)
fi

if [[ ${#files[@]} -eq 0 ]]; then
  echo "No .arduinoml or .groovy file to generate." >&2
  exit 1
fi

generated=0
failed=()
log="$(mktemp)"
trap 'rm -f "$log" "$log.ino"' EXIT

for file in "${files[@]}"; do
  if [[ ! -f "$file" ]]; then
    echo "ERROR   $file: file not found" >&2
    failed+=("$file")
    continue
  fi

  name="$(basename "$file")"
  case "$name" in
    *.arduinoml)
      name="${name%.arduinoml}"; kind="external"
      (cd "$ANTLR" && mvn -q exec:java -Dexec.args="$file") > "$log.ino" 2> "$log" ;;
    *.groovy)
      name="${name%.groovy}"; kind="internal"
      java -jar "$GROOVY_JAR" "$file" > "$log.ino" 2> "$log" ;;
    *)
      echo "SKIPPED $file: not a .arduinoml or .groovy file" >&2
      continue ;;
  esac
  status=$?

  # a failed run, or one that printed no Arduino code, does not produce any .ino
  if [[ $status -ne 0 ]] || ! grep -q "void loop()" "$log.ino"; then
    echo "ERROR   ${file#"$ROOT"/}" >&2
    # the reason: Groovy writes it on stderr, Maven (ANTLR) on stdout inside its "[ERROR] Failed to execute goal" line
    cat "$log" "$log.ino" | sed 's/\x1b\[[0-9;]*m//g' \
      | sed -n 's/.*executing the Java class\. \(.*\) -> \[Help 1\].*/\1/p; /^\[ERROR\]/d; /Exception\|^Caused by/p' \
      | head -3 | sed 's/^/        /' >&2
    failed+=("$file")
    continue
  fi

  mkdir -p "$OUT/$kind/$name"
  mv "$log.ino" "$OUT/$kind/$name/$name.ino"
  echo "OK      ${file#"$ROOT"/}  ->  scenarios/$kind/$name/$name.ino"
  generated=$((generated + 1))
done

echo
echo "$generated generated, ${#failed[@]} failed."
[[ ${#failed[@]} -eq 0 ]]
