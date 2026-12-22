# Noted for Nothing

Record a thought through your Bluetooth earbuds or put your Android phone on the table to capture a conversation. Noted for Nothing saves the audio and turns it into editable English text on your phone. No account, server or subscription.

**Early Android prototype · Android 12 or newer · MIT**  
Inspired by Nothing. Voice notes can use compatible Bluetooth microphones from any brand. Physical headset testing is still pending. This independent, community-built app is unaffiliated with Nothing Technology or other apps named Noted.

<p>
  <img src="docs/voice.png" width="245" alt="Voice note screen with the Bluetooth earbud microphone selected">
  <img src="docs/meeting.png" width="245" alt="Meeting screen with the phone microphone selected">
  <img src="docs/detail.png" width="245" alt="Voice note transcript and playback controls">
</p>

*Android views rendered in a simulated phone layout with sample notes.*

## Your first note

1. Pair your Bluetooth earphones in Android Bluetooth settings. Keep **Phone calls** enabled for the headset so Android can use its microphone.
2. Open Noted for Nothing and tap **Record voice note**. Allow Microphone and Nearby devices. Allow notifications if you want to stop from the lock screen.
3. Wait for **Recording** and check that the input looks right. Say a short sentence, then tap **Stop and save**. The first transcription takes extra time to unpack the offline model.
4. Open the newest item in **Saved notes**, or tap the magnifying glass to search by transcript or note type. Play the audio, correct the text with **Edit**, or share a copy. Check names, numbers and deadlines.

For a group, switch to **Meeting** and place the phone near the centre of the table. Ask everyone for permission to record and transcribe. The phone microphone is used even with earbuds connected. Start a short trial before the real meeting. Recordings stop after three hours, when storage is low, or if the selected input changes.

**Privacy.** The app has no internet permission. It keeps unencrypted WAV and text files in app-private storage and excludes them from Android backup. Uninstalling clears local notes. Save copies before uninstalling. An app you share with may upload data. Deleting a note here does not remove those copies.

## Which earphones can I use?

There is no manufacturer check. A headset needs to appear as a communication device and provide microphone input through Bluetooth hands-free audio (SCO) or LE Audio. Music playback alone does not establish microphone support. The current voice note mode does not select wired or USB microphones.

| Setup | What to try |
|---|---|
| Bluetooth earphones from any brand, including Nothing | Wear them and record a sentence a few steps away from your phone. Check the input, listen back and try a second note with the screen locked. Each phone and headset combination needs testing. |
| Android phone with or without earphones | Choose **Meeting** and place the phone near the speakers. Check both near and distant voices. |
| [Nothing Ear (3) case](https://support.nothing.tech/hc/en-us/articles/38937982288913-What-can-the-TALK-button-on-the-Ear-3-charging-case-be-used-for) | Nothing documents TALK for calls. This app cannot select or identify the case mic directly. Whether TALK can switch it during a voice note is unverified. |

Start from the app and stay in Bluetooth range. The app does not remap earbud gestures or turn a charging case into a standalone recorder. There is no capture of both sides of cellular calls, Meet or Zoom, speaker identification or automatic summary.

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

Noted for Nothing code is available under the [MIT license](LICENSE). Dependencies, the Gradle wrapper and the model retain their own licenses. See [notices](app/src/main/assets/NOTICE.txt) and the [Apache license](app/src/main/assets/Apache-2.0.txt).
