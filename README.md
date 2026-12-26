# Immich Swipe

![GitHub release (latest by date)](https://img.shields.io/github/v/release/markvoronin354/immich-swipe-android)
![GitHub License](https://img.shields.io/github/license/markvoronin354/immich-swipe-android)
![Kotlin](https://img.shields.io/badge/language-Kotlin-purple)
![Android](https://img.shields.io/badge/platform-Android-green)

[Version française disponible ici](README.fr.md) | [Privacy Policy](PRIVACY_POLICY.md)

Immich Swipe is an open-source Android application designed to make sorting your photos and videos hosted on your [Immich](https://immich.app/) server easy and fun.

This project is a fork based on the original project at [Minos2020/immich-swipe-android](https://github.com/Minos2020/immich-swipe-android). I created this fork to act as a rough draft for new ideas and features that I would love to see added in the future.

> **Disclaimer**: This is an independent project and is not affiliated in any way with the official Immich project.

## 📸 Overview

|                                         Home Screen                                          |                                    Sorting Stack                                     |                                       Review Mode                                        |
|:--------------------------------------------------------------------------------------------:|:------------------------------------------------------------------------------------:|:----------------------------------------------------------------------------------------:|
| <img src="metadata/en-US/images/phoneScreenshots/05_Light_home_screen.png" width="200"> | <img src="metadata/en-US/images/phoneScreenshots/02_Light_swipe_screen.png" width="200"> | <img src="metadata/en-US/images/phoneScreenshots/04_Light_review_screen.png" width="200"> |
|                                     *Browse your albums*                                     |                                  *Swipe to decide*                                   |                                 *Check before deleting*                                  |

## ✨ Features

- **🚀 Fast Sorting Stack**: Swipe right to keep and left to delete by default, and choose what each of the four directions does (Keep, Delete, Archive, Favorite, Lock). Archive, Favorite, Lock and Add to Album are also on the toolbar. Sorted assets disappear from the timeline in real-time.
- **👯 Duplicates Finder & Cleanup**: Discover and resolve duplicate photo clusters with side-by-side comparison, zoom preview, video playback, and format detail analysis.
- **📁 Smart Collections**: Access special groups such as **All photos & videos**, **Not in an album**, and **Duplicates**.
- **📊 Usage Statistics**: Visualize your progress with statistics and decision breakdowns.
- **🛡️ Advanced Review Mode**: Inspect all decisions (Delete, Keep, Archive, Favorite, Lock) and see estimated reclaimed space before syncing with Immich.
- **⚙️ Customizable Actions & Interactions**: Configure action buttons, swipe gestures, vibration feedback, auto-advance, and video autoplay.
- **🔄 Multi-Account Support**: Switch between multiple Immich user accounts seamlessly with account-specific local progress.
- **🗃️ Database & Cache Management**: Export, import, or clear your local database (JSON format) and manage image/video caches.
- **🚦 Connection Diagnostics**: Real-time connection status indicator, HTTP/IP support, servers behind a private certificate authority (install its CA in Android's settings) or a proxy that needs custom request headers, and in-app log viewer.
- **🎨 Modern Interface**: Built with Jetpack Compose and Material Design 3, with English, French, and Spanish language support.

## 🔀 What's different from the original

This fork has diverged a lot from [Minos2020/immich-swipe-android](https://github.com/Minos2020/immich-swipe-android) since it branched off in August 2026. The main differences:

**Swiping & sorting**
- Choose what each swipe direction does (Keep, Delete, Archive, Favorite, Lock, Add to Album), plus a drag-to-album strip, in their own settings sub menu.
- Add-to-album picker with recently used albums first, new album creation, and Archive/Lock shortcuts. It ticks the albums a photo is already in, tapping one removes the photo from it, and the picker stays open until you tap Done, so you can change several albums at once.
- Star ratings, editable descriptions, camera info, and the albums an asset belongs to in the metadata panel.
- People management from the metadata panel, or from an optional card button you can place and hide like the other card buttons: see the faces Immich found on a photo, give a face to a person (or a new one), rename people, draw a face Immich missed, or remove a wrong one.
- Live/motion photos and GIFs.
- Full-resolution viewing, pinch-to-zoom up to 10x, and a restyled fullscreen viewer.
- Reorderable toolbar with a live preview, configurable double-tap action.

**Duplicates**
- AI-powered "Best Shot" analyzer, batch keep/delete all, multi-select, an "undecided only" filter, and pinch-to-peek.
- Redesigned screen and fullscreen preview with next/previous navigation.

**Accounts & connectivity**
- Switch between saved accounts from the profile popup instead of signing out and back in.
- API keys are encrypted with the Android Keystore.
- Per-account custom request headers, support for user-installed certificate authorities, and retry with exponential backoff.
- Clear messages naming the API key permissions that are missing, and a warning when the server is too old to save rotations.
- Server storage usage, an "Include external archives" toggle, and a choice between web or app for "Open in Immich".

**Design**
- Material 3 Expressive throughout: motion scheme, morphing loading indicators, shared-element transitions, and edge-to-edge.
- Color palette picker with a custom palette editor.
- Optional neumorphic app style with soft raised and pressed surfaces, in light and dark.
- Optional glass app style with frosted panes that take on the colors of the photo behind them, in light and dark, with five backgrounds (Glow, Aurora, Dunes, Bokeh and Snow) or a photo of your own.

**Extras**
- First-run tutorial, cleanup reminder notifications, toggleable asset timeline, and shipped baseline profiles.

**Removed**
- **SKIP.** The original could set a photo aside via a "SKIP" album created on your Immich server. It added a lot of sync complexity and kept hard photos in the pile instead of shrinking it, so it was removed.
- The default card display mode setting.

## ⚙️ Configuration & API Key Permissions

1. Enter your Immich server URL or IP address with port (e.g., `https://immich.your-domain.com` or `http://10.0.0.10:2283`).
2. Enter your Immich API Key ([create one in Immich under User Settings > API Keys](https://my.immich.app/user-settings?isOpen=api-keys)).
3. Select an album or virtual collection and start sorting!

### 🔐 API Key Permissions

To ensure proper functionality while adhering to the **Principle of Least Privilege**, configure your API key with the following permissions on your Immich server:

- `asset.read`
- `asset.statistics`
- `asset.download`
- `asset.update`
- `asset.edit.create`
- `asset.delete`
- `asset.view`
- `album.read`
- `album.update`
- `albumAsset.create`
- `duplicate.read`
- `user.read`
- `userProfileImage.read`
- `album.create`

Optional permissions, needed only for the feature named:

- `album.delete`: deleting albums from the home screen.
- `albumAsset.delete`: removing a photo from an album in the add-to-album picker.
- People management (metadata panel > People): `face.read`, `face.create`, `face.update`, `face.delete`, `person.read`, `person.create` and `person.update`. Viewing the faces alone needs only `face.read` and `person.read`.

## 📦 Installation

|                                                                                                                       **Orion Store**                                                                                                                        |   **Direct Download**   |     **Play Store**     |
|:----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------:|:-------------------------:|:----------------------:|
| [<img src="https://github.com/RookieEnough/Orion-Store/blob/main/assets/orion-badge.png?raw=true"  alt="Get it on Orion Store" height="50">](https://rookieenough.github.io/Orion-Data/redirect.html?id=immich-swipe-android) | [<img src="https://img.shields.io/badge/Direct%20Download-APK-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download the latest APK" height="50">](https://github.com/markvoronin354/immich-swipe-android/releases) | [<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="75">](https://play.google.com/store/apps/details?id=com.markvoronin.immichswipe) |

## 🛠️ Build

If you want to compile the application yourself:

- **JDK 17** or higher required.
- **Android Studio** (Ladybug version or newer recommended).
- Clone the repository and import the project into Android Studio.
- Sync Gradle.
- Run `./gradlew assembleDebug` to generate a debug APK.
- Add `-PabiSplits=true` to a release build to get one small APK per CPU type (plus a universal one). Split APKs use scaled version codes (base x 10 plus an ABI offset), so do not mix them with F-Droid or Play builds.

## 📄 License

This project is licensed under the GNU GPL v3. See the [LICENSE](LICENSE) file for more details.

## ⚖️ Disclaimer

While this project is developed with care and tested regularly, I cannot guarantee absolute data safety. By using Immich Swipe, you acknowledge that the author shall not be held liable for any data loss or accidental deletion of media.

Please keep in mind:
- **Trash Safety**: Immich Swipe never permanently deletes files or empties the trash on your Immich server. Deleted items are sent to Immich Trash and remain recoverable through the official Immich web/app interface during your server's trash retention period.
- **Principle of Least Privilege**: To minimize risks, configure your API key with only the strictly required permissions listed in [Configuration & API Key Permissions](#%EF%B8%8F-configuration--api-key-permissions).
