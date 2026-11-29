#!/bin/bash
# Gradle on the owner's PC (16 cores, 32 GB: the owner, 29 November 2026, "use every single processor"): JDK 17, the
# unix-domain tmpdir (HANDOVER section 20), the Kotlin compiler in-process, the real Python first on PATH, parallel
# projects, 8 test classes at once (-PtestForks; TEST_FORKS=n to change), one build at a time (a lock folder in
# C:\Users\Public).
# Usage: tools/pc/gradle.sh <worktree name under .claude/worktrees> <log file> <gradle tasks and flags...>
wt=$1; log=$2; shift 2
export PATH="/c/Users/SultanAlmarri/AppData/Local/Programs/Python/py312-embed:$PATH"
export JAVA_HOME='C:\Users\SultanAlmarri\.jdks\temurin-17'
export JAVA_TOOL_OPTIONS='-Djdk.net.unixdomain.tmpdir=C:\Users\Public'
W="C:\\Users\\SultanAlmarri\\ProjectMinhad\\Noor\\.claude\\worktrees\\$wt"
cd "/c/Users/SultanAlmarri/ProjectMinhad/Noor/.claude/worktrees/$wt" || exit 2
LOCK=/c/Users/Public/noor-gradle.lock
until mkdir "$LOCK" 2>/dev/null; do sleep 5; done
trap 'rmdir "$LOCK"' EXIT
cmd //c "$W\\gradlew.bat -p $W --parallel --max-workers=14 -Dorg.gradle.jvmargs=-Xmx8g -Pkotlin.compiler.execution.strategy=in-process -PtestForks=${TEST_FORKS:-8} -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/ $*" > "$log" 2>&1
echo "EXIT $?" >> "$log"
tail -25 "$log"
