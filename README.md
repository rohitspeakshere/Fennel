# Fennel

Record a thought through your Bluetooth earbuds or put your Android phone on the table to capture a conversation. Fennel saves the audio and turns it into editable English text on your phone. No account, server or subscription.

**Early Android prototype · Android 12 or newer · MIT**  
Designed for Nothing Ear (open). Physical headset testing is still pending. This is an independent community project with no affiliation to Nothing.

<p>
  <img src="docs/voice.png" width="245" alt="Voice note screen with the Bluetooth earbud microphone selected">
  <img src="docs/meeting.png" width="245" alt="Meeting screen with the phone microphone selected">
  <img src="docs/detail.png" width="245" alt="Voice note transcript and playback controls">
</p>

*Android views rendered in a simulated phone layout with sample notes.*

## Your first note

1. Pair Ear (open) in Android Bluetooth settings. Keep **Phone calls** enabled for the headset so Android can use its microphone.
2. Open Fennel and tap **Record voice note**. Allow Microphone and Nearby devices. Allow notifications if you want to stop from the lock screen.
3. Wait for **Recording** and check that the input looks right. Say a short sentence, then tap **Stop and save**. The first transcription takes extra time to unpack the offline model.
4. Open the newest item in **Saved notes**, or tap the magnifying glass to search by transcript or note type. Play the audio, correct the text with **Edit**, or share a copy. Check names, numbers and deadlines.

For a group, switch to **Meeting** and place the phone near the centre of the table. Ask everyone for permission to record and transcribe. The phone microphone is used even with earbuds connected. Start a short trial before the real meeting. Recordings stop after three hours, when storage is low, or if the selected input changes.

**Privacy.** The app has no internet permission. It keeps unencrypted WAV and text files in app-private storage and excludes them from Android backup. Uninstalling clears local notes. Save copies before uninstalling. An app you share with may upload data. Deleting a note here does not remove those copies.

## What works on each device?

| Device | Intended input | What needs testing |
|---|---|---|
| [Ear (open)](https://checkout.nothing.tech/products/ear-open) | Bluetooth headset mic | Primary target. Check real routing, disconnects and screen-off capture. |
| [Ear (3)](https://support.nothing.tech/hc/en-us/articles/38937982288913-What-can-the-TALK-button-on-the-Ear-3-charging-case-be-used-for) | Bluetooth headset mic | Test the case TALK button separately. Fennel cannot select or identify Super Mic directly. |
| [Ear](https://checkout-us.nothing.tech/products/ear), [Ear (a)](https://checkout.nothing.tech/products/ear-a), [Ear (2)](https://checkout-eu.nothing.tech/products/ear-2), [Ear (stick)](https://checkout-us.nothing.tech/products/ear-stick) and other headsets | Bluetooth hands-free input if Android exposes it | Test each phone, Android version and firmware combination. Music playback alone does not prove microphone support. |
| Android phone | Built-in mic for meetings | Compare two speakers and listen for clipping or missing words. |

The phone must remain in range. Fennel does not turn a charging case into a standalone recorder. Start from the app. The [Ear (open) double pinch and hold](https://support.nothing.tech/hc/en-us/articles/28228830807825-How-do-I-activate-the-Voice-Assistant-on-Ear-open) can invoke the system assistant in Nothing X. Fennel does not take over that gesture. There is no capture of both sides of cellular calls, Meet or Zoom, speaker identification or automatic summary.

## Using Essential

[Essential](https://play.google.com/store/apps/details?id=com.nothing.napkin) and [Essential Space](https://play.google.com/store/apps/details?id=com.nothing.ntessentialspace) are separate apps. Nothing [lists audio import](https://nothing.tech/compare-essential-plans) for Essential. Whether the Android app accepts WAV files or lets you import without first pairing Ear (note) is unverified.

Try **Share → Save WAV** with a harmless test sentence. In Essential, look for file import and select the saved copy. If Essential is listed in the Android share sheet, you can also try **Share → Share WAV**. There is no automatic sync. [Nothing's cloud processing](https://nothing.tech/essential-privacy) is separate from local transcription. Get permission before sharing recordings.

## Build from source

Install JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set ANDROID_HOME or open the repository in Android Studio. From the repository root, run the following on macOS or Linux. Use gradlew.bat on Windows.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A debug build is for testing. Keep the signing key for updates. A build signed with a different key cannot replace the installed app without uninstalling it first.

The first build downloads dependencies and a [small US English Vosk model](https://alphacephei.com/vosk/models). Gradle verifies the model SHA-256 and bundles the archive. Allow roughly 200 MB for the installed app and unpacked model, plus about 115 MB per recording hour. No download is needed on first launch.

## Implementation

- Voice notes request an Android [communication device](https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)). The app checks the [actual AudioRecord input](https://developer.android.com/reference/android/media/AudioRecord#getRoutedDevice()) before writing audio and while recording. Headset hardware can switch internal mics without reporting that change to Android.
- A user-started [foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#microphone) writes mono 16 kHz, 16-bit PCM. Interrupted recordings are recovered when possible on the next cold launch. One session runs at a time.
- Stopping releases the microphone before [Vosk](https://github.com/alphacep/vosk-api) processes the saved WAV. You can defer transcription and retry from the note. Recognition accuracy depends on the room, language, accent and Bluetooth link.
- The app never requests a privileged call-audio source. See [Android audio sharing](https://developer.android.com/media/platform/sharing-audio-input).

## Help test a headset

Follow the [short compatibility check](docs/testing.md). File an issue with the model, firmware, phone, Android version and results. Please leave out real recordings, transcripts, identifiers and private meeting details.

Fennel code is available under the [MIT license](LICENSE). Dependencies, the Gradle wrapper and the model retain their own licenses. See [notices](app/src/main/assets/NOTICE.txt) and the [Apache license](app/src/main/assets/Apache-2.0.txt).
