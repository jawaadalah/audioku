package id.audioku.app;
// FEATURE_HOME FEATURE_ROOM_MODE FEATURE_QUICK_PROFILES FEATURE_VISUALIZER
// FEATURE_EQUALIZER FEATURE_PRESETS FEATURE_CUSTOM_PRESET FEATURE_TOOLS
// FEATURE_BASS_BOOSTER FEATURE_TREBLE_BOOSTER FEATURE_VIRTUAL_SURROUND
// FEATURE_VOLUME_BOOSTER FEATURE_BALANCE FEATURE_MONO_INFO FEATURE_SOUND_TEST
// FEATURE_SYSTEM_VOLUME FEATURE_TOOLS_READBACK FEATURE_SINGLE_ENGINE_VOLUME_UI
// FEATURE_TONE_GENERATOR FEATURE_SPEAKER_CLEANER FEATURE_ADAPTATION
// FEATURE_REVERB FEATURE_SETTINGS_LANGUAGE FEATURE_ABOUT
// FEATURE_OUTPUT_PROFILES FEATURE_APP_PROFILES FEATURE_HIRES_DASHBOARD
// FEATURE_ADAPT_PRO FEATURE_FLOATING_PANEL FEATURE_PREMIUM_ROOMS
// FEATURE_SPATIAL FEATURE_DIALOG_CLARITY FEATURE_HEARING_HISTORY
// FEATURE_FFT_VISUALIZER FEATURE_BOOST_CHIP_GRID_2COL
// FEATURE_PROPRIETARY_LICENSE FEATURE_OFFLINE FEATURE_PREMIUM_UI
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.audiofx.Visualizer;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private int tab = 0;
    private LinearLayout content;
    private Button[] navBtns = new Button[4];
    private Visualizer viz;
    private WaveView wave;
    private final Handler ui = new Handler();
    private Thread toneThread;
    private volatile boolean toneOn = false;
    private int adaptSel250 = -1, adaptSel1k = -1, adaptSel4k = -1;

    public static final String[] MODES = {"Otomatis", "Film", "Musik", "Game", "Suara"};
    public static final String[] PROFILES = {"Gaming", "Film", "Musik", "Podcast", "Tidur"};
    public static final String[] PRESETS = {"Normal", "Pop", "Klasik", "Jazz", "Rock", "Dance", "Bass", "Treble", "Vocal", "Flat", "Kustom"};
    // Reference 5-point curves in dB at approx 60Hz, 250Hz, 1kHz, 4kHz, 12kHz.
    private static final java.util.HashMap<String, float[]> CURVES = new java.util.HashMap<>();
    static {
        CURVES.put("Normal", new float[]{0, 0, 0, 0, 0});
        CURVES.put("Flat", new float[]{0, 0, 0, 0, 0});
        CURVES.put("Pop", new float[]{-1, 2, 4, 2, -1});
        CURVES.put("Klasik", new float[]{4, 3, 0, 3, 4});
        CURVES.put("Jazz", new float[]{3, 2, 1, 2, 3});
        CURVES.put("Rock", new float[]{5, 3, -1, 3, 5});
        CURVES.put("Dance", new float[]{6, 4, 0, 2, 3});
        CURVES.put("Bass", new float[]{7, 5, 2, 0, 0});
        CURVES.put("Treble", new float[]{0, 0, 1, 5, 7});
        CURVES.put("Vocal", new float[]{-2, 1, 5, 4, 2});
        CURVES.put("Film", new float[]{4, 2, 0, 2, 4});
        CURVES.put("Musik", new float[]{3, 1, 2, 3, 4});
        CURVES.put("Game", new float[]{0, 1, 4, 5, 3});
        CURVES.put("Suara", new float[]{-2, 1, 5, 4, 2});
        CURVES.put("Gaming", new float[]{1, 1, 4, 5, 4});
        CURVES.put("Podcast", new float[]{-1, 2, 5, 3, 1});
        CURVES.put("Tidur", new float[]{2, 2, 0, -2, -3});
    }

    private void toast(String s) { Toast.makeText(this, Lang.tr(this, s), Toast.LENGTH_LONG).show(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(Store.theme(this)); // v1.6.0: palette from the chosen theme before any view is built
        Store.migrateAppProfilesV2(this); // v1.6.1 one-time per-app state migration
        AudioEngine.init();
        AudioEngine.applyAll(this); // FEATURE_REAPPLY: stored settings re-applied on open
        AudioService.start(this); // foreground service keeps the effects alive after the UI closes
        requestNotifPermission();
        buildShell();
        showTab();
    }
    @Override protected void onResume() {
        super.onResume();
        AudioEngine.applyAll(this); // re-apply on resume (output state may have changed)
        if (tab == 0 && content != null) showTab();
    }
    private void requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 43); } catch (Throwable ignored) {}
        }
    }
    @Override protected void onPause() {
        // v1.5.0: every user change belongs to the active output's snapshot.
        try { Store.saveOutputSnapshot(this, Store.outputType(this)); } catch (Throwable ignored) {}
        super.onPause();
    }
    @Override protected void onDestroy() { stopTone(); releaseViz(); super.onDestroy(); }

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(Ui.headerBg(this, Ui.profileAccent(Store.lastProfile(this))));
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 12));
        header.addView(Ui.tv(this, "AudioKu — Booster Suara Premium", 19, Ui.INK, true));
        header.addView(Ui.tv(this, "Mesin audio global perangkatmu  •  by Jawaadalah", 12, Ui.MUTED, false));
        root.addView(header);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 16));
        sv.addView(content);
        root.addView(sv);
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        String[] labels = {"Beranda", "Equalizer", "Tools", "Setelan"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(Lang.tr(this, labels[i])); b.setTextSize(13); b.setAllCaps(false);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            b.setOnClickListener(v -> { tab = idx; showTab(); });
            navBtns[i] = b; nav.addView(b);
        }
        root.addView(nav);
        setContentView(root);
    }
    private void showTab() {
        for (int i = 0; i < 4; i++) {
            boolean act = i == tab;
            navBtns[i].setBackground(Ui.bg(act ? Ui.ACCENT : Ui.CARD2, Ui.dp(this, 10), act ? 0 : 1));
            navBtns[i].setTextColor(act ? Ui.DARKTXT : Ui.INK);
        }
        content.removeAllViews();
        if (tab == 0) tabHome();
        else if (tab == 1) tabEq();
        else if (tab == 2) tabTools();
        else tabSettings();
    }

    // ---------------------------------------------------------- helpers
    private Switch makeSwitch(boolean on, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setOnCheckedChangeListener(l);
        return s;
    }
    private SeekBar seek(int max, int val, SeekBar.OnSeekBarChangeListener l) {
        SeekBar sb = new SeekBar(this);
        sb.setMax(max); sb.setProgress(val);
        sb.setOnSeekBarChangeListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, Ui.dp(this, 2), 0, Ui.dp(this, 6)); sb.setLayoutParams(p);
        return sb;
    }
    private abstract static class OnSeek implements SeekBar.OnSeekBarChangeListener {
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) {}
    }
    private String freqLabel(int milliHz) {
        int hz = milliHz / 1000;
        if (hz >= 1000) { int k = hz / 1000; return (hz % 1000 == 0) ? k + " kHz" : String.format(java.util.Locale.US, "%.1f kHz", hz / 1000.0); }
        return hz + " Hz";
    }
    // v1.1.0: preset curves strengthened x1.6 (was max ~+/-7 dB, now ~+/-11 dB).
    private static final double CURVE_SCALE = 1.6;
    private void applyCurve(String name) {
        float[] curve = CURVES.get(name);
        if (curve == null || !AudioEngine.hasEq()) return;
        short[] r = AudioEngine.range();
        int n = AudioEngine.bands();
        double[] refF = {60, 250, 1000, 4000, 12000};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            double f = Math.max(20, AudioEngine.centerFreq(i) / 1000.0);
            double db = interp(refF, curve, f);
            int mb = (int) Math.round(db * 100 * CURVE_SCALE);
            if (mb < r[0]) mb = r[0]; if (mb > r[1]) mb = r[1];
            if (i > 0) sb.append(",");
            sb.append(mb);
        }
        Store.setBandLevels(this, sb.toString());
        AudioEngine.applyAll(this);
    }
    private double interp(double[] xs, float[] ys, double x) {
        if (x <= xs[0]) return ys[0];
        if (x >= xs[xs.length - 1]) return ys[ys.length - 1];
        for (int i = 1; i < xs.length; i++) {
            if (x <= xs[i]) {
                double t = (Math.log(x) - Math.log(xs[i - 1])) / (Math.log(xs[i]) - Math.log(xs[i - 1]));
                return ys[i - 1] + t * (ys[i] - ys[i - 1]);
            }
        }
        return ys[ys.length - 1];
    }
    private void applyMode(int mode) {
        Store.setMode(this, mode);
        Store.setMaster(this, true);
        switch (mode) {
            case 1: applyCurve("Film"); Store.setPreset(this, "Kustom"); Store.setBass(this, 50); Store.setVirtualizer(this, 70); Store.setLoudness(this, 20); Store.setReverb(this, 2); break;
            case 2: applyCurve("Musik"); Store.setPreset(this, "Kustom"); Store.setBass(this, 40); Store.setVirtualizer(this, 30); Store.setLoudness(this, 10); Store.setReverb(this, 1); break;
            case 3: applyCurve("Game"); Store.setPreset(this, "Kustom"); Store.setBass(this, 30); Store.setVirtualizer(this, 50); Store.setLoudness(this, 25); Store.setReverb(this, 0); break;
            case 4: applyCurve("Suara"); Store.setPreset(this, "Vocal"); Store.setBass(this, 10); Store.setVirtualizer(this, 10); Store.setLoudness(this, 30); Store.setReverb(this, 0); break;
            default: applyCurve("Normal"); Store.setPreset(this, "Normal"); Store.setBass(this, 30); Store.setVirtualizer(this, 40); Store.setLoudness(this, 10); Store.setReverb(this, 0); break;
        }
        AudioEngine.applyAll(this);
    }
    private void applyProfile(String name) {
        Store.setMaster(this, true);
        Store.setLastProfile(this, name);
        Store.setDialogMode(this, false);
        applyCurve(name);
        Store.setPreset(this, "Kustom");
        if ("Gaming".equals(name)) { Store.setBass(this, 30); Store.setVirtualizer(this, 50); Store.setLoudness(this, 25); }
        else if ("Film".equals(name)) { Store.setBass(this, 50); Store.setVirtualizer(this, 70); Store.setLoudness(this, 20); Store.setReverb(this, 2); }
        else if ("Musik".equals(name)) { Store.setBass(this, 40); Store.setVirtualizer(this, 30); Store.setLoudness(this, 10); }
        else if ("Podcast".equals(name)) { Store.setBass(this, 10); Store.setVirtualizer(this, 10); Store.setLoudness(this, 30); }
        else if ("Tidur".equals(name)) { Store.setBass(this, 15); Store.setVirtualizer(this, 10); Store.setLoudness(this, 0); }
        AudioEngine.applyAll(this);
        toast("Profil diterapkan.");
    }

    private TextView diagLine(String s) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(12); t.setTextColor(Ui.MUTED);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, Ui.dp(this, 1), 0, Ui.dp(this, 1)); t.setLayoutParams(p);
        return t;
    }
    /** Real read-back diagnostics from the device effects — never a fake "active". */
    private void fillDiagnostics(LinearLayout card) {
        card.addView(Ui.tv(this, "Diagnostik efek (baca-balik perangkat):", 12, Ui.INK, true));
        String on = Lang.tr(this, "Aktif"), off = Lang.tr(this, "Nonaktif"), ns = Lang.tr(this, "tidak didukung perangkat");
        if (!AudioEngine.eqPresent()) card.addView(diagLine("Equalizer: " + ns));
        else card.addView(diagLine("Equalizer: " + (AudioEngine.eqEnabled() ? on : off) + " • " + AudioEngine.bands() + " " + Lang.tr(this, "band")));
        if (!AudioEngine.bassSupported()) card.addView(diagLine("BassBoost: " + ns + " — " + Lang.tr(this, "fallback EQ aktif")));
        else card.addView(diagLine("BassBoost: " + on + " • " + Lang.tr(this, "Kekuatan") + " " + AudioEngine.bassStrength() + "/1000"));
        if (!AudioEngine.virtSupported()) {
            String s = "Virtualizer: " + ns + " — " + Lang.tr(this, "fallback EQ aktif");
            if (AudioEngine.virtFallbackActive) s += " • " + Lang.tr(this, "fallback reverb ringan aktif");
            card.addView(diagLine(s));
        } else card.addView(diagLine("Virtualizer: " + on + " • " + Lang.tr(this, "Kekuatan") + " " + AudioEngine.virtStrength() + "/1000"));
        if (!AudioEngine.loudPresent()) card.addView(diagLine("LoudnessEnhancer: " + ns));
        else { int g = AudioEngine.loudGainMb(); card.addView(diagLine("LoudnessEnhancer: " + g + " mB (" + String.format(java.util.Locale.US, "%+.1f", g / 100.0) + " dB)")); }
        if (!AudioEngine.dynPresent()) card.addView(diagLine("DynamicsProcessing: " + (AudioEngine.dynApiAvailable() ? ns : Lang.tr(this, "tidak tersedia di Android ini"))));
        else { float dg = AudioEngine.dynInputGainDb(); card.addView(diagLine("DynamicsProcessing: " + (AudioEngine.dynEnabled() ? on : off) + " • " + String.format(java.util.Locale.US, "%+.1f", dg) + " dB")); }
        if (!AudioEngine.compPresent()) card.addView(diagLine("Kompresor Multiband: " + (AudioEngine.dynApiAvailable() ? ns : Lang.tr(this, "tidak tersedia di Android ini"))));
        else if (AudioEngine.compFallbackActive) card.addView(diagLine("Kompresor Multiband: " + Lang.tr(this, "MBC tidak tersedia di HP ini — cadangan Dinamis aktif")));
        else { float pg = AudioEngine.compMidPostGainDb(); card.addView(diagLine("Kompresor Multiband: " + (AudioEngine.compMbcEnabled() ? on : off) + " • " + AudioEngine.compBandCount() + " " + Lang.tr(this, "band") + (pg > -900f ? " • PostGain " + String.format(java.util.Locale.US, "%+.1f", pg) + " dB" : ""))); }
        if (!AudioEngine.reverbPresent()) card.addView(diagLine("PresetReverb: " + ns));
        else card.addView(diagLine("PresetReverb: " + Lang.tr(this, "Preset") + " " + AudioEngine.reverbPreset()));
        String err = AudioEngine.lastError();
        if (!err.isEmpty()) card.addView(diagLine(Lang.tr(this, "Error terakhir:") + " " + err));
        card.addView(diagLine(Lang.tr(this, "Layanan latar menjaga efek tetap aktif walau aplikasi ditutup.")));
    }

    // ---------------------------------------------------------- HOME
    // v1.6.0 (FEATURE_SIMPLE_HOME): Home is as calm as the Equalizer tab —
    // four main cards (compact Status, Mode Ruang, Profil Cepat, Wave)
    // plus two collapsed folds (premium rooms/profiles, engine detail).
    private void tabHome() {
        // (a) Compact status: 4 short lines, full diagnostics live in the fold below.
        LinearLayout st = Ui.card(this);
        st.addView(Ui.cardHeader(this, "Status Mesin"));
        st.addView(Ui.tv(this, Store.master(this) ? "Mesin aktif di sesi audio global (session 0)." : "Mesin nonaktif. Aktifkan Mode Ruang untuk mulai.", 13, Ui.MUTED, false));
        String outT = AudioService.detectOutputType(this);
        st.addView(diagLine(Lang.tr(this, "Output aktif:") + " " + outputTypeLabel(outT)));
        String lp = Store.lastProfile(this);
        st.addView(diagLine(Lang.tr(this, "Profil aktif:") + " " + (lp == null || lp.isEmpty() ? "—" : Lang.tr(this, lp))));
        int beng = Store.boostEngine(this);
        String engName = beng == AudioEngine.BOOST_PREAMP ? "Preamp EQ"
                : beng == AudioEngine.BOOST_LOUDNESS ? "Loudness"
                : beng == AudioEngine.BOOST_COMPRESSOR ? Lang.tr(this, "Kompresor") : Lang.tr(this, "Dinamis");
        st.addView(diagLine(Lang.tr(this, "Mesin aktif:") + " " + engName + " • " + Store.loudness(this) + " %"));
        content.addView(st);

        LinearLayout room = Ui.card(this);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(Ui.tv(this, "Mode Ruang (Atmos-like)", 16, Ui.INK, true));
        col.addView(Ui.tv(this, Store.master(this) ? "Aktif" : "Nonaktif", 13, Ui.ACCENT, false));
        row.addView(col);
        row.addView(makeSwitch(Store.master(this), (b, on) -> { Store.setMaster(this, on); AudioEngine.applyAll(this); showTab(); }));
        room.addView(row);
        Ui.gap(room, this, 6);
        room.addView(Ui.chipGrid(this, MODES, Store.mode(this), i -> { applyMode(i); toast("Mode diterapkan."); showTab(); }));
        content.addView(room);

        LinearLayout prof = Ui.card(this);
        prof.addView(Ui.cardHeader(this, "Profil Cepat"));
        prof.addView(Ui.chipGrid(this, PROFILES, -1, i -> applyProfile(PROFILES[i])));
        content.addView(prof);
        content.addView(premiumRoomCard());
        content.addView(detailFold());

        LinearLayout wv = Ui.card(this);
        wv.addView(Ui.cardHeader(this, "Gelombang Suara"));
        wave = new WaveView(this);
        wave.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 90)));
        wv.addView(wave);
        Button perm = Ui.btn(this, "Ketuk untuk izin mikrofon agar visualizer membaca audio yang diputar. Tanpa izin, tampil animasi diam.", false);
        perm.setTextSize(12);
        perm.setOnClickListener(v -> requestVizPermission());
        wv.addView(perm);
        wv.addView(Ui.chipGrid(this, new String[]{"Gelombang", "FFT"}, Store.vizFft(this) ? 1 : 0, i -> { Store.setVizFft(this, i == 1); showTab(); }));
        content.addView(wv);
        startWaveIdle();
    }
    /** v1.6.0: full effect diagnostics + the Hi-Res dashboard live in ONE
     *  collapsed fold on Home ("Detail Mesin & Hi-Res", closed by default),
     *  together with the honest-limit note — Home stays calm. */
    private LinearLayout detailFold() {
        Ui.Fold f = Ui.foldCard(this, "detail", "Detail Mesin & Hi-Res", false, () -> showTab());
        fillDiagnostics(f.body);
        Ui.gap(f.body, this, 6);
        f.body.addView(outputCard());
        Ui.gap(f.body, this, 6);
        f.body.addView(hiresCard());
        Ui.gap(f.body, this, 6);
        f.body.addView(Ui.tv(this, "Batas jujur: efek sesi global tidak berlaku ke semua aplikasi di semua HP, tergantung produsen perangkat. Ini bukan Dolby Atmos asli — Dolby adalah merek Dolby Laboratories; AudioKu memakai efek audio bawaan Android.", 12, Ui.MUTED, false));
        return f;
    }
    /** Samsung clash guidance — moved from Home to Settings in v1.6.0. */
    private LinearLayout clashCard() {
        LinearLayout clash = Ui.card(this);
        clash.addView(Ui.cardHeader(this, "Hindari Bentrok Efek (Samsung)"));
        clash.addView(Ui.tv(this, "Dolby Atmos sistem dan Equalizer bawaan Samsung memproses suara bersamaan dengan AudioKu dan bisa melemahkan efeknya. Saat memakai AudioKu, matikan Dolby Atmos di setelan suara HP dan jadikan Equalizer bawaan Normal.", 12, Ui.MUTED, false));
        Button snd = Ui.btn(this, "Buka Setelan Suara Sistem", true);
        snd.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS)); }
            catch (Throwable t) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) {} }
        });
        clash.addView(snd);
        return clash;
    }

    // ---------------------------------------------------------- EQUALIZER
    private void tabEq() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, "Preset"));
        card.addView(Ui.chipGrid(this, PRESETS, presetIndex(), i -> {
            String p = PRESETS[i];
            Store.setPreset(this, p);
            if (!"Kustom".equals(p)) applyCurve(p);
            showTab();
        }));
        card.addView(Ui.tv(this, "Geser slider untuk membuat preset Kustom milikmu.", 12, Ui.MUTED, false));
        content.addView(card);

        LinearLayout bandsCard = Ui.card(this);
        bandsCard.addView(Ui.cardHeader(this, "Equalizer"));
        if (!AudioEngine.hasEq()) {
            bandsCard.addView(Ui.tv(this, "Mesin nonaktif. Aktifkan Mode Ruang untuk mulai.", 13, Ui.MUTED, false));
            content.addView(bandsCard);
            return;
        }
        final short[] r = AudioEngine.range();
        final int span = r[1] - r[0];
        int n = AudioEngine.bands();
        final int[] levels = currentLevels(n, r);
        for (int i = 0; i < n; i++) {
            final int band = i;
            LinearLayout head = new LinearLayout(this); head.setOrientation(LinearLayout.HORIZONTAL);
            TextView fl = Ui.tv(this, freqLabel(AudioEngine.centerFreq(i)), 14, Ui.INK, true);
            fl.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); head.addView(fl);
            final TextView vl = Ui.tv(this, fmtDb(levels[i]), 13, Ui.ACCENT, false); head.addView(vl);
            bandsCard.addView(head);
            bandsCard.addView(seek(span, levels[i] - r[0], new OnSeek() {
                public void onProgressChanged(SeekBar s, int prog, boolean user) {
                    if (!user) return;
                    int mb = prog + r[0];
                    levels[band] = mb;
                    vl.setText(fmtDb(mb));
                    AudioEngine.setBand(MainActivity.this, band, mb);
                }
                public void onStopTrackingTouch(SeekBar s) {
                    saveLevels(levels);
                    Store.setPreset(MainActivity.this, "Kustom");
                    AudioEngine.applyAll(MainActivity.this);
                    showTab();
                }
            }));
        }
        content.addView(bandsCard);
    }
    private int presetIndex() {
        String p = Store.preset(this);
        for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i].equals(p)) return i;
        return 0;
    }
    private String fmtDb(int mb) { return String.format(java.util.Locale.US, "%+.1f dB", mb / 100.0); }
    private int[] currentLevels(int n, short[] r) {
        int[] out = new int[n];
        String raw = Store.bandLevels(this);
        if (raw != null && !raw.isEmpty()) {
            String[] parts = raw.split(",");
            for (int i = 0; i < n && i < parts.length; i++) { try { out[i] = Integer.parseInt(parts[i].trim()); } catch (Throwable ignored) {} }
        } else {
            for (int i = 0; i < n; i++) { try { out[i] = AudioEngine.bandLevel(i); } catch (Throwable t) { out[i] = 0; } }
        }
        for (int i = 0; i < n; i++) { if (out[i] < r[0]) out[i] = r[0]; if (out[i] > r[1]) out[i] = r[1]; }
        return out;
    }
    private void saveLevels(int[] levels) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < levels.length; i++) { if (i > 0) sb.append(","); sb.append(levels[i]); }
        Store.setBandLevels(this, sb.toString());
    }

    // ---------------------------------------------------------- TOOLS
    // v1.2.0 (FEATURE_TOOLS_READBACK): every tool card shows its own live
    // read-back status from the device, not only the Home diagnostics card.
    private TextView bassStatusLine() {
        if (!AudioEngine.bassSupported()) return diagLine("BassBoost: " + Lang.tr(this, "tidak didukung perangkat") + " — " + Lang.tr(this, "fallback EQ aktif"));
        return diagLine("BassBoost: " + Lang.tr(this, "Kekuatan") + " " + AudioEngine.bassStrength() + "/1000");
    }
    private TextView virtStatusLine() {
        if (!AudioEngine.virtSupported()) {
            String s = "Virtualizer: " + Lang.tr(this, "tidak didukung perangkat") + " — " + Lang.tr(this, "fallback EQ aktif");
            if (AudioEngine.virtFallbackActive) s += " • " + Lang.tr(this, "fallback reverb ringan aktif");
            return diagLine(s);
        }
        return diagLine("Virtualizer: " + Lang.tr(this, "Kekuatan") + " " + AudioEngine.virtStrength() + "/1000");
    }
    private String loudHwText() {
        if (!AudioEngine.loudPresent()) return "LoudnessEnhancer: " + Lang.tr(this, "tidak didukung perangkat");
        int g = AudioEngine.loudGainMb();
        return "LoudnessEnhancer: " + g + " mB (" + String.format(java.util.Locale.US, "%+.1f", g / 100.0) + " dB)";
    }
    private String loudPreampText() {
        int mb = AudioEngine.preampMb(this);
        return Lang.tr(this, "Preamp EQ aktif:") + " " + String.format(java.util.Locale.US, "%+.1f", mb / 100.0) + " dB";
    }
    // v1.3.0 (FEATURE_BOOST_ENGINE_SELECT): status of the Volume Booster
    // card — selected engine, requested gain, and the read-back of the one
    // active engine. The other engines are disabled, so there is exactly
    // one read-back line and it is the truth for the user's device.
    private String boostStatusText() {
        int eng = Store.boostEngine(this);
        String name = eng == AudioEngine.BOOST_PREAMP ? "Preamp EQ"
                : eng == AudioEngine.BOOST_LOUDNESS ? "Loudness"
                : eng == AudioEngine.BOOST_COMPRESSOR ? Lang.tr(this, "Kompresor") : Lang.tr(this, "Dinamis");
        StringBuilder sb = new StringBuilder();
        sb.append(Lang.tr(this, "Mesin aktif:")).append(" ").append(name);
        sb.append(" • ").append(Lang.tr(this, "Gain diminta:")).append(" ")
          .append(String.format(java.util.Locale.US, "%+.1f", AudioEngine.requestedBoostDb(this))).append(" dB");
        sb.append("\n");
        if (eng == AudioEngine.BOOST_PREAMP) {
            sb.append(loudPreampText());
        } else if (eng == AudioEngine.BOOST_LOUDNESS) {
            sb.append(loudHwText());
        } else if (eng == AudioEngine.BOOST_COMPRESSOR) {
            // v1.4.0: read-back of the MBC instance — MBC in use, band
            // count, middle-band postGain actually installed, limiter.
            if (!AudioEngine.compPresent()) {
                sb.append("Kompresor Multiband: ").append(AudioEngine.dynApiAvailable()
                        ? Lang.tr(this, "tidak didukung perangkat") : Lang.tr(this, "tidak tersedia di Android ini"));
                if (!AudioEngine.errComp.isEmpty()) sb.append(" — ").append(AudioEngine.errComp);
            } else if (AudioEngine.compFallbackActive) {
                sb.append(Lang.tr(this, "MBC tidak tersedia di HP ini — cadangan Dinamis aktif"));
                float dg2 = AudioEngine.dynInputGainDb();
                if (dg2 > -900f) sb.append(" • ").append(String.format(java.util.Locale.US, "%+.1f", dg2)).append(" dB");
                if (!AudioEngine.errComp.isEmpty()) sb.append("\n").append(Lang.tr(this, "Error terakhir:")).append(" ").append(AudioEngine.errComp);
            } else {
                sb.append("Kompresor Multiband: ").append(AudioEngine.compEnabled() ? Lang.tr(this, "Aktif") : Lang.tr(this, "Nonaktif"));
                sb.append(" • MBC ").append(AudioEngine.compMbcEnabled() ? Lang.tr(this, "Aktif") : Lang.tr(this, "Nonaktif"));
                sb.append(" • ").append(AudioEngine.compBandCount()).append(" ").append(Lang.tr(this, "band"));
                float pg = AudioEngine.compMidPostGainDb();
                if (pg > -900f) sb.append(" • PostGain ").append(String.format(java.util.Locale.US, "%+.1f", pg)).append(" dB");
                sb.append(" • Limiter ").append(AudioEngine.compLimiterInUse() ? Lang.tr(this, "Aktif") : Lang.tr(this, "Nonaktif"));
                if (!AudioEngine.errComp.isEmpty()) sb.append("\n").append(Lang.tr(this, "Error terakhir:")).append(" ").append(AudioEngine.errComp);
            }
        } else if (!AudioEngine.dynPresent()) {
            sb.append("DynamicsProcessing: ").append(AudioEngine.dynApiAvailable()
                    ? Lang.tr(this, "tidak didukung perangkat") : Lang.tr(this, "tidak tersedia di Android ini"));
            if (!AudioEngine.errDyn.isEmpty()) sb.append(" — ").append(AudioEngine.errDyn);
        } else {
            float dg = AudioEngine.dynInputGainDb();
            sb.append("DynamicsProcessing: ").append(AudioEngine.dynEnabled() ? Lang.tr(this, "Aktif") : Lang.tr(this, "Nonaktif"));
            if (dg > -900f) sb.append(" • ").append(String.format(java.util.Locale.US, "%+.1f", dg)).append(" dB");
            String sum = AudioEngine.dynConfigSummary();
            if (!sum.isEmpty()) sb.append(" • ").append(sum);
            if (!AudioEngine.errDyn.isEmpty()) sb.append("\n").append(Lang.tr(this, "Error terakhir:")).append(" ").append(AudioEngine.errDyn);
        }
        return sb.toString();
    }

    private LinearLayout toolSection(String title) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.VERTICAL);
        s.addView(Ui.tv(this, title, 14, Ui.INK, true));
        return s;
    }
    // v1.6.0 (FEATURE_SIMPLE_TOOLS): Tools is grouped into foldable
    // sections — Booster and Volume open by default, the rest closed —
    // instead of one long wall of cards.
    private void tabTools() {
        Ui.Fold fBoost = Ui.foldCard(this, "tools_booster", "Booster", true, () -> showTab());
        LinearLayout bass = toolSection("Bass Booster");
        bass.addView(seek(100, Store.bass(this), new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) { Store.setBass(MainActivity.this, p); AudioEngine.applyAll(MainActivity.this); } }
            public void onStopTrackingTouch(SeekBar s) { showTab(); } // refresh read-back status
        }));
        bass.addView(bassStatusLine());
        fBoost.body.addView(bass);
        Ui.gap(fBoost.body, this, 8);
        LinearLayout treb = toolSection("Treble Booster");
        treb.addView(seek(100, Store.treble(this), new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (!u) return;
                // v1.1.0: treble is a dynamic lift inside AudioEngine.applyAll;
                // the stored user bands are no longer overwritten here.
                Store.setTreble(MainActivity.this, p);
                AudioEngine.applyAll(MainActivity.this);
            }
        }));
        fBoost.body.addView(treb);
        Ui.gap(fBoost.body, this, 8);
        LinearLayout virt = toolSection("Virtual Surround");
        virt.addView(seek(100, Store.virtualizer(this), new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) { Store.setVirtualizer(MainActivity.this, p); AudioEngine.applyAll(MainActivity.this); } }
            public void onStopTrackingTouch(SeekBar s) { showTab(); } // refresh read-back status
        }));
        virt.addView(virtStatusLine());
        fBoost.body.addView(virt);
        content.addView(fBoost);

        Ui.Fold fVol = Ui.foldCard(this, "tools_volume", "Volume", true, () -> showTab());
        // v1.3.0 (FEATURE_BOOST_ENGINE_SELECT): the Volume Booster engines
        // are mutually exclusive. In v1.2.0 LoudnessEnhancer + EQ preamp ran
        // stacked together, and on the user's Samsung raising the slider
        // made the sound QUIETER (system gain compensation) — with stacked
        // engines it was impossible to tell which one hurt. Now the user
        // picks ONE engine (Dinamis = DynamicsProcessing by default,
        // Preamp EQ, or Loudness), only that engine receives the slider
        // gain, and the card shows its read-back as proof.
        LinearLayout loud = toolSection("Volume Booster");
        final TextView loudVal = Ui.tv(this, Store.loudness(this) + " %", 13, Ui.ACCENT, false);
        loud.addView(loudVal);
        // v1.4.0: Kompresor is DISPLAYED second, but stored as the new
        // index BOOST_COMPRESSOR (3). The display<->stored mapping below
        // keeps the v1.3.0 stored values untouched: 0 Dinamis, 1 Preamp
        // EQ, 2 Loudness still mean exactly what they meant before.
        String[] boostEngines = {"Dinamis", "Kompresor", "Preamp EQ", "Loudness"};
        final int[] boostDisplayToStored = {AudioEngine.BOOST_DYNAMIC, AudioEngine.BOOST_COMPRESSOR, AudioEngine.BOOST_PREAMP, AudioEngine.BOOST_LOUDNESS};
        int storedEng = Store.boostEngine(this);
        int boostDisplaySel = storedEng == AudioEngine.BOOST_COMPRESSOR ? 1
                : storedEng == AudioEngine.BOOST_PREAMP ? 2
                : storedEng == AudioEngine.BOOST_LOUDNESS ? 3 : 0;
        loud.addView(Ui.chipGrid(this, boostEngines, boostDisplaySel, i -> { Store.setBoostEngine(this, boostDisplayToStored[i]); AudioEngine.applyAll(this); showTab(); }));
        final TextView loudStatus = diagLine(boostStatusText());
        final TextView loudWarn = Ui.tv(this, "Volume Booster di atas 70% dapat menimbulkan distorsi. Turunkan bila suara pecah.", 12, Ui.RED, false);
        loudWarn.setVisibility(Store.loudness(this) > 70 ? View.VISIBLE : View.GONE);
        loud.addView(seek(100, Store.loudness(this), new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) { Store.setLoudness(MainActivity.this, p); loudVal.setText(p + " %"); loudWarn.setVisibility(p > 70 ? View.VISIBLE : View.GONE); AudioEngine.applyAll(MainActivity.this); loudStatus.setText(boostStatusText()); } }
        }));
        loud.addView(loudStatus);
        loud.addView(Ui.tv(this, "Di sebagian HP Samsung, mesin Loudness/Preamp bisa diturunkan otomatis oleh sistem; mesin Dinamis adalah jalur utama — bila satu mesin membuat suara turun, pindah mesin.", 12, Ui.MUTED, false));
        loud.addView(Ui.tv(this, "Kompresor mengangkat bagian suara yang pelan di tiap pita frekuensi — suara terasa lebih penuh dan padat.", 12, Ui.MUTED, false));
        loud.addView(loudWarn);
        fVol.body.addView(loud);
        Ui.gap(fVol.body, this, 8);

        // v1.2.0 (FEATURE_SYSTEM_VOLUME): real system media volume control —
        // AudioManager STREAM_MUSIC, the actual volume every app plays at.
        LinearLayout sysVol = toolSection("Volume Sistem");
        final AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        final int sysMax = am == null ? 0 : am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        final int sysCur = am == null ? 0 : am.getStreamVolume(AudioManager.STREAM_MUSIC);
        final TextView sysVal = Ui.tv(this, sysCur + " / " + sysMax, 13, Ui.ACCENT, false);
        sysVol.addView(sysVal);
        sysVol.addView(seek(Math.max(1, sysMax), sysCur, new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (!u || am == null) return;
                try { am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0); } catch (Throwable ignored) {}
                sysVal.setText(p + " / " + sysMax);
            }
        }));
        Button sysMaxBtn = Ui.btn(this, "Volume Maks", true);
        sysMaxBtn.setOnClickListener(v -> {
            if (am != null) { try { am.setStreamVolume(AudioManager.STREAM_MUSIC, sysMax, 0); } catch (Throwable ignored) {} }
            showTab();
        });
        sysVol.addView(sysMaxBtn);
        sysVol.addView(Ui.tv(this, "Ini volume media asli HP yang dipakai semua aplikasi — geser dan langsung terdengar.", 12, Ui.MUTED, false));
        fVol.body.addView(sysVol);
        content.addView(fVol);

        Ui.Fold fFx = Ui.foldCard(this, "tools_fx", "Efek & Keseimbangan", false, () -> showTab());
        LinearLayout rev = toolSection("Reverb");
        String[] revNames = {"None", "Small Room", "Medium Room", "Large Room", "Medium Hall", "Large Hall", "Plate"};
        rev.addView(Ui.chipGrid(this, revNames, Store.reverb(this), i -> { Store.setReverb(this, i); AudioEngine.applyAll(this); showTab(); }));
        if (!AudioEngine.reverbPresent()) rev.addView(diagLine("PresetReverb: " + Lang.tr(this, "tidak didukung perangkat")));
        else rev.addView(diagLine("PresetReverb: " + Lang.tr(this, "Preset") + " " + AudioEngine.reverbPreset()));
        rev.addView(Ui.tv(this, "Reverb global bersifat auxiliary: di banyak HP tidak terdengar walau preset terbaca; ini batas Android, bukan setelanmu.", 12, Ui.MUTED, false));
        fFx.body.addView(rev);
        Ui.gap(fFx.body, this, 8);
        LinearLayout bal = toolSection("Keseimbangan Kiri/Kanan");
        final TextView balVal = Ui.tv(this, balanceLabel(Store.balance(this)), 13, Ui.ACCENT, false);
        bal.addView(balVal);
        bal.addView(seek(100, Store.balance(this), new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) { Store.setBalance(MainActivity.this, p); balVal.setText(balanceLabel(p)); } }
        }));
        bal.addView(Ui.tv(this, "Keseimbangan berlaku untuk Tes Suara dan Generator Nada di aplikasi ini. Android tidak menyediakan balance global untuk semua aplikasi.", 12, Ui.MUTED, false));
        fFx.body.addView(bal);
        Ui.gap(fFx.body, this, 8);
        LinearLayout mono = toolSection("Audio Mono");
        mono.addView(Ui.tv(this, "Untuk memakai audio mono di seluruh sistem, buka Pengaturan HP > Aksesibilitas > Audio mono. AudioKu tidak bisa mengubah setelan sistem itu tanpa izin khusus.", 12, Ui.MUTED, false));
        fFx.body.addView(mono);
        content.addView(fFx);

        Ui.Fold fTest = Ui.foldCard(this, "tools_test", "Uji Suara", false, () -> showTab());
        LinearLayout test = toolSection("Tes Suara");
        Button tl = Ui.btn(this, "Tes Kiri", false); tl.setOnClickListener(v -> playTone(880, 900, 1f, 0f));
        Button tr2 = Ui.btn(this, "Tes Kanan", false); tr2.setOnClickListener(v -> playTone(880, 900, 0f, 1f));
        Button ts = Ui.btn(this, "Tes Stereo", true); ts.setOnClickListener(v -> { playTone(660, 700, 1f, 0f); ui.postDelayed(() -> playTone(990, 700, 0f, 1f), 800); });
        test.addView(tl); test.addView(tr2); test.addView(ts);
        fTest.body.addView(test);
        Ui.gap(fTest.body, this, 8);
        LinearLayout gen = toolSection("Generator Nada Uji");
        final TextView freqVal = Ui.tv(this, "440 Hz", 13, Ui.ACCENT, false);
        gen.addView(freqVal);
        final int[] genFreq = {440};
        gen.addView(seek(1950, 390, new OnSeek() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) { genFreq[0] = 50 + p; freqVal.setText(genFreq[0] + " Hz"); } }
        }));
        Button play = Ui.btn(this, "Putar Nada", true);
        play.setOnClickListener(v -> { float[] lr = balanceVolumes(); startTone(genFreq[0], lr[0], lr[1]); });
        Button stop = Ui.btn(this, "Berhenti", false);
        stop.setOnClickListener(v -> stopTone());
        gen.addView(play); gen.addView(stop);
        fTest.body.addView(gen);
        Ui.gap(fTest.body, this, 8);
        LinearLayout clean = toolSection("Pembersih Speaker");
        clean.addView(Ui.tv(this, "Nada sapuan uji 165 Hz dan frekuensi naik-turun yang umum dipakai untuk membantu menggetarkan speaker. Ini nada uji biasa, bukan janji ajaib mengeluarkan air atau debu.", 12, Ui.MUTED, false));
        Button sweep = Ui.btn(this, "Putar Sapuan Pembersih", true);
        sweep.setOnClickListener(v -> playCleanerSweep());
        clean.addView(sweep);
        fTest.body.addView(clean);
        content.addView(fTest);

        content.addView(overlayCard());
        content.addView(adaptProCard());
    }
    private String balanceLabel(int v) {
        if (v == 50) return Lang.tr(this, "Tengah");
        if (v < 50) return Lang.tr(this, "Kiri") + " " + (50 - v) + "%";
        return Lang.tr(this, "Kanan") + " " + (v - 50) + "%";
    }
    private float[] balanceVolumes() {
        int b = Store.balance(this);
        float l = b <= 50 ? 1f : 1f - (b - 50) / 50f;
        float r = b >= 50 ? 1f : 1f - (50 - b) / 50f;
        return new float[]{l, r};
    }
    private LinearLayout adaptCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, "Adaptasi Suara"));
        card.addView(Ui.tv(this, "Dengarkan nada tiap frekuensi, lalu pilih seberapa jelas terdengar. AudioKu menyusun profil EQ personal untukmu.", 12, Ui.MUTED, false));
        // v1.2.0: choices are read back from the Store, so they survive
        // activity recreation instead of living only in activity fields.
        adaptSel250 = Store.adaptSel(this, 0);
        adaptSel1k = Store.adaptSel(this, 1);
        adaptSel4k = Store.adaptSel(this, 2);
        int[] freqs = {250, 1000, 4000};
        String[] names = {"250 Hz", "1 kHz", "4 kHz"};
        for (int i = 0; i < 3; i++) {
            final int idx = i; final int f = freqs[i];
            card.addView(Ui.tv(this, names[i], 14, Ui.INK, true));
            Button p = Ui.btnSmall(this, "Putar"); p.setOnClickListener(v -> playTone(f, 1200, 1f, 1f)); card.addView(p);
            int cur = idx == 0 ? adaptSel250 : (idx == 1 ? adaptSel1k : adaptSel4k);
            card.addView(Ui.chipRow(this, new String[]{"Jelas", "Kurang Jelas"}, cur, pick -> {
                if (idx == 0) adaptSel250 = pick; else if (idx == 1) adaptSel1k = pick; else adaptSel4k = pick;
                Store.setAdaptSel(MainActivity.this, idx, pick);
                tab = 2; showTab();
            }));
        }
        Button apply = Ui.btn(this, "Terapkan Profil Adaptasi", true);
        apply.setOnClickListener(v -> {
            if (AudioEngine.hasEq()) {
                int n = AudioEngine.bands(); short[] r = AudioEngine.range();
                int[] lv = currentLevels(n, r);
                int[] sels = {adaptSel250, adaptSel1k, adaptSel4k};
                int[] targets = {250, 1000, 4000};
                for (int k = 0; k < 3; k++) {
                    if (sels[k] != 1) continue;
                    int best = 0; long bd = Long.MAX_VALUE;
                    for (int i = 0; i < n; i++) { long d = Math.abs((long) AudioEngine.centerFreq(i) / 1000 - targets[k]); if (d < bd) { bd = d; best = i; } }
                    lv[best] = Math.min(r[1], lv[best] + 400);
                }
                saveLevels(lv);
                Store.setPreset(this, "Kustom");
                Store.setAdapt(this, adaptSel250 + "," + adaptSel1k + "," + adaptSel4k);
                AudioEngine.applyAll(this);
            }
            toast("Profil adaptasi diterapkan ke Equalizer.");
        });
        card.addView(apply);
        return card;
    }

    // ---------------------------------------------------------- tone playback
    private void playTone(final int freq, final int ms, final float volL, final float volR) {
        stopTone();
        toneOn = true;
        toneThread = new Thread(() -> {
            int rate = 44100;
            int frames = rate * ms / 1000;
            AudioTrack at = null;
            try {
                int buf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                at = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(buf, 8192), AudioTrack.MODE_STREAM);
                at.setStereoVolume(volL, volR);
                at.play();
                short[] chunk = new short[2048];
                int done = 0;
                while (toneOn && done < frames) {
                    int m = Math.min(chunk.length / 2, frames - done);
                    for (int i = 0; i < m; i++) {
                        double t = (done + i) / (double) rate;
                        double fade = Math.min(1.0, Math.min(done + i, frames - done - i) / 2000.0);
                        short s = (short) (Math.sin(2 * Math.PI * freq * t) * 20000 * Math.max(0, fade));
                        chunk[i * 2] = s; chunk[i * 2 + 1] = s;
                    }
                    at.write(chunk, 0, m * 2);
                    done += m;
                }
            } catch (Throwable ignored) {
            } finally { if (at != null) { try { at.stop(); at.release(); } catch (Throwable ignored) {} } }
        });
        toneThread.start();
    }
    private void startTone(final int freq, final float volL, final float volR) {
        stopTone();
        toneOn = true;
        toneThread = new Thread(() -> {
            int rate = 44100;
            AudioTrack at = null;
            try {
                int buf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                at = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(buf, 8192), AudioTrack.MODE_STREAM);
                at.setStereoVolume(volL, volR);
                at.play();
                short[] chunk = new short[2048];
                long idx = 0;
                while (toneOn) {
                    for (int i = 0; i < chunk.length / 2; i++) {
                        short s = (short) (Math.sin(2 * Math.PI * freq * (idx + i) / (double) rate) * 20000);
                        chunk[i * 2] = s; chunk[i * 2 + 1] = s;
                    }
                    at.write(chunk, 0, chunk.length);
                    idx += chunk.length / 2;
                }
            } catch (Throwable ignored) {
            } finally { if (at != null) { try { at.stop(); at.release(); } catch (Throwable ignored) {} } }
        });
        toneThread.start();
    }
    private void playCleanerSweep() {
        stopTone();
        toneOn = true;
        toneThread = new Thread(() -> {
            int rate = 44100;
            AudioTrack at = null;
            try {
                int buf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                at = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(buf, 8192), AudioTrack.MODE_STREAM);
                at.setStereoVolume(1f, 1f);
                at.play();
                int totalSec = 10;
                int frames = rate * totalSec;
                short[] chunk = new short[2048];
                double phase = 0;
                int done = 0;
                while (toneOn && done < frames) {
                    int m = Math.min(chunk.length / 2, frames - done);
                    for (int i = 0; i < m; i++) {
                        double sec = (done + i) / (double) rate;
                        double f;
                        if (sec < 3) f = 165;                       // 165 Hz speaker-cleaner style burst base
                        else { double cyc = (sec - 3) % 2.0; f = cyc < 1.0 ? 150 + 700 * cyc : 850 - 700 * (cyc - 1.0); }
                        phase += 2 * Math.PI * f / rate;
                        short s = (short) (Math.sin(phase) * 22000);
                        chunk[i * 2] = s; chunk[i * 2 + 1] = s;
                    }
                    at.write(chunk, 0, m * 2);
                    done += m;
                }
            } catch (Throwable ignored) {
            } finally { if (at != null) { try { at.stop(); at.release(); } catch (Throwable ignored) {} } }
        });
        toneThread.start();
    }
    private void stopTone() {
        toneOn = false;
        if (toneThread != null) { try { toneThread.join(300); } catch (Throwable ignored) {} toneThread = null; }
    }

    // ---------------------------------------------------------- visualizer
    public class WaveView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float[] mags = new float[24];
        double phase = 0;
        public WaveView(android.content.Context c) { super(c); paint.setColor(Ui.ACCENT); paint.setStrokeWidth(Ui.dp(c, 4)); paint.setStrokeCap(Paint.Cap.ROUND); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            int n = mags.length;
            float slot = w / (float) n;
            for (int i = 0; i < n; i++) {
                float amp = mags[i] * h * 0.45f + 4;
                float x = slot * i + slot / 2f;
                cv.drawLine(x, h / 2f - amp, x, h / 2f + amp, paint);
            }
        }
    }
    private final Runnable waveTick = new Runnable() {
        public void run() {
            if (wave == null || tab != 0) return;
            if (viz == null) {
                wave.phase += 0.25;
                for (int i = 0; i < wave.mags.length; i++) wave.mags[i] = (float) (0.25 + 0.2 * Math.sin(wave.phase + i * 0.6));
                wave.invalidate();
            }
            ui.postDelayed(this, 90);
        }
    };
    private void startWaveIdle() { ui.removeCallbacks(waveTick); ui.post(waveTick); }
    private void requestVizPermission() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { startViz(); }
        else requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 42);
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 42 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startViz();
    }
    private void startViz() {
        try {
            releaseViz();
            viz = new Visualizer(0);
            viz.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            viz.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                public void onWaveFormDataCapture(Visualizer v, byte[] wf, int rate) {
                    if (wave == null || Store.vizFft(MainActivity.this)) return;
                    for (int i = 0; i < wave.mags.length; i++) {
                        int idx = (int) ((long) i * wf.length / wave.mags.length);
                        wave.mags[i] = Math.abs(wf[idx] - 128) / 128f;
                    }
                    wave.invalidate();
                }
                public void onFftDataCapture(Visualizer v, byte[] fft, int rate) {
                    // v1.5.0 (FEATURE_FFT_VISUALIZER): real FFT magnitudes per bar.
                    if (wave == null || !Store.vizFft(MainActivity.this) || fft == null || fft.length < 4) return;
                    int bins = fft.length / 2 - 1;
                    for (int i = 0; i < wave.mags.length; i++) {
                        int k = 1 + (int) ((long) i * bins / wave.mags.length);
                        float re = fft[2 * k], im = fft[2 * k + 1];
                        double mag = Math.sqrt(re * re + im * im) / 140.0;
                        wave.mags[i] = (float) Math.min(1.0, mag);
                    }
                    wave.invalidate();
                }
            }, Visualizer.getMaxCaptureRate() / 2, true, true);
            viz.setEnabled(true);
        } catch (Throwable t) { viz = null; }
    }
    private void releaseViz() { if (viz != null) { try { viz.setEnabled(false); viz.release(); } catch (Throwable ignored) {} viz = null; } }

    // ---------------------------------------------------------- v1.5.0 flagship features
    private String outputTypeLabel(String t) {
        if (Store.OUT_BT.equals(t)) return "Bluetooth";
        if (Store.OUT_WIRED.equals(t)) return Lang.tr(this, "Kabel");
        return "Speaker";
    }
    /** Feature 1: per-output profile lines (v1.6.0: plain block inside
     *  the Home detail fold, no longer a standalone card). */
    private LinearLayout outputCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.addView(Ui.tv(this, "Profil Output Otomatis", 13, Ui.INK, true));
        String t = AudioService.detectOutputType(this);
        card.addView(Ui.tv(this, Lang.tr(this, "Output aktif:") + " " + outputTypeLabel(t), 13, Ui.ACCENT, false));
        card.addView(Ui.tv(this, "Setelanmu tersimpan terpisah untuk Speaker, Kabel, dan Bluetooth — berganti output, profilnya ikut berganti otomatis.", 12, Ui.MUTED, false));
        return card;
    }
    /** Feature 3: Hi-Res dashboard lines (v1.6.0: plain block inside the
     *  Home detail fold) — everything read from public APIs. */
    private LinearLayout hiresCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.addView(Ui.tv(this, "Dasbor Hi-Res", 13, Ui.INK, true));
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        String devLabel = "—";
        if (am != null) {
            AudioDeviceInfo best = null; int bestPri = -1;
            try {
                for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                    int ty = d.getType(); int pri = 0;
                    if (ty == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || ty == 26) pri = 3;
                    else if (ty == AudioDeviceInfo.TYPE_WIRED_HEADSET || ty == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || ty == AudioDeviceInfo.TYPE_USB_HEADSET) pri = 2;
                    else if (ty == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) pri = 1;
                    if (pri > bestPri) { bestPri = pri; best = d; }
                }
            } catch (Throwable ignored) {}
            if (best != null) {
                CharSequence nm = best.getProductName();
                devLabel = outputTypeLabel(AudioService.detectOutputType(this)) + (nm != null && nm.length() > 0 ? " • " + nm : "");
            }
        }
        card.addView(diagLine(Lang.tr(this, "Perangkat output:") + " " + devLabel));
        if (am != null) {
            String sr = "—", fb = "—";
            try { sr = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE); } catch (Throwable ignored) {}
            try { fb = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER); } catch (Throwable ignored) {}
            card.addView(diagLine(Lang.tr(this, "Laju sampel output:") + " " + (sr == null ? "—" : sr) + " Hz"));
            card.addView(diagLine(Lang.tr(this, "Buffer output:") + " " + (fb == null ? "—" : fb) + " frame"));
        }
        int nativeRate = 0;
        try { nativeRate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC); } catch (Throwable ignored) {}
        card.addView(diagLine(Lang.tr(this, "Laju sampel asli:") + " " + nativeRate + " Hz"));
        final TextView codecLine = diagLine(Lang.tr(this, "Codec Bluetooth:") + " " + Lang.tr(this, "tidak terbaca (batasan Android)"));
        card.addView(codecLine);
        tryReadBtCodec(codecLine);
        return card;
    }
    /** Best-effort Bluetooth codec read via the (hidden) A2DP codec API.
     *  Any failure keeps the honest "not readable" text — never a guess. */
    private void tryReadBtCodec(final TextView target) {
        try {
            BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            final BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
            if (ad == null || !ad.isEnabled()) return;
            ad.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
                @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    try {
                        java.util.List devs = proxy.getConnectedDevices();
                        if (devs != null && !devs.isEmpty()) {
                            Object dev = devs.get(0);
                            Object status = proxy.getClass().getMethod("getCodecStatus", android.bluetooth.BluetoothDevice.class).invoke(proxy, dev);
                            Object cfg = status.getClass().getMethod("getCodecConfig").invoke(status);
                            int type = (Integer) cfg.getClass().getMethod("getCodecType").invoke(cfg);
                            int rate = (Integer) cfg.getClass().getMethod("getSampleRate").invoke(cfg);
                            final String txt = Lang.tr(MainActivity.this, "Codec Bluetooth:") + " " + codecName(type) + (rate > 0 ? " • " + rate + " Hz" : "");
                            runOnUiThread(() -> target.setText(txt));
                        }
                    } catch (Throwable ignored) { /* stays "tidak terbaca" */ }
                    try { ad.closeProfileProxy(BluetoothProfile.A2DP, proxy); } catch (Throwable ignored) {}
                }
                @Override public void onServiceDisconnected(int profile) {}
            }, BluetoothProfile.A2DP);
        } catch (Throwable ignored) { /* stays "tidak terbaca" */ }
    }
    private String codecName(int t) {
        switch (t) {
            case 0: return "SBC"; case 1: return "AAC"; case 2: return "aptX";
            case 3: return "aptX HD"; case 4: return "LDAC"; case 5: return "LC3";
            default: return "tipe " + t;
        }
    }
    /** Human-readable state of the last foreground app, e.g. "Normal",
     *  "Otomatis→Musik" or "Gaming", from the service's stored record. */
    private String lastAppStateLabel() {
        String raw = Store.lastAppState(this);
        int st = Store.APP_NORMAL; String prof = "";
        if (raw != null && !raw.isEmpty()) {
            int bar = raw.indexOf('|');
            try {
                st = Integer.parseInt(bar >= 0 ? raw.substring(0, bar) : raw);
                if (bar >= 0) prof = raw.substring(bar + 1);
            } catch (Throwable ignored) { st = Store.APP_NORMAL; }
            if (st < 0 || st >= Store.APP_STATES.length) st = Store.APP_NORMAL;
        }
        if (st == Store.APP_AUTO) {
            return Lang.tr(this, "Otomatis") + (prof.isEmpty() ? "" : "→" + Lang.tr(this, prof));
        }
        return Lang.tr(this, Store.APP_STATES[st]);
    }
    /** Feature 2 status card (Settings since v1.6.0): usage-access
     *  permission + last detected app WITH its v1.6.1 state. */
    private LinearLayout appProfileCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, "Profil per Aplikasi"));
        boolean granted = AudioService.usageAccessGranted(this);
        card.addView(Ui.tv(this, Lang.tr(this, "Izin akses penggunaan:") + " " + (granted ? Lang.tr(this, "Diberikan") : Lang.tr(this, "Belum diberikan")), 13, Ui.ACCENT, false));
        String la = Store.lastApp(this);
        card.addView(Ui.tv(this, Lang.tr(this, "Aplikasi depan terakhir:") + " " + (la == null || la.isEmpty() ? Lang.tr(this, "Belum terdeteksi") : la + " — " + lastAppStateLabel()), 12, Ui.MUTED, false));
        card.addView(Ui.tv(this, "Bawaan semua aplikasi adalah Normal (standar): profil tidak berganti otomatis. Pemetaan populer hanya berjalan untuk aplikasi yang kamu setel ke Otomatis; profil lain dipilih per aplikasi di kartu Tetapkan Profil Aplikasi.", 12, Ui.MUTED, false));
        Button b = Ui.btn(this, "Buka Izin Akses Penggunaan", !granted);
        b.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
            catch (Throwable t) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) {} }
        });
        card.addView(b);
        return card;
    }
    /** Features 7+8+9: premium rooms, spatial widening, dialog clarity.
     *  v1.6.0: one collapsed fold on Home ("Ruang & Profil Premium"). */
    private LinearLayout premiumRoomCard() {
        Ui.Fold fold = Ui.foldCard(this, "premium", "Ruang & Profil Premium", false, () -> showTab());
        LinearLayout card = fold.body;
        card.addView(Ui.tv(this, "Ruang Premium", 14, Ui.INK, true));
        String cur = Store.roomPreset(this);
        int curIdx = -1;
        for (int i = 0; i < Profiles.PREMIUM_ROOMS.length; i++) if (Profiles.PREMIUM_ROOMS[i].equals(cur)) curIdx = i;
        card.addView(Ui.chipGrid(this, Profiles.PREMIUM_ROOMS, curIdx, i -> {
            Profiles.clearDialog(this);
            Profiles.applyPremiumRoom(this, Profiles.PREMIUM_ROOMS[i]);
            toast("Profil diterapkan.");
            showTab();
        }));
        Ui.gap(card, this, 6);
        card.addView(Ui.tv(this, "Suara Spasial", 14, Ui.INK, true));
        card.addView(Ui.chipGrid(this, Profiles.SPATIAL_NAMES, Store.spatial(this), i -> { Profiles.applySpatial(this, i); showTab(); }));
        card.addView(Ui.tv(this, "Simulasi pelebaran panggung suara — tanpa pelacakan kepala.", 12, Ui.MUTED, false));
        Ui.gap(card, this, 6);
        boolean dlg = Store.dialogMode(this);
        Button db = Ui.btn(this, "Penjernih Dialog", dlg);
        db.setOnClickListener(v -> {
            if (Store.dialogMode(this)) { Profiles.clearDialog(this); }
            else { Profiles.applyDialog(this); toast("Profil diterapkan."); }
            showTab();
        });
        card.addView(db);
        card.addView(Ui.tv(this, "Dialog diangkat, musik latar diturunkan.", 12, Ui.MUTED, false));
        return fold;
    }
    /** Feature 5: floating panel — v1.6.0 a collapsed fold in Tools. */
    private LinearLayout overlayCard() {
        Ui.Fold fold = Ui.foldCard(this, "tools_overlay", "Panel Melayang", false, () -> showTab());
        LinearLayout card = fold.body;
        boolean perm = FloatingPanel.canOverlay(this);
        card.addView(Ui.tv(this, Lang.tr(this, "Izin gambar di atas aplikasi lain:") + " " + (perm ? Lang.tr(this, "Diberikan") : Lang.tr(this, "Belum diberikan")), 13, Ui.ACCENT, false));
        Button b = Ui.btn(this, "Buka Izin Panel Melayang", !perm);
        b.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Throwable t) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) {} }
        });
        card.addView(b);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        TextView lab = Ui.tv(this, "Tampilkan panel melayang", 14, Ui.INK, false);
        lab.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); row.addView(lab);
        row.addView(makeSwitch(Store.overlayOn(this) && perm, (btn, on) -> {
            Store.setOverlayOn(this, on);
            AudioService.refreshOverlay(this);
            showTab();
        }));
        card.addView(row);
        return fold;
    }
    // ------------------------------------------------ feature 4: Adaptasi Suara Pro
    public static final int[] ADAPT_PRO_FREQS = {250, 500, 1000, 2000, 4000, 8000};
    public class AdaptView extends View {
        public AdaptView(android.content.Context c) { super(c); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG); pl.setColor(Ui.ACCENT);
            Paint pr = new Paint(Paint.ANTI_ALIAS_FLAG); pr.setColor(Ui.BLUE);
            float slot = w / 12f, bw = slot * 0.36f;
            for (int f = 0; f < 6; f++) {
                for (int e = 0; e < 2; e++) {
                    int ans = Store.adaptPro(MainActivity.this, f, e);
                    float frac = ans < 0 ? 0.06f : (3 - ans) / 3f * 0.92f + 0.08f;
                    float x = slot * (f * 2 + e) + slot * 0.5f - bw / 2f;
                    cv.drawRect(x, h - frac * h, x + bw, h, e == 0 ? pl : pr);
                }
            }
        }
    }
    private LinearLayout adaptProCard() {
        // v1.6.0: collapsed fold in Tools; each ear test is ONE compact
        // row — ear label + small Play button + the 3 answer chips in a
        // wrapping flow — instead of the old stacked full-width blocks.
        Ui.Fold fold = Ui.foldCard(this, "tools_adapt", "Adaptasi Suara Pro", false, () -> showTab());
        LinearLayout card = fold.body;
        card.addView(Ui.tv(this, "Dengarkan nada tiap frekuensi, lalu pilih seberapa jelas terdengar. AudioKu menyusun profil EQ personal untukmu.", 12, Ui.MUTED, false));
        String[] ansNames = {"Jelas", "Kurang Jelas", "Tidak Terdengar"};
        for (int f = 0; f < ADAPT_PRO_FREQS.length; f++) {
            final int fi = f; final int freq = ADAPT_PRO_FREQS[f];
            card.addView(Ui.tv(this, freqLabel(freq * 1000), 14, Ui.INK, true));
            for (int e = 0; e < 2; e++) {
                final int ear = e;
                LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
                TextView el = Ui.tv(this, e == 0 ? "Kiri" : "Kanan", 13, Ui.MUTED, false);
                el.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 46), -2)); row.addView(el);
                Button p = Ui.btnSmall(this, "Putar");
                p.setOnClickListener(v -> playTone(freq, 1200, ear == 0 ? 1f : 0f, ear == 0 ? 0f : 1f));
                row.addView(p);
                int curAns = Store.adaptPro(this, fi, ear);
                LinearLayout chips = Ui.flowRow(this, ansNames, curAns, pick -> {
                    Store.setAdaptPro(MainActivity.this, fi, ear, pick);
                    tab = 2; showTab();
                });
                chips.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(chips);
                card.addView(row);
            }
        }
        card.addView(Ui.tv(this, "Grafik hasil tes dengar", 13, Ui.INK, true));
        AdaptView av = new AdaptView(this);
        av.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 70)));
        card.addView(av);
        Button apply = Ui.btn(this, "Terapkan Profil Adaptasi", true);
        apply.setOnClickListener(v -> {
            if (AudioEngine.hasEq()) {
                int n = AudioEngine.bands(); short[] r = AudioEngine.range();
                int[] lv = currentLevels(n, r);
                double corrL = 0, corrR = 0; int cntL = 0, cntR = 0;
                for (int f = 0; f < ADAPT_PRO_FREQS.length; f++) {
                    int aL = Store.adaptPro(this, f, 0), aR = Store.adaptPro(this, f, 1);
                    int cL = aL <= 0 ? 0 : aL == 1 ? 300 : 600;
                    int cR = aR <= 0 ? 0 : aR == 1 ? 300 : 600;
                    if (aL >= 0) { corrL += cL; cntL++; }
                    if (aR >= 0) { corrR += cR; cntR++; }
                    int avg = (cL + cR) / 2;
                    if (avg == 0) continue;
                    int best = 0; long bd = Long.MAX_VALUE;
                    for (int i = 0; i < n; i++) { long d = Math.abs((long) AudioEngine.centerFreq(i) / 1000 - ADAPT_PRO_FREQS[f]); if (d < bd) { bd = d; best = i; } }
                    lv[best] = Math.min(r[1], lv[best] + avg);
                }
                saveLevels(lv);
                Store.setPreset(this, "Kustom");
                AudioEngine.applyAll(this);
                if (cntL > 0 && cntR > 0) {
                    double diffDb = (corrL / cntL - corrR / cntR) / 100.0;
                    int bal = 50 - (int) Math.round(diffDb * 2);
                    if (bal < 5) bal = 5; if (bal > 95) bal = 95;
                    Store.setBalance(this, bal);
                }
            }
            toast("Profil adaptasi diterapkan ke Equalizer.");
            showTab();
        });
        card.addView(apply);
        card.addView(Ui.tv(this, "Android tidak menyediakan EQ per telinga global; koreksi diterapkan dari rata-rata kedua telinga dan selisihnya menjadi saran Balance.", 12, Ui.MUTED, false));
        return fold;
    }
    // ------------------------------------------------ feature 10: hearing history
    public class HistView extends View {
        private final int[] vals; private final int maxV;
        public HistView(android.content.Context c, int[] vals, int maxV) { super(c); this.vals = vals; this.maxV = Math.max(1, maxV); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Ui.ACCENT);
            float slot = w / (float) Math.max(1, vals.length), bw = slot * 0.55f;
            for (int i = 0; i < vals.length; i++) {
                float frac = vals[i] / (float) maxV;
                float x = slot * i + (slot - bw) / 2f;
                cv.drawRect(x, h - Math.max(3, frac * h), x + bw, h, p);
            }
        }
    }
    private LinearLayout hearingCard() {
        // v1.6.0: collapsed fold in Settings + a "last sample" line that
        // proves the per-minute sampler in the service is alive.
        Ui.Fold fold = Ui.foldCard(this, "set_hearing", "Riwayat Dengar", false, () -> showTab());
        LinearLayout card = fold.body;
        int[] today = Store.hearingDay(this, Store.todayKey());
        card.addView(diagLine(Lang.tr(this, "Menit dengar hari ini:") + " " + today[0]));
        card.addView(diagLine(Lang.tr(this, "Menit volume tinggi (≥85%):") + " " + today[1]));
        card.addView(diagLine(Lang.tr(this, "Volume maks hari ini:") + " " + today[2] + " %"));
        String lastS = Store.lastHearingSample(this);
        card.addView(diagLine(Lang.tr(this, "Sampel terakhir:") + " " + (lastS == null || lastS.isEmpty() ? Lang.tr(this, "Belum ada sampel") : lastS)));
        String[] days = Store.hearingDays(this);
        if (days.length > 0) {
            int[] vals = new int[days.length]; int mx = 1;
            for (int i = 0; i < days.length; i++) { vals[days.length - 1 - i] = Store.hearingDay(this, days[i])[0]; if (vals[days.length - 1 - i] > mx) mx = vals[days.length - 1 - i]; }
            HistView hv = new HistView(this, vals, mx);
            hv.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 60)));
            card.addView(hv);
        }
        if (today[1] > 60) card.addView(Ui.tv(this, "Peringatan: volume tinggi terlalu lama hari ini — turunkan volume demi kesehatan telinga.", 12, Ui.RED, false));
        card.addView(Ui.tv(this, "Sampel per menit adalah perkiraan, bukan pengukuran medis.", 12, Ui.MUTED, false));
        return fold;
    }
    // ------------------------------------------------ feature 2: app mapping (Settings)
    private String appSearchQuery = "";
    private LinearLayout appMappingCard() {
        // v1.6.0: collapsed fold with a search field. By default ONLY the
        // apps the user assigned a non-Normal state are listed (v1.6.1);
        // the full launcher list appears (max 12 matches) while typing.
        Ui.Fold fold = Ui.foldCard(this, "set_appmap", "Tetapkan Profil Aplikasi", false, () -> showTab());
        LinearLayout card = fold.body;
        card.addView(Ui.tv(this, "Ketuk aplikasi untuk memilih profilnya: Normal (standar), Otomatis, Gaming, Film, Musik, Podcast, Tidur. Semua aplikasi berawalan Normal — tidak ada pergantian otomatis sebelum kamu menetapkannya.", 12, Ui.MUTED, false));
        final java.util.ArrayList<String[]> allApps = new java.util.ArrayList<>();
        try {
            Intent qi = new Intent(Intent.ACTION_MAIN);
            qi.addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo> apps = getPackageManager().queryIntentActivities(qi, 0);
            java.util.Collections.sort(apps, (a, b) -> String.valueOf(a.loadLabel(getPackageManager())).compareToIgnoreCase(String.valueOf(b.loadLabel(getPackageManager()))));
            for (android.content.pm.ResolveInfo ri : apps) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(getPackageName())) continue;
                allApps.add(new String[]{pkg, String.valueOf(ri.loadLabel(getPackageManager()))});
            }
        } catch (Throwable t) {
            card.addView(Ui.tv(this, "Daftar aplikasi tidak terbaca di perangkat ini.", 12, Ui.MUTED, false));
            return fold;
        }
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        final Runnable render = () -> {
            listBox.removeAllViews();
            String q = appSearchQuery == null ? "" : appSearchQuery.trim().toLowerCase(java.util.Locale.US);
            int shown = 0;
            for (String[] ap : allApps) {
                final String pkg = ap[0];
                String label = ap[1];
                // v1.6.1: state cycle Normal -> Otomatis -> Gaming -> Film
                // -> Musik -> Podcast -> Tidur -> Normal (Store.APP_STATES).
                int st = Store.appState(this, pkg);
                boolean assigned = st != Store.APP_NORMAL;
                if (q.isEmpty()) {
                    if (!assigned) continue; // default view: user-assigned (non-Normal) apps only
                } else {
                    if (!label.toLowerCase(java.util.Locale.US).contains(q) && !pkg.toLowerCase(java.util.Locale.US).contains(q)) continue;
                    if (shown >= 12) break; // search results capped at 12
                }
                Button b = Ui.btn(this, label + " — " + Lang.tr(this, Store.APP_STATES[st]), assigned);
                b.setTextSize(13);
                b.setOnClickListener(v -> {
                    int now = Store.appState(this, pkg);
                    Store.setAppState(this, pkg, (now + 1) % Store.APP_STATES.length);
                    showTab();
                });
                listBox.addView(b);
                shown++;
            }
            if (q.isEmpty()) listBox.addView(Ui.tv(this, "Hanya aplikasi yang sudah kamu tetapkan (bukan Normal) yang tampil; ketik untuk mencari aplikasi lain.", 12, Ui.MUTED, false));
        };
        android.widget.EditText search = Ui.input(this, "Cari aplikasi");
        if (appSearchQuery != null && !appSearchQuery.isEmpty()) search.setText(appSearchQuery);
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { appSearchQuery = s == null ? "" : s.toString(); render.run(); }
            public void afterTextChanged(android.text.Editable s) {}
        });
        card.addView(search);
        card.addView(listBox);
        render.run();
        return fold;
    }

    // ---------------------------------------------------------- SETTINGS
    private void tabSettings() {
        content.addView(Ui.sectionTitle(this, "Pengaturan"));
        LinearLayout lang = Ui.card(this);
        lang.addView(Ui.cardHeader(this, "Bahasa"));
        lang.addView(Ui.tv(this, "Seluruh teks antarmuka mengikuti bahasa pilihanmu.", 12, Ui.MUTED, false));
        int cur = 0;
        for (int i = 0; i < Lang.CODES.length; i++) if (Lang.CODES[i].equals(Lang.cur(this))) cur = i;
        lang.addView(Ui.chipGrid(this, Lang.NAMES, cur, i -> { Lang.set(this, Lang.CODES[i]); showTab(); }));
        content.addView(lang);

        // v1.6.0 (FEATURE_THEMES): theme picker — 4 blue-family themes.
        LinearLayout themeCard = Ui.card(this);
        themeCard.addView(Ui.cardHeader(this, "Tema"));
        themeCard.addView(Ui.tv(this, "Pilih tema warna aplikasi. Semua tema tetap keluarga biru.", 12, Ui.MUTED, false));
        themeCard.addView(Ui.chipGrid(this, Ui.THEME_NAMES, Store.theme(this), i -> {
            Store.setTheme(this, i);
            Ui.applyTheme(i);
            recreate();
        }));
        content.addView(themeCard);

        content.addView(hearingCard());
        content.addView(appProfileCard());
        content.addView(clashCard());
        content.addView(appMappingCard());

        LinearLayout about = Ui.card(this);
        about.addView(Ui.cardHeader(this, "Tentang"));
        about.addView(Ui.tv(this, "AudioKu v1.6.1 — Booster Suara Premium", 15, Ui.INK, true));
        about.addView(Ui.tv(this, "AudioKu memakai efek audio resmi Android: Equalizer, BassBoost, Virtualizer, LoudnessEnhancer, DynamicsProcessing, dan PresetReverb pada sesi audio global. 100% offline.", 12, Ui.MUTED, false));
        about.addView(Ui.tv(this, "Batas jujur: efek sesi global tidak berlaku ke semua aplikasi di semua HP, tergantung produsen perangkat. Ini bukan Dolby Atmos asli — Dolby adalah merek Dolby Laboratories; AudioKu memakai efek audio bawaan Android.", 12, Ui.MUTED, false));
        about.addView(Ui.tv(this, "© 2026 Jawaadalah — Semua hak dilindungi. Lisensi Proprietary.", 12, Ui.MUTED, false));
        content.addView(about);
    }
}
