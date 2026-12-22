package io.github.rohitspeakshere.voicenotes;

import android.app.Application;

public final class NoteApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        if (new Notes(getFilesDir()).recover() > 0)
            NoteService.notice = "Recovered interrupted audio. Open the saved note to transcribe it.";
    }
}
