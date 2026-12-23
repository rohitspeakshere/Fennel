# Testing 0.3.0

The Android 15 emulator ran locally on Apple silicon. The test used generated English audio and a virtual microphone. It establishes app behavior in this setup only.

| Check | Result |
|---|---|
| Android build | All 22 unit and simulated screen tests passed. Lint reported no issues. APK signing and alignment verified. |
| File input | Decoded a local M4A from Android’s document picker. Sent WAV and M4A through Android audio share intents with a read grant and confirmation. |
| Short transcript | On the 5-second demo sentence, the new recognizer heard “Friday at ten” and “Maya”. The previous one heard “Friday and ten” and “my”. This is a spot check. |
| Highlight playback | Opened the 13-second meeting fixture and tapped the 00:06 marker. Playback advanced from the selected sentence. |
| Longer input | Reprocessed an 88-second recording containing six repetitions of the meeting fixture. It produced one decision and two possible follow-ups. The full transcript sometimes spelled “room” with an extra o. |
| Recording | A virtual mic session survived pause, resume and screen sleep. The saved file contained emulator audio. No claim about real speech pickup follows from this test. |
| Layout | Reviewed the library and input selector at 320 dp and about 411 dp wide. |
| Pending | Physical microphones, screen-off behavior on vendor devices, actual call recorder share menus, full three-hour run, sustained battery use, Essential import and Ear (3) case switching. |

# Headset compatibility check

Use a quiet room and a made-up sentence. Keep other people out of the recording unless they have agreed. Check the audio by ear before evaluating transcription.

## Voice note

1. Turn off dual connection for the first run. Connect your headset to Android with call audio enabled.
2. Put the phone across the room, stay in Bluetooth range and wear the earbuds. Choose **Earphones** and tap the red button. Wait for the recording indicator.
3. Say “The blue notebook is on the desk. Move the demo to Friday at ten.” Stop, play it back and check the text. The voice should sound close even when the phone is several metres away.
4. Repeat with the phone locked after starting. Wait a minute and stop from the notification. Check the duration, audio and transcript.
5. Start a fresh note. Say “before”, disconnect the earbuds, wait for the app to stop and then say “after”. Listen for unintended phone audio. Report any silent switch as a bug.

## Room and case

- Repeat in **Meeting** mode with the phone on the table and earbuds connected. Compare a near and a distant voice. Check the app reports the phone microphone. Start recording, wait for the timer, lock the screen and turn the phone face down. Keep the microphone openings clear. Confirm the duration and both voices on playback. Repeat face up as a comparison.
- For Ear (3), choose **Ear (3) case → Start test** in the input menu. Separate the phone, case and earbuds. Speak before and after double-pressing TALK, then press once to unlock. Move the case closer and farther from your mouth while speaking. Save the test, listen back and check the transcript. Report whether the change is audible. A Bluetooth route name alone cannot establish which physical mic is active.
- For Essential, export a test WAV. Note separately whether sign-in works without Ear (note), whether file import exists and whether transcription succeeds. Skip any step that requests pairing hardware you don't have.

## Import

Choose **Voice note → Import audio**. Use a file you own with a known phrase. Try a local 16-bit PCM WAV, an M4A and an MP3. Compare duration and playback before judging the transcript. Verify that cancelling file selection creates no note and that cancelling transcription leaves the audio available for retry.

## Report

Copy this into a GitHub issue. A failure is just as useful as a pass.

```text
Headset model and firmware
Phone model and Android version
Noted for Nothing version
Displayed input and actual microphone heard
Screen locked / unlocked
Disconnect behaviour
Playback, transcription and editing
Optional Essential import result
Steps to reproduce any failure
```

Keep the test audio private. Do not post serial numbers, Bluetooth addresses, raw device logs or account details.
