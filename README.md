# Disha Screen Translator

**Disha Labs · Real tools. Zero distractions.** · [العربية](README.ar.md)

![Android 10+](https://img.shields.io/badge/Android-10%2B-16875F) ![ARM64](https://img.shields.io/badge/ABI-arm64--v8a-23547A) ![Release candidate](https://img.shields.io/badge/1.0-release_candidate-825C19)

Read a page in another language without leaving it. Tap the floating bubble to translate the whole screen, or draw a box around a single paragraph. Results appear over the original text where they fit. Crowded pages open in a movable, scrollable panel.

**Zero ads · No mandatory subscription · Offline translation · Optional Gemini**

[GitHub Releases](https://github.com/Disha-Galal/disha.screen.translator-/releases) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [Test report](TESTING.md)

## Availability

Version 1.0 is available as source code. The APK awaits permanent signing and device validation. After publication, download the APK and matching checksum from Releases. Verify them before installing. Switching from a Debug build can require uninstalling it and losing local settings and packs.

| Build | Details |
|---|---|
| Android | Android 10+ (API 29), ARM64 only. Target SDK 35 |
| Primary target | Oppo A94 CPH2203, Android 13. Physical-device verification pending |
| Local Release APK | 22,800,497 bytes (21.74 MiB), unsigned. Downloaded packs use additional storage |
| Local validation | 16 logic tests and 4 Robolectric tests passed. Lint reported 0 errors and 17 warnings |
| Interface | English and Arabic, RTL, dark theme |

## First translation

1. Open **Language packs** online and download the languages you need. English is bundled. Arabic is the default target. Remove unused packs from the same screen.
2. Choose **Fast** or leave **Auto** at its default. After download, local translation requires no login or API key.
3. Start the service. Allow display over apps, notifications and Android screen sharing. Select the entire display if prompted. Return to the source app.
4. Tap the bubble for the selected mode. Hold for tools, drag to reposition, or hide and restore it from the notification. Stop sharing from Android, the notification or Emergency stop.

| Mode | How it works |
|---|---|
| Full screen | Translate visible Latin-script blocks on demand |
| Region | Draw a rectangle. Only its cropped image goes to local OCR |
| Selected text | Select text and choose Translate with Disha in supporting apps, or paste manually. No capture session needed |

**OCR and translation differ.** The bundled Latin recognizer reads English, French, Spanish, Portuguese, German, Italian and other supported Latin scripts. It does not read Arabic script. Translate Arabic as selected or pasted text or choose it as a target. Offline choices follow [ML Kit’s translation language list](https://developers.google.com/ml-kit/language/translation/translation-language-support). Set the source manually for short or ambiguous text.

## Optional Gemini

Smart mode and Auto with advanced context send text to Google, including any sensitive content in the selection. Screenshots stay on device. Use your own [AI Studio key](https://aistudio.google.com/apikey) from a project **without billing**. Check [free-tier availability](https://ai.google.dev/gemini-api/docs/pricing) for your region and model. Disha does not enable billing or verify the project’s billing status.

In Gemini API settings enter your key, confirm the model (default `gemini-3.1-flash-lite`) and optionally set a daily ceiling. Save & test uses one request. Missing keys, network errors or incomplete replies trigger local fallback when packs are available. Google may use free-tier inputs to improve products.

## Permissions and limits

- Overlay permission displays the bubble and results. The foreground service and MediaProjection provide an authorized sharing session. Notifications expose Show and Stop controls.
- Internet and network state support language packs and optional online translation. No camera, microphone, storage or accessibility access is requested.
- Android may show a sharing indicator while idle. The capture surface is detached between requests. OCR runs on demand. No battery or speed benchmarks are claimed.
- Protected content can appear blank. Rotation cancels a pending capture. Retry after rotating. Complex columns can read out of order.

## Build and ownership

With JDK 17, Android SDK 35 and Build Tools 35.0.0, run `./gradlew clean testReleaseUnitTest lintRelease assembleRelease`. The output `app/build/outputs/apk/release/app-release-unsigned.apk` requires signing. See [release procedure](SECURITY.md) and [third-party notices](THIRD_PARTY_NOTICES.md).

© 2026 [Moustafa Mohamed Galal](AUTHORS.md), Founder & Developer · Disha Labs. All rights reserved. The [Source Available License](LICENSE) permits personal, noncommercial use. Commercial exploitation requires written permission.
