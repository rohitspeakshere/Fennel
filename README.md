# Noted for Nothing

**Say it now. Find it later.** Record a thought through your earphones or leave your phone face down for a meeting. When you stop, your phone turns the audio into a searchable English note. Tap a timestamp beside a highlight to hear what was said.

An independent project for the Nothing community. Compatible Bluetooth earphones from other brands can work too.

**Android 12+ · Offline English · 0.3.0 test build · MIT app code**

<p>
  <img src="docs/intro.png" width="240" alt="Choose earphones, use the phone microphone or import a recording">
  <img src="docs/library.png" width="240" alt="Searchable notes with a record button and microphone selector">
  <img src="docs/detail.png" width="240" alt="A meeting decision and two follow-ups linked to the original audio">
</p>

*Android 15 emulator screens with sample recordings. Physical headset testing is pending.*

## Make your first note

1. Choose **Use earphones** or **Use phone mic**. The app remembers your choice. Tap the left side of the recording bar whenever you want to change it.
2. Tap the red button. Allow the microphone, and Nearby devices if using Bluetooth. Wait for **Recording** and check the input name before speaking.
3. Tap **Stop and save**. The recording is saved before English transcription starts. Your note opens automatically when the transcript is ready.
4. Use **Highlights** when available, or read the full **Transcript**. Choose **Copy** to copy the current view, **Share** to send text or audio, or **…** for editing, transcription and deletion.

Already using an earlier test build? Install the update over it. Open a note and choose **… → Transcribe again** to try the new model. Confirm only if you want to replace the existing text, including any edits. Back up important notes before changing builds.

## Choose the microphone

| Setting | How to use it |
|---|---|
| Phone mic | Record a personal note without pairing a headset. |
| Earphones | Pair them in Android with Phone calls enabled. Stay within Bluetooth range. If no headset mic is available, the app lets you choose the phone explicitly. |
| Meeting | Ask everyone for permission. Start recording, wait for the timer, then place the phone face down on a firm surface with the microphone openings clear. Test from every seat. |
| Ear (3) case | Run the experimental comparison below before relying on it. |

**Pause** keeps the microphone open to check the audio route and discards incoming samples until you resume. To allow lock-screen controls, open **Settings → Lock screen controls**. A change in audio input stops the recording. Interrupted audio is recovered on the next launch where possible.

## Calls and imported recordings

If your calling or recording app can export a recording and everyone has agreed to its use, choose **Share → Noted for Nothing → Transcribe**. You can also tap **Import** and select a local M4A, MP3 or PCM WAV. Android codec and file-provider support varies. A cloud file provider may download the original.

This app has no access to both sides of a live phone or WhatsApp call. The Bluetooth microphone sends your voice to the phone. Playback of the other person's voice does not grant apps access to it. [Android restricts call recording](https://developer.android.com/media/platform/sharing-audio-input#voice_call_ordinary_app) and [limits playback capture](https://developer.android.com/media/platform/av-capture).

## Why it's free

The phone runs [Parakeet TDT-CTC 110M](https://huggingface.co/nvidia/parakeet-tdt_ctc-110m) using [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx). There is no account, hosted transcription service or per-minute charge. Your device supplies the storage, battery and processing power. The 0.3.0 test APK is about 165 MiB including the English model. Allow extra space for installation and recordings.

- Each session or imported file can be up to three hours, about 115 MB per hour. Battery, storage and interruptions may shorten recordings. One recording or transcription task runs at a time.
- Audio is processed in short sections, choosing pauses when possible. Recognition can miss names or words, especially with overlapping voices. The app uses sentence patterns to quote possible decisions and follow-ups. It can miss or misclassify them. Use the time buttons to check the audio.
- The app requests no internet permission. WAV files, transcripts and approximate time markers live in app-private storage without additional app-level encryption. Android backup is disabled. Uninstalling removes local notes. Copies you share may be retained or uploaded by their recipient.

## Try the Ear (3) case

1. Connect Ear (3) and leave the earbuds out of the case. Tap the input selector, then **Ear (3) case → Start test**.
2. Wait for the recording indicator. Hold the case at arm’s length and say “earbuds”. Double-press TALK, speak close to the case and say “case”. Press once to unlock.
3. Stop, save and listen for a change. Android may report the same Bluetooth device for either microphone. The transcript cannot confirm which microphone was active.
4. If the switch works, compare a short tabletop test with the phone in Meeting mode.

[Nothing documents TALK lock during calls](https://support.nothing.tech/hc/en-us/articles/38937982288913-What-can-the-TALK-button-on-the-Ear-3-charging-case-be-used-for). Outside a call, holding TALK can activate Essential Space on supported phones or the voice assistant. Noted for Nothing cannot remap TALK, force or detect the case mic, or record from a disconnected case.

## Essential and other apps

**Share → Save WAV** exports an audio file. If your version of [Essential](https://play.google.com/store/apps/details?id=com.nothing.napkin) accepts imports, try a harmless test recording. [Essential Space](https://play.google.com/store/apps/details?id=com.nothing.ntessentialspace) is a separate app. There is no automatic sync. Import support without Ear (note) is unverified. Check the destination app's privacy practices before sharing.

## Build and test

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set ANDROID_HOME or open the project in Android Studio. Use gradlew.bat on Windows.

```sh
./gradlew checkPrototype
```

The first build downloads dependencies, the [Android runtime](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4) and the [quantized model](https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models). Gradle verifies both release assets against pinned SHA-256 digests. The debug APK appears at `app/build/outputs/apk/debug/app-debug.apk`. Keep your signing key for updates. A separately signed build can't update an existing install.

Bluetooth mode requires a hands-free or LE Audio [communication device](https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)). The app checks the [routed input](https://developer.android.com/reference/android/media/AudioRecord#getRoutedDevice()) while recording mono 16 kHz PCM. Music playback alone is insufficient. See the [test results and headset checklist](docs/testing.md).

This community project is unaffiliated with Nothing Technology and other apps called Noted. The [MIT license](LICENSE) covers the application code. The model uses [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Third-party libraries, the font and the Gradle wrapper keep their own licenses. See the [notices](app/src/main/assets/NOTICE.txt).
