package id.audioku.app;
// FEATURE_STORE FEATURE_PERSIST FEATURE_REAPPLY
// FEATURE_OUTPUT_PROFILES FEATURE_APP_PROFILES FEATURE_APP_PROFILE_NORMAL_DEFAULT FEATURE_ADAPT_PRO
// FEATURE_HEARING_HISTORY FEATURE_SPATIAL FEATURE_DIALOG_MODE FEATURE_OVERLAY_PREF
// FEATURE_THEME_PREF FEATURE_FOLD_STATE
import android.content.Context;
import android.content.SharedPreferences;

/** All state in the single SharedPreferences store named "audioku". */
public class Store {
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("audioku", Context.MODE_PRIVATE); }
    public static boolean master(Context c) { return sp(c).getBoolean("master", true); }
    public static void setMaster(Context c, boolean v) { sp(c).edit().putBoolean("master", v).apply(); }
    public static int mode(Context c) { return sp(c).getInt("mode", 0); } // 0 Auto 1 Film 2 Music 3 Game 4 Voice
    public static void setMode(Context c, int v) { sp(c).edit().putInt("mode", v).apply(); }
    public static String preset(Context c) { return sp(c).getString("preset", "Normal"); }
    public static void setPreset(Context c, String v) { sp(c).edit().putString("preset", v).apply(); }
    public static String bandLevels(Context c) { return sp(c).getString("bands", ""); }
    public static void setBandLevels(Context c, String v) { sp(c).edit().putString("bands", v).apply(); }
    public static int bass(Context c) { return sp(c).getInt("bass", 0); }
    public static void setBass(Context c, int v) { sp(c).edit().putInt("bass", v).apply(); }
    public static int treble(Context c) { return sp(c).getInt("treble", 0); }
    public static void setTreble(Context c, int v) { sp(c).edit().putInt("treble", v).apply(); }
    public static int virtualizer(Context c) { return sp(c).getInt("virt", 0); }
    public static void setVirtualizer(Context c, int v) { sp(c).edit().putInt("virt", v).apply(); }
    public static int loudness(Context c) { return sp(c).getInt("loud", 0); }
    public static void setLoudness(Context c, int v) { sp(c).edit().putInt("loud", v).apply(); }
    // v1.3.0: the Volume Booster has ONE selectable engine at a time
    // (0 = Dinamis/DynamicsProcessing, default; 1 = Preamp EQ; 2 = Loudness).
    // v1.4.0: 3 = Kompresor (multiband compressor) appended as a new value;
    // the meanings of 0/1/2 stored by v1.3.0 users do NOT change.
    public static int boostEngine(Context c) { return sp(c).getInt("boosteng", 0); }
    public static void setBoostEngine(Context c, int v) { sp(c).edit().putInt("boosteng", v).apply(); }
    public static int reverb(Context c) { return sp(c).getInt("reverb", 0); }
    public static void setReverb(Context c, int v) { sp(c).edit().putInt("reverb", v).apply(); }
    public static int balance(Context c) { return sp(c).getInt("balance", 50); } // 0 left .. 100 right
    public static void setBalance(Context c, int v) { sp(c).edit().putInt("balance", v).apply(); }
    public static String adapt(Context c) { return sp(c).getString("adapt", ""); }
    public static void setAdapt(Context c, String v) { sp(c).edit().putString("adapt", v).apply(); }
    // v1.2.0: each Sound Adaptation choice stored individually.
    public static int adaptSel(Context c, int idx) { return sp(c).getInt("adapt" + idx, -1); }
    public static void setAdaptSel(Context c, int idx, int v) { sp(c).edit().putInt("adapt" + idx, v).apply(); }

    // ------------------------------------------------ v1.5.0 output profiles (feature 1)
    // One settings snapshot per output type: "spk" (speaker), "wired"
    // (wired/USB headset), "bt" (Bluetooth). Snapshot fields mirror the
    // live settings: mode, bands, bass, treble, virt, reverb, boosteng, loud.
    public static final String OUT_SPEAKER = "spk", OUT_WIRED = "wired", OUT_BT = "bt";
    public static String outputType(Context c) { return sp(c).getString("outtype", OUT_SPEAKER); }
    public static void setOutputType(Context c, String v) { sp(c).edit().putString("outtype", v).apply(); }
    public static boolean snapshotExists(Context c, String type) { return sp(c).contains("out_" + type + "_loud"); }
    /** Save the CURRENT live settings as the snapshot for an output type. */
    public static void saveOutputSnapshot(Context c, String type) {
        sp(c).edit()
            .putInt("out_" + type + "_mode", mode(c))
            .putString("out_" + type + "_bands", bandLevels(c))
            .putInt("out_" + type + "_bass", bass(c))
            .putInt("out_" + type + "_treble", treble(c))
            .putInt("out_" + type + "_virt", virtualizer(c))
            .putInt("out_" + type + "_reverb", reverb(c))
            .putInt("out_" + type + "_boosteng", boostEngine(c))
            .putInt("out_" + type + "_loud", loudness(c))
            .apply();
    }
    /** Load an output snapshot into the live settings (no-op if none saved). */
    public static void loadOutputSnapshot(Context c, String type) {
        SharedPreferences s = sp(c);
        if (!s.contains("out_" + type + "_loud")) return;
        s.edit()
            .putInt("mode", s.getInt("out_" + type + "_mode", 0))
            .putString("bands", s.getString("out_" + type + "_bands", ""))
            .putInt("bass", s.getInt("out_" + type + "_bass", 0))
            .putInt("treble", s.getInt("out_" + type + "_treble", 0))
            .putInt("virt", s.getInt("out_" + type + "_virt", 0))
            .putInt("reverb", s.getInt("out_" + type + "_reverb", 0))
            .putInt("boosteng", s.getInt("out_" + type + "_boosteng", 0))
            .putInt("loud", s.getInt("out_" + type + "_loud", 0))
            .apply();
    }

    // ------------------------------------------------ v1.5.0 per-app profiles (feature 2)
    // User mapping stored as one string: "pkg=Profile;pkg=Profile".
    public static String appProfile(Context c, String pkg) {
        String all = sp(c).getString("appmap", "");
        if (all == null || all.isEmpty() || pkg == null) return "";
        for (String e : all.split(";")) {
            int eq = e.indexOf('=');
            if (eq > 0 && e.substring(0, eq).equals(pkg)) return e.substring(eq + 1);
        }
        return "";
    }
    public static void setAppProfile(Context c, String pkg, String profile) {
        String all = sp(c).getString("appmap", "");
        StringBuilder sb = new StringBuilder();
        if (all != null && !all.isEmpty()) {
            for (String e : all.split(";")) {
                int eq = e.indexOf('=');
                if (eq > 0 && !e.substring(0, eq).equals(pkg)) { if (sb.length() > 0) sb.append(";"); sb.append(e); }
            }
        }
        if (profile != null && !profile.isEmpty()) { if (sb.length() > 0) sb.append(";"); sb.append(pkg).append("=").append(profile); }
        sp(c).edit().putString("appmap", sb.toString()).apply();
    }
    public static String lastApp(Context c) { return sp(c).getString("lastapp", ""); }
    public static void setLastApp(Context c, String v) { sp(c).edit().putString("lastapp", v).apply(); }
    /** State of the last foreground app as "stateIndex|resolvedProfile"
     *  (resolvedProfile is the built-in mapping name for Otomatis, the
     *  profile name for an explicit state, "" when none). */
    public static String lastAppState(Context c) { return sp(c).getString("lastappstate", ""); }
    public static void setLastAppState(Context c, String v) { sp(c).edit().putString("lastappstate", v).apply(); }

    // --------------------------------------- v1.6.1 per-app profile STATES
    // User order 9 Dec 2026: every app starts at NORMAL (standard) — no
    // automatic profile switching at all until the user assigns the app
    // Otomatis or an explicit profile. State indices:
    //   0 Normal (default, stored as "no entry"), 1 Otomatis,
    //   2 Gaming, 3 Film, 4 Musik, 5 Podcast, 6 Tidur.
    // The tap cycle in Settings follows exactly this order.
    public static final String[] APP_STATES = {"Normal", "Otomatis", "Gaming", "Film", "Musik", "Podcast", "Tidur"};
    public static final int APP_NORMAL = 0, APP_AUTO = 1, APP_GAMING = 2, APP_FILM = 3,
            APP_MUSIK = 4, APP_PODCAST = 5, APP_TIDUR = 6;
    /** Current state index for an app; unset/unknown apps are APP_NORMAL. */
    public static int appState(Context c, String pkg) {
        String v = appProfile(c, pkg);
        if (v == null || v.isEmpty()) return APP_NORMAL;
        for (int i = 1; i < APP_STATES.length; i++) if (APP_STATES[i].equals(v)) return i;
        return APP_NORMAL;
    }
    /** Store a state; APP_NORMAL removes the entry (Normal == no entry). */
    public static void setAppState(Context c, String pkg, int state) {
        if (state <= APP_NORMAL || state >= APP_STATES.length) setAppProfile(c, pkg, "");
        else setAppProfile(c, pkg, APP_STATES[state]);
    }
    /** One-time v1.6.1 migration (flag "app_profile_v2_migrated", idempotent).
     *  Old scheme (v1.5.0/v1.6.0): indices 0=Otomatis (implicit: no entry),
     *  1=Gaming, 2=Film, 3=Musik, 4=Podcast, 5=Tidur (stored by name).
     *  New scheme shifts every old index by +1: 0=Normal, 1=Otomatis,
     *  2=Gaming, 3=Film, 4=Musik, 5=Podcast, 6=Tidur. Stored entries keep
     *  their names, so a user's explicit old picks (Gaming..Tidur, and a
     *  stored "Otomatis" if one exists) keep exactly the same meaning;
     *  unknown legacy values are dropped back to Normal. Apps with no
     *  entry were implicitly Otomatis before and become Normal now —
     *  that default change is precisely the user's order. */
    public static void migrateAppProfilesV2(Context c) {
        SharedPreferences s = sp(c);
        if (s.getBoolean("app_profile_v2_migrated", false)) return;
        String all = s.getString("appmap", "");
        StringBuilder sb = new StringBuilder();
        if (all != null && !all.isEmpty()) {
            for (String e : all.split(";")) {
                int eq = e.indexOf('=');
                if (eq <= 0) continue;
                String pkg = e.substring(0, eq), val = e.substring(eq + 1);
                boolean known = false;
                for (int i = 1; i < APP_STATES.length; i++) if (APP_STATES[i].equals(val)) { known = true; break; }
                if (!known) continue; // unknown legacy value -> Normal (entry dropped)
                if (sb.length() > 0) sb.append(";");
                sb.append(pkg).append("=").append(val);
            }
        }
        s.edit().putString("appmap", sb.toString()).putBoolean("app_profile_v2_migrated", true).apply();
    }
    public static String lastProfile(Context c) { return sp(c).getString("lastprofile", ""); }
    public static void setLastProfile(Context c, String v) { sp(c).edit().putString("lastprofile", v).apply(); }

    // ------------------------------------------------ v1.5.0 Adaptasi Suara Pro (feature 4)
    // 6 frequencies x 2 ears, index = freqIdx*2 + ear (ear 0 = left, 1 = right).
    // Value: -1 unanswered, 0 Jelas, 1 Kurang Jelas, 2 Tidak Terdengar.
    public static int adaptPro(Context c, int freqIdx, int ear) { return sp(c).getInt("adaptpro_" + (freqIdx * 2 + ear), -1); }
    public static void setAdaptPro(Context c, int freqIdx, int ear, int v) { sp(c).edit().putInt("adaptpro_" + (freqIdx * 2 + ear), v).apply(); }

    // ------------------------------------------------ v1.5.0 spatial + dialog + premium room
    public static int spatial(Context c) { return sp(c).getInt("spatial", 1); } // 0 Sempit 1 Sedang 2 Lebar 3 "360"
    public static void setSpatial(Context c, int v) { sp(c).edit().putInt("spatial", v).apply(); }
    public static boolean dialogMode(Context c) { return sp(c).getBoolean("dialog", false); }
    public static void setDialogMode(Context c, boolean v) { sp(c).edit().putBoolean("dialog", v).apply(); }
    public static String roomPreset(Context c) { return sp(c).getString("roompreset", ""); }
    public static void setRoomPreset(Context c, String v) { sp(c).edit().putString("roompreset", v).apply(); }

    // ------------------------------------------------ v1.5.0 floating panel (feature 5)
    public static boolean overlayOn(Context c) { return sp(c).getBoolean("overlay", false); }
    public static void setOverlayOn(Context c, boolean v) { sp(c).edit().putBoolean("overlay", v).apply(); }

    // ------------------------------------------------ v1.5.0 visualizer mode (feature 11)
    public static boolean vizFft(Context c) { return sp(c).getBoolean("vizfft", false); }
    public static void setVizFft(Context c, boolean v) { sp(c).edit().putBoolean("vizfft", v).apply(); }

    // ------------------------------------------------ v1.5.0 hearing history (feature 10)
    // One entry per day: key "hist_yyyyMMdd" = "samples,highMinutes,maxPct".
    // "hist_days" keeps the known dates, newest first, capped at 7.
    public static void recordHearingSample(Context c, int volPct) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US);
        String today = f.format(new java.util.Date());
        SharedPreferences s = sp(c);
        String key = "hist_" + today;
        String raw = s.getString(key, "");
        int samples = 0, high = 0, max = 0;
        if (raw != null && !raw.isEmpty()) {
            String[] p = raw.split(",");
            try { samples = Integer.parseInt(p[0]); high = Integer.parseInt(p[1]); max = Integer.parseInt(p[2]); } catch (Throwable ignored) {}
        }
        samples += 1; // one sample == roughly one minute of listening
        if (volPct >= 85) high += 1;
        if (volPct > max) max = volPct;
        // v1.6.0: remember the wall-clock time of the latest sample so the
        // Settings card can prove the sampler is alive ("Sampel terakhir").
        s.edit().putString("hist_last", new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date())).apply();
        String days = s.getString("hist_days", "");
        java.util.ArrayList<String> list = new java.util.ArrayList<>();
        if (days != null && !days.isEmpty()) for (String d : days.split(",")) if (!d.equals(today)) list.add(d);
        list.add(0, today);
        while (list.size() > 7) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) { if (i > 0) sb.append(","); sb.append(list.get(i)); }
        s.edit().putString(key, samples + "," + high + "," + max).putString("hist_days", sb.toString()).apply();
    }
    /** @return int[]{samplesMinutes, highMinutes, maxPct} for a yyyyMMdd date, zeros when absent. */
    public static int[] hearingDay(Context c, String yyyymmdd) {
        String raw = sp(c).getString("hist_" + yyyymmdd, "");
        int[] out = {0, 0, 0};
        if (raw != null && !raw.isEmpty()) {
            String[] p = raw.split(",");
            try { out[0] = Integer.parseInt(p[0]); out[1] = Integer.parseInt(p[1]); out[2] = Integer.parseInt(p[2]); } catch (Throwable ignored) {}
        }
        return out;
    }
    public static String[] hearingDays(Context c) {
        String days = sp(c).getString("hist_days", "");
        if (days == null || days.isEmpty()) return new String[0];
        return days.split(",");
    }
    public static String todayKey() {
        return new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date());
    }
    /** Wall-clock "HH:mm" of the most recent hearing sample, "" when none yet. */
    public static String lastHearingSample(Context c) { return sp(c).getString("hist_last", ""); }

    // ------------------------------------------------ v1.6.0 theme choice (feature: pilihan tema)
    // 0 Samudra (default), 1 Midnight, 2 Nebula, 3 Teal Abyss — all blue family.
    public static int theme(Context c) { return sp(c).getInt("theme", 0); }
    public static void setTheme(Context c, int v) { sp(c).edit().putInt("theme", v).apply(); }

    // ------------------------------------------------ v1.6.0 foldable-card state
    // Each collapsible card remembers whether it is open, keyed by a short id.
    public static boolean foldOpen(Context c, String key, boolean def) { return sp(c).getBoolean("fold_" + key, def); }
    public static void setFoldOpen(Context c, String key, boolean v) { sp(c).edit().putBoolean("fold_" + key, v).apply(); }
    private Store() {}
}
