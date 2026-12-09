#!/bin/bash
# Gradle on the owner's PC (16 cores, 32 GB: the owner, 29 November 2026, "use every single processor"): JDK 17, the
# unix-domain tmpdir (HANDOVER section 20), the Kotlin compiler in-process, the real Python first on PATH, parallel
# projects, test classes several at once (-PtestForks, 12 by default since 9 December 2026: the owner, "use it 100%
# ... I don't mind it lagging"; TEST_FORKS=n and MAX_WORKERS=n to change), and at most TWO builds at a time across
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
  for l in /c/Users/Public/noor-gradle.lock /c/Users/Public/noor-gradle.lock2 /c/Users/Public/noor-gradle.lock3; do
    if mkdir "$l" 2>/dev/null; then LOCK=$l; break; fi
  done
  [ -n "$LOCK" ] || sleep 5
done
trap 'rmdir "$LOCK"' EXIT
# (Round 11, the owner, 9 December 2026: "learn from your mistakes") Leftovers of a cancelled run: a test process kept a
# core busy for 27 minutes after its build was stopped, and a stopped release build kept classes.dex locked. When no
# other build holds the other slot, no test process belongs to a live build: stop them, and any daemon left busy.
# (Round 12: a third slot, noor-gradle.lock3. Two builds left the CPU at 55-65% while both compiled, which uses few
# cores, and the RAM had room.)
OTHERS=0; for l in /c/Users/Public/noor-gradle.lock /c/Users/Public/noor-gradle.lock2 /c/Users/Public/noor-gradle.lock3; do [ "$l" != "$LOCK" ] && [ -d "$l" ] && OTHERS=1; done
if [ "$OTHERS" = 0 ]; then
  powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -match 'Gradle Test Executor|GradleWorkerMain' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'stopped leftover ' + \$_.ProcessId }"
fi
cmd //c "$W\\gradlew.bat -p $W --parallel --max-workers=${MAX_WORKERS:-16} -Dorg.gradle.jvmargs=-Xmx8g -Pkotlin.compiler.execution.strategy=in-process -PtestForks=${TEST_FORKS:-12} -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/ $*" > "$log" 2>&1
echo "EXIT $?" >> "$log"
tail -25 "$log"
