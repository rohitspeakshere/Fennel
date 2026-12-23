package io.github.rohitspeakshere.voicenotes;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Sparse character offsets into this exact transcript. Seek points are optional. */
final class Moments {
    private final TreeMap<Integer, Integer> points = new TreeMap<>();

    private static File sidecar(File wav) {
        return new File(wav.getParentFile(), wav.getName().replace(".wav", ".times"));
    }

    void align(String words, int offset, int startMs, String[] tokens, float[] seconds) {
        points.put(offset, startMs);
        if (tokens == null || seconds == null || tokens.length != seconds.length) return;
        int at = 0;
        for (int i = 0; i < tokens.length; i++) {
            String part = tokens[i].replace('▁', ' ').trim();
            if (part.isEmpty()) continue;
            int match = words.indexOf(part, at);
            if (match < 0 || match - at > 3) break;
            if (match == 0 || Character.isWhitespace(words.charAt(match - 1))) {
                int ms = startMs + Math.round(seconds[i] * 1000);
                if (ms >= startMs) points.put(offset + match, ms);
            }
            at = match + part.length();
        }
    }

    int locate(int offset) {
        Map.Entry<Integer, Integer> previous = points.floorEntry(offset);
        return previous == null || offset - previous.getKey() > 3 ? -1 : previous.getValue();
    }

    void save(File wav, String text) throws IOException {
        Path path = sidecar(wav).toPath(), temp = Paths.get(path + ".tmp");
        try (DataOutputStream out =
                new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
            out.writeInt(text.length());
            out.writeInt(text.hashCode());
            for (Map.Entry<Integer, Integer> e : points.entrySet()) {
                out.writeInt(e.getKey());
                out.writeInt(e.getValue());
            }
        }
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
    }

    static Moments read(File wav, String text) {
        Moments m = new Moments();
        File target = sidecar(wav);
        if (!target.isFile()) return m;
        try (DataInputStream in =
                new DataInputStream(new BufferedInputStream(new FileInputStream(target)))) {
            if (in.readInt() != text.length() || in.readInt() != text.hashCode()) return m;
            while (in.available() >= 8) {
                int pos = in.readInt(), ms = in.readInt();
                if (pos >= 0 && pos < text.length() && ms >= 0 && ms <= 10_800_000)
                    m.points.put(pos, ms);
            }
        } catch (IOException ignored) {
            /* Playback and plain text remain usable. */
        }
        return m;
    }

    static void clear(File wav) throws IOException {
        Files.deleteIfExists(sidecar(wav).toPath());
        Files.deleteIfExists(Paths.get(sidecar(wav).getPath() + ".tmp"));
    }
}
