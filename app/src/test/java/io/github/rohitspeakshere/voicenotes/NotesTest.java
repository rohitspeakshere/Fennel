package io.github.rohitspeakshere.voicenotes;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.zip.*;
import static org.junit.Assert.*;

public class NotesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    Notes notes;

    @Before public void setup() { notes = new Notes(temp.getRoot()); }

    File part(String name, int bytes) throws IOException {
        File partial = new File(notes.folder, name + ".part");
        try (RandomAccessFile out = new RandomAccessFile(partial, "rw")) {
            out.setLength(44 + bytes);
            if (bytes > 0) { out.seek(44); out.write(123); }
        }
        return partial;
    }
    @Test public void producesValidMonoPcmAndPreservesPayload() throws Exception {
        File audio = Notes.finish(part("voice-1700000000001", 32000));
        ByteBuffer bytes = ByteBuffer.wrap(Files.readAllBytes(audio.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(32044, bytes.capacity());
        assertEquals("RIFF", new String(bytes.array(), 0, 4));
        assertEquals("WAVEfmt ", new String(bytes.array(), 8, 8));
        assertEquals(32036, bytes.getInt(4));
        assertEquals(1, bytes.getShort(20));
        assertEquals(1, bytes.getShort(22));
        assertEquals(16000, bytes.getInt(24));
        assertEquals(16, bytes.getShort(34));
        assertEquals("data", new String(bytes.array(), 36, 4));
        assertEquals(32000, bytes.getInt(40));
        assertEquals(123, bytes.get(44));
        assertEquals("00:01", Notes.duration(audio));
    }
    @Test public void recoversOnlyCompleteSamplesOnce() throws Exception {
        part("room-1700000000001", 32003);
        part("voice-1700000000002", 0);
        assertEquals(1, notes.recover());
        assertEquals(0, notes.recover());
        assertEquals(1, notes.list().size());
        assertEquals(32046, notes.list().get(0).length());
    }
    @Test public void doesNotReadPathsOutsideLibrary() throws Exception {
        File f = Notes.finish(part("voice-1700000000001", 64));
        assertNull(notes.lookup(null));
        assertNull(notes.lookup("../notes/" + f.getName()));
        assertNull(notes.lookup("voice-1700000000001.txt"));
        assertEquals(f, notes.lookup(f.getName()));
    }
    @Test public void transcriptSurvivesEditAndNotesSortByTime() throws Exception {
        File f = Notes.finish(part("room-1700000000003", 200));
        Notes.finish(part("voice-1700000000001", 200));
        Notes.writeText(f, "First");
        Notes.writeText(f, "Revised\n• café");
        assertEquals("Revised\n• café", Notes.readText(f));
        assertEquals("Meeting", Notes.title(notes.list().get(0)));
        assertEquals(2, notes.list().size());
    }
    @Test public void rejectingParentPathsInModelZip() throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            zip.putNextEntry(new ZipEntry("vosk-model-small-en-us-0.15/../outside"));
            zip.write(1);
        }
        assertThrows(IOException.class, () -> Notes.extractModel(new ByteArrayInputStream(data.toByteArray()),
                new File(temp.getRoot(), "model")));
        assertFalse(new File(temp.getRoot(), "outside").exists());
    }

    @Test public void importedAndCaseNotesKeepDistinctLabels() throws Exception {
        File incomplete = new File(notes.folder, "import-1700000000000.pending");
        assertTrue(incomplete.createNewFile());
        assertEquals(0, notes.recover());
        assertFalse(incomplete.exists());
        File test = Notes.finish(part("case-1700000000001", 48000));
        File file = Notes.finish(part("import-1700000000002", 32000));
        assertEquals("Case test", Notes.title(notes.lookup(test.getName())));
        assertEquals("Imported audio", Notes.title(notes.lookup(file.getName())));
        assertEquals(2, notes.list().size());
    }

    @Test public void convertsStereoTo16kAcrossChunkBoundaries() throws Exception {
        for (int hz : new int[] {8000, 16000, 44100, 48000}) {
            var converter = new AudioImport.Pcm(hz, 2);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            for (int pos = 0; pos < hz; pos += 71) {
                ByteBuffer bytes = ByteBuffer.allocate(Math.min(71, hz - pos) * 4).order(ByteOrder.LITTLE_ENDIAN);
                while (bytes.hasRemaining()) bytes.putShort((short)10000).putShort((short)-20000);
                bytes.flip();
                converter.write(bytes, output);
            }
            assertEquals(Notes.BYTES_PER_SECOND, output.size());
            ByteBuffer samples = ByteBuffer.wrap(output.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
            while (samples.hasRemaining()) assertEquals(-5000, samples.getShort());
        }
    }

    @Test public void rejectsIncompleteSamplesAndOversizeInput() throws Exception {
        var converter = new AudioImport.Pcm(16000, 1);
        var out = new ByteArrayOutputStream();
        assertThrows(IOException.class, () -> converter.write(ByteBuffer.allocate(1), out));
        converter.written = Notes.LIMIT;
        assertThrows(IOException.class, () -> converter.write(ByteBuffer.allocate(2), out));
        assertThrows(IOException.class, () -> new AudioImport.Pcm(0, 1));
    }

    @Test public void importStopsAtExactlyThreeHours() throws Exception {
        assertEquals(115200000L, 3600L * Notes.BYTES_PER_SECOND);
        assertEquals(345600000L, Notes.LIMIT);
        var converter = new AudioImport.Pcm(Notes.RATE, 1);
        converter.written = Notes.LIMIT - 2;
        var output = new ByteArrayOutputStream();
        converter.write(ByteBuffer.allocate(2), output);
        assertEquals(Notes.LIMIT, converter.written);
        assertThrows(IOException.class, () -> converter.write(ByteBuffer.allocate(2), output));
        assertEquals(2, output.size());
    }
}
