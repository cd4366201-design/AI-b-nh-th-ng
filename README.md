# OmniAI for Android

OmniAI is a Vietnamese Android chat app foundation using Kotlin, Jetpack Compose, MVVM, and Room. It targets Android 8.0+ (`minSdk 26`) and packages only `arm64-v8a`.

## Included in this source

- Persistent conversations, message history, title search, and project folders.
- OpenAI Chat Completions-compatible online requests with configurable HTTPS endpoint/model.
- API key encryption using an AES/GCM key held in Android Keystore; the key is not embedded in source or build configuration.
- Light/dark theme, voice input through Android speech recognition, and speech output through Android TextToSpeech.
- Text/source-file import, PDF text extraction, and image OCR.
- Fenced code blocks with basic token coloring, copy, and save actions.
- Optional DuckDuckGo web search for a prompt, with up to five source citations in the answer; tap the globe icon or ask explicitly to search/find sources or request current/latest information.
- Image Studio: import, undo/redo, preserve original, rotate/flip, brightness, contrast, saturation, text, selected-area fill, selfie segmentation, preset beach background, photo color correction, PNG export.
- Video Studio: text-to-video or selected-image payload (first image sent as a data URI), 9:16/16:9/1:1, duration, subtitle, offline H.264 MP4 montage, configurable HTTPS API, provider pricing warning/confirmation, progress/cancel, preview, save and share.
- System instructions directing the online assistant to refuse malware, data theft, intrusion, and attack requests.

## Build

Install Android Studio with Android SDK Platform 35 and a JDK 17 toolchain. Open this directory in Android Studio and run the `assembleRelease` Gradle task. The release variant is configured to be signed with the local debug signing key so it can be installed for evaluation; replace that signing configuration with a private release keystore before distribution.

## Current limitations

- GitHub Actions builds release APKs with JDK 17 and Android SDK 35. Local build requires Android SDK 35 and JDK 17.
- Offline inference is not implemented: there is no llama.cpp JNI runtime and no GGUF model bundled. The app explicitly reports that offline mode is unavailable; the `gguf` packaging rule alone does not provide inference.
- The APK size requirement (100 MB+) is not met. No model or unrelated padding data is included.
- Device-level speech recognition depends on an installed Android speech service. Online requests require a user-provided key and a compatible API endpoint.
- Web searches send the query to DuckDuckGo and require network access; search is user-controlled with the globe button.
- Image editing uses local presets and selfie segmentation, not a general generative image model. Selected-area fill samples a neighboring pixel; it is not content-aware inpainting. Arbitrary natural-language edits are not supported.
- Offline video export creates H.264 MP4 montages from images with subtitles, without music or generated transitions. Online image-to-video requires an API that accepts an `image` data URI; request schema, pricing, generation progress, and availability are provider-dependent. AI storyboard generation and narration are not implemented.
- The APK signing setup is for local evaluation only, not a production release.

## Project layout

```text
app/src/main/AndroidManifest.xml
app/src/main/java/com/omniai/app/
  ChatViewModel.kt
  MainActivity.kt
  data/OmniDatabase.kt
  data/WebSearch.kt
  security/KeyVault.kt
  ui/OmniScreen.kt
```
