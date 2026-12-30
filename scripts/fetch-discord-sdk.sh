#!/usr/bin/env bash
# Discord's SDK terms don't allow redistributing it, so it isn't in the repository.
# It is attached to a draft release tagged build-deps, which only a token with write access can read.
set -euo pipefail
repo="$GITHUB_REPOSITORY"
id=$(gh api "repos/$repo/releases?per_page=100" --jq '[.[]|select(.draft and .tag_name=="build-deps")|.assets[]|select(.name=="discord_partner_sdk.aar")][0].id // empty' || true)
if [ -z "$id" ]; then
  echo "::warning::Discord SDK not found, building without Discord activity"
  exit 1
fi
aar=ZalithLauncher/libs/discord_partner_sdk.aar
gh api -H "Accept: application/octet-stream" "repos/$repo/releases/assets/$id" > "$aar"
tmp=$(mktemp -d)
unzip -q "$aar" -d "$tmp"
out=ZalithLauncher/src/main/jni/discord
mkdir -p "$out"
cp -r "$tmp/jni" "$out/libs"
cp -r "$tmp/prefab/modules/discord_partner_sdk/include" "$out/include"
