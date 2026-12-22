package io.github.rohitspeakshere.voicenotes;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.*;
import java.io.File;
import java.util.concurrent.*;

/** One user-initiated session at a time, visible until the audio or transcript is saved. */
public final class NoteService extends Service {
    static final String START = "capture", RETRY = "retry", STOP = "stop", CANCEL = "cancel";
    static final int IDLE = 0, PREPARING = 1, RECORDING = 2, PROCESSING = 3;
    static volatile int state = IDLE, progress, revision;
    static volatile boolean isVoice = true;
    static volatile float level;
    static volatile long seconds;
    static volatile String source = "", notice = "";
    private static final String CHANNEL = "session";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean stopRecording, cancelSpeech;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean active;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Recording and transcription", NotificationManager.IMPORTANCE_LOW));
    }

    private void foreground(boolean processing) {
        int immutable = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent show = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), immutable);
        PendingIntent action = PendingIntent.getService(this, 2,
                new Intent(this, NoteService.class).setAction(processing ? CANCEL : STOP), immutable);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_signal).setContentIntent(show)
                .setContentTitle(processing ? "Transcribing on this phone" : getString(R.string.mic_notification, getString(R.string.app_name)))
                .setContentText(processing ? "Audio saved. You can retry later." : "Tap to see the input and timer.")
                .setOnlyAlertOnce(true).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(new Notification.Action.Builder(null, processing ? "Cancel transcription" : "Stop and save", action).build())
                .build();
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        if (processing) type = Build.VERSION.SDK_INT >= 35
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING : ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        startForeground(17, n, type);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : intent.getAction();
        if (active) {
            if (STOP.equals(action)) stopRecording = true;
            if (CANCEL.equals(action)) cancelSpeech = true;
            return START_NOT_STICKY;
        }
        if (!START.equals(action) && !RETRY.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        active = true;
        stopRecording = cancelSpeech = false;
        seconds = progress = 0;
        level = 0;
        notice = source = "";
        isVoice = intent.getIntExtra("device", -1) >= 0;
        state = PREPARING;
        boolean retry = RETRY.equals(action);
        try {
            foreground(retry);
            worker.execute(() -> session(intent, retry));
        } catch (RuntimeException e) {
            notice = "Could not start. Keep the app open and check microphone permissions.";
            complete();
        }
        return START_NOT_STICKY;
    }

    private void session(Intent request, boolean retry) {
        PowerManager.WakeLock power = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoiceNotes:note");
        File wav = null;
        try {
            power.acquire(TimeUnit.HOURS.toMillis(4));
            Notes notes = new Notes(getFilesDir());
            if (retry) {
                wav = notes.lookup(request.getStringExtra("file"));
            } else {
                int id = request.getIntExtra("device", -1);
                File part = notes.create(id >= 0);
                if (new StatFs(notes.folder.getPath()).getAvailableBytes() < 110L * 1024 * 1024) {
                    notice = "Free at least 110 MB for recording and transcription.";
                    return;
                }
                try {
                    Mic.capture(getSystemService(AudioManager.class), id, part, () -> stopRecording);
                } catch (Mic.Problem e) {
                    notice = e.getMessage();
                } catch (Exception e) {
                    notice = "Recording interrupted. Check permissions, storage and audio settings.";
                }
                if (part.exists()) wav = Notes.finish(part);
            }
            if (wav == null) {
                if (notice.isEmpty()) notice = "No audio captured.";
                return;
            }
            foreground(true);
            state = PROCESSING;
            String text = Speech.run(this, wav, () -> cancelSpeech, percent -> progress = percent);
            if (cancelSpeech || text == null) {
                note("Audio saved. Open the note to transcribe later.");
            } else if (text.isEmpty()) {
                note("No speech recognised. Check the audio in your saved note.");
            } else {
                Notes.writeText(wav, text);
                note("Audio and transcript saved on this phone.");
            }
        } catch (Exception | LinkageError e) {
            note(wav == null ? "Could not finish saving. Check storage and reopen the app."
                    : "Audio saved. Transcription failed. Open the note to retry.");
        } finally {
            if (power.isHeld()) power.release();
            main.post(this::complete);
        }
    }

    private void note(String message) {
        notice = notice.isEmpty() ? message : notice + " " + message;
    }
    private void complete() {
        active = false;
        state = IDLE;
        revision++;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onTimeout(int startId, int type) {
        cancelSpeech = true;
        stopRecording = true;
        stopSelf();
    }
    @Override public void onDestroy() {
        stopRecording = cancelSpeech = true;
        worker.shutdown();
        super.onDestroy();
    }
}
