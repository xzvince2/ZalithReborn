<div align="center">
    <img width="256" src="ZalithLauncher/src/main/res/drawable/app_name_title.png">

# Zenith Launcher

[![Latest release](https://img.shields.io/github/v/release/xzvince2/Zenith-Launcher)](https://github.com/xzvince2/Zenith-Launcher/releases/latest)
![Downloads](https://img.shields.io/github/downloads/xzvince2/Zenith-Launcher/total)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

</div>

A Minecraft: Java Edition launcher for Android. Zenith (formerly ZalithReborn) continues the archived [Zalith Launcher](https://github.com/ZalithLauncher/ZalithLauncher), which is based on [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher).

**[Download](https://github.com/xzvince2/Zenith-Launcher/releases/latest)** · [Website](https://xzvince2.github.io/Zenith-Launcher/) · [Discord](https://discord.gg/hXsPqgtBkz) · [TikTok](https://www.tiktok.com/@z.hanzz45)

Android 8.0 or newer. Most phones need the `arm64-v8a` APK.

## Features

- Newer Minecraft versions, including 26.x (SDL3)
- Frame generation (experimental): LSFG with your own `Lossless.dll`, or Win-FG on Vulkan renderers
- Backup and restore
- Material 3 Expressive UI with color themes and adjustable UI size
- Kopper Zink and MobileGL renderers, custom GPU drivers, force OpenGL/Vulkan
- Cleanroom loader, loader/version changes per instance, modpack export
- Quick download for mods, resource packs and shaders
- Multiplayer rooms through Terracotta
- Built-in screen recorder with audio
- Custom resolution, control opacity, ZalithLauncher 2 control layout import
- Per-instance memory, log upload to mclo.gs
- In-app updates

## Screenshots

| Light | Dark |
|---|---|
| ![Light](.github/images/home_light.jpg) | ![Dark](.github/images/home_dark.jpg) |
| **In game** | |
| ![In game](.github/images/game.jpg) | |

## License

Open source under the [GPL v3 license](LICENSE). Not affiliated with Mojang or Microsoft.

<h2 align="center">Special Thanks</h2>

This project uses several useful code libraries. Special thanks to them!

#### Code Libraries Used by PojavLauncher

>- [Boardwalk](https://github.com/zhuowei/Boardwalk) (JVM Launcher): Unknown license / [Apache License 2.0](https://github.com/zhuowei/Boardwalk/blob/master/LICENSE) or GNU GPLv2.
>- Android Support Library: [Apache License 2.0](https://android.googlesource.com/platform/prebuilts/maven_repo/android/+/master/NOTICE.txt).
>- [GL4ES](https://github.com/PojavLauncherTeam/gl4es): [MIT License](https://github.com/ptitSeb/gl4es/blob/master/LICENSE).
>- [OpenJDK](https://github.com/PojavLauncherTeam/openjdk-multiarch-jdk8u): [GNU GPLv2 License](https://openjdk.java.net/legal/gplv2+ce.html).
>- [LWJGL3](https://github.com/PojavLauncherTeam/lwjgl3): [BSD-3 License](https://github.com/LWJGL/lwjgl3/blob/master/LICENSE.md).
>- [LWJGLX](https://github.com/PojavLauncherTeam/lwjglx) (LWJGL2 API compatibility layer for LWJGL3): Unknown license.
>- [Mesa 3D Graphics Library](https://gitlab.freedesktop.org/mesa/mesa): [MIT License](https://docs.mesa3d.org/license.html).
>- [pro-grade](https://github.com/pro-grade/pro-grade) (Java Sandbox Security Manager): [Apache License 2.0](https://github.com/pro-grade/pro-grade/blob/master/LICENSE.txt).
>- [bhook](https://github.com/bytedance/bhook) (For exit code capture): [MIT License](https://github.com/bytedance/bhook/blob/main/LICENSE).
>- [libepoxy](https://github.com/anholt/libepoxy): [MIT License](https://github.com/anholt/libepoxy/blob/master/COPYING).
>- [virglrenderer](https://github.com/PojavLauncherTeam/virglrenderer): [MIT License](https://gitlab.freedesktop.org/virgl/virglrenderer/-/blob/master/COPYING).

#### Additional Code Libraries Used by Zalith Launcher

>- [HMCL](https://github.com/HMCL-dev/HMCL) (uses some source code): [GPL-3.0 License](https://github.com/HMCL-dev/HMCL/blob/main/LICENSE)
>- [CommonMark](https://github.com/thephpleague/commonmark) (for rendering Markdown text): [BSD-3-Clause License](https://github.com/thephpleague/commonmark/blob/2.5/LICENSE)
>- [AndroidViewAnimations](https://github.com/daimajia/AndroidViewAnimations) (uses part of the animation source code): [MIT License](https://github.com/daimajia/AndroidViewAnimations/blob/master/License)
>- [TapTargetView](https://github.com/KeepSafe/TapTargetView) (for creating onboarding guides): [Apache License 2.0](https://github.com/KeepSafe/TapTargetView/blob/master/LICENSE)

#### Additional Code Libraries Used by Zenith Launcher

>- [Bloodframe](bloodframe) (LSFG frame generation)
>- [Win-FG](https://github.com/The412Banner/win-fg) (Vulkan frame generation): MIT License
>- [NG-GL4ES](https://github.com/BZLZHH/NG-GL4ES) (Krypton Wrapper renderer): MIT License
>- [Discord Social SDK](https://discord.com/developers/docs/discord-social-sdk) (Discord activity): proprietary, not part of this repository
>- [SimpleFPEWrapper](https://github.com/MobileGL-Dev/SimpleFPEWrapper) (SFPEW layer, from ZalithLauncher 2): LGPL-3.0
>- [Terracotta](https://github.com/burningtnt/Terracotta) (multiplayer rooms)
