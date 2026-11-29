#!/bin/bash
# Gradle on the owner's PC (HANDOVER: JAVA_HOME 17, unix-domain tmpdir, Kotlin in-process), one build at a time.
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
cmd //c "$W\\gradlew.bat -p $W --no-parallel -Dorg.gradle.jvmargs=-Xmx3g -Pkotlin.compiler.execution.strategy=in-process -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/ $*" > "$log" 2>&1
echo "EXIT $?" >> "$log"
tail -25 "$log"
