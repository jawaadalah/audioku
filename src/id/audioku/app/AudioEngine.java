package id.audioku.app;
// FEATURE_ENGINE FEATURE_EQ FEATURE_BASSBOOST FEATURE_VIRTUALIZER FEATURE_LOUDNESS FEATURE_REVERB
// FEATURE_PRIORITY_100 FEATURE_DIAGNOSTICS_READBACK FEATURE_DYNAMIC_BASS_TREBLE_FALLBACK FEATURE_VIRT_FALLBACK
// FEATURE_EQ_PREAMP_UNIVERSAL FEATURE_APPLY_ALL_ALWAYS
// FEATURE_DYNAMICS_PROCESSING FEATURE_SINGLE_ENGINE_VOLUME FEATURE_BOOST_ENGINE_SELECT
// FEATURE_MBC_COMPRESSOR FEATURE_ERROR_CLEAR_PER_APPLY
// FEATURE_SINGLE_UNIFIED_DYNAMICS_CONFIG FEATURE_MBC_FALLBACK_DYNAMIC FEATURE_DIALOG_MBC
// FEATURE_NO_SETCONFIG_AFTER_INIT
import android.content.Context;
import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.media.audiofx.Virtualizer;
import android.os.Build;

/** Real Android audio effects attached to the global session 0.
 *  Effects are created with priority 100 so AudioKu wins control over
 *  lower-priority clients. Every failure is recorded in a per-effect
 *  status string instead of being swallowed silently.
 *  Honest limit: session-0 effects do not reach every app on every device. */
public class AudioEngine {
    public static final int EFFECT_PRIORITY = 100;
    // Selectable Volume Booster engines — exactly one is active.
    // Stored values keep their meaning across versions (0 Dinamis,
    // 1 Preamp EQ, 2 Loudness, 3 Kompresor appended in v1.4.0).
    public static final int BOOST_DYNAMIC = 0, BOOST_PREAMP = 1, BOOST_LOUDNESS = 2, BOOST_COMPRESSOR = 3;
    // v1.5.0 STRUCTURAL FIX (FEATURE_SINGLE_UNIFIED_DYNAMICS_CONFIG):
    // Dinamis and Kompresor now share ONE DynamicsProcessing instance
    // whose config is built ONCE at construction with FIXED stage band
    // counts for its whole lifetime: PreEq = 5, MBC = 4, PostEq = 5,
    // Limiter in use. The v1.4.0 approach (a separate MBC instance whose
    // config was rebuilt per mode) was rejected on the user's Samsung
    // with "PreEqBandCount changed from 1 to 0" / "MbcBandCount changed
    // from 1 to 0" — the MBC stage never became active there. Now every
    // later update only flips stage enabled flags and per-band values
    // through per-stage setters; the band counts NEVER change.
    public static final int PRE_EQ_BAND_COUNT = 5;
    public static final int MBC_BAND_COUNT = 4;
    public static final int POST_EQ_BAND_COUNT = 5;
    private static Equalizer eq;
    private static BassBoost bass;
    private static Virtualizer virt;
    private static LoudnessEnhancer loud;
    private static PresetReverb reverb;
    private static DynamicsProcessing dyn;
    private static boolean ready = false;
    // Per-effect diagnostics: last error text ("" = no error recorded).
    // These are wiped at the start of every applyAll (see clearErrors)
    // so they only ever describe the most recent apply.
    public static volatile String errEq = "", errBass = "", errVirt = "", errLoud = "", errReverb = "", errDyn = "", errComp = "";
    private static boolean bassSupported = false, virtSupported = false;
    public static volatile boolean virtFallbackActive = false;
    // v1.5.0: true when Kompresor mode was requested but the device
    // read-back says the MBC stage is not in use/enabled — in that case
    // the engine honestly runs as Dinamis (input gain + limiter) and
    // the UI says so instead of printing a fake "Aktif".
    public static volatile boolean compFallbackActive = false;

    public static synchronized void init() {
        if (ready) return;
        try { eq = new Equalizer(EFFECT_PRIORITY, 0); } catch (Throwable t) { eq = null; errEq = errText(t); }
        try { bass = new BassBoost(EFFECT_PRIORITY, 0); } catch (Throwable t) { bass = null; errBass = errText(t); }
        try { virt = new Virtualizer(EFFECT_PRIORITY, 0); } catch (Throwable t) { virt = null; errVirt = errText(t); }
        try { loud = new LoudnessEnhancer(0); } catch (Throwable t) { loud = null; errLoud = errText(t); }
        try { reverb = new PresetReverb(EFFECT_PRIORITY, 0); } catch (Throwable t) { reverb = null; errReverb = errText(t); }
        // DynamicsProcessing only exists on Android 9 (API 28)+; below
        // that dyn stays null and the UI honestly says so.
        if (Build.VERSION.SDK_INT >= 28) {
            try { dyn = new DynamicsProcessing(EFFECT_PRIORITY, 0, buildUnifiedConfig()); }
            catch (Throwable t) { dyn = null; errDyn = errText(t); }
        }
        if (bass != null) { try { bassSupported = bass.getStrengthSupported(); } catch (Throwable t) { errBass = errText(t); } }
        if (virt != null) { try { virtSupported = virt.getStrengthSupported(); } catch (Throwable t) { errVirt = errText(t); } }
        ready = true;
    }
    private static String errText(Throwable t) {
        String m = t.getMessage();
        return t.getClass().getSimpleName() + (m == null || m.isEmpty() ? "" : ": " + m);
    }
    /** Wipe every per-effect error before a new apply runs, so an error
     *  string only ever describes the apply that just happened. */
    private static void clearErrors() {
        errEq = ""; errBass = ""; errVirt = ""; errLoud = ""; errReverb = ""; errDyn = ""; errComp = "";
    }

    // ------------------------------------------------ unified DynamicsProcessing config
    /** The ONE config this app ever installs on the DynamicsProcessing
     *  instance, built once at construction: PreEq present with
     *  PRE_EQ_BAND_COUNT bands (not in use), MBC in use with
     *  MBC_BAND_COUNT bands, PostEq present with POST_EQ_BAND_COUNT
     *  bands (not in use), Limiter in use. Because the counts are fixed
     *  here and never rebuilt, no later setter can trip the framework's
     *  band-count consistency check. Only call on API 28+. */
    private static DynamicsProcessing.Config buildUnifiedConfig() {
        // v1.6.0 ROOT-CAUSE FIX (FEATURE_NO_SETCONFIG_AFTER_INIT): EVERY
        // stage object is installed explicitly here, including the PreEq
        // and PostEq Eq stages with their full band counts. In v1.5.0
        // the Eq stages were never set on the builder, so the built
        // config's PreEq stage object carried band count 0 while the
        // builder header said 5 — the first whole-stage setter on the
        // user's Samsung then tripped "PreEqBandCount changed from 5
        // to 0". With all four stage objects present and counted, the
        // installed config is internally consistent, and after this
        // constructor NO whole-stage setter (and no setConfig) is ever
        // called again: applyAll only flips the instance enabled flag,
        // the input gain, and PER-BAND MBC values.
        DynamicsProcessing.Config.Builder b = new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                false, PRE_EQ_BAND_COUNT,
                true, MBC_BAND_COUNT,
                false, POST_EQ_BAND_COUNT,
                true)
            .setInputGainAllChannelsTo(0f)
            .setPreEqAllChannelsTo(eqStage(false))
            .setMbcAllChannelsTo(mbcNeutralStage())
            .setPostEqAllChannelsTo(eqStage(true))
            .setLimiterAllChannelsTo(limiterStage());
        return b.build();
    }
    /** Neutral MBC band: ratio 1:1 and threshold 0 dB mean NO
     *  compression happens, so the (always-enabled) MBC stage is
     *  acoustically off while its band count never changes. */
    private static DynamicsProcessing.MbcBand mbcBandNeutral(int band) {
        float cutoff = band == 0 ? 200f : band == 1 ? 1000f : band == 2 ? 4000f : 20000f;
        return new DynamicsProcessing.MbcBand(true, cutoff, 5f, 150f,
                1f, 0f, 0f, -80f, 1f, 0f, 0f);
    }
    /** The MBC stage as installed at construction: in use, enabled,
     *  fixed MBC_BAND_COUNT bands, all neutral (no compression). */
    private static DynamicsProcessing.Mbc mbcNeutralStage() {
        DynamicsProcessing.Mbc stage = new DynamicsProcessing.Mbc(true, true, MBC_BAND_COUNT);
        for (int i = 0; i < MBC_BAND_COUNT; i++) stage.setBand(i, mbcBandNeutral(i));
        return stage;
    }
    /** Push MBC band values into the live instance — per-band setters
     *  ONLY, so no stage band count can ever change after construction. */
    private static void applyMbcBands(int pct, boolean dialog, boolean neutral) {
        for (int i = 0; i < MBC_BAND_COUNT; i++) {
            dyn.setMbcBandAllChannelsTo(i, neutral ? mbcBandNeutral(i) : mbcBandFor(i, pct, dialog));
        }
    }
    /** A neutral EQ stage (PreEq or PostEq) with the fixed band count
     *  and 0 dB on every band. Only call on API 28+. */
    private static DynamicsProcessing.Eq eqStage(boolean post) {
        int n = post ? POST_EQ_BAND_COUNT : PRE_EQ_BAND_COUNT;
        DynamicsProcessing.Eq stage = new DynamicsProcessing.Eq(false, false, n);
        float[] cuts = {90f, 250f, 1000f, 4000f, 12000f};
        for (int i = 0; i < n; i++) stage.setBand(i, new DynamicsProcessing.EqBand(true, cuts[Math.min(i, cuts.length - 1)], 0f));
        return stage;
    }
    /** The final Limiter stage: attack 1 ms, release 100 ms, ratio 10,
     *  threshold -1 dB, postGain 0 — in use and enabled so boosted gain
     *  does not clip. Only call on API 28+. */
    private static DynamicsProcessing.Limiter limiterStage() {
        return new DynamicsProcessing.Limiter(true, true, 0, 1f, 100f, 10f, -1f, 0f);
    }
    /** Slider percent mapped to DynamicsProcessing input gain: 0..+12 dB. */
    public static float dynGainDb(Context c) {
        return Math.max(0f, Math.min(12f, Store.loudness(c) * 12 / 100f));
    }
    // ------------------------------------------------ Kompresor (MBC) mapping
    /** Compressor threshold for a slider percent: -18 dB at 0% down to -36 dB at 100%. */
    public static float compThresholdDb(int pct) {
        pct = Math.max(0, Math.min(100, pct));
        return -18f - 18f * pct / 100f;
    }
    /** Compressor ratio for a slider percent: 2:1 at 0% up to 6:1 at 100%. */
    public static float compRatio(int pct) {
        pct = Math.max(0, Math.min(100, pct));
        return 2f + 4f * pct / 100f;
    }
    /** Compressor makeup (post) gain per band: 0 dB at 0% up to +8 dB at 100%. */
    public static float compPostGainDb(int pct) {
        pct = Math.max(0, Math.min(100, pct));
        return 8f * pct / 100f;
    }
    /** One MBC band for the Kompresor engine. Cutoffs split the spectrum
     *  at 200 Hz / 1 kHz / 4 kHz; the last band's cutoff is the top of
     *  the range. Attack 5 ms, release 150 ms, knee 3 dB, noise gate
     *  parked at -80 dB with expander ratio 1 (gate effectively open),
     *  preGain 0. In dialog mode the two middle bands (200 Hz–1 kHz and
     *  1–4 kHz, where speech lives) get extra post gain so dialogue is
     *  lifted above the background (FEATURE_DIALOG_MBC). */
    private static DynamicsProcessing.MbcBand mbcBandFor(int band, int pct, boolean dialog) {
        float cutoff = band == 0 ? 200f : band == 1 ? 1000f : band == 2 ? 4000f : 20000f;
        float post = compPostGainDb(pct);
        if (dialog) {
            if (band == 1) post += 2f;
            if (band == 2) post += 4f;
            if (post > 12f) post = 12f;
        }
        return new DynamicsProcessing.MbcBand(true, cutoff, 5f, 150f,
                compRatio(pct), compThresholdDb(pct), 3f, -80f, 1f, 0f, post);
    }
    /** A complete MBC stage with the FIXED MBC_BAND_COUNT. Only the
     *  enabled flag and per-band values vary — never the band count. */
    private static DynamicsProcessing.Mbc mbcStage(boolean enabled, int pct, boolean dialog) {
        DynamicsProcessing.Mbc stage = new DynamicsProcessing.Mbc(true, enabled, MBC_BAND_COUNT);
        for (int i = 0; i < MBC_BAND_COUNT; i++) stage.setBand(i, mbcBandFor(i, pct, dialog));
        return stage;
    }
    /** Gain the user is asking for, in dB, for the currently selected engine. */
    public static float requestedBoostDb(Context c) {
        int pct = Math.max(0, Math.min(100, Store.loudness(c)));
        switch (Store.boostEngine(c)) {
            case BOOST_PREAMP: return pct * 10 / 100f;   // EQ preamp: up to +10 dB
            case BOOST_LOUDNESS: return pct * 20 / 100f; // LoudnessEnhancer: up to +20 dB
            case BOOST_COMPRESSOR: return compPostGainDb(pct); // MBC makeup gain: up to +8 dB
            default: return pct * 12 / 100f;             // DynamicsProcessing: up to +12 dB
        }
    }
    public static boolean hasEq() { init(); return eq != null; }
    public static short bands() { init(); return eq == null ? 5 : eq.getNumberOfBands(); }
    public static int centerFreq(int b) { init(); return eq == null ? 0 : eq.getCenterFreq((short) b); } // milliHz
    public static short[] range() { init(); return eq == null ? new short[]{-1500, 1500} : eq.getBandLevelRange(); }
    public static short bandLevel(int b) { init(); return eq == null ? 0 : eq.getBandLevel((short) b); }

    // ------------------------------------------------ diagnostics (read-back from the device)
    public static boolean eqPresent() { init(); return eq != null; }
    public static boolean eqEnabled() { init(); if (eq == null) return false; try { return eq.getEnabled(); } catch (Throwable t) { errEq = errText(t); return false; } }
    public static boolean bassPresent() { init(); return bass != null; }
    public static boolean bassSupported() { init(); return bass != null && bassSupported; }
    public static int bassStrength() { init(); if (bass == null) return -1; try { return bass.getRoundedStrength(); } catch (Throwable t) { errBass = errText(t); return -1; } }
    public static boolean virtPresent() { init(); return virt != null; }
    public static boolean virtSupported() { init(); return virt != null && virtSupported; }
    public static int virtStrength() { init(); if (virt == null) return -1; try { return virt.getRoundedStrength(); } catch (Throwable t) { errVirt = errText(t); return -1; } }
    public static boolean loudPresent() { init(); return loud != null; }
    public static int loudGainMb() { init(); if (loud == null) return -1; try { return (int) loud.getTargetGain(); } catch (Throwable t) { errLoud = errText(t); return -1; } }
    public static boolean dynApiAvailable() { return Build.VERSION.SDK_INT >= 28; }
    public static boolean dynPresent() { init(); return dyn != null; }
    public static boolean dynEnabled() { init(); if (dyn == null) return false; try { return dyn.getEnabled(); } catch (Throwable t) { errDyn = errText(t); return false; } }
    /** Read-back of the DynamicsProcessing input gain actually set on the device (channel 0, dB). -999 when unavailable. */
    public static float dynInputGainDb() {
        init();
        if (dyn == null) return -999f;
        try { return dyn.getInputGainByChannelIndex(0); }
        catch (Throwable t) { errDyn = errText(t); return -999f; }
    }
    /** Short read-back summary of the installed DynamicsProcessing config. */
    public static String dynConfigSummary() {
        init();
        if (dyn == null) return "";
        try {
            DynamicsProcessing.Config cfg = dyn.getConfig();
            return "inputGain=" + cfg.getInputGainByChannelIndex(0) + " dB, limiterInUse=" + cfg.isLimiterInUse()
                    + ", channels=" + dyn.getChannelCount();
        } catch (Throwable t) { errDyn = errText(t); return ""; }
    }
    public static boolean reverbPresent() { init(); return reverb != null; }
    public static int reverbPreset() { init(); if (reverb == null) return -1; try { return reverb.getPreset(); } catch (Throwable t) { errReverb = errText(t); return -1; } }
    // ------------------------------------------------ Kompresor read-back (same unified instance)
    public static boolean compPresent() { init(); return dyn != null; }
    public static boolean compEnabled() { init(); if (dyn == null) return false; try { return dyn.getEnabled(); } catch (Throwable t) { errComp = errText(t); return false; } }
    /** Whether the MBC stage of the unified instance is really in use, read back via getConfig()/getMbcByChannelIndex(0). */
    public static boolean compMbcInUse() {
        init();
        if (dyn == null) return false;
        try { return dyn.getConfig().isMbcInUse(); }
        catch (Throwable t) { errComp = errText(t); return false; }
    }
    /** Whether the MBC stage is really enabled, read back via getConfig()/getMbcByChannelIndex(0). */
    public static boolean compMbcEnabled() {
        init();
        if (dyn == null) return false;
        try { return dyn.getMbcByChannelIndex(0).isEnabled(); }
        catch (Throwable t) { errComp = errText(t); return false; }
    }
    /** Band count of the MBC stage, read back via getConfig()/getMbcByChannelIndex(0).getBandCount() (must read 4). */
    public static int compBandCount() {
        init();
        if (dyn == null) return -1;
        try { return dyn.getConfig().getMbcBandCount(); }
        catch (Throwable t) { errComp = errText(t); return -1; }
    }
    /** Post (makeup) gain actually installed on the middle MBC band, read back from the device. -999 when unavailable. */
    public static float compMidPostGainDb() {
        init();
        if (dyn == null) return -999f;
        try { return dyn.getMbcBandByChannelIndex(0, MBC_BAND_COUNT / 2).getPostGain(); }
        catch (Throwable t) { errComp = errText(t); return -999f; }
    }
    /** Whether the Limiter stage is in use, read back via getLimiterByChannelIndex(0). */
    public static boolean compLimiterInUse() {
        init();
        if (dyn == null) return false;
        try { return dyn.getLimiterByChannelIndex(0).isInUse(); }
        catch (Throwable t) { errComp = errText(t); return false; }
    }
    public static boolean dynLimiterInUse() { return compLimiterInUse(); }
    public static String lastError() {
        String[] all = {errEq, errBass, errVirt, errLoud, errReverb, errDyn, errComp};
        for (String e : all) if (e != null && !e.isEmpty()) return e;
        return "";
    }

    // ------------------------------------------------ dynamic bass / treble fallback
    public static int bassLiftMb(Context c, int freqHz) {
        int v = Store.bass(c);
        if (v <= 0 || freqHz >= 500) return 0;
        double f = freqHz <= 100 ? 1.0 : (Math.log(500) - Math.log(freqHz)) / (Math.log(500) - Math.log(100));
        return (int) Math.round(v * 10 * f); // up to +1000 mB = +10 dB
    }
    public static int trebleLiftMb(Context c, int freqHz) {
        int v = Store.treble(c);
        if (v <= 0 || freqHz <= 4000) return 0;
        double f = freqHz >= 12000 ? 1.0 : (Math.log(freqHz) - Math.log(4000)) / (Math.log(12000) - Math.log(4000));
        return (int) Math.round(v * 10 * f); // up to +1000 mB = +10 dB above 12 kHz
    }
    /** Universal EQ preamp: added ONLY when the Preamp engine is selected. */
    public static int preampMb(Context c) {
        if (!Store.master(c) || Store.boostEngine(c) != BOOST_PREAMP) return 0;
        return Math.max(0, Math.min(1000, Store.loudness(c) * 10));
    }
    private static int clamp(int v, short[] r) { return v < r[0] ? r[0] : (v > r[1] ? r[1] : v); }
    private static int effectiveLevel(Context c, int band, int storedMb, short[] r) {
        int fHz = Math.max(20, centerFreq(band) / 1000);
        return clamp(storedMb + bassLiftMb(c, fHz) + trebleLiftMb(c, fHz) + preampMb(c), r);
    }
    private static short presetFor(int idx) {
        switch (idx) {
            case 1: return PresetReverb.PRESET_SMALLROOM;
            case 2: return PresetReverb.PRESET_MEDIUMROOM;
            case 3: return PresetReverb.PRESET_LARGEROOM;
            case 4: return PresetReverb.PRESET_MEDIUMHALL;
            case 5: return PresetReverb.PRESET_LARGEHALL;
            case 6: return PresetReverb.PRESET_PLATE;
            default: return PresetReverb.PRESET_NONE;
        }
    }

    /** Apply every stored setting to the hardware effects. Called on start (re-apply),
     *  on resume, and whenever the audio output device set changes. */
    public static synchronized void applyAll(Context c) {
        // Clear every per-effect error FIRST, before init() and before any
        // effect is touched, so the error fields only describe THIS apply.
        clearErrors();
        init();
        boolean on = Store.master(c);
        // Volume Booster engines are mutually exclusive. Only the selected
        // engine may be enabled and receive the slider gain; at 0% every
        // booster engine is off — fully neutral.
        int pct = Math.max(0, Math.min(100, Store.loudness(c)));
        int beng = Store.boostEngine(c);
        boolean boostOn = on && pct > 0;
        boolean dynOn = boostOn && beng == BOOST_DYNAMIC;
        boolean loudOn = boostOn && beng == BOOST_LOUDNESS;
        boolean compOn = boostOn && beng == BOOST_COMPRESSOR;
        try { if (eq != null) eq.setEnabled(on); } catch (Throwable t) { errEq = errText(t); }
        try { if (bass != null) bass.setEnabled(on); } catch (Throwable t) { errBass = errText(t); }
        try { if (virt != null) virt.setEnabled(on); } catch (Throwable t) { errVirt = errText(t); }
        // LoudnessEnhancer: enabled ONLY in Loudness mode.
        try {
            if (loud != null) {
                if (loudOn) loud.setTargetGain(Math.max(0, Math.min(2000, Store.loudness(c) * 20)));
                else loud.setTargetGain(0);
                loud.setEnabled(loudOn);
            }
        } catch (Throwable t) { errLoud = errText(t); }
        // The ONE unified DynamicsProcessing instance serves both the
        // Dinamis and Kompresor modes. Stage band counts were fixed at
        // construction and are never rebuilt; an apply only changes the
        // MBC stage enabled flag, the per-band MBC values, the input
        // gain and the instance enabled flag — all through per-stage
        // setters that keep the counts intact.
        compFallbackActive = false;
        if (Build.VERSION.SDK_INT >= 28 && dyn != null) {
            boolean dialog = Store.dialogMode(c);
            // v1.6.0: after construction, ONLY these operations touch the
            // DynamicsProcessing instance — setEnabled, the input gain,
            // and per-band MBC setters. No whole-stage setter and no
            // config rebuild ever happens again (see buildUnifiedConfig),
            // so the framework band-count check cannot trip. The MBC
            // stage stays enabled with fixed bands; "off" is expressed
            // as neutral per-band values (ratio 1, threshold 0, gain 0),
            // and the Limiter stage installed at construction is always
            // in use whenever the instance is enabled.
            if (dynOn) {
                try {
                    applyMbcBands(pct, dialog, true);
                    dyn.setInputGainAllChannelsTo(dynGainDb(c));
                    dyn.setEnabled(true);
                } catch (Throwable t) { errDyn = errText(t); }
            } else if (compOn) {
                try {
                    dyn.setInputGainAllChannelsTo(0f);
                    applyMbcBands(pct, dialog, false);
                    dyn.setEnabled(true);
                    // Honest fallback: verify from the device read-back
                    // that the MBC stage is in use and that the middle
                    // band really carries the requested makeup gain. If
                    // the device refuses it, run as Dinamis instead
                    // (input gain + limiter) and let the UI say so.
                    boolean mbcOk = false;
                    try {
                        float want = compPostGainDb(pct) + (dialog ? 4f : 0f);
                        float got = dyn.getMbcBandByChannelIndex(0, MBC_BAND_COUNT / 2).getPostGain();
                        mbcOk = dyn.getConfig().isMbcInUse() && Math.abs(got - want) <= 0.6f;
                    } catch (Throwable t) { errComp = errText(t); }
                    if (!mbcOk) {
                        compFallbackActive = true;
                        try { dyn.setInputGainAllChannelsTo(dynGainDb(c)); } catch (Throwable t) { errComp = errText(t); }
                    }
                } catch (Throwable t) { errComp = errText(t); }
            } else {
                try {
                    dyn.setInputGainAllChannelsTo(0f);
                    applyMbcBands(pct, dialog, true);
                    dyn.setEnabled(false);
                } catch (Throwable t) { if (beng == BOOST_COMPRESSOR) errComp = errText(t); else errDyn = errText(t); }
            }
        }
        // Virtualizer fallback: hardware virtualizer unsupported -> light reverb,
        // but only when the user has not chosen a reverb themselves.
        virtFallbackActive = on && !virtSupported() && Store.virtualizer(c) > 0 && Store.reverb(c) == 0;
        int effReverb = virtFallbackActive ? 1 : Store.reverb(c);
        try { if (reverb != null) reverb.setEnabled(on && effReverb > 0); } catch (Throwable t) { errReverb = errText(t); }
        if (!on) return;
        // Always compute and apply the effective level of every band
        // (stored levels default to 0), so the dynamic bass/treble lift
        // and the EQ preamp apply even with empty stored bands.
        if (eq != null) {
            short[] r = range();
            int nb = bands();
            int[] storedArr = new int[nb];
            String raw = Store.bandLevels(c);
            if (raw != null && !raw.isEmpty()) {
                String[] parts = raw.split(",");
                for (int i = 0; i < Math.min(parts.length, nb); i++) {
                    try { storedArr[i] = Integer.parseInt(parts[i].trim()); } catch (Throwable ignored) {}
                }
            }
            for (int i = 0; i < nb; i++) {
                try { eq.setBandLevel((short) i, (short) effectiveLevel(c, i, storedArr[i], r)); }
                catch (Throwable t) { errEq = errText(t); }
            }
        }
        try { if (bass != null) bass.setStrength((short) Math.max(0, Math.min(1000, Store.bass(c) * 10))); } catch (Throwable t) { errBass = errText(t); }
        try { if (virt != null) virt.setStrength((short) Math.max(0, Math.min(1000, Store.virtualizer(c) * 10))); } catch (Throwable t) { errVirt = errText(t); }
        try { if (reverb != null) reverb.setPreset(presetFor(effReverb)); } catch (Throwable t) { errReverb = errText(t); }
    }
    public static void setBand(Context c, int b, int storedMb) {
        init();
        if (eq != null) {
            try { eq.setBandLevel((short) b, (short) effectiveLevel(c, b, storedMb, range())); }
            catch (Throwable t) { errEq = errText(t); }
        }
    }
    private AudioEngine() {}
}
