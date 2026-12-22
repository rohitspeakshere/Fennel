package io.github.rohitspeakshere.voicenotes;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;

import java.io.*;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.*;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int INK = 0xff181818, DIM = 0xff616163, PAPER = 0xffF0F0EF,
            SOFT = 0xfff1f1f3, RED = 0xffD02E21, LIGHT = 0xff707074;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean voice = true, caseTest;
    private LinearLayout options;
    private TextView guidance;
    private int phase = -1, revision = -1;
    private Notes notes;
    private DotClock timer;
    private TextView status, source, action, voiceTab, roomTab, hint, notice, help;
    private Meter meter;
    private LinearLayout library, tools;
    private MediaPlayer player;
    private TextView playButton;
    private String exportFile;
    private boolean busy;
    private final Runnable tick = new Runnable() {
        public void run() {
            render();
            handler.postDelayed(this, phase == NoteService.IDLE ? 450 : 100);
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        notes = new Notes(getFilesDir());
        if (saved == null && NoteService.state != NoteService.IDLE) voice = NoteService.isVoice;
        if (saved != null) {
            voice = saved.getBoolean("voice", true);
            caseTest = saved.getBoolean("caseTest");
            exportFile = saved.getString("export");
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);
        getWindow().setDecorFitsSystemWindows(false);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        LinearLayout page = column();
        scroll.addView(page);
        pad(page, 16, 14);
        LinearLayout top = row();
        page.addView(top);
        pad(top, 0, 2);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_signal);
        icon.setColorFilter(RED);
        LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(dp(29),dp(29));
        iconSize.rightMargin = dp(6);
        top.addView(icon, iconSize);
        TextView wordmark = label(getString(R.string.app_name), 26, INK);
        wordmark.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        wordmark.setLetterSpacing(-.04f);
        wordmark.setMaxLines(2);
        wordmark.setAutoSizeTextTypeUniformWithConfiguration(16,26,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        wordmark.setMinHeight(dp(48));
        wordmark.setGravity(Gravity.CENTER_VERTICAL);
        half(top, wordmark);
        tools = row();
        tools.setBackground(shape(Color.WHITE, 32));
        tools.addView(tool(R.drawable.ic_search, "Search notes", this::search));
        tools.addView(tool(R.drawable.ic_about, "How it works", this::about));
        top.addView(tools);

        LinearLayout card = column();
        card.setBackground(shape(0xff1B1C1D, 28));
        pad(card, 14, 15);
        add(page, card, 13);
        LinearLayout tabs = row();
        tabs.setBackground(shape(0xff303133, 28));
        pad(tabs, 3, 3);
        card.addView(tabs);
        voiceTab = button("Voice note", () -> select(true));
        roomTab = button("Meeting", () -> select(false));
        half(tabs, voiceTab);
        half(tabs, roomTab);
        status = mono("", 12, DIM);
        status.setLetterSpacing(.08f);
        status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(card, status, 21);
        timer = new DotClock(this);
        LinearLayout.LayoutParams digits = new LinearLayout.LayoutParams(-1,dp(69));
        digits.topMargin = dp(7);
        card.addView(timer,digits);
        meter = new Meter();
        card.addView(meter, new LinearLayout.LayoutParams(-1, dp(36)));
        source = label("", 17, Color.WHITE);
        source.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        source.setGravity(Gravity.CENTER);
        add(card, source, 3);
        hint = label("", 14, 0xffc3c4c6);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(dp(2), 1f);
        add(card, hint, 5);
        action = button("Record voice note", this::tap);
        action.setMinHeight(dp(56));
        action.setTextSize(17);
        add(card, action, 16);
        LinearLayout bottom = row();
        pad(bottom, 14, 5);
        half(bottom, mono("OFFLINE  /  ENGLISH", 11, DIM));
        bottom.addView(mono("3 HOUR LIMIT", 11, DIM));
        add(page,bottom,4);
        notice = label("", 15, INK);
        notice.setBackground(shape(Color.WHITE, 16));
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        pad(notice, 14, 12);
        add(page, notice, 12);
        help = button("Open Bluetooth settings", () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        add(page, help, 8);
        options = row();
        pad(options, 0, 0);
        TextView test = button("Ear (3) case", this::caseGuide);
        TextView file = button("Import audio", this::importAudio);
        test.setBackground(pressable(Color.WHITE));
        file.setBackground(pressable(Color.WHITE));
        test.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_case, 0, 0, 0);
        file.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_import, 0, 0, 0);
        for (TextView item : new TextView[] {test, file}) {
            item.setCompoundDrawablePadding(dp(7));
            item.setTextSize(14);
            pad(item,13,9);
        }
        half(options, test);
        View divider = new View(this);
        divider.setBackgroundColor(PAPER);
        options.addView(divider, new LinearLayout.LayoutParams(dp(10), dp(22)));
        half(options, file);
        add(page, options, 4);
        guidance = label("1   Say “earbuds” with the case at arm’s length.\n\n"
                + "2   Double-press TALK. Bring the case close and say “case”. Press once to unlock.\n\n"
                + "3   Stop and save. Listen for a change in sound. Android may show the same headset for both mics.", 16, INK);
        pad(guidance, 21, 19);
        guidance.setLineSpacing(dp(2), 1);
        guidance.setBackground(shape(Color.WHITE, 24));
        add(page, guidance, 6);
        library = column();
        pad(library,0,0);
        add(page,library,21);
        setContentView(scroll);
        render();
    }

    private void select(boolean isVoice) {
        if (NoteService.state != NoteService.IDLE || busy) return;
        voice = isVoice;
        caseTest = false;
        NoteService.notice = "";
        phase = -1;
        render();
    }
    private void render() {
        int now = NoteService.state;
        boolean idle = now == NoteService.IDLE, processing = now == NoteService.PROCESSING;
        boolean importing = now == NoteService.IMPORTING;
        boolean testing = now == NoteService.RECORDING && NoteService.caseTest;
        boolean changed = phase != now || revision != NoteService.revision;
        if (changed) {
            phase = now;
            revision = NoteService.revision;
            busy = false;
            options.setVisibility(idle && voice ? View.VISIBLE : View.GONE);
            guidance.setVisibility(testing ? View.VISIBLE : View.GONE);
            library.setVisibility(idle ? View.VISIBLE : View.GONE);
            tools.setVisibility(idle ? View.VISIBLE : View.INVISIBLE);
            voiceTab.setEnabled(idle);
            roomTab.setEnabled(idle);
            voiceTab.setBackground(shape(voice ? Color.WHITE : 0xff303133, 24));
            roomTab.setBackground(shape(voice ? 0xff303133 : Color.WHITE, 24));

            int bg = now == NoteService.RECORDING ? RED : Color.WHITE;
            action.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33888888), shape(bg, 40), null));
            action.setTextColor(now == NoteService.RECORDING ? Color.WHITE : INK);
            status.setTextColor(now == NoteService.RECORDING ? 0xffff7868 : 0xffc4c5c8);
            meter.setVisibility(View.VISIBLE);
            action.setCompoundDrawablesRelativeWithIntrinsicBounds(idle ? R.drawable.ic_record : 0, 0, idle ? R.drawable.ic_space : 0, 0);
            pad(action,23,10);
            voiceTab.setTextColor(voice ? INK : 0xffe6e6e6);
            roomTab.setTextColor(voice ? 0xffe6e6e6 : INK);
            status.setText(importing ? "IMPORTING AUDIO" : idle ? "READY" : processing ? "TRANSCRIBING" :
                    now == NoteService.RECORDING ? "●  RECORDING" : "CHECKING INPUT");
            action.setText(idle ? (voice ? "Record voice note" : "Record meeting") :
                    processing ? "Transcribe later" : now == NoteService.RECORDING ? "Stop and save" : "Cancel");
            hint.setText(importing ? "Preparing a local copy for transcription."
                    : testing ? "Case test  ·  Physical mic unconfirmed"
                    : processing ? "Your audio is saved. You can cancel and retry transcription later."
                    : now == NoteService.RECORDING ? (voice ? "You can lock the screen." : "Face down is fine. Keep the mics clear.")
                    : !idle ? "Wait for the recording indicator."
                    : voice ? "For your voice, outside of calls."
                    : "Start first. Then place the phone face down.");
            if (idle) reload();
            voiceTab.setSelected(voice);
            roomTab.setSelected(!voice);
        }
        action.setEnabled(!busy);
        if (!changed && idle && NoteService.notice.contentEquals(notice.getText())) return;
        if (idle && !NoteService.notice.contentEquals(notice.getText())) notice.setText(NoteService.notice);
        help.setVisibility(idle && voice && NoteService.notice.contains("Bluetooth") ? View.VISIBLE : View.GONE);
        notice.setVisibility(idle && !NoteService.notice.isEmpty() ? View.VISIBLE : View.GONE);
        source.setText(importing ? "Decoding audio" : idle ? (voice ? "Bluetooth earbud mic" : "Phone microphone")
                : processing ? "English  ·  On this device"
                : now == NoteService.PREPARING ? "Getting ready…" : NoteService.source);
        timer.show(idle ? "00:00" : processing || importing ? NoteService.progress + "%" : Notes.time(NoteService.seconds));
        if (changed || !idle) meter.push(now == NoteService.RECORDING ? NoteService.level : 0, changed);
    }
    private void tap() {
        if (busy) return;
        int s = NoteService.state;
        if (s != NoteService.IDLE) {
            send(new Intent(this, NoteService.class)
                    .setAction(s == NoteService.PROCESSING || s == NoteService.IMPORTING ? NoteService.CANCEL : NoteService.STOP), false);
            return;
        }
        caseTest = false;
        if (!voice) {
            new AlertDialog.Builder(this).setTitle("Record this meeting?")
                    .setMessage("Ask everyone before recording and transcribing. Once the timer starts, place the phone face down near the middle of the table. Keep its microphones clear.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Everyone agrees", (d,w) -> permissions()).show();
        } else permissions();
    }
    private void caseGuide() {
        if (busy || !voice || NoteService.state != NoteService.IDLE) return;
        new AlertDialog.Builder(this).setTitle("Ear (3) case test")
                .setMessage("Connect Ear (3) and leave the buds out of the case. Use your own voice in a quiet room.\n\n"
                + "After Recording appears, double-press TALK to try locking the case mic. Press once to unlock. This gesture is documented for calls. It may not switch here.\n\n"
                + "The app transcribes the Bluetooth audio it receives. Play it back to compare the mics.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Start test", (d,w) -> { caseTest = true; permissions(); }).show();
    }
    private void importAudio() {
        if (busy || NoteService.state != NoteService.IDLE) return;
        new AlertDialog.Builder(this).setTitle("Import and transcribe")
                .setMessage("Choose an audio file you have permission to use. Try a local M4A, MP3 or WAV up to three hours long. This app saves its own audio copy and transcribes English offline.")
                .setNegativeButton("Cancel", null).setPositiveButton("Choose audio", (d,w) -> {
                    try {
                        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 12);
                    } catch (ActivityNotFoundException e) { toast("No file picker is available."); }
                }).show();
    }
    private boolean granted(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    private void permissions() {
        ArrayList<String> needed = new ArrayList<>();
        if (!granted(Manifest.permission.RECORD_AUDIO)) needed.add(Manifest.permission.RECORD_AUDIO);
        if (voice && !granted(Manifest.permission.BLUETOOTH_CONNECT)) needed.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)
                && !getPreferences(0).getBoolean("asked", false)) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
            getPreferences(0).edit().putBoolean("asked", true).apply();
        }
        if (needed.isEmpty()) chooseInput();
        else requestPermissions(needed.toArray(new String[0]), 10);
    }
    @Override public void onRequestPermissionsResult(int id, String[] p, int[] grants) {
        super.onRequestPermissionsResult(id, p, grants);
        if (id != 10) return;
        if (granted(Manifest.permission.RECORD_AUDIO) && (!voice || granted(Manifest.permission.BLUETOOTH_CONNECT)))
            chooseInput();
        else new AlertDialog.Builder(this).setTitle("Permissions needed")
                .setMessage("Allow Microphone to record. Voice notes also use Nearby devices to select your earbuds.")
                .setPositiveButton("App settings", (d,w) -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))).setNegativeButton("Cancel", null).show();
    }
    private void chooseInput() {
        if (!voice) { start(-1); return; }
        List<AudioDeviceInfo> devices = Mic.headsets(getSystemService(AudioManager.class));
        if (devices.isEmpty()) {
            NoteService.notice = "No Bluetooth microphone found. Connect your earphones and enable Phone calls in Bluetooth settings.";
            render();
        } else if (devices.size() == 1) start(devices.get(0).getId());
        else new AlertDialog.Builder(this).setTitle("Choose your microphone")
                .setItems(devices.stream().map(Mic::name).toArray(String[]::new),
                        (d,w) -> start(devices.get(w).getId())).show();
    }
    private void start(int device) {
        send(new Intent(this, NoteService.class).setAction(NoteService.START).putExtra("device", device)
                .putExtra("caseTest", device >= 0 && caseTest), true);
    }
    private void send(Intent i, boolean start) {
        busy = true;
        action.setEnabled(false);
        try {
            if (start) startForegroundService(i); else startService(i);
            handler.postDelayed(() -> { busy = false; render(); }, 1500);
        } catch (RuntimeException e) {
            busy = false;
            NoteService.notice = "Could not start a session. Check app permissions and try again.";
            render();
        }
    }
    private ImageButton tool(int id, String description, Runnable run) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(id);
        b.setContentDescription(description);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22888888), shape(Color.WHITE,24), null));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        b.setOnClickListener(v -> run.run());
        return b;
    }
    private void reload() {
        library.removeAllViews();
        List<File> files = notes.list();
        LinearLayout head = row();
        TextView saved = label("Saved notes", 23, INK);
        saved.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        saved.setLetterSpacing(-.035f);
        half(head, saved);
        pad(head, 5, 0);
        head.addView(mono(String.format(Locale.ROOT,"%02d", files.size()), 14, DIM));
        library.addView(head);
        if (files.isEmpty()) {
            TextView empty = label("Your recordings and transcripts will appear here.", 15, DIM);
            empty.setBackground(shape(Color.WHITE,20));
            pad(empty,18,20);
            add(library,empty,12);
            return;
        }
        String previous = "";
        java.time.LocalDate today = java.time.LocalDate.now();
        for (File file : files) {
            Date date = new Date(Notes.timestamp(file));
            java.time.LocalDate day = date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            String group = day.equals(today) ? "Today" : day.equals(today.minusDays(1)) ? "Yesterday"
                    : DateFormat.getDateInstance(DateFormat.MEDIUM).format(date);
            if (!previous.equals(group)) {
                TextView dayLabel = mono(group.toUpperCase(Locale.getDefault()), 11, DIM);
                pad(dayLabel,6,0);
                add(library,dayLabel,13);
                previous = group;
            }
            addNote(library, file, null);
        }
    }
    private void addNote(LinearLayout parent, File f, Dialog search) {
        LinearLayout box = column();
        box.setBackground(pressable(Color.WHITE));
        pad(box,17,15);
        String title = Notes.title(f);
        if (Notes.text(f).isFile()) {
            try (BufferedReader in = new BufferedReader(new FileReader(Notes.text(f)))) {
                char[] chars = new char[82];
                int n = in.read(chars);
                if (n > 0) title = new String(chars,0,n).split("[.?!\\n]",2)[0];
            } catch (IOException ignored) { /* Fall back to the mode name. */ }
        }
        TextView name = label(title, 17, INK);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(name);
        LinearLayout meta = row();
        String when = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(Notes.timestamp(f)));
        TextView type = mono(Notes.title(f).toUpperCase(Locale.ROOT), 11, DIM);
        type.setBackground(shape(SOFT,5));
        pad(type,6,3);
        half(meta, label(when + "  ·  " + Notes.duration(f),13,DIM));
        meta.addView(type);
        add(box,meta,6);
        box.setOnClickListener(v -> {
            if (NoteService.state == NoteService.IDLE && !busy) {
                if (search != null) search.dismiss();
                detail(f);
            } else toast("Finish the current session first.");
        });
        add(parent,box,8);
    }

    private void search() {
        Dialog dialog = sheet();
        LinearLayout page = sheetPage(dialog, "Search");
        EditText field = new EditText(this);
        field.setHint("Search transcripts");
        field.setTextSize(17);
        field.setSingleLine();
        field.setBackground(shape(SOFT,24));
        pad(field,18,13);
        add(page,field,10);
        ScrollView scroll = new ScrollView(this);
        LinearLayout results = column();
        scroll.addView(results);
        add(page,scroll,10);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        dialog.setOnDismissListener(d -> pool.shutdownNow());
        field.addTextChangedListener(new android.text.TextWatcher() {
            int version;
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void onTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(android.text.Editable text) {
                int request = ++version;
                String q = text.toString().trim().toLowerCase(Locale.ROOT);
                pool.execute(() -> {
                    List<File> matches = new ArrayList<>();
                    for (File f : notes.list()) {
                        if (Thread.currentThread().isInterrupted()) return;
                        try {
                            if (q.isEmpty() || Notes.title(f).toLowerCase(Locale.ROOT).contains(q)
                                    || (Notes.text(f).isFile() && Notes.readText(f).toLowerCase(Locale.ROOT).contains(q))) matches.add(f);
                        } catch (IOException ignored) { /* An unavailable note is not a match. */ }
                    }
                    handler.post(() -> {
                        if (!dialog.isShowing() || request != version) return;
                        results.removeAllViews();
                        if (matches.isEmpty()) add(results,label(q.isEmpty() ? "No saved notes yet." : "No matching notes.",16,DIM),16);
                        for (File f : matches) addNote(results,f,dialog);
                    });
                });
            }
        });
        dialog.show();
        field.setText("");
        field.requestFocus();
    }
    private Dialog sheet() {
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        dialog.getWindow().setStatusBarColor(Color.WHITE);
        dialog.getWindow().setNavigationBarColor(Color.WHITE);
        return dialog;
    }
    private LinearLayout sheetPage(Dialog dialog, String title) {
        LinearLayout page = column();
        page.setBackgroundColor(Color.WHITE);
        pad(page,20,14);
        dialog.getWindow().setDecorFitsSystemWindows(false);
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left+dp(20),i.top+dp(10),i.right+dp(20),i.bottom+dp(10));
            return insets;
        });
        LinearLayout bar = row();
        half(bar,label(title,22,INK));
        bar.addView(button("Done",dialog::dismiss));
        page.addView(bar);
        dialog.setContentView(page);
        dialog.getWindow().setLayout(-1,-1);
        dialog.getWindow().getInsetsController().setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        return page;
    }
    private void detail(File wav) {
        boolean hasText = Notes.text(wav).isFile();
        String content;
        try { content = hasText ? Notes.readText(wav) : ""; }
        catch (IOException e) { toast("Transcript unavailable."); return; }
        Dialog dialog = sheet();
        LinearLayout page = sheetPage(dialog, Notes.title(wav));
        Date date = new Date(Notes.timestamp(wav));
        add(page, label(DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(date)
                + "   ·   " + Notes.duration(wav), 14, DIM), 10);
        LinearLayout body = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        TextView play = button(getString(R.string.play), () -> {});
        playButton = play;
        SeekBar scrub = new SeekBar(this);
        LinearLayout playback = row();
        playback.setBackground(shape(INK,36));
        pad(playback,5,5);
        play.setBackground(shape(RED,26));
        play.setTextColor(Color.WHITE);
        play.setMinWidth(dp(68));
        playback.addView(play);
        scrub.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
        scrub.setThumbTintList(android.content.res.ColorStateList.valueOf(RED));
        scrub.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff88898b));
        scrub.setEnabled(false);
        half(playback, scrub);
        TextView elapsed = mono("00:00", 13, Color.WHITE);
        pad(elapsed, 9, 0);
        playback.addView(elapsed);
        add(page,playback,24);
        page.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
        play.setOnClickListener(v -> {
            try {
                if (player == null) {
                    player = new MediaPlayer();
                    player.setDataSource(wav.getAbsolutePath());
                    player.prepare();
                    scrub.setMax(player.getDuration());
                    scrub.setEnabled(true);
                    player.setOnCompletionListener(mp -> {
                        play.setText(R.string.play);
                        mp.seekTo(0);
                        scrub.setProgress(0);
                    });
                    scrub.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                        public void onProgressChanged(SeekBar s, int pos, boolean user) {
                            elapsed.setText(Notes.time(pos / 1000));
                            if (player != null && user) player.seekTo(pos);
                        }
                        public void onStartTrackingTouch(SeekBar s) {}
                        public void onStopTrackingTouch(SeekBar s) {}
                    });
                    handler.post(new Runnable() {
                        public void run() {
                            if (player == null || !dialog.isShowing()) return;
                            if (player.isPlaying()) scrub.setProgress(player.getCurrentPosition());
                            handler.postDelayed(this, 400);
                        }
                    });
                }
                if (player.isPlaying()) { player.pause(); play.setText(R.string.play); }
                else { player.start(); play.setText(R.string.pause); }
            } catch (IOException | RuntimeException e) {
                releasePlayer();
                play.setText(R.string.play);
                toast("Unable to play this recording.");
            }
        });
        LinearLayout commands = row();
        add(page, commands, 12);
        add(body, mono("TRANSCRIPT   /   ENGLISH", 12, DIM), 26);
        TextView text = label(content, 21, INK);
        if (hasText) {

            text.setTextIsSelectable(true);
            text.setLineSpacing(dp(6), 1f);
            add(body, text, 10);
            half(commands, button("Edit", () -> edit(wav, text)));
            commands.addView(new Space(this), dp(8), 1);
        } else {
            add(body, button("Transcribe offline", () -> {
                dialog.dismiss();
                send(new Intent(this, NoteService.class).setAction(NoteService.RETRY)
                        .putExtra("file", wav.getName()), true);
            }), 10);
        }
        Runnable remove = () -> new AlertDialog.Builder(this)
                .setTitle("Delete this note?").setMessage("This removes the recording and transcript from this device.")
                .setNegativeButton("Keep", null).setPositiveButton("Delete", (d,w) -> {
                    dialog.dismiss();
                    try {
                        Files.deleteIfExists(Notes.text(wav).toPath());
                        Files.deleteIfExists(new File(Notes.text(wav).getPath() + ".tmp").toPath());
                        Files.deleteIfExists(wav.toPath());
                        NoteService.notice = "";
                    } catch (IOException e) { toast("Unable to remove all files."); }
                    reload();
                }).show();
        TextView share = button("Share", () -> {
            String[] options = hasText ? new String[]{"Share WAV","Save WAV","Share text"}
                    : new String[]{"Share WAV","Save WAV"};
            new AlertDialog.Builder(this).setTitle("Share or save a copy").setItems(options, (d,which) -> {
                if (which == 0) shareAudio(wav);
                else if (which == 1) export(wav);
                else {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, text.getText().toString());
                    startActivity(Intent.createChooser(i, "Share transcript"));
                }
            }).show();
        });
        share.setTextColor(Color.WHITE);
        share.setBackground(pressable(INK));
        half(commands,share);
        commands.addView(new Space(this),dp(8),1);
        commands.addView(tool(R.drawable.ic_delete,"Delete note",remove));
        dialog.setOnDismissListener(d -> { releasePlayer(); reload(); });
        dialog.show();
    }
    private void edit(File wav, TextView view) {
        EditText editor = new EditText(this);
        editor.setText(view.getText());
        editor.setMaxLines(12);
        editor.setMinLines(4);
        editor.setGravity(Gravity.TOP);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this).setTitle("Edit transcript").setView(editor)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", (d,w) -> {
                    String revised = editor.getText().toString().trim();
                    if (revised.isEmpty()) { toast("Transcript left unchanged."); return; }
                    try { Notes.writeText(wav, revised); view.setText(revised); }
                    catch (IOException e) { toast("Unable to save changes."); }
                }).show();
    }
    private void shareAudio(File wav) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", wav);
        Intent share = new Intent(Intent.ACTION_SEND).setType("audio/wav")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        share.setClipData(ClipData.newRawUri("Recording", uri));
        startActivity(Intent.createChooser(share, "Share audio"));
    }
    private void export(File file) {
        exportFile = file.getName();
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/wav").putExtra(Intent.EXTRA_TITLE, exportFile);
        startActivityForResult(i, 11);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == 12 && !busy && NoteService.state == NoteService.IDLE) {
            if (!ContentResolver.SCHEME_CONTENT.equals(data.getData().getScheme())) {
                toast("Select an audio document from your phone.");
                return;
            }
            send(new Intent(this, NoteService.class).setAction(NoteService.IMPORT)
                    .setData(data.getData()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), true);
            return;
        }
        if (request != 11) return;
        File f = notes.lookup(exportFile);
        if (f == null) { toast("Audio unavailable."); return; }
        Uri uri = data.getData();
        toast("Saving a copy…");
        new Thread(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException();
                Files.copy(f.toPath(), out);
                runOnUiThread(() -> toast("Audio exported."));
            } catch (IOException | SecurityException e) { runOnUiThread(() -> toast("Export failed.")); }
        }, "audio-export").start();
    }
    private void about() {
        new AlertDialog.Builder(this).setTitle(getString(R.string.app_name) + "   /   " + BuildConfig.VERSION_NAME)
                .setMessage("Voice note uses your Bluetooth mic. During calls you hear the other person through your earphones, but Android does not give this app their audio. Import an authorised recording instead.\n\n"
                + "For a meeting, get permission first. Start recording, check the timer and place the phone face down with its mics clear. Allow notifications to stop from the lock screen. Record or import up to 3 hours at a time, about 115 MB per hour.\n\n"
                + "Vosk transcribes English offline after you stop. No per-minute fees. Your phone supplies the storage and battery. Check names and dates. Files remain private to this app until you share or export them. Uninstalling deletes local notes.\n\n"
                + "Share → Save WAV exports a copy for other apps to import. Essential availability varies. This independent community app is unaffiliated with Nothing Technology.")
                .setPositiveButton("Close", null).setNeutralButton("Licenses", (d,w) -> licenses()).show();
    }
    private void licenses() {
        StringBuilder out = new StringBuilder();
        for (String file : new String[]{"NOTICE.txt","MIT.txt","Apache-2.0.txt"}) {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open(file)))) {
                for (String line; (line = r.readLine()) != null; ) out.append(line).append('\n');
            } catch (IOException e) { toast("License unavailable."); return; }
        }
        new AlertDialog.Builder(this).setTitle("Open source").setMessage(out)
                .setPositiveButton("Done", null).show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("voice", voice);
        out.putString("export", exportFile);
        out.putBoolean("caseTest", caseTest);
    }
    @Override protected void onResume() {
        super.onResume();
        handler.post(tick);
    }
    @Override protected void onPause() {
        handler.removeCallbacks(tick);
        if (player != null && player.isPlaying()) {
            player.pause();
            playButton.setText(R.string.play);
        }
        super.onPause();
    }
    private void releasePlayer() {
        if (player != null) { player.release(); player = null; }
    }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void pad(View v, int x, int y) { v.setPadding(dp(x), dp(y), dp(x), dp(y)); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radius));
        g.setColor(color);
        return g;
    }
    private Drawable pressable(int color) {
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000), shape(color,16), null);
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private void add(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(gap);
        parent.addView(child,p);
    }
    private void half(LinearLayout row, View child) {
        row.addView(child,new LinearLayout.LayoutParams(0,-2,1));
    }
    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(size);
        return t;
    }
    private TextView mono(String text, int size, int color) {
        TextView t = label(text,size,color);
        t.setTypeface(Typeface.MONOSPACE);
        return t;
    }
    private TextView button(String text, Runnable run) {
        TextView b = label(text,15,INK);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setBackground(pressable(SOFT));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setFocusable(true);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        b.setOnClickListener(v -> run.run());
        pad(b,12,8);
        return b;
    }
    private final class Meter extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float[] samples = new float[57];
        Meter() { super(MainActivity.this); }
        void push(float value, boolean reset) {
            if (reset) Arrays.fill(samples, 0);
            System.arraycopy(samples,1,samples,0,samples.length-1);
            samples[samples.length-1] = value;
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            float spacing = getWidth() / (float)samples.length;
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.min(dp(3), spacing*.5f));
            for (int i = 0; i < samples.length; i++) {
                boolean done = phase == NoteService.PROCESSING && (i + 1) * 100 <= samples.length * NoteService.progress;
                float h = done ? dp(9) : samples[i] * (getHeight()*.44f) + .5f;
                if (phase == NoteService.IDLE) h = i % 7 == 0 ? dp(3) : dp(1);
                float x = (i+.5f)*spacing;
                paint.setColor(done || samples[i] > .01f ? 0xffff6354 : 0xff626467);
                canvas.drawLine(x,getHeight()/2f-h,x,getHeight()/2f+h,paint);
            }
        }
    }
}
