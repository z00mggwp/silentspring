#!/usr/bin/env bash
# Runs real Spring programs that measure which annotations worked, and compares that with what silentspring says.
set -euo pipefail
cd "$(dirname "$0")"
spring=${1:-3.5.8}
tool="java -jar ../target/silentspring.jar"
bad=0
same() {
  if diff "$2" "$3" > out/diff.txt; then echo "ok     $1: $(wc -l < "$2") silent, and all of them found"
  else echo "FAILED $1 (< is measured, > is what silentspring says)"; cat out/diff.txt; bad=1; fi
}
mkdir -p out
for one in app off; do
  ( cd $one; sed -i "s|\(starter-parent</artifactId><version>\)[^<]*|\1$spring|" pom.xml; mvn -q -B package -DskipTests )
done
java -jar app/target/truth.jar > out/app.txt
java -jar off/target/truth.jar > out/off.txt
grep -h '^TRUTH' out/app.txt out/off.txt
awk '/^TRUTH.*silent$/ {print $2}' out/app.txt | sort > out/app.silent
awk '/^TRUTH.*silent$/ {print $2}' out/off.txt | sort > out/off.silent
for from in app/target/classes app/target/truth.jar; do
  $tool $from > out/said.txt || true
  sed -n 's/^  \([a-zA-Z]*\)() .*/\1/p' out/said.txt | sort -u > out/said
  same "$from" out/app.silent out/said
done
cat out/said.txt
$tool off/target/truth.jar > out/said.txt || true
sed -n 's/^  @\([a-zA-Z]*\) is missing$/\1/p' out/said.txt | sort > out/said
same off out/off.silent out/said
cat out/said.txt
exit $bad
