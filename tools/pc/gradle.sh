#!/bin/bash
# Gradle on the owner's PC (16 cores, 32 GB: the owner, 29 November 2026, "use every single processor"): JDK 17, the
# unix-domain tmpdir (HANDOVER section 20), the Kotlin compiler in-process, the real Python first on PATH, parallel
# projects, test classes several at once (-PtestForks; TEST_FORKS=n to change), and at most TWO builds at a time across
# worktrees (lock folders C:\Users\Public\noor-gradle.lock and noor-gradle.lock2; helpers work in parallel).
# Usage: tools/pc/gradle.sh <worktree name under .claude/worktrees> <log file> <gradle tasks and flags...>
wt=$1; log=$2; shift 2
export PATH="/c/Users/SultanAlmarri/AppData/Local/Programs/Python/py312-embed:$PATH"
export JAVA_HOME='C:\Users\SultanAlmarri\.jdks\temurin-17'
export JAVA_TOOL_OPTIONS='-Djdk.net.unixdomain.tmpdir=C:\Users\Public'
W="C:\\Users\\SultanAlmarri\\ProjectMinhad\\Noor\\.claude\\worktrees\\$wt"
cd "/c/Users/SultanAlmarri/ProjectMinhad/Noor/.claude/worktrees/$wt" || exit 2
LOCK=""
until [ -n "$LOCK" ]; do
  for l in /c/Users/Public/noor-gradle.lock /c/Users/Public/noor-gradle.lock2; do
    if mkdir "$l" 2>/dev/null; then LOCK=$l; break; fi
  done
  [ -n "$LOCK" ] || sleep 5
done
trap 'rmdir "$LOCK"' EXIT
cmd //c "$W\\gradlew.bat -p $W --parallel --max-workers=8 -Dorg.gradle.jvmargs=-Xmx6g -Pkotlin.compiler.execution.strategy=in-process -PtestForks=${TEST_FORKS:-6} -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/ $*" > "$log" 2>&1
echo "EXIT $?" >> "$log"
tail -25 "$log"
