# Noted for Nothing

The demo moves to Friday. Maya is sending the slides. You’re halfway out the door and your phone is in your pocket.

**Say it now. Find it later.** Open Noted for Nothing, tap **Record voice note** and put your phone away. Speak through your Nothing earphones. After you stop, your phone turns the recording into a searchable English note. Play it back, correct a name or share the text.

We built this voice-first notebook for the Nothing community, starting with the earphones we already wear. It’s an independent fan project with no affiliation with Nothing Technology or other apps called Noted. No account, server or subscription is required.

**Android 12+ · Offline English transcription · MIT · Early test build**

<p>
  <img src="docs/voice.png" width="245" alt="Voice note screen with the Bluetooth earbud microphone selected">
  <img src="docs/meeting.png" width="245" alt="Meeting screen with the phone microphone selected">
  <img src="docs/detail.png" width="245" alt="Voice note transcript and playback controls">
</p>

*Android views rendered in a simulated phone layout with sample notes.*

## Three ways to capture a thought

| Where you are | What to use | What records |
|---|---|---|
| On your way out | **Voice note** | Your connected Bluetooth earphones send your voice to the phone. |
| Around a table | **Meeting** | The phone records the room. You can take the earphones off. |
| Trying the Ear (3) case | **Voice note → Ear (3) case** | The app records the Bluetooth input. Switching to the case mic with TALK is experimental. |

The phone saves the audio in all three setups. Physical headset testing is still pending. Start with a short test and get permission before recording or transcribing others.

## Your first note

1. Pair your Nothing earphones in Android Bluetooth settings. Keep **Phone calls** enabled for the headset so Android can use its microphone.
2. Open Noted for Nothing and tap **Record voice note**. Allow Microphone and Nearby devices. Allow notifications if you want to stop from the lock screen.
3. Wait for **Recording** and check that the input looks right. Say a short sentence, then tap **Stop and save**. The first transcription takes extra time to unpack the offline model.
4. Open the newest item in **Saved notes**, or tap the magnifying glass to search by transcript or note type. Play the audio, correct the text with **Edit**, or share a copy. Check names, numbers and deadlines.

For a group, ask everyone for permission to record and transcribe. Choose **Meeting**, check **Phone microphone**, then tap **Record meeting** and confirm. Wait for the red recording indicator and timer. Place the phone face down near the centre of the table with the mic openings clear. Use a firm surface, test a few seconds from each seat and listen back. The phone microphone is used even with earbuds connected. Start a short trial before the real meeting. Recordings stop after three hours, when storage is low, or if the selected input changes.

**Privacy.** The app has no internet permission. It keeps unencrypted WAV and text files in app-private storage and excludes them from Android backup. Uninstalling clears local notes. Save copies before uninstalling. An app you share with may upload data. Deleting a note here does not remove those copies.

## Why there is no per-minute charge

[Vosk](https://alphacephei.com/vosk/) runs the [English model](https://alphacephei.com/vosk/models) on your own phone. There is no hosted transcription service to pay for. Your phone supplies the computing power, battery and storage. Recording and import are limited to three hours per file, about 115 MB per hour or 346 MB for three hours. Free space, battery and interruptions may shorten a recording. Transcription starts after saving and its duration depends on your phone.

## Try the Ear (3) case

1. Connect Ear (3) and leave the buds out of the case. Choose **Voice note → Ear (3) case → Start test**. Wait for **Recording**.
2. Hold the case at arm’s length and say “earbuds”. Double-press **TALK** and speak close to the case. Say “case”. Press once to unlock.
3. Tap **Stop and save**. Open the **Case test** note and listen for a change. A transcript alone cannot identify the physical microphone. The app transcribes whatever audio reaches it through the selected Bluetooth connection.
4. If the switch works, try a short tabletop recording with permission. Have each person speak in turn. Compare it with **Meeting** on the phone before using it for a real conversation.

[Nothing’s TALK guide](https://support.nothing.tech/hc/en-us/articles/38937982288913-What-can-the-TALK-button-on-the-Ear-3-charging-case-be-used-for) describes double-press lock during calls. Holding TALK outside a call can open Essential Space on supported Nothing phones or the assistant on other phones. This app cannot directly select or detect the case mic, remap TALK or start recording from the case alone. Stay within Bluetooth range.

## Calls and audio import

You can hear the other caller because Android sends their voice to the earphones for playback. The Bluetooth microphone carries your own voice back. Connecting the earphones does not give this app access to the caller’s audio. Live call recording is unsupported. [Android restricts voice call audio capture](https://developer.android.com/media/platform/sharing-audio-input#voice_call_ordinary_app). If your calling app or recorder offers an audio export and you have permission, save a local copy. In **Voice note**, tap **Import audio → Choose audio**. Try a local M4A, MP3 or 16-bit PCM WAV up to three hours long. Codec and document provider support vary. The app makes a separate mono WAV and transcribes it on the phone. A cloud file provider may download the source file.

## Using Essential

[Essential](https://play.google.com/store/apps/details?id=com.nothing.napkin) and [Essential Space](https://play.google.com/store/apps/details?id=com.nothing.ntessentialspace) are separate apps. Nothing [lists audio import](https://nothing.tech/compare-essential-plans) for Essential. Whether the Android app accepts WAV files or lets you import without first pairing Ear (note) is unverified.

Try **Share → Save WAV** with a harmless test sentence. In Essential, look for file import and select the saved copy. If Essential is listed in the Android share sheet, you can also try **Share → Share WAV**. If Essential lets you export an audio file, you can also try importing that file into Noted for Nothing. There is no automatic sync. [Nothing's cloud processing](https://nothing.tech/essential-privacy) is separate from local transcription. Get permission before sharing recordings.

## Build from source

Install JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set ANDROID_HOME or open the repository in Android Studio. From the repository root, run the following on macOS or Linux. Use gradlew.bat on Windows.

```sh
./gradlew checkPrototype
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A debug build is for testing. Keep the signing key for updates. A build signed with a different key cannot replace the installed app without uninstalling it first.

The first build downloads dependencies and a [small US English Vosk model](https://alphacephei.com/vosk/models). Gradle verifies the model SHA-256 and bundles the archive. Allow roughly 200 MB for the installed app and unpacked model, plus about 115 MB per recording hour. No download is needed on first launch.

## Implementation

- Voice notes request an Android [communication device](https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)). The app checks the [actual AudioRecord input](https://developer.android.com/reference/android/media/AudioRecord#getRoutedDevice()) before writing audio and while recording. Headset hardware can switch internal mics without reporting that change to Android.
- A user-started [foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#microphone) writes mono 16 kHz, 16-bit PCM. Interrupted recordings are recovered when possible on the next cold launch. One session runs at a time.
- Stopping releases the microphone before [Vosk](https://github.com/alphacep/vosk-api) processes the saved WAV. You can defer transcription and retry from the note. Recognition accuracy depends on the room, language, accent and Bluetooth link.
- The app never requests a privileged call-audio source. See [Android audio sharing](https://developer.android.com/media/platform/sharing-audio-input).

## Other brands are welcome

Compatible Bluetooth earphones from other brands can work, too. There is no manufacturer check. Android must expose a communication device with hands-free (SCO) or LE Audio microphone input. Music playback alone does not establish microphone support. Voice note mode does not select wired or USB microphones.

## Help test a headset

Follow the [short compatibility check](docs/testing.md). File an issue with the model, firmware, phone, Android version and results. Please leave out real recordings, transcripts, identifiers and private meeting details.

Noted for Nothing code is available under the [MIT license](LICENSE). Dependencies, the Gradle wrapper and the model retain their own licenses. See [notices](app/src/main/assets/NOTICE.txt) and the [Apache license](app/src/main/assets/Apache-2.0.txt).
