package io.github.rohitspeakshere.voicenotes;

import static org.junit.Assert.*;

import android.app.AlertDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LibraryTest {
    @Test
    public void openAndEditNote() throws Exception {
        Notes notes = new Notes(RuntimeEnvironment.getApplication().getFilesDir());
        File part = notes.create(true);
        try (RandomAccessFile f = new RandomAccessFile(part, "rw")) {
            f.setLength(Notes.HEADER + Notes.BYTES_PER_SECOND);
        }
        File wav = Notes.finish(part);
        Notes.writeText(wav, "Friday at ten");
        try (var screen = Robolectric.buildActivity(MainActivity.class).setup()) {
            android.view.View row =
                    (android.view.View)
                            ScreenTest.find(
                                            screen.get().findViewById(android.R.id.content),
                                            "Friday at ten")
                                    .getParent();
            assertTrue(((android.view.View) row.getParent()).performClick());
            android.app.Dialog detail = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(ScreenTest.find(detail.getWindow().getDecorView(), "Play"));
            ScreenTest.control(detail.getWindow().getDecorView(), "More options").performClick();
            AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
            org.robolectric.Shadows.shadowOf(menu).clickOnItem(0);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            AlertDialog edit = ShadowAlertDialog.getLatestAlertDialog();
            ScreenTest.find(edit.getWindow().getDecorView(), "Friday at ten")
                    .setText("Friday at eleven");
            edit.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals("Friday at eleven", Notes.readText(wav));
        }
    }
}
