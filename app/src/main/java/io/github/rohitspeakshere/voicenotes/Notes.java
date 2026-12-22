package io.github.rohitspeakshere.voicenotes;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** A note is a canonical little-endian mono WAV and a UTF-8 sidecar. */
final class Notes {
    static final int RATE = 16000, BYTES_PER_SECOND = RATE * 2, HEADER = 44;
    static final long LIMIT = 3L * 3600 * BYTES_PER_SECOND;
    final File folder;

    Notes(File files) {
        folder = new File(files, "notes");
        folder.mkdirs();
    }
    File create(boolean bluetooth) {
        String name = (bluetooth ? "voice-" : "room-") + System.currentTimeMillis();
        return new File(folder, name + ".part");
    }
    File lookup(String name) {
        if (name == null || !name.matches("(voice|room|import|case)-[0-9]{13}\\.wav")) return null;
        File file = new File(folder, name);
        return file.isFile() ? file : null;
    }
    List<File> list() {
        ArrayList<File> all = new ArrayList<>();
        File[] files = folder.listFiles();
        if (files != null) for (File f : files) if (lookup(f.getName()) != null) all.add(f);
        all.sort(Comparator.comparingLong(Notes::timestamp).reversed());
        return all;
    }
    static long timestamp(File file) {
        String name = file.getName();
        return Long.parseLong(name.substring(name.indexOf('-') + 1, name.indexOf('.')));
    }
    static String title(File f) {
        if (f.getName().startsWith("case-")) return "Case test";
        if (f.getName().startsWith("import-")) return "Imported audio";
        return f.getName().startsWith("voice-") ? "Voice note" : "Meeting";
    }
    static String time(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }
    static String duration(File f) {
        return time(Math.max(1, (f.length() - HEADER + BYTES_PER_SECOND/2) / BYTES_PER_SECOND));
    }
    static File text(File wav) {
        return new File(wav.getParentFile(), wav.getName().replace(".wav", ".txt"));
    }
    static void writeText(File wav, String content) throws IOException {
        File target = text(wav);
        Path pending = new File(target.getPath() + ".tmp").toPath();
        Files.write(pending, content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.move(pending, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    static String readText(File wav) throws IOException {
        return new String(Files.readAllBytes(text(wav).toPath()), java.nio.charset.StandardCharsets.UTF_8);
    }
    static File finish(File part) throws IOException {
        long bytes = (part.length() - HEADER) & ~1L;
        if (bytes <= 0) {
            Files.deleteIfExists(part.toPath());
            return null;
        }
        if (bytes > LIMIT + BYTES_PER_SECOND) throw new IOException("Audio too long");
        byte[] header = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x46464952).putInt(36 + (int)bytes).putInt(0x45564157)
                .putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1)
                .putInt(RATE).putInt(BYTES_PER_SECOND).putShort((short)2).putShort((short)16)
                .putInt(0x61746164).putInt((int)bytes).array();
        try (RandomAccessFile file = new RandomAccessFile(part, "rw")) {
            file.setLength(bytes + HEADER);
            file.write(header);
        }
        File wav = new File(part.getParentFile(), part.getName().replace(".part", ".wav"));
        Files.move(part.toPath(), wav.toPath());
        return wav;
    }
    // Only run on cold process startup, before a recording can start.
    int recover() {
        // Imported clips are reusable from their source. Never recover incomplete decodes.
        File[] pending = folder.listFiles(f -> f.getName().matches("import-[0-9]{13}[.]pending"));
        if (pending != null) for (File partial : pending) {
            try { Files.deleteIfExists(partial.toPath()); }
            catch (IOException ignored) { /* Try again next launch. */ }
        }
        int count = 0;
        File[] parts = folder.listFiles(f -> f.getName().endsWith(".part"));
        if (parts != null) for (File part : parts) {
            try { if (finish(part) != null) count++; }
            catch (IOException ignored) { /* Keep the original for the next start. */ }
        }
        return count;
    }
    static void extractModel(InputStream source, File dest) throws IOException {
        String prefix = "vosk-model-small-en-us-0.15/";
        String root = dest.getCanonicalPath() + File.separator;
        try (ZipInputStream stream = new ZipInputStream(new BufferedInputStream(source))) {
            for (ZipEntry entry; (entry = stream.getNextEntry()) != null; ) {
                if (!entry.getName().startsWith(prefix)) throw new IOException("Unexpected model path");
                if (entry.isDirectory()) continue;
                File out = new File(dest, entry.getName().substring(prefix.length()));
                if (!out.getCanonicalPath().startsWith(root)) throw new IOException("Unsafe model path");
                Files.createDirectories(out.getParentFile().toPath());
                Files.copy(stream, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        if (!new File(dest, "am/final.mdl").isFile()) throw new IOException("Missing acoustic model");
    }
}
