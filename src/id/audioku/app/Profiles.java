package id.audioku.app;
// FEATURE_PROFILES_SHARED FEATURE_PREMIUM_ROOMS FEATURE_SPATIAL_APPLY
import android.content.Context;

/** Shared profile application logic used by the main activity, the service,
 *  the QS tile, the home-screen widget and the floating panel, so every
 *  entry point applies exactly the same settings through AudioEngine. */
public class Profiles {
    public static final String[] QUICK = {"Gaming", "Film", "Musik", "Podcast", "Tidur"};
    public static final String[] PREMIUM_ROOMS = {"Konser", "Studio", "Panggung", "Tabung"};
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
        // v1.5.0 premium rooms (feature 7): warm/spacious house curves.
        CURVES.put("Konser", new float[]{5, 3, 1, 3, 5});
        CURVES.put("Studio", new float[]{1, 0, 0, 1, 1});
        CURVES.put("Panggung", new float[]{6, 4, 2, 2, 3});
        CURVES.put("Tabung", new float[]{4, 5, 2, 0, -1});
        CURVES.put("Dialog", new float[]{-3, 0, 5, 6, 3});
    }
    private static final double CURVE_SCALE = 1.6;
    private static double interp(double[] xs, float[] ys, double x) {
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
    /** Compute the stored band levels for a named curve and store them (no apply). */
    public static void applyCurveToStore(Context c, String name) {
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
        Store.setBandLevels(c, sb.toString());
    }
    /** Apply one of the quick profiles exactly like the Home chips do. */
    public static void applyProfile(Context c, String name) {
        Store.setMaster(c, true);
        applyCurveToStore(c, name);
        Store.setPreset(c, "Kustom");
        Store.setLastProfile(c, name);
        if ("Gaming".equals(name)) { Store.setBass(c, 30); Store.setVirtualizer(c, 50); Store.setLoudness(c, 25); }
        else if ("Film".equals(name)) { Store.setBass(c, 50); Store.setVirtualizer(c, 70); Store.setLoudness(c, 20); Store.setReverb(c, 2); }
        else if ("Musik".equals(name)) { Store.setBass(c, 40); Store.setVirtualizer(c, 30); Store.setLoudness(c, 10); }
        else if ("Podcast".equals(name)) { Store.setBass(c, 10); Store.setVirtualizer(c, 10); Store.setLoudness(c, 30); }
        else if ("Tidur".equals(name)) { Store.setBass(c, 15); Store.setVirtualizer(c, 10); Store.setLoudness(c, 0); }
        AudioEngine.applyAll(c);
    }
    /** Next quick profile in the cycle (tile / widget). */
    public static String nextProfile(Context c) {
        String cur = Store.lastProfile(c);
        int idx = -1;
        for (int i = 0; i < QUICK.length; i++) if (QUICK[i].equals(cur)) idx = i;
        return QUICK[(idx + 1) % QUICK.length];
    }
    // ------------------------------------------------ feature 7: premium rooms
    /** Premium room presets: real combinations of EQ curve + reverb +
     *  virtualizer + booster engine settings, applied through the same path. */
    public static void applyPremiumRoom(Context c, String name) {
        Store.setMaster(c, true);
        applyCurveToStore(c, name);
        Store.setPreset(c, "Kustom");
        Store.setRoomPreset(c, name);
        Store.setLastProfile(c, name);
        if ("Konser".equals(name)) {          // big hall: wide, spacious
            Store.setReverb(c, 5); Store.setVirtualizer(c, 70); Store.setBass(c, 45);
            Store.setBoostEngine(c, AudioEngine.BOOST_COMPRESSOR); Store.setLoudness(c, 40);
        } else if ("Studio".equals(name)) {   // near-flat, small room, clean
            Store.setReverb(c, 1); Store.setVirtualizer(c, 20); Store.setBass(c, 20);
            Store.setBoostEngine(c, AudioEngine.BOOST_DYNAMIC); Store.setLoudness(c, 15);
        } else if ("Panggung".equals(name)) { // stage: punchy, medium hall
            Store.setReverb(c, 4); Store.setVirtualizer(c, 50); Store.setBass(c, 60);
            Store.setBoostEngine(c, AudioEngine.BOOST_DYNAMIC); Store.setLoudness(c, 30);
        } else if ("Tabung".equals(name)) {   // tube: warm mid-bass, gentle space
            Store.setReverb(c, 2); Store.setVirtualizer(c, 30); Store.setBass(c, 55);
            Store.setBoostEngine(c, AudioEngine.BOOST_COMPRESSOR); Store.setLoudness(c, 25);
        }
        AudioEngine.applyAll(c);
    }
    // ------------------------------------------------ feature 8: spatial widening
    public static final String[] SPATIAL_NAMES = {"Sempit", "Sedang", "Lebar", "360"};
    public static final int[] SPATIAL_VIRT = {20, 45, 75, 100};
    /** Simulated soundstage widening: virtualizer strength per level,
     *  a light edge-band EQ lift, and a touch of reverb at the 360 level.
     *  Honest simulation — no head tracking. */
    public static void applySpatial(Context c, int level) {
        level = Math.max(0, Math.min(3, level));
        Store.setSpatial(c, level);
        Store.setMaster(c, true);
        Store.setVirtualizer(c, SPATIAL_VIRT[level]);
        if (level == 3 && Store.reverb(c) == 0) Store.setReverb(c, 1);
        AudioEngine.applyAll(c);
    }
    // ------------------------------------------------ feature 9: dialog clarity
    /** Dialog clarity profile: strengthened Vocal curve plus, when the
     *  Kompresor engine runs, extra MBC post gain on the speech bands
     *  (dialog flag in AudioEngine). Falls back to Vocal curve + Dinamis
     *  when MBC is unavailable on the device. */
    public static void applyDialog(Context c) {
        Store.setMaster(c, true);
        Store.setDialogMode(c, true);
        applyCurveToStore(c, "Dialog");
        Store.setPreset(c, "Kustom");
        Store.setLastProfile(c, "Dialog");
        Store.setBass(c, 10); Store.setVirtualizer(c, 15);
        Store.setBoostEngine(c, AudioEngine.BOOST_COMPRESSOR);
        if (Store.loudness(c) < 30) Store.setLoudness(c, 40);
        AudioEngine.applyAll(c);
    }
    public static void clearDialog(Context c) {
        if (Store.dialogMode(c)) { Store.setDialogMode(c, false); AudioEngine.applyAll(c); }
    }
    private Profiles() {}
}
