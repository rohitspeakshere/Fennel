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
    static final String START = "capture",
            RETRY = "retry",
            IMPORT = "import",
            STOP = "stop",
            CANCEL = "cancel";
    static final int IDLE = 0, PREPARING = 1, RECORDING = 2, PROCESSING = 3, IMPORTING = 4;
    static volatile int state = IDLE, progress, revision;
    static volatile boolean isVoice = true, caseTest;
    static volatile float level;
    static volatile long seconds;
    static volatile String source = "", notice = "", completed = "";
    static volatile boolean paused;
    private static final String CHANNEL = "session";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean stopRecording, cancelSpeech;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean active;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class)
                .createNotificationChannel(
                        new NotificationChannel(
                                CHANNEL,
                                "Recording and transcription",
                                NotificationManager.IMPORTANCE_LOW));
    }

    private void foreground(boolean processing) {
        boolean importing = state == IMPORTING;
        int immutable = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent show =
                PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), immutable);
        PendingIntent action =
                PendingIntent.getService(
                        this,
                        2,
                        new Intent(this, NoteService.class).setAction(processing ? CANCEL : STOP),
                        immutable);
        Notification n =
                new Notification.Builder(this, CHANNEL)
                        .setSmallIcon(R.drawable.ic_signal)
                        .setContentIntent(show)
                        .setContentTitle(
                                importing
                                        ? "Importing audio"
                                        : processing
                                                ? "Transcribing on this phone"
                                                : paused
                                                        ? "Paused • Mic open, audio discarded"
                                                        : getString(
                                                                R.string.mic_notification,
                                                                getString(R.string.app_name)))
                        .setContentText(
                                importing
                                        ? "Preparing an offline copy."
                                        : processing
                                                ? "Audio saved. You can retry later."
                                                : "Tap to see the input and timer.")
                        .setOnlyAlertOnce(true)
                        .setOngoing(true)
                        .setCategory(Notification.CATEGORY_SERVICE)
                        .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                        .addAction(
                                new Notification.Action.Builder(
                                                null,
                                                importing
                                                        ? "Cancel import"
                                                        : processing
                                                                ? "Cancel transcription"
                                                                : "Stop and save",
                                                action)
                                        .build())
                        .build();
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        if (processing)
            type =
                    Build.VERSION.SDK_INT >= 35
                            ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                            : ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        startForeground(17, n, type);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : intent.getAction();
        if (active) {
            if (STOP.equals(action)) stopRecording = true;
            if ("pause".equals(action) && state == RECORDING) {
                paused = !paused;
                try {
                    foreground(false);
                } catch (RuntimeException e) {
                    stopRecording = true;
                }
            }
            if (CANCEL.equals(action)) cancelSpeech = true;
            return START_NOT_STICKY;
        }
        boolean importing = IMPORT.equals(action);
        if (!START.equals(action) && !RETRY.equals(action) && !importing) {
            stopSelf();
            return START_NOT_STICKY;
        }
        active = true;
        stopRecording = cancelSpeech = false;
        seconds = progress = 0;
        level = 0;
        notice = source = completed = "";
        paused = false;
        int input = intent.getIntExtra("device", -1);
        isVoice = importing || input >= 0 || intent.getBooleanExtra("personal", false);
        caseTest = input >= 0 && intent.getBooleanExtra("caseTest", false);
        state = importing ? IMPORTING : PREPARING;
        boolean retry = RETRY.equals(action);
        try {
            foreground(retry || importing);
            worker.execute(() -> session(intent, retry));
        } catch (RuntimeException e) {
            notice = "Could not start. Keep the app open and check microphone permissions.";
            complete();
        }
        return START_NOT_STICKY;
    }

    private void session(Intent request, boolean retry) {
        PowerManager.WakeLock power =
                getSystemService(PowerManager.class)
                        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoiceNotes:note");
        File wav = null;
        try {
            power.acquire(TimeUnit.HOURS.toMillis(4));
            Notes notes = new Notes(getFilesDir());
            if (IMPORT.equals(request.getAction())) {
                try {
                    wav =
                            AudioImport.read(
                                    this,
                                    notes,
                                    request.getData(),
                                    () -> cancelSpeech,
                                    percent -> progress = percent);
                } catch (Exception e) {
                    notice =
                            "Could not import audio. Try a shorter local M4A, MP3 or PCM WAV and"
                                + " check free space.";
                    return;
                }
                if (wav == null) {
                    notice = cancelSpeech ? "Import cancelled." : "No audio in this file.";
                    return;
                }
            } else if (retry) {
                wav = notes.lookup(request.getStringExtra("file"));
            } else {
                int id = request.getIntExtra("device", -1);
                File part =
                        request.getBooleanExtra("personal", false)
                                ? notes.create(true)
                                : caseTest
                                        ? new File(
                                                notes.folder,
                                                "case-" + System.currentTimeMillis() + ".part")
                                        : notes.create(id >= 0);
                if (new StatFs(notes.folder.getPath()).getAvailableBytes() < 110L * 1024 * 1024) {
                    notice = "Free at least 110 MB for recording and transcription.";
                    return;
                }
                try {
                    Mic.capture(
                            getSystemService(AudioManager.class), id, part, () -> stopRecording);
                } catch (Mic.Problem e) {
                    notice = e.getMessage();
                } catch (Exception e) {
                    notice =
                            "Recording interrupted. Check permissions, storage and audio settings.";
                }
                if (part.exists()) wav = Notes.finish(part);
            }
            if (wav == null) {
                if (notice.isEmpty()) notice = "No audio captured.";
                return;
            }
            completed = wav.getName();
            progress = 0;
            state = PROCESSING;
            foreground(true);
            Moments moments = new Moments();
            String text =
                    Speech.run(
                            this, wav, () -> cancelSpeech, percent -> progress = percent, moments);
            if (cancelSpeech || text == null) {
                note("Audio saved. Open the note to transcribe later.");
            } else if (text.isEmpty()) {
                note("No speech recognised. Check the audio in your saved note.");
            } else {
                Notes.writeText(wav, text);
                try {
                    moments.save(wav, text);
                } catch (java.io.IOException ignored) {
                    /* Seek markers are optional. */
                }
                if (caseTest) note("Test saved. Listen for a change when you pressed TALK.");
            }
        } catch (Exception | LinkageError e) {
            note(
                    wav == null
                            ? "Could not finish saving. Check storage and reopen the app."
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
        active = paused = false;
        state = IDLE;
        revision++;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTimeout(int startId, int type) {
        cancelSpeech = true;
        stopRecording = true;
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopRecording = cancelSpeech = true;
        worker.shutdown();
        super.onDestroy();
    }
}
