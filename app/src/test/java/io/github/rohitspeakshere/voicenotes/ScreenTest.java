package io.github.rohitspeakshere.voicenotes;

import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class ScreenTest {
    static TextView find(View view, String phrase) {
        if (view instanceof TextView t && t.getText().toString().contains(phrase)) return t;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = find(group.getChildAt(i), phrase);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test public void startsIdleAndRequiresMeetingConsent() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            View content = controller.get().findViewById(android.R.id.content);
            String name = controller.get().getApplicationInfo().loadLabel(controller.get().getPackageManager()).toString();
            assertEquals("Noted for Nothing", name);
            assertNotNull(find(content, name));
            assertNotNull(find(content, "Record voice note"));
            assertNotNull(find(content, "Bluetooth earbud mic"));
            find(content, "Meeting").performClick();
            assertNotNull(find(content, "Phone microphone"));
            find(content, "Record meeting").performClick();
            AlertDialog ask = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(ask.isShowing());
            ask.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            assertEquals(NoteService.IDLE, NoteService.state);
        }
    }

    @Test public void noHeadsetDoesNotStartPhoneMicrophone() {
        var app = org.robolectric.RuntimeEnvironment.getApplication();
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
                android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.POST_NOTIFICATIONS);
        try (var activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            View page = activity.get().findViewById(android.R.id.content);
            find(page, "Record voice note").performClick();
            assertNotNull(find(page, "No Bluetooth microphone found"));
            assertEquals(NoteService.IDLE, NoteService.state);
            assertNull(org.robolectric.Shadows.shadowOf(app).getNextStartedService());
        } finally {
            NoteService.notice = "";
        }
    }

    @Test public void caseTestRequiresConfirmationAndBluetooth() {
        var app = org.robolectric.RuntimeEnvironment.getApplication();
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
                android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.POST_NOTIFICATIONS);
        try (var activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            View page = activity.get().findViewById(android.R.id.content);
            find(page, "Ear (3) case").performClick();
            AlertDialog ask = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(ask.isShowing());
            assertEquals(NoteService.IDLE, NoteService.state);
            ask.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertNotNull(find(page, "No Bluetooth microphone found"));
            assertNull(org.robolectric.Shadows.shadowOf(app).getNextStartedService());
            find(page, "Meeting").performClick();
            assertFalse(find(page, "Ear (3) case").isShown());
        } finally { NoteService.notice = ""; }
    }

    @Test public void importUsesAnAudioDocumentAndNoMic() {
        try (var activity = Robolectric.buildActivity(MainActivity.class).setup()) {
            View page = activity.get().findViewById(android.R.id.content);
            find(page, "Import audio").performClick();
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            var shadow = org.robolectric.Shadows.shadowOf(activity.get());
            var pick = shadow.getNextStartedActivityForResult();
            assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT, pick.intent.getAction());
            assertEquals("audio/*", pick.intent.getType());
            assertEquals(NoteService.IDLE, NoteService.state);
            android.net.Uri uri = android.net.Uri.parse("content://documents/test");
            activity.get().onActivityResult(pick.requestCode, -1, new android.content.Intent().setData(uri));
            var service = org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication())
                    .getNextStartedService();
            assertEquals(NoteService.IMPORT, service.getAction());
            assertEquals(uri, service.getData());
            assertFalse(service.hasExtra("device"));
        }
    }

    @Test public void meetingSurvivesActivityPauseAndRecreation() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            View page = controller.get().findViewById(android.R.id.content);
            find(page, "Meeting").performClick();
            assertNotNull(find(page, "face down"));
            NoteService.state = NoteService.RECORDING;
            NoteService.isVoice = false;
            NoteService.source = "Phone microphone";
            NoteService.seconds = 67;
            controller.pause().stop().restart().start().resume();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            controller.recreate();
            page = controller.get().findViewById(android.R.id.content);
            assertNotNull(find(page, "Stop and save"));
            assertNotNull(find(page, "Phone microphone"));
            assertNotNull(find(page, "Keep the mics clear"));
            assertFalse(find(page, "Voice note").isEnabled());
            assertEquals(NoteService.RECORDING, NoteService.state);
        } finally {
            NoteService.state = NoteService.IDLE;
            NoteService.isVoice = true;
            NoteService.source = "";
            NoteService.seconds = 0;
        }
    }
}
