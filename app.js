// Fills downloads and notes from the latest GitHub release; the plain links stay if this fails
(async () => {
  const response = await fetch('https://api.github.com/repos/xzvince2/Zenith-Launcher/releases/latest');
  if (!response.ok) return;
  const release = await response.json();
  document.getElementById('version').textContent = release.tag_name;
  const names = [
    ['arm64-v8a', 'arm64-v8a', 'Most phones'],
    ['universal', null, 'Works everywhere'],
    ['armeabi-v7a', 'armeabi-v7a', 'Older phones'],
    ['x86_64', 'x86_64', 'Emulators, Chromebooks'],
    ['x86', 'x86', 'Old emulators']
  ];
  const apks = release.assets.filter(a => a.name.endsWith('.apk'));
  const items = names.flatMap(([label, suffix, hint]) => {
    const apk = apks.find(a => suffix ? a.name.endsWith(`-${suffix}.apk`)
        : !/-(arm64-v8a|armeabi-v7a|x86_64|x86)\.apk$/.test(a.name));
    if (!apk) return [];
    const link = document.createElement('a');
    link.className = 'item';
    link.href = apk.browser_download_url;
    link.textContent = label;
    const info = document.createElement('span');
    info.textContent = `${hint} · ${Math.round(apk.size / 1048576)} MB`;
    link.append(info);
    if (label === 'arm64-v8a') document.getElementById('main-download').href = apk.browser_download_url;
    return [link];
  });
  if (items.length) document.getElementById('assets').replaceChildren(...items);
  if (release.body) {
    // Shown as plain text, with the Markdown marks tidied
    document.getElementById('notes').textContent = release.body
        .replace(/\r/g, '').replace(/^#+\s*/gm, '').replace(/\*\*|`/g, '').replace(/^(\s*)[-*] /gm, '$1• ').trim();
  }
})().catch(() => {});
