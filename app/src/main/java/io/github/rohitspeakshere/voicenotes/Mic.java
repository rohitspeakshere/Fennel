package io.github.rohitspeakshere.voicenotes;

import android.annotation.SuppressLint;
import android.media.*;
import android.os.SystemClock;

import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Resolve a real input, then verify it for every block before persisting PCM. */
final class Mic {
    static final class Problem extends IOException {
        Problem(String message) {
            super(message);
        }
    }

    static boolean wireless(AudioDeviceInfo d) {
        return d != null
                && (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                        || d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET);
    }

    static List<AudioDeviceInfo> headsets(AudioManager audio) {
        List<AudioDeviceInfo> result = new ArrayList<>();
        for (AudioDeviceInfo d : audio.getAvailableCommunicationDevices())
            if (wireless(d)) result.add(d);
        return result;
    }

    static String name(AudioDeviceInfo input) {
        String s = input.getProductName().toString().trim();
        return s.isEmpty() ? "Bluetooth headset" : s;
    }

    static boolean current(AudioManager am, int id) {
        AudioDeviceInfo d = am.getCommunicationDevice();
        return d != null && d.getId() == id;
    }

    private static boolean correct(AudioManager am, int id, AudioDeviceInfo routed) {
        if (routed == null) return false;
        return id < 0
                ? routed.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC
                : wireless(routed) && current(am, id);
    }

    @SuppressLint(
            "MissingPermission") // MainActivity requests mic access before starting the service.
    static void capture(AudioManager am, int id, File part, BooleanSupplier stop) throws Exception {
        boolean bluetooth = id >= 0;
        boolean selected = false;
        AudioRecord recorder = null;
        if (am.getMode() != AudioManager.MODE_NORMAL)
            throw new Problem("Finish your call or voice chat before recording.");
        try {
            AudioDeviceInfo target = null;
            if (bluetooth) {
                for (AudioDeviceInfo d : headsets(am)) if (d.getId() == id) target = d;
                if (target == null || !am.setCommunicationDevice(target))
                    throw new Problem(
                            "Connect your earbuds and enable Phone calls in Bluetooth settings.");
                selected = true;
                long timeout = SystemClock.elapsedRealtime() + 8000;
                while (!current(am, id)
                        && SystemClock.elapsedRealtime() < timeout
                        && !stop.getAsBoolean()) Thread.sleep(80);
                if (stop.getAsBoolean()) return;
                if (!current(am, id))
                    throw new Problem("Bluetooth mic unavailable. Reconnect and try again.");
            }
            int channel = AudioFormat.CHANNEL_IN_MONO, pcm = AudioFormat.ENCODING_PCM_16BIT;
            int min = AudioRecord.getMinBufferSize(Notes.RATE, channel, pcm);
            if (min <= 0) throw new Problem("This device cannot record 16 kHz mono audio.");
            AudioFormat format =
                    new AudioFormat.Builder()
                            .setSampleRate(Notes.RATE)
                            .setChannelMask(channel)
                            .setEncoding(pcm)
                            .build();
            recorder =
                    new AudioRecord.Builder()
                            .setAudioFormat(format)
                            .setAudioSource(
                                    bluetooth
                                            ? MediaRecorder.AudioSource.VOICE_COMMUNICATION
                                            : MediaRecorder.AudioSource.MIC)
                            .setBufferSizeInBytes(Math.max(16000, min * 2))
                            .build();
            if (!bluetooth) {
                for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_INPUTS))
                    if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC) {
                        recorder.setPreferredDevice(d);
                        break;
                    }
            }
            if (stop.getAsBoolean()) return;
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new Problem("Cannot start the mic. Check microphone access.");
            long deadline = SystemClock.elapsedRealtime() + 5000;
            byte[] block = new byte[3200];
            long total = 0;
            int inputId = -1;
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(new byte[Notes.HEADER]);
                long lastBlock = SystemClock.elapsedRealtime();
                while (!stop.getAsBoolean()) {
                    int n = recorder.read(block, 0, block.length, AudioRecord.READ_NON_BLOCKING);
                    long now = SystemClock.elapsedRealtime();
                    if (n < 0 || now - lastBlock > 5000)
                        throw new Problem("The mic stopped delivering audio.");
                    if (n == 0) {
                        Thread.sleep(35);
                        continue;
                    }
                    lastBlock = now;
                    AudioDeviceInfo route = recorder.getRoutedDevice();
                    if (!correct(am, id, route)) {
                        if (inputId == -1 && now < deadline) continue;
                        throw new Problem(
                                inputId == -1
                                        ? "Could not verify the selected mic. No audio saved."
                                        : "The mic changed. Recording stopped to protect your"
                                              + " privacy.");
                    }
                    if (inputId != -1 && inputId != route.getId())
                        throw new Problem("Input changed. Recording stopped.");
                    AudioRecordingConfiguration config = recorder.getActiveRecordingConfiguration();
                    if (config != null && config.isClientSilenced())
                        throw new Problem(
                                "Android muted the mic. Check calls and privacy settings.");
                    if (inputId == -1) {
                        inputId = route.getId();
                        NoteService.source = bluetooth ? name(target) : "Phone microphone";
                        NoteService.state = NoteService.RECORDING;
                        continue; // Discard audio captured while the route was settling.
                    }
                    if (total % (Notes.BYTES_PER_SECOND * 5) < n
                            && new android.os.StatFs(part.getParent()).getAvailableBytes()
                                    < 16 * 1024 * 1024)
                        throw new Problem("Storage is nearly full. Recording stopped.");
                    if (stop.getAsBoolean()) break;
                    if (NoteService.paused) {
                        NoteService.level = 0;
                        continue; // Keep monitoring the route, discard all samples during pause.
                    }
                    n = (int) Math.min(n, Notes.LIMIT - total);
                    out.write(block, 0, n);
                    total += n;
                    int peak = 0;
                    for (int i = 0; i + 1 < n; i += 2)
                        peak = Math.max(peak, Math.abs((block[i] & 255) | (block[i + 1] << 8)));
                    NoteService.level = (float) Math.sqrt(peak / 32768.0);
                    NoteService.seconds = total / Notes.BYTES_PER_SECOND;
                    if (total >= Notes.LIMIT)
                        throw new Problem("Three-hour recording limit reached.");
                }
            }
        } finally {
            try {
                if (recorder != null) recorder.release();
            } finally {
                if (selected) am.clearCommunicationDevice();
            }
        }
    }
}
