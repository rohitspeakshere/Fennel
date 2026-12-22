package io.github.rohitspeakshere.voicenotes;

import android.content.Context;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.util.function.*;

/** Runs after capture. No connection or account is required. */
final class Speech {
    static String run(Context context, File wav, BooleanSupplier cancel, IntConsumer progress)
            throws Exception {
        File model = new File(context.getNoBackupFilesDir(), "en-us-0.15");
        File ready = new File(model, "ready");
        if (!ready.exists()) {
            Notes.extractModel(context.getAssets().open("english.zip"), model);
            if (!ready.createNewFile()) throw new IOException("Cannot mark the model ready");
        }
        if (cancel.getAsBoolean()) return null;
        StringBuilder transcript = new StringBuilder();
        try (Model acoustic = new Model(model.getAbsolutePath());
             Recognizer recognizer = new Recognizer(acoustic, Notes.RATE);
             RandomAccessFile audio = new RandomAccessFile(wav, "r")) {
            audio.seek(Notes.HEADER);
            byte[] chunk = new byte[8000];
            long size = audio.length();
            for (int n; (n = audio.read(chunk)) > 0;) {
                if (cancel.getAsBoolean()) return null;
                if (recognizer.acceptWaveForm(chunk, n)) append(transcript, recognizer.getResult());
                progress.accept((int) (audio.getFilePointer() * 100L / size));
            }
            append(transcript, recognizer.getFinalResult());
        }
        return transcript.toString();
    }

    private static void append(StringBuilder out, String result) throws Exception {
        String s = new JSONObject(result).optString("text", "").trim();
        if (s.isEmpty()) return;
        if (out.length() > 0) out.append("\n\n");
        out.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1)).append('.');
    }
}
