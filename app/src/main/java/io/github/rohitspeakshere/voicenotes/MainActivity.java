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
    private static final int INK = 0xff191918,
            PAPER = 0xffF6F5F2,
            DIM = 0xff656563,
            RED = 0xffcc301c,
            SOFT = 0xffeae9e5,
            WHITE = Color.WHITE,
            DARK = 0xff19191a,
            GRAY = 0xffbdbdbe;
    private static final int PHONE = 0, EAR = 1, ROOM = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick =
            new Runnable() {
                public void run() {
                    render();
                    handler.postDelayed(this, phase == NoteService.IDLE ? 450 : 100);
                }
            };
    private Notes notes;
    private LinearLayout root, library;
    private TextView notice, action, hint, status, pause;
    private DotClock timer;
    private Signal meter;
    private int phase = -1, revision = -1, mode, filter;
    private boolean busy, welcome, caseTest;
    private String exportFile;
    private Typeface family, strong;
    private TextView playButton;
    private MediaPlayer player;
    private Uri incoming;
    private Dialog open;

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        notes = new Notes(getFilesDir());
        family = getResources().getFont(R.font.book);
        strong = getResources().getFont(R.font.bold);
        if (family == null) family = getResources().getFont(R.font.manrope);
        if (strong == null) strong = Typeface.DEFAULT_BOLD;
        mode = getPreferences(0).getInt("input", PHONE);
        welcome =
                !getPreferences(0).getBoolean("introduced", false)
                        && notes.list().isEmpty()
                        && NoteService.state == NoteService.IDLE;
        if (!notes.list().isEmpty())
            getPreferences(0).edit().putBoolean("introduced", true).apply();
        if (saved != null) {
            caseTest = saved.getBoolean("caseTest");
            filter = saved.getInt("filter");
            exportFile = saved.getString("export");
            incoming = saved.getParcelable("incoming");
        }
        getWindow().setDecorFitsSystemWindows(false);
        root = column();
        root.setOnApplyWindowInsetsListener(
                (v, insets) -> {
                    Insets i =
                            insets.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout());
                    v.setPadding(i.left, i.top, i.right, i.bottom);
                    return insets;
                });
        setContentView(root);
        render();
        if (saved == null
                && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0)
            receive(getIntent());
        else if (incoming != null) confirmShare();
    }

    private void bars(boolean dark) {
        int flags =
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : flags, flags);
        int color = dark ? DARK : PAPER;
        root.setBackgroundColor(color);
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
    }

    private void render() {
        int now = NoteService.state;
        if (phase != now || revision != NoteService.revision) {
            boolean showNote = now == NoteService.IDLE && !NoteService.completed.isEmpty();

            phase = now;
            revision = NoteService.revision;
            busy = false;
            root.removeAllViews();
            bars(now != NoteService.IDLE);
            if (now == NoteService.IDLE) {
                if (welcome && !showNote) intro();
                else {
                    welcome = false;
                    if (showNote) filter = 0;
                    home();
                    if (showNote) {
                        File wav = notes.lookup(NoteService.completed);
                        NoteService.completed = "";
                        if (wav != null && NoteService.notice.isEmpty()) detail(wav);
                    }
                }
            } else session();
        }
        if (now == NoteService.IDLE) {
            if (notice != null && !NoteService.notice.contentEquals(notice.getText())) {
                notice.setText(NoteService.notice);
                notice.setVisibility(NoteService.notice.isEmpty() ? View.GONE : View.VISIBLE);
            }
            return;
        }
        boolean live = now == NoteService.RECORDING, paused = NoteService.paused;
        if (live) {
            timer.show(Notes.time(NoteService.seconds));
            meter.sample(paused ? 0 : NoteService.level);
            status.setText(paused ? "PAUSED" : "●  RECORDING");
            pause.setText(paused ? "Resume" : "Pause");
            hint.setText(
                    paused
                            ? "No audio is being saved."
                            : NoteService.caseTest
                                    ? "Double-press TALK and speak close to the case. Press once to"
                                          + " unlock."
                                    : NoteService.isVoice
                                            ? "You can lock the screen."
                                            : "Place the phone face down. Keep the mics clear.");
        } else {
            timer.show(now == NoteService.PREPARING ? "00:00" : NoteService.progress + "%");
        }
    }

    private void resetPage() {
        phase = -1;
        render();
    }

    private LinearLayout scrollPage(LinearLayout parent) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        scroll.addView(page);
        parent.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private void brand(LinearLayout row) {
        ImageView image = new ImageView(this);
        image.setImageResource(R.drawable.ic_signal);
        image.setColorFilter(0xffe83b26);
        row.addView(image, dp(25), dp(25));
        TextView logo = title(getString(R.string.app_name), 18);
        logo.setMaxLines(1);
        logo.setAutoSizeTextTypeUniformWithConfiguration(
                13, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        pad(logo, 6, 0);
        half(row, logo);
    }

    private void intro() {
        LinearLayout page = scrollPage(root);
        pad(page, 25, 17);
        LinearLayout header = row();
        brand(header);
        TextView skip = button("Skip", () -> finishIntro(PHONE));
        skip.setBackground(pressable(Color.TRANSPARENT));
        header.addView(skip);
        page.addView(header);
        View art = new Signal(this, Signal.LOOP);
        page.addView(
                art,
                new LinearLayout.LayoutParams(
                        -1,
                        dp(getResources().getConfiguration().screenHeightDp < 720 ? 155 : 228),
                        1));
        TextView hero =
                title(
                        "Say it now.\nFind it later.",
                        getResources().getConfiguration().screenWidthDp < 360 ? 37 : 45);
        hero.setLetterSpacing(-.052f);
        hero.setLineSpacing(-dp(7), 1);
        page.addView(hero);
        TextView sub =
                label(
                        "Record a thought or a meeting. Get searchable English notes on your phone,"
                            + " even offline.",
                        16,
                        DIM);
        sub.setLineSpacing(dp(3), 1);
        add(page, sub, 14);
        TextView begin = button("Use earphones", () -> finishIntro(EAR));
        begin.setBackground(pressable(INK));
        begin.setTextColor(WHITE);
        begin.setMinHeight(dp(58));
        begin.setTextSize(17);
        begin.setCompoundDrawablesRelativeWithIntrinsicBounds(
                icon(R.drawable.ic_ear, WHITE), null, icon(R.drawable.ic_arrow, WHITE), null);
        pad(begin, 20, 10);
        add(page, begin, 28);
        TextView use = button("Use phone mic", () -> finishIntro(PHONE));
        use.setMinHeight(dp(56));
        use.setCompoundDrawablesRelativeWithIntrinsicBounds(
                icon(R.drawable.ic_phone, INK), null, icon(R.drawable.ic_arrow, INK), null);
        pad(use, 20, 10);
        add(page, use, 10);
        TextView later =
                button(
                        "Import a recording",
                        () -> {
                            finishIntro(PHONE);
                            importAudio();
                        });
        later.setBackground(pressable(Color.TRANSPARENT));
        add(page, later, 6);
    }

    private void finishIntro(int m) {
        welcome = false;
        getPreferences(0).edit().putBoolean("introduced", true).apply();
        choose(m);
    }

    private void choose(int input) {
        mode = input;
        caseTest = false;
        getPreferences(0).edit().putInt("input", mode).apply();
        NoteService.notice = "";
        resetPage();
    }

    private void home() {
        LinearLayout head = row();
        pad(head, 17, 9);
        root.addView(head);
        brand(head);
        head.addView(tool(R.drawable.ic_search, "Search notes", this::search));
        head.addView(tool(R.drawable.ic_tune, "Settings and help", this::about));
        LinearLayout page = scrollPage(root);
        pad(page, 22, 8);
        notice = label("", 15, INK);
        notice.setVisibility(View.GONE);
        notice.setOnClickListener(
                v -> {
                    NoteService.notice = "";
                    render();
                });
        notice.setBackground(shape(0xffffe4da, 18));
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        pad(notice, 15, 13);
        page.addView(notice);
        library = column();
        page.addView(library, new LinearLayout.LayoutParams(-1, -2, 1));
        reload();

        LinearLayout outer = column();
        pad(outer, 16, 13);
        root.addView(outer);
        LinearLayout dock = row();
        dock.setBackground(shape(INK, 34));
        int color = WHITE;
        pad(dock, 12, 12);
        outer.addView(dock);
        LinearLayout pick = column();
        pad(pick, 5, 7);
        pick.setBackground(pressable(Color.TRANSPARENT));
        pick.setGravity(Gravity.CENTER_HORIZONTAL);
        pick.setFocusable(true);
        pick.setOnClickListener(v -> inputMenu());
        pick.setContentDescription("Choose input");
        TextView kind = title(mode == ROOM ? "Meeting" : "Voice note", 16);
        kind.setMaxLines(1);
        kind.setAutoSizeTextTypeUniformWithConfiguration(
                11, 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        kind.setTextColor(color);
        kind.setCompoundDrawablesRelativeWithIntrinsicBounds(
                null, null, icon(R.drawable.ic_up, color), null);
        kind.setCompoundDrawablePadding(0);
        pick.addView(kind, new LinearLayout.LayoutParams(-2, -2));
        TextView input = label(mode == EAR ? "Earphones" : "Phone mic", 14, GRAY);
        input.setGravity(Gravity.CENTER);
        add(pick, input, 3);
        half(dock, pick);
        View record = pressDisc(false);
        dock.addView(record, dp(74), dp(74));
        LinearLayout file = column();
        file.setGravity(Gravity.CENTER);
        file.setOnClickListener(v -> importAudio());
        file.setFocusable(true);
        file.setContentDescription("Import audio");
        file.setBackground(pressable(Color.TRANSPARENT));
        ImageView down = new ImageView(this);
        down.setImageDrawable(icon(R.drawable.ic_import, color));
        file.addView(down, dp(23), dp(23));
        TextView caption = label("Import", 14, color);
        caption.setGravity(Gravity.CENTER);
        add(file, caption, 4);
        dock.addView(file, new LinearLayout.LayoutParams(0, dp(66), 1));
    }

    private View pressDisc(boolean recording) {
        Signal key = new Signal(this, recording ? Signal.STOP : Signal.DISC);
        key.setContentDescription(
                recording
                        ? "Stop and save"
                        : mode == ROOM ? "Record meeting" : "Record voice note");
        key.setFocusable(true);
        key.setOnClickListener(
                v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    tap();
                });
        key.setStateListAnimator(pressAnim());
        return key;
    }

    private android.animation.StateListAnimator pressAnim() {
        android.animation.StateListAnimator states = new android.animation.StateListAnimator();
        for (boolean down : new boolean[] {true, false}) {
            float scale = down ? .9f : 1;
            android.animation.ObjectAnimator a =
                    android.animation.ObjectAnimator.ofPropertyValuesHolder(
                            (View) null,
                            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, scale));
            a.setDuration(105);
            states.addState(down ? new int[] {android.R.attr.state_pressed} : new int[] {}, a);
        }
        return states;
    }

    private void session() {
        LinearLayout pane = scrollPage(root);
        pad(pane, 23, 23);
        boolean live = phase == NoteService.RECORDING,
                processing = phase == NoteService.PROCESSING,
                start = phase == NoteService.PREPARING;
        status =
                mono(
                        start
                                ? "CHECKING INPUT"
                                : processing ? "TRANSCRIBING" : live ? "RECORDING" : "IMPORTING",
                        12,
                        live ? 0xffff6b53 : GRAY);
        status.setLetterSpacing(.09f);
        status.setGravity(Gravity.CENTER);
        add(pane, status, 18);
        TextView what =
                title(
                        live
                                ? NoteService.caseTest
                                        ? "Case test"
                                        : NoteService.isVoice ? "Voice note" : "Meeting"
                                : start
                                        ? "Getting ready"
                                        : processing ? "Making your note" : "Reading audio",
                        31);
        what.setTextColor(WHITE);
        what.setGravity(Gravity.CENTER);
        add(pane, what, 12);
        meter = new Signal(this, live ? Signal.LIVE : Signal.TRACE);
        pane.addView(meter, new LinearLayout.LayoutParams(-1, dp(135), 1));
        timer = new DotClock(this);
        pane.addView(timer, -1, dp(68));
        TextView source =
                label(
                        live
                                ? NoteService.source
                                : start ? "Wait for the timer" : "English  ·  On this phone",
                        17,
                        WHITE);
        source.setGravity(Gravity.CENTER);
        add(pane, source, 26);
        hint =
                label(
                        processing
                                ? "Your audio is saved. You can switch apps."
                                : start ? "Checking your microphone…" : "Creating a local copy.",
                        15,
                        GRAY);
        hint.setGravity(Gravity.CENTER);
        add(pane, hint, 9);
        if (live) {
            TextView cap = mono("3 HOURS MAX", 11, GRAY);
            cap.setGravity(Gravity.CENTER);
            add(pane, cap, 14);
            pause =
                    button(
                            "Pause",
                            () -> {
                                if (!busy)
                                    startService(
                                            new Intent(this, NoteService.class).setAction("pause"));
                            });
            pause.setTextColor(WHITE);
            pause.setBackground(pressable(0xff343436));
            add(pane, pause, 23);
            LinearLayout controls = row();
            controls.setGravity(Gravity.CENTER);
            controls.addView(pressDisc(true), dp(88), dp(88));
            add(pane, controls, 28);
        }
        action =
                button(
                        processing ? "Transcribe later" : live ? "Stop and save" : "Cancel",
                        this::tap);
        action.setBackground(pressable(live ? Color.TRANSPARENT : 0xff343436));
        action.setTextColor(WHITE);
        add(pane, action, live ? 0 : 44);
    }

    private void inputMenu() {
        if (busy || phase != NoteService.IDLE) return;
        Dialog d = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = d.getWindow();
        win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        win.setDimAmount(.35f);
        win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.setGravity(Gravity.BOTTOM);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = column();
        list.setBackground(shape(PAPER, 30));
        pad(list, 20, 22);
        scroll.addView(list);
        scroll.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    Insets b =
                            i.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout());
                    v.setPadding(dp(8) + b.left, b.top, dp(8) + b.right, b.bottom + dp(8));
                    return i;
                });
        LinearLayout head = row();
        half(head, title("Record with", 27));
        head.addView(tool(R.drawable.ic_close, "Close", d::dismiss));
        list.addView(head);
        int[] icons = {
            R.drawable.ic_phone, R.drawable.ic_ear, R.drawable.ic_room, R.drawable.ic_case
        };
        String[] choices = {"Phone mic", "Earphones", "Meeting", "Ear (3) case"};
        String[] blurbs = {
            "A quick personal voice note",
            "Use a Bluetooth microphone",
            "Phone face down on the table",
            "Test the TALK button"
        };
        for (int i = 0; i < 4; i++) {
            int opt = i;
            LinearLayout item = row();
            pad(item, 14, 16);
            item.setBackground(pressable(mode == i ? INK : WHITE));
            int fg = mode == i ? WHITE : INK;
            ImageView image = new ImageView(this);
            image.setImageDrawable(icon(icons[i], fg));
            item.addView(image, dp(25), dp(25));
            LinearLayout cells = column();
            pad(cells, 13, 0);
            TextView name = title(choices[i], 17);
            name.setTextColor(fg);
            cells.addView(name);
            add(cells, label(blurbs[i], 14, mode == i ? GRAY : DIM), 3);
            half(item, cells);
            if (mode == i) item.addView(label("●", 15, 0xffff533e));
            item.setFocusable(true);
            item.setOnClickListener(
                    v -> {
                        d.dismiss();
                        if (opt == 3) caseGuide();
                        else choose(opt);
                    });
            add(list, item, 9);
        }
        add(
                list,
                label(
                        "Up to 3 hours per recording. Ask everyone before recording or"
                            + " transcribing.",
                        14,
                        DIM),
                17);
        d.setContentView(scroll);
        d.setCanceledOnTouchOutside(true);
        win.setLayout(-1, -2);
        d.show();
    }

    private void tap() {
        if (busy) return;
        int s = NoteService.state;
        if (s != NoteService.IDLE) {
            send(
                    new Intent(this, NoteService.class)
                            .setAction(
                                    s == NoteService.PROCESSING || s == NoteService.IMPORTING
                                            ? NoteService.CANCEL
                                            : NoteService.STOP),
                    false);
            return;
        }
        caseTest = false;
        if (mode == ROOM)
            new AlertDialog.Builder(this)
                    .setTitle("Record this meeting?")
                    .setMessage(
                            "Ask everyone before recording and transcribing. Once the timer starts,"
                                + " place the phone face down with the microphones clear.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Everyone agrees", (d, w) -> permissions())
                    .show();
        else permissions();
    }

    private void receive(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        setIntent(new Intent(this, MainActivity.class));
        if (busy || NoteService.state != NoteService.IDLE) {
            toast("Finish your current note first.");
            return;
        }
        Object value;
        try {
            value = i.getParcelableExtra(Intent.EXTRA_STREAM);
        } catch (BadParcelableException e) {
            toast("Unable to open this recording.");
            return;
        }
        if (!(value instanceof Uri uri)
                || !acceptable(uri)
                || i.getType() == null
                || !i.getType().startsWith("audio/")) {
            toast("Share a single audio recording.");
            return;
        }
        if (open != null && open.isShowing()) open.dismiss();
        incoming = uri;
        confirmShare();
    }

    private boolean acceptable(Uri uri) {
        return "content".equals(uri.getScheme())
                && uri.getAuthority() != null
                && !(getPackageName() + ".files").equals(uri.getAuthority());
    }

    private void confirmShare() {
        new AlertDialog.Builder(this)
                .setTitle("Transcribe this recording?")
                .setMessage(
                        "Only import audio you have permission to use. A copy and its English"
                            + " transcript will stay on this phone.")
                .setNegativeButton("Cancel", (d, w) -> incoming = null)
                .setOnCancelListener(d -> incoming = null)
                .setPositiveButton(
                        "Transcribe",
                        (d, w) -> {
                            Uri uri = incoming;
                            incoming = null;
                            if (welcome) finishIntro(PHONE);
                            if (uri != null) importDocument(uri);
                        })
                .show();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        receive(i);
    }

    private void importDocument(Uri uri) {
        if (!acceptable(uri) || busy || NoteService.state != NoteService.IDLE) {
            toast("Choose one available audio file.");
            return;
        }
        send(
                new Intent(this, NoteService.class)
                        .setAction(NoteService.IMPORT)
                        .setData(uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                true);
    }

    private boolean bluetooth() {
        return caseTest || mode == EAR;
    }

    private void caseGuide() {
        if (busy || NoteService.state != NoteService.IDLE) return;
        new AlertDialog.Builder(this)
                .setTitle("Ear (3) case test")
                .setMessage(
                        "Connect Ear (3) and leave the buds out of the case. Use your own voice in"
                            + " a quiet room.\n\n"
                            + "After Recording appears, double-press TALK to try locking the case"
                            + " mic. Press once to unlock. This gesture is documented for calls. It"
                            + " may not switch here.\n\n"
                            + "The app transcribes the Bluetooth audio it receives. Play it back to"
                            + " compare the mics.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                        "Start test",
                        (d, w) -> {
                            caseTest = true;
                            permissions();
                        })
                .show();
    }

    private void importAudio() {
        if (busy || NoteService.state != NoteService.IDLE) return;
        new AlertDialog.Builder(this)
                .setTitle("Import and transcribe")
                .setMessage(
                        "Choose an audio file you have permission to use. Try a local M4A, MP3 or"
                            + " WAV up to three hours long. This app saves its own audio copy and"
                            + " transcribes English offline.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                        "Choose audio",
                        (d, w) -> {
                            try {
                                startActivityForResult(
                                        new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                                .addCategory(Intent.CATEGORY_OPENABLE)
                                                .setType("audio/*"),
                                        12);
                            } catch (ActivityNotFoundException e) {
                                toast("No file picker is available.");
                            }
                        })
                .show();
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void permissions() {
        ArrayList<String> needed = new ArrayList<>();
        if (!granted(Manifest.permission.RECORD_AUDIO))
            needed.add(Manifest.permission.RECORD_AUDIO);
        if (bluetooth() && !granted(Manifest.permission.BLUETOOTH_CONNECT))
            needed.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (needed.isEmpty()) chooseInput();
        else requestPermissions(needed.toArray(new String[0]), 10);
    }

    @Override
    public void onRequestPermissionsResult(int id, String[] p, int[] grants) {
        super.onRequestPermissionsResult(id, p, grants);
        if (id == 13 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            toast("Allow notifications in app settings for lock screen controls.");
            return;
        }
        if (id != 10) return;
        if (granted(Manifest.permission.RECORD_AUDIO)
                && (!bluetooth() || granted(Manifest.permission.BLUETOOTH_CONNECT))) chooseInput();
        else
            new AlertDialog.Builder(this)
                    .setTitle("Permissions needed")
                    .setMessage(
                            "Allow Microphone to record. Only Bluetooth recording also needs Nearby"
                                + " devices.")
                    .setPositiveButton(
                            "App settings",
                            (d, w) ->
                                    startActivity(
                                            new Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Cancel", null)
                    .show();
    }

    private void chooseInput() {
        if (!bluetooth()) {
            start(-1);
            return;
        }
        List<AudioDeviceInfo> devices;
        try {
            devices = Mic.headsets(getSystemService(AudioManager.class));
        } catch (RuntimeException e) {
            toast("Bluetooth unavailable. Check Nearby devices permission.");
            return;
        }
        if (devices.isEmpty()) {
            NoteService.notice =
                    "No Bluetooth microphone found. Connect your earphones and enable Phone calls"
                        + " in Bluetooth settings.";
            render();
            new AlertDialog.Builder(this)
                    .setTitle("Connect your earphones")
                    .setMessage(
                            "No Bluetooth microphone found. Pair your earphones with Phone calls"
                                + " enabled, then try again.")
                    .setPositiveButton(
                            "Bluetooth settings",
                            (a, b) -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))
                    .setNeutralButton("Use phone mic", (a, b) -> choose(PHONE))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else if (devices.size() == 1) start(devices.get(0).getId());
        else
            new AlertDialog.Builder(this)
                    .setTitle("Choose your microphone")
                    .setItems(
                            devices.stream().map(Mic::name).toArray(String[]::new),
                            (d, w) -> start(devices.get(w).getId()))
                    .show();
    }

    private void start(int device) {
        send(
                new Intent(this, NoteService.class)
                        .setAction(NoteService.START)
                        .putExtra("device", device)
                        .putExtra("caseTest", device >= 0 && caseTest)
                        .putExtra("personal", device < 0 && mode == PHONE),
                true);
    }

    private void send(Intent i, boolean start) {
        busy = true;

        try {
            if (start) startForegroundService(i);
            else startService(i);
            handler.postDelayed(
                    () -> {
                        busy = false;
                        render();
                    },
                    1500);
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
        b.setBackground(
                new RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33888888),
                        shape(Color.TRANSPARENT, 24),
                        null));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        b.setOnClickListener(v -> run.run());
        return b;
    }

    private void reload() {
        if (library == null || phase != NoteService.IDLE) return;
        library.removeAllViews();
        List<File> files = notes.list();
        if (files.isEmpty()) {
            LinearLayout blank = column();
            blank.setGravity(Gravity.CENTER);
            blank.addView(new Signal(this, Signal.LOOP), -1, dp(212));
            TextView heading = title("Your first note", 34);
            heading.setGravity(Gravity.CENTER);
            add(blank, heading, 19);
            TextView body =
                    label(
                            mode == EAR
                                    ? "Connect your earphones and tap the red button. Your"
                                          + " transcript appears after you stop."
                                    : mode == ROOM
                                            ? "Tap the red button. Once everyone agrees, place the"
                                                  + " phone face down."
                                            : "Tap the red button and start talking. Your"
                                                  + " transcript appears after you stop.",
                            16,
                            DIM);
            body.setLineSpacing(dp(3), 1);
            body.setGravity(Gravity.CENTER);
            pad(body, 13, 0);
            add(blank, body, 12);
            TextView button = button("Choose microphone", this::inputMenu);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = dp(24);
            blank.addView(button, lp);
            library.addView(blank, new LinearLayout.LayoutParams(-1, -2, 1));
            return;
        }
        LinearLayout headline = row();
        headline.setGravity(Gravity.BOTTOM);
        headline.addView(title("Notes", 43));
        TextView count = mono(String.format(Locale.ROOT, "%02d", files.size()), 16, RED);
        pad(count, 11, 7);
        headline.addView(count);
        add(library, headline, 6);
        LinearLayout filters = row();
        String[] labels = {"All", "Voice", "Meetings", "Imports"};
        HorizontalScrollView line = new HorizontalScrollView(this);
        line.setHorizontalScrollBarEnabled(false);
        line.addView(filters);
        add(library, line, 14);
        for (int i = 0; i < labels.length; i++) {
            int key = i;
            TextView tab =
                    button(
                            labels[i],
                            () -> {
                                filter = key;
                                reload();
                            });
            boolean narrow = getResources().getConfiguration().screenWidthDp < 385;
            tab.setTextSize(narrow ? 13 : 14);
            tab.setTextColor(i == filter ? WHITE : INK);
            tab.setBackground(
                    new InsetDrawable(
                            new RippleDrawable(
                                    android.content.res.ColorStateList.valueOf(0x33888888),
                                    shape(i == filter ? INK : SOFT, 24),
                                    null),
                            0,
                            dp(5),
                            0,
                            dp(5)));
            pad(tab, narrow ? 10 : 15, 8);
            tab.setSelected(i == filter);
            filters.addView(tab);
            filters.addView(new Space(this), dp(6), 1);
        }
        String previous = "";
        java.time.LocalDate today = java.time.LocalDate.now();
        for (File f : files) {
            int type =
                    f.getName().startsWith("room-") ? 2 : f.getName().startsWith("import-") ? 3 : 1;
            if (filter != 0 && type != filter) continue;
            Date date = new Date(Notes.timestamp(f));
            java.time.LocalDate day =
                    date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            String group =
                    day.equals(today)
                            ? "Today"
                            : day.equals(today.minusDays(1))
                                    ? "Yesterday"
                                    : DateFormat.getDateInstance(DateFormat.MEDIUM).format(date);
            if (!previous.equals(group)) {
                TextView label = mono(group.toUpperCase(Locale.getDefault()), 12, DIM);
                label.setLetterSpacing(.09f);
                add(library, label, 23);
                previous = group;
            }
            addNote(library, f, null);
        }
        if (previous.isEmpty())
            add(library, label("Nothing here yet. Try a different filter.", 16, DIM), 26);
    }

    private void addNote(LinearLayout parent, File f, Dialog search) {
        LinearLayout row = row();
        pad(row, 0, 17);
        row.setGravity(Gravity.TOP);
        row.setBackground(pressable(Color.TRANSPARENT));
        boolean meeting = f.getName().startsWith("room-"),
                imported = f.getName().startsWith("import-");
        ImageView graphic = new ImageView(this);
        graphic.setImageDrawable(
                icon(
                        meeting
                                ? R.drawable.ic_room
                                : imported ? R.drawable.ic_import : R.drawable.ic_signal,
                        meeting ? WHITE : imported ? INK : RED));
        graphic.setBackground(shape(meeting ? INK : imported ? 0xffe7e6e2 : 0xffffe3db, 15));
        pad(graphic, 12, 12);
        row.addView(graphic, dp(47), dp(47));
        LinearLayout box = column();
        box.setPadding(dp(14), 0, 0, 0);
        half(row, box);
        String first = Notes.title(f);
        if (Notes.text(f).isFile()) {
            try (BufferedReader in = new BufferedReader(new FileReader(Notes.text(f)))) {
                char[] chars = new char[1040];
                int n = in.read(chars);
                if (n > 0) {
                    String title = new Highlights(new String(chars, 0, n)).title;
                    if (!title.isEmpty()) first = title;
                }
            } catch (IOException ignored) {
                /* Use the mode name. */
            }
        }
        TextView name = title(first, 17);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(name);
        String when =
                DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(Notes.timestamp(f)));
        add(
                box,
                label(
                        when
                                + "   ·   "
                                + Notes.duration(f)
                                + "   ·   "
                                + (Notes.text(f).isFile() ? Notes.title(f) : "Audio only"),
                        13,
                        DIM),
                5);
        row.setFocusable(true);
        row.setOnClickListener(
                v -> {
                    if (NoteService.state != NoteService.IDLE || busy) {
                        toast("Finish the current session first.");
                        return;
                    }
                    if (search != null) search.dismiss();
                    detail(f);
                });
        add(parent, row, 1);
        View rule = new View(this);
        rule.setBackgroundColor(0xffddddd9);
        parent.addView(rule, -1, Math.max(1, dp(1)));
    }

    private void search() {
        Dialog dialog = sheet();
        LinearLayout page = sheetPage(dialog, "Search");
        EditText field = new EditText(this);
        field.setHint("Search transcripts");
        field.setTextSize(17);
        field.setSingleLine();
        field.setBackground(shape(SOFT, 24));
        pad(field, 18, 13);
        add(page, field, 10);
        ScrollView scroll = new ScrollView(this);
        LinearLayout results = column();
        scroll.addView(results);
        add(page, scroll, 10);
        java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newSingleThreadExecutor();
        dialog.setOnDismissListener(d -> pool.shutdownNow());
        field.addTextChangedListener(
                new android.text.TextWatcher() {
                    int version;

                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                    public void onTextChanged(CharSequence s, int a, int b, int c) {}

                    public void afterTextChanged(android.text.Editable text) {
                        int request = ++version;
                        String q = text.toString().trim().toLowerCase(Locale.ROOT);
                        pool.execute(
                                () -> {
                                    List<File> matches = new ArrayList<>();
                                    for (File f : notes.list()) {
                                        if (Thread.currentThread().isInterrupted()) return;
                                        try {
                                            if (q.isEmpty()
                                                    || Notes.title(f)
                                                            .toLowerCase(Locale.ROOT)
                                                            .contains(q)
                                                    || (Notes.text(f).isFile()
                                                            && Notes.readText(f)
                                                                    .toLowerCase(Locale.ROOT)
                                                                    .contains(q))) matches.add(f);
                                        } catch (IOException ignored) {
                                            /* An unavailable note is not a match. */
                                        }
                                    }
                                    handler.post(
                                            () -> {
                                                if (!dialog.isShowing() || request != version)
                                                    return;
                                                results.removeAllViews();
                                                if (matches.isEmpty())
                                                    add(
                                                            results,
                                                            label(
                                                                    q.isEmpty()
                                                                            ? "No saved notes yet."
                                                                            : "No matching notes.",
                                                                    16,
                                                                    DIM),
                                                            16);
                                                for (File f : matches) addNote(results, f, dialog);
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
        open = dialog;
        dialog.getWindow().setStatusBarColor(Color.WHITE);
        dialog.getWindow().setNavigationBarColor(Color.WHITE);
        return dialog;
    }

    private LinearLayout sheetPage(Dialog dialog, String title) {
        LinearLayout page = column();
        page.setBackgroundColor(PAPER);
        pad(page, 20, 14);
        dialog.getWindow().setDecorFitsSystemWindows(false);
        page.setOnApplyWindowInsetsListener(
                (v, insets) -> {
                    Insets i =
                            insets.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout()
                                            | WindowInsets.Type.ime());
                    v.setPadding(
                            i.left + dp(20), i.top + dp(10), i.right + dp(20), i.bottom + dp(10));
                    return insets;
                });
        LinearLayout bar = row();
        half(bar, title(title, 19));
        bar.addView(button("Done", dialog::dismiss));
        page.addView(bar);
        dialog.setContentView(page);
        dialog.getWindow().setLayout(-1, -1);
        dialog.getWindow()
                .getInsetsController()
                .setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        return page;
    }

    private void detail(File wav) {
        boolean hasText = Notes.text(wav).isFile();
        String content;
        try {
            content = hasText ? Notes.readText(wav) : "";
        } catch (IOException e) {
            toast("Transcript unavailable.");
            return;
        }
        Dialog dialog = sheet();
        open = dialog;
        LinearLayout page = sheetPage(dialog, Notes.title(wav));
        Date date = new Date(Notes.timestamp(wav));
        Highlights insights = new Highlights(content);
        TextView heading = title(insights.title.isEmpty() ? "Saved recording" : insights.title, 26);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(page, heading, 18);
        add(
                page,
                label(
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                        .format(date)
                                + "   ·   "
                                + Notes.duration(wav),
                        14,
                        DIM),
                8);
        LinearLayout body = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        TextView play = button(getString(R.string.play), () -> {});
        playButton = play;
        SeekBar scrub = new SeekBar(this);
        LinearLayout playback = row();
        playback.setBackground(shape(INK, 36));
        pad(playback, 5, 5);
        play.setBackground(shape(RED, 26));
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
        add(page, playback, 24);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        java.util.function.IntConsumer playbackAt =
                ms -> {
                    try {
                        if (player == null) {
                            player = new MediaPlayer();
                            player.setDataSource(wav.getAbsolutePath());
                            player.prepare();
                            scrub.setMax(player.getDuration());
                            scrub.setEnabled(true);
                            player.setOnCompletionListener(
                                    mp -> {
                                        play.setText(R.string.play);
                                        mp.seekTo(0);
                                        scrub.setProgress(0);
                                    });
                            scrub.setOnSeekBarChangeListener(
                                    new SeekBar.OnSeekBarChangeListener() {
                                        public void onProgressChanged(
                                                SeekBar s, int pos, boolean user) {
                                            elapsed.setText(Notes.time(pos / 1000));
                                            if (player != null && user) player.seekTo(pos);
                                        }

                                        public void onStartTrackingTouch(SeekBar s) {}

                                        public void onStopTrackingTouch(SeekBar s) {}
                                    });
                            handler.post(
                                    new Runnable() {
                                        public void run() {
                                            if (player == null || !dialog.isShowing()) return;
                                            if (player.isPlaying())
                                                scrub.setProgress(player.getCurrentPosition());
                                            handler.postDelayed(this, 400);
                                        }
                                    });
                        }
                        if (ms >= 0) {
                            player.seekTo(Math.max(0, ms - 220), MediaPlayer.SEEK_CLOSEST);
                            player.start();
                            play.setText(R.string.pause);
                        } else if (player.isPlaying()) {
                            player.pause();
                            play.setText(R.string.play);
                        } else {
                            player.start();
                            play.setText(R.string.pause);
                        }
                    } catch (IOException | RuntimeException e) {
                        releasePlayer();
                        play.setText(R.string.play);
                        toast("Unable to play this recording.");
                    }
                };
        play.setOnClickListener(v -> playbackAt.accept(-1));
        Moments moments = Moments.read(wav, content);
        String summary = insights.excerpt();
        TextView full = label(content, 18, INK);
        full.setLineSpacing(dp(5), 1);
        full.setTextIsSelectable(true);
        LinearLayout quotes = column();
        LinearLayout commands = row();
        add(page, commands, 12);
        if (hasText) {
            boolean useful =
                    !summary.isEmpty()
                            && !summary.replaceAll("\\s+", " ")
                                    .equals(content.replaceAll("\\s+", " "));
            if (useful) {
                LinearLayout tabs = row();
                TextView points = button("Highlights", () -> {}),
                        all = button("Transcript", () -> {});
                half(tabs, points);
                tabs.addView(new Space(this), dp(6), 1);
                half(tabs, all);
                add(body, tabs, 19);
                java.util.function.Consumer<Boolean> show =
                        active -> {
                            quotes.setVisibility(active ? View.VISIBLE : View.GONE);
                            full.setVisibility(active ? View.GONE : View.VISIBLE);
                            points.setSelected(active);
                            all.setSelected(!active);
                            points.setBackground(pressable(active ? INK : SOFT));
                            points.setTextColor(active ? WHITE : INK);
                            all.setBackground(pressable(active ? SOFT : INK));
                            all.setTextColor(active ? INK : WHITE);
                        };
                points.setOnClickListener(v -> show.accept(true));
                all.setOnClickListener(v -> show.accept(false));
                show.accept(!wav.getName().startsWith("voice-") || content.length() > 330);
                for (int n = 0; n < 2; n++) {
                    List<String> lines = n == 0 ? insights.decisions : insights.next;
                    if (lines.isEmpty()) continue;
                    add(quotes, mono(n == 0 ? "DECISIONS" : "POSSIBLE NEXT STEPS", 12, DIM), 24);
                    for (String line : lines) {
                        LinearLayout item = row();
                        item.setGravity(Gravity.TOP);
                        int ms = moments.locate(content.indexOf(line));
                        if (ms >= 0) {
                            TextView jump =
                                    button(Notes.time(ms / 1000), () -> playbackAt.accept(ms));
                            jump.setBackground(pressable(0xffffe6df));
                            jump.setTextColor(RED);
                            jump.setTypeface(Typeface.MONOSPACE);
                            jump.setTextSize(13);
                            jump.setContentDescription("Play at " + Notes.time(ms / 1000));
                            pad(jump, 9, 5);
                            item.addView(jump);
                            item.addView(new Space(this), dp(12), 1);
                        } else item.addView(label("•  ", 19, RED));
                        TextView words = label(line, 16, INK);
                        words.setLineSpacing(dp(3), 1);
                        words.setTextIsSelectable(true);
                        half(item, words);
                        add(quotes, item, 11);
                    }
                }
                add(quotes, label("Selected from your transcript.", 13, DIM), 17);
                add(body, quotes, 0);
            } else {
                add(body, mono("TRANSCRIPT", 12, DIM), 24);
                quotes.setVisibility(View.GONE);
            }
            add(body, full, 14);
            half(
                    commands,
                    button(
                            "Copy",
                            () -> {
                                String value =
                                        quotes.getVisibility() == View.VISIBLE
                                                ? summary
                                                : full.getText().toString();
                                getSystemService(ClipboardManager.class)
                                        .setPrimaryClip(ClipData.newPlainText("Note", value));
                                if (Build.VERSION.SDK_INT < 33) toast("Copied.");
                            }));
            commands.addView(new Space(this), dp(8), 1);
        } else {
            add(
                    body,
                    label(
                            "Your recording is saved. Make a searchable English transcript on this"
                                + " phone.",
                            16,
                            DIM),
                    20);
            add(body, button("Transcribe offline", () -> retry(dialog, wav)), 14);
        }
        Runnable remove =
                () ->
                        new AlertDialog.Builder(this)
                                .setTitle("Delete this note?")
                                .setMessage(
                                        "This removes the recording and transcript from this"
                                            + " device.")
                                .setNegativeButton("Keep", null)
                                .setPositiveButton(
                                        "Delete",
                                        (d, w) -> {
                                            dialog.dismiss();
                                            try {
                                                Moments.clear(wav);
                                                Files.deleteIfExists(Notes.text(wav).toPath());
                                                Files.deleteIfExists(
                                                        new File(Notes.text(wav).getPath() + ".tmp")
                                                                .toPath());
                                                Files.deleteIfExists(wav.toPath());
                                                NoteService.notice = "";
                                            } catch (IOException e) {
                                                toast("Unable to remove all files.");
                                            }
                                            reload();
                                        })
                                .show();
        TextView share =
                button(
                        "Share",
                        () -> {
                            List<String> options = new ArrayList<>();
                            if (hasText) options.add("Share transcript");
                            if (!summary.isEmpty() && quotes.getChildCount() > 0)
                                options.add("Share highlights");
                            options.add("Share WAV");
                            options.add("Save WAV");
                            new AlertDialog.Builder(this)
                                    .setTitle("Share or save a copy")
                                    .setItems(
                                            options.toArray(new String[0]),
                                            (d, i) -> {
                                                String which = options.get(i);
                                                if (which.equals("Share WAV")) shareAudio(wav);
                                                else if (which.equals("Save WAV")) export(wav);
                                                else
                                                    startActivity(
                                                            Intent.createChooser(
                                                                    new Intent(Intent.ACTION_SEND)
                                                                            .setType("text/plain")
                                                                            .putExtra(
                                                                                    Intent
                                                                                            .EXTRA_TEXT,
                                                                                    which.equals(
                                                                                                    "Share"
                                                                                                        + " highlights")
                                                                                            ? summary
                                                                                            : full.getText()
                                                                                                    .toString()),
                                                                    "Share note"));
                                            })
                                    .show();
                        });
        share.setTextColor(WHITE);
        share.setBackground(pressable(INK));
        half(commands, share);
        commands.addView(new Space(this), dp(8), 1);
        commands.addView(
                tool(
                        R.drawable.ic_more,
                        "More options",
                        () -> {
                            String[] items =
                                    hasText
                                            ? new String[] {
                                                "Edit transcript", "Transcribe again", "Delete note"
                                            }
                                            : new String[] {"Delete note"};
                            new AlertDialog.Builder(this)
                                    .setItems(
                                            items,
                                            (d, i) -> {
                                                if (!hasText || i == 2) remove.run();
                                                else if (i == 0) edit(wav, full, dialog);
                                                else
                                                    new AlertDialog.Builder(this)
                                                            .setTitle("Replace this transcript?")
                                                            .setMessage(
                                                                    "The English model will listen"
                                                                        + " again. A successful"
                                                                        + " result replaces the"
                                                                        + " current text, including"
                                                                        + " any edits. Your"
                                                                        + " recording stays"
                                                                        + " unchanged.")
                                                            .setPositiveButton(
                                                                    "Transcribe",
                                                                    (a, b) -> retry(dialog, wav))
                                                            .setNegativeButton("Cancel", null)
                                                            .show();
                                            })
                                    .show();
                        }));
        dialog.setOnDismissListener(
                d -> {
                    if (open == dialog) {
                        releasePlayer();
                        open = null;
                    }
                    if (!isDestroyed()) reload();
                });
        dialog.show();
    }

    private void retry(Dialog dialog, File wav) {
        dialog.dismiss();
        send(
                new Intent(this, NoteService.class)
                        .setAction(NoteService.RETRY)
                        .putExtra("file", wav.getName()),
                true);
    }

    private void edit(File wav, TextView view, Dialog dialog) {
        EditText editor = new EditText(this);
        editor.setText(view.getText());
        editor.setMaxLines(12);
        editor.setMinLines(4);
        editor.setGravity(Gravity.TOP);
        editor.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
                .setTitle("Edit transcript")
                .setView(editor)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                        "Save",
                        (d, w) -> {
                            String revised = editor.getText().toString().trim();
                            if (revised.isEmpty()) {
                                toast("Transcript left unchanged.");
                                return;
                            }
                            try {
                                Notes.writeText(wav, revised);
                                dialog.dismiss();
                                handler.post(() -> detail(wav));
                            } catch (IOException e) {
                                toast("Unable to save changes.");
                            }
                        })
                .show();
    }

    private void shareAudio(File wav) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", wav);
        Intent share =
                new Intent(Intent.ACTION_SEND)
                        .setType("audio/wav")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        share.setClipData(ClipData.newRawUri("Recording", uri));
        startActivity(Intent.createChooser(share, "Share audio"));
    }

    private void export(File file) {
        exportFile = file.getName();
        Intent i =
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("audio/wav")
                        .putExtra(Intent.EXTRA_TITLE, exportFile);
        startActivityForResult(i, 11);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == 12 && !busy && NoteService.state == NoteService.IDLE) {
            if (!ContentResolver.SCHEME_CONTENT.equals(data.getData().getScheme())) {
                toast("Select an audio document from your phone.");
                return;
            }
            importDocument(data.getData());
            return;
        }
        if (request != 11) return;
        File f = notes.lookup(exportFile);
        if (f == null) {
            toast("Audio unavailable.");
            return;
        }
        Uri uri = data.getData();
        toast("Saving a copy…");
        new Thread(
                        () -> {
                            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                                if (out == null) throw new IOException();
                                Files.copy(f.toPath(), out);
                                runOnUiThread(() -> toast("Audio exported."));
                            } catch (IOException | SecurityException e) {
                                runOnUiThread(() -> toast("Export failed."));
                            }
                        },
                        "audio-export")
                .start();
    }

    private void about() {
        Dialog d = sheet();
        LinearLayout page = sheetPage(d, "Settings");
        LinearLayout list = scrollPage(page);
        add(list, title("Recording", 23), 16);
        add(
                list,
                button(
                        "Choose microphone",
                        () -> {
                            d.dismiss();
                            inputMenu();
                        }),
                12);
        add(
                list,
                button(
                        "Ear (3) case test",
                        () -> {
                            d.dismiss();
                            caseGuide();
                        }),
                8);
        add(
                list,
                button(
                        "Lock screen controls",
                        () -> {
                            if (Build.VERSION.SDK_INT >= 33
                                    && !granted(Manifest.permission.POST_NOTIFICATIONS))
                                requestPermissions(
                                        new String[] {Manifest.permission.POST_NOTIFICATIONS}, 13);
                            else
                                startActivity(
                                        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(
                                                        Settings.EXTRA_APP_PACKAGE,
                                                        getPackageName()));
                        }),
                8);
        add(
                list,
                label(
                        "Allow notifications to stop and save from the lock screen. For group"
                            + " recordings, ask everyone first.",
                        15,
                        DIM),
                12);
        section(
                list,
                "Calls",
                "To transcribe a call, share an authorised recording from your phone or calling app"
                    + " to Noted for Nothing. Android protects live call audio.");
        section(
                list,
                "Offline English",
                "Parakeet runs on your phone after you stop. No account, network permission or"
                    + " per-minute fee. Each recording or import can be up to 3 hours, about 115 MB"
                    + " per hour. Storage, battery and interruptions may shorten it.");
        section(
                list,
                "Your files",
                "Audio and text stay in app-private storage until you share or export them."
                    + " Uninstalling removes your local notes. Check important details against the"
                    + " audio.");
        section(
                list,
                "Noted for Nothing  " + BuildConfig.VERSION_NAME,
                "Made for the Nothing community. Independent of Nothing Technology. Other"
                    + " compatible Bluetooth earphones work too.");
        add(list, button("Open source licenses", this::licenses), 15);
        add(
                list,
                button(
                        "Show introduction",
                        () -> {
                            d.dismiss();
                            welcome = true;
                            resetPage();
                        }),
                8);
        d.show();
    }

    private void section(LinearLayout list, String name, String text) {
        add(list, title(name, 19), 23);
        TextView body = label(text, 15, DIM);
        body.setLineSpacing(dp(2), 1);
        add(list, body, 7);
    }

    private TextView title(String s, int size) {
        TextView t = label(s, size, INK);
        t.setTypeface(strong);
        t.setLetterSpacing(-.03f);
        return t;
    }

    private Drawable icon(int id, int color) {
        Drawable d = getDrawable(id).mutate();
        d.setTint(color);
        return d;
    }

    private void licenses() {
        StringBuilder out = new StringBuilder();
        for (String file :
                new String[] {
                    "NOTICE.txt", "MIT.txt", "Apache-2.0.txt", "Manrope-OFL.txt", "ONNX-MIT.txt"
                }) {
            try (BufferedReader r =
                    new BufferedReader(new InputStreamReader(getAssets().open(file)))) {
                for (String line; (line = r.readLine()) != null; ) out.append(line).append('\n');
            } catch (IOException e) {
                toast("License unavailable.");
                return;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Open source")
                .setMessage(out)
                .setPositiveButton("Done", null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("filter", filter);
        out.putParcelable("incoming", incoming);
        out.putString("export", exportFile);
        out.putBoolean("caseTest", caseTest);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        if (player != null && player.isPlaying()) {
            player.pause();
            playButton.setText(R.string.play);
        }
        super.onPause();
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override
    protected void onDestroy() {
        if (open != null && open.isShowing()) open.dismiss();
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void pad(View v, int x, int y) {
        v.setPadding(dp(x), dp(y), dp(x), dp(y));
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radius));
        g.setColor(color);
        return g;
    }

    private Drawable pressable(int color) {
        return new RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22000000), shape(color, 22), null);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setBaselineAligned(false);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private void add(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(gap);
        parent.addView(child, p);
    }

    private void half(LinearLayout row, View child) {
        row.addView(child, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setTypeface(family);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(size);
        return t;
    }

    private TextView mono(String text, int size, int color) {
        TextView t = label(text, size, color);
        t.setTypeface(Typeface.MONOSPACE);
        return t;
    }

    private TextView button(String text, Runnable run) {
        TextView b = label(text, 15, INK);
        b.setTypeface(strong);
        b.setBackground(pressable(SOFT));
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setFocusable(true);
        b.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {
                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View host, android.view.accessibility.AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName(Button.class.getName());
                    }
                });
        b.setOnClickListener(v -> run.run());
        pad(b, 12, 8);
        return b;
    }
}
