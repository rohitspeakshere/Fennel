package io.github.rohitspeakshere.voicenotes;

import android.content.Context;

import com.k2fsa.sherpa.onnx.*;

import java.io.*;
import java.util.function.*;

/** Bounded, sequential offline recognition. The APK holds the model and vocabulary. */
final class Speech {
    static final int WINDOW = 28 * Notes.RATE;

    // Prefer the middle of a sustained pause. On continuous speech choose a
    // low-energy boundary and leave at least two seconds for the next pass.
    static int cut(float[] samples) {
        int hop = Notes.RATE / 50;
        int quiet = 0, longest = 0, middle = -1;
        for (int i = 0; i + hop <= samples.length; i += hop) {
            double energy = 0;
            for (int k = i; k < i + hop; k += 4) energy += samples[k] * samples[k];
            quiet = energy <= .002 * .002 * hop / 4 ? quiet + hop : 0;
            int center = i + hop - quiet / 2;
            if (quiet >= Notes.RATE / 2
                    && quiet > longest
                    && center >= Notes.RATE * 7
                    && center < samples.length - 2 * Notes.RATE) {
                longest = quiet;
                middle = center;
            }
        }
        if (middle > 0) return middle;
        if (samples.length < WINDOW) return samples.length;
        double min = Double.MAX_VALUE;
        int cut = 0;
        for (int i = 18 * Notes.RATE; i < samples.length - 2 * Notes.RATE; i += hop) {
            double energy = 0;
            for (int k = i - 4 * hop; k < i + 4 * hop; k += 4) energy += samples[k] * samples[k];
            if (energy <= min) {
                min = energy;
                cut = i;
            }
        }
        return cut;
    }

    static String run(
            Context context,
            File wav,
            BooleanSupplier cancel,
            IntConsumer progress,
            Moments moments)
            throws IOException {
        OfflineRecognizerConfig config = new OfflineRecognizerConfig();
        OfflineModelConfig model = config.getModelConfig();
        model.getNemo().setModel("model.int8.onnx");
        model.setTokens("tokens.txt");
        model.setNumThreads(Math.min(3, Runtime.getRuntime().availableProcessors()));
        model.setDebug(false);
        if (cancel.getAsBoolean()) return null;
        OfflineRecognizer recognizer = new OfflineRecognizer(context.getAssets(), config);
        StringBuilder transcript = new StringBuilder();
        try (RandomAccessFile audio = new RandomAccessFile(wav, "r")) {
            int total = (int) ((audio.length() - Notes.HEADER) / 2);
            byte[] buffer = new byte[WINDOW * 2];
            for (int at = 0; at < total; ) {
                if (cancel.getAsBoolean()) return null;
                int count = Math.min(WINDOW, total - at);
                audio.seek(Notes.HEADER + at * 2L);
                audio.readFully(buffer, 0, count * 2);
                float[] data = new float[count];
                for (int n = 0; n < count; n++)
                    data[n] = ((buffer[n * 2] & 255) | (buffer[n * 2 + 1] << 8)) / 32768f;
                if (count > 10 * Notes.RATE) count = cut(data);
                int first = count, last = 0;
                for (int n = 0; n < count; n++) {
                    if (Math.abs(data[n]) > .0005f) {
                        first = Math.min(first, n);
                        last = n;
                    }
                }
                if (first < count) {
                    // Long leading/trailing pauses can destabilise per-window feature
                    // normalisation.
                    int from = Math.max(0, first - Notes.RATE / 5);
                    int to = Math.min(count, last + 1 + Notes.RATE / 5);
                    float[] input = java.util.Arrays.copyOfRange(data, from, to);
                    if (input.length < Notes.RATE / 2)
                        input = java.util.Arrays.copyOf(input, Notes.RATE / 2);
                    OfflineStream stream = recognizer.createStream();
                    try {
                        stream.acceptWaveform(input, Notes.RATE);
                        recognizer.decode(stream);
                        OfflineRecognizerResult result = recognizer.getResult(stream);
                        String words = result.getText().trim();
                        if (!words.isEmpty()) {
                            if (transcript.length() > 0) {
                                if (Character.isLetterOrDigit(
                                                transcript.charAt(transcript.length() - 1))
                                        && Character.isUpperCase(words.charAt(0)))
                                    transcript.append('.');
                                transcript.append("\n\n");
                            }
                            moments.align(
                                    words,
                                    transcript.length(),
                                    (at + from) / 16,
                                    result.getTokens(),
                                    result.getTimestamps());
                            transcript.append(words);
                        }
                    } finally {
                        stream.release();
                    }
                }
                at += count;
                progress.accept((int) (at * 100L / total));
            }
        } finally {
            recognizer.release();
        }
        String result = transcript.toString().trim();
        if (!result.isEmpty() && Character.isLetterOrDigit(result.charAt(result.length() - 1)))
            result += ".";
        return result;
    }
}
