# Headset compatibility check

Use a quiet room and a made-up sentence. Keep other people out of the recording unless they have agreed. Check the audio by ear before evaluating transcription.

## Voice note

1. Turn off dual connection for the first run. Connect your headset to Android with call audio enabled.
2. Put the phone across the room, stay in Bluetooth range and wear the earbuds. Tap **Record voice note**. Wait for the recording indicator.
3. Say “The blue notebook is on the desk. Move the demo to Friday at ten.” Stop, play it back and check the text. The voice should sound close even when the phone is several metres away.
4. Repeat with the phone locked after starting. Wait a minute and stop from the notification. Check the duration, audio and transcript.
5. Start a fresh note. Say “before”, disconnect the earbuds, wait for the app to stop and then say “after”. Listen for unintended phone audio. Report any silent switch as a bug.

## Room and case

- Repeat in **Meeting** mode with the phone on the table and earbuds connected. Compare a near and a distant voice. Check the app reports the phone microphone.
- On Ear (3) only, try holding TALK during a voice note, with phone, case and buds separated. Compare speech near each device. Record whether a switch can be heard. A Bluetooth route name alone cannot establish which physical mic is active.
- For Essential, export a test WAV. Note separately whether sign-in works without Ear (note), whether file import exists and whether transcription succeeds. Skip any step that requests pairing hardware you don't have.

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
