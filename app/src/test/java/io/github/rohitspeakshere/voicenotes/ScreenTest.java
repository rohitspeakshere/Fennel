package io.github.rohitspeakshere.voicenotes;

import static org.junit.Assert.*;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class ScreenTest {
    static TextView find(View view, String phrase) {
        if (view instanceof TextView t && t.getText().toString().contains(phrase)) return t;
        if (view instanceof ViewGroup g)
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView found = find(g.getChildAt(i), phrase);
                if (found != null) return found;
            }
        return null;
    }

    static View control(View v, String name) {
        if (name.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription()))
            return v;
        if (v instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = control(group.getChildAt(i), name);
                if (child != null) return child;
            }
        return null;
    }

    static View page(MainActivity a) {
        return a.findViewById(android.R.id.content);
    }

    static View dialog() {
        return ShadowDialog.getLatestDialog().getWindow().getDecorView();
    }

    static void grant() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
                .grantPermissions(
                        Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT);
    }

    static Intent service() {
        return Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
    }

    static void button(int b) {
        ShadowAlertDialog.getLatestAlertDialog().getButton(b).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    static void select(View page, String name) {
        control(page, "Choose input").performClick();
        ((View) find(dialog(), name).getParent().getParent()).performClick();
    }

    @After
    public void clean() {
        NoteService.notice = NoteService.completed = NoteService.source = "";
        NoteService.state = NoteService.IDLE;
        NoteService.seconds = 0;
        NoteService.isVoice = true;
        NoteService.caseTest = NoteService.paused = false;
    }

    @Test
    public void onboardingIsSilentAndRemembersInput() {
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View p = page(c.get());
            assertNotNull(find(p, "Noted for Nothing"));
            assertNotNull(find(p, "Say it now."));
            assertNull(service());
            find(p, "Use earphones").performClick();
            c.recreate();
            assertNotNull(find(page(c.get()), "Earphones"));
            assertNull(find(page(c.get()), "Say it now."));
            assertNull(service());
        }
    }

    @Test
    public void phoneVoiceNoteNeedsNoEarbuds() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
                .grantPermissions(Manifest.permission.RECORD_AUDIO);
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View p = page(c.get());
            find(p, "Use phone mic").performClick();
            control(p, "Record voice note").performClick();
            Intent request = service();
            assertEquals(NoteService.START, request.getAction());
            assertTrue(request.getBooleanExtra("personal", false));
            assertEquals(-1, request.getIntExtra("device", 0));
        }
    }

    @Test
    public void meetingRequiresConsent() {
        grant();
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View p = page(c.get());
            find(p, "Skip").performClick();
            select(p, "Meeting");
            control(p, "Record meeting").performClick();
            button(AlertDialog.BUTTON_NEGATIVE);
            assertNull(service());
            control(p, "Record meeting").performClick();
            button(AlertDialog.BUTTON_POSITIVE);
            Intent request = service();
            assertFalse(request.getBooleanExtra("personal", true));
            assertEquals(-1, request.getIntExtra("device", 0));
        }
    }

    @Test
    public void noHeadsetDoesNotStartPhoneMic() {
        grant();
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View p = page(c.get());
            find(p, "Use earphones").performClick();
            control(p, "Record voice note").performClick();
            assertNotNull(find(p, "No Bluetooth microphone found"));
            assertNull(service());
            button(AlertDialog.BUTTON_NEUTRAL);
            assertNotNull(find(p, "Phone mic"));
            assertNull(service());
        }
    }

    @Test
    public void caseTestRequiresConfirmationAndBluetooth() {
        grant();
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            View p = page(c.get());
            find(p, "Skip").performClick();
            select(p, "Ear (3) case");
            assertNull(service());
            button(AlertDialog.BUTTON_POSITIVE);
            assertNotNull(find(p, "No Bluetooth microphone found"));
            assertNull(service());
        }
    }

    @Test
    public void incomingAudioWaitsForPermission() {
        Uri uri = Uri.parse("content://recorder/take");
        Intent i =
                new Intent(Intent.ACTION_SEND)
                        .setType("audio/mpeg")
                        .putExtra(Intent.EXTRA_STREAM, uri);
        try (var c = Robolectric.buildActivity(MainActivity.class, i).setup()) {
            assertNull(service());
            button(AlertDialog.BUTTON_POSITIVE);
            Intent request = service();
            assertEquals(NoteService.IMPORT, request.getAction());
            assertEquals(uri, request.getData());
            assertFalse(request.hasExtra("device"));
        }
    }

    @Test
    public void refusesFileLinksAndNetworkStreams() {
        for (String link :
                new String[] {
                    "file:///tmp/note.wav",
                    "https://example.com/a.wav",
                    "content://io.github.rohitspeakshere.voicenotes.files/note"
                }) {
            Intent i =
                    new Intent(Intent.ACTION_SEND)
                            .setType("audio/wav")
                            .putExtra(Intent.EXTRA_STREAM, Uri.parse(link));
            try (var c = Robolectric.buildActivity(MainActivity.class, i).setup()) {
                assertNull(service());
                assertNull(ShadowAlertDialog.getLatestAlertDialog());
            }
        }
    }

    @Test
    public void oldPickerStillWorksWithoutMicrophone() {
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            find(page(c.get()), "Import a recording").performClick();
            button(AlertDialog.BUTTON_POSITIVE);
            var pick = Shadows.shadowOf(c.get()).getNextStartedActivityForResult();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, pick.intent.getAction());
            assertEquals("audio/*", pick.intent.getType());
            Uri uri = Uri.parse("content://documents/test");
            c.get().onActivityResult(pick.requestCode, -1, new Intent().setData(uri));
            assertEquals(uri, service().getData());
        }
    }

    @Test
    public void meetingSurvivesPauseAndRecreation() {
        NoteService.state = NoteService.RECORDING;
        NoteService.isVoice = false;
        NoteService.source = "Phone microphone";
        NoteService.seconds = 67;
        try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
            c.pause().stop().restart().start().resume();
            c.recreate();
            View p = page(c.get());
            assertNotNull(find(p, "Stop and save"));
            assertNotNull(find(p, "Phone microphone"));
            assertNotNull(find(p, "Keep the mics clear"));
            assertNotNull(control(p, "01:07"));
            assertNull(control(p, "Record voice note"));
            find(p, "Pause").performClick();
            assertEquals("pause", service().getAction());
            NoteService.paused = true;
            c.recreate();
            assertNotNull(find(page(c.get()), "Resume"));
        }
    }
}
