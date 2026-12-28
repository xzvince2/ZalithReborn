#!/usr/bin/env bash
# Renames com.movtery.* to com.xvince.* (app package becomes com.xvince.zenith) and the launcher
# name to Zenith. net.kdt and org.lwjgl stay: native code and the game depend on them.
# Run once from the repository root. Copyright headers and credits are left alone.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

# 1. References, in all three spellings. The launcher package goes first, then anything else under movtery
git grep -lIE 'com[._/]movtery' -- . ':!tools/rename.sh' | xargs sed -i -E \
    -e 's#com([./])movtery([./])zalithlauncher#com\1xvince\2zenith#g' \
    -e 's#com_movtery_zalithlauncher#com_xvince_zenith#g' \
    -e 's#com([._/])movtery([._/])#com\1xvince\2#g'

# 2. Source folders (java, aidl, tests)
find . -depth -type d -path '*/com/movtery' -not -path './.git/*' | while read -r old; do
    new="${old%movtery}xvince"
    mkdir -p "$new"
    for entry in "$old"/*; do
        name="$(basename "$entry")"
        [ "$name" = zalithlauncher ] && name=zenith
        git mv "$entry" "$new/$name"
    done
    rmdir "$old"
done

# 3. Names people see, and the APK file name the updater looks for
sed -i 's/^launcher_name=.*/launcher_name=ZenithLauncher/; s/^launcher_app_name=.*/launcher_app_name=Zenith Launcher/' ZalithLauncher/gradle.properties
sed -i 's/"ZalithLauncher-\$version/"ZenithLauncher-$version/g' \
    "$(git grep -l '"ZalithLauncher-\$version' -- '*UpdateUtils.kt')"
sed -i 's#/ZalithLauncher")#/ZenithLauncher")#; s#"Movies/ZalithLauncher/#"Movies/ZenithLauncher/#' \
    "$(git grep -l 'Movies/ZalithLauncher' -- '*ScreenRecorder.kt')"
sed -i 's/"ZalithCrashReport"/"ZenithCrashReport"/' ZalithLauncher/src/main/java/net/kdt/pojavlaunch/PojavApplication.java
sed -i 's/rootProject.name = "Zalith Launcher"/rootProject.name = "Zenith Launcher"/' settings.gradle.kts

echo "Left with the old package name:"
git grep -nIE 'com[._/]movtery' -- . ':!tools/rename.sh' || echo "  nothing"
