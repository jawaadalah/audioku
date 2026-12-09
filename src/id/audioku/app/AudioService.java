package id.audioku.app;
// FEATURE_FOREGROUND_SERVICE FEATURE_DEVICE_REAPPLY
// FEATURE_OUTPUT_PROFILES FEATURE_APP_PROFILES FEATURE_APP_PROFILE_NORMAL_DEFAULT FEATURE_HEARING_HISTORY FEATURE_FLOATING_PANEL
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Foreground service that owns the audio engine so the session-0 effects
 *  keep living after the activity is closed or swiped away by the system.
 *  v1.5.0: it also owns the per-output profile snapshots, the per-app
 *  profile polling, the hearing-history sampling and the floating panel. */
public class AudioService extends Service {
    public static final String ACTION_OFF = "id.audioku.app.ACTION_OFF";
    public static final String ACTION_REFRESH_OVERLAY = "id.audioku.app.ACTION_REFRESH_OVERLAY";
    private static final int NOTIF_ID = 4101;
    private static final String CHANNEL = "audioku_engine";
    private AudioDeviceCallback deviceCallback;
    private final Handler loop = new Handler(Looper.getMainLooper());
    private FloatingPanel floatingPanel;
    private boolean appProfileActive = false;
    private String appliedAppPkg = "";

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, AudioService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {}
    }
    public static void refreshOverlay(Context c) {
        try {
            Intent i = new Intent(c, AudioService.class);
            i.setAction(ACTION_REFRESH_OVERLAY);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {}
    }

    @Override public void onCreate() {
        super.onCreate();
        Store.migrateAppProfilesV2(this); // v1.6.1 one-time per-app state migration
        AudioEngine.init();
        // Seed every output snapshot with the current settings the first
        // time, then pin the current output type from the live devices.
        for (String t : new String[]{Store.OUT_SPEAKER, Store.OUT_WIRED, Store.OUT_BT}) {
            if (!Store.snapshotExists(this, t)) Store.saveOutputSnapshot(this, t);
        }
        Store.setOutputType(this, detectOutputType(this));
        AudioEngine.applyAll(this);
        registerDeviceCallback();
        loop.postDelayed(usageTick, 3000);
        // v1.6.0 (FEATURE_HEARING_SAMPLER_ALIVE): the first hearing sample
        // runs IMMEDIATELY at service start (not after 60 s), then the
        // runnable re-posts itself every 60 s for the service lifetime.
        loop.post(hearTick);
        updateOverlay();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_OFF.equals(intent.getAction())) {
            Store.setMaster(this, false);
            AudioEngine.applyAll(this);
            hideOverlay();
            try { stopForeground(true); } catch (Throwable ignored) {}
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_REFRESH_OVERLAY.equals(intent.getAction())) {
            updateOverlay();
            return START_STICKY;
        }
        AudioEngine.applyAll(this);
        goForeground();
        updateOverlay();
        return START_STICKY;
    }
    @Override public void onDestroy() {
        unregisterDeviceCallback();
        loop.removeCallbacks(usageTick);
        loop.removeCallbacks(hearTick);
        hideOverlay();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }

    // ------------------------------------------------ feature 1: output profiles
    /** Classify the currently preferred output: Bluetooth first, then
     *  wired/USB, else the built-in speaker. */
    public static String detectOutputType(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return Store.OUT_SPEAKER;
            boolean wired = false;
            for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == 26 /* TYPE_LE_AUDIO (API 31) */ || t == 23 /* TYPE_HEARING_AID */) return Store.OUT_BT;
                if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                        || t == AudioDeviceInfo.TYPE_USB_HEADSET || t == AudioDeviceInfo.TYPE_USB_DEVICE) wired = true;
            }
            if (wired) return Store.OUT_WIRED;
        } catch (Throwable ignored) {}
        return Store.OUT_SPEAKER;
    }
    /** When the active output type changes: save the live settings into
     *  the OLD output's snapshot, load the NEW output's snapshot, apply. */
    private void onOutputMaybeChanged() {
        String now = detectOutputType(this);
        String cur = Store.outputType(this);
        if (!now.equals(cur)) {
            Store.saveOutputSnapshot(this, cur);
            Store.setOutputType(this, now);
            if (!Store.snapshotExists(this, now)) Store.saveOutputSnapshot(this, now);
            Store.loadOutputSnapshot(this, now);
            appProfileActive = false; appliedAppPkg = "";
        }
        AudioEngine.applyAll(this);
    }

    private void registerDeviceCallback() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            deviceCallback = new AudioDeviceCallback() {
                @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) { onOutputMaybeChanged(); }
                @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) { onOutputMaybeChanged(); }
            };
            am.registerAudioDeviceCallback(deviceCallback, new Handler(Looper.getMainLooper()));
        } catch (Throwable ignored) {}
    }
    private void unregisterDeviceCallback() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null && deviceCallback != null) am.unregisterAudioDeviceCallback(deviceCallback);
        } catch (Throwable ignored) {}
        deviceCallback = null;
    }

    // ------------------------------------------------ feature 2: per-app profiles
    public static boolean usageAccessGranted(Context c) {
        try {
            android.app.AppOpsManager ops = (android.app.AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode = Build.VERSION.SDK_INT >= 29
                    ? ops.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName())
                    : ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName());
            return mode == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) { return false; }
    }
    /** Built-in popular-app mapping. v1.6.1: consulted ONLY for apps the
     *  user explicitly set to Otomatis — never applied on its own. */
    public static String defaultAppProfile(String pkg) {
        if (pkg == null) return "";
        switch (pkg) {
            case "com.spotify.music":
            case "com.google.android.apps.youtube.music": return "Musik";
            case "com.google.android.youtube":
            case "com.netflix.mediaclient": return "Film";
            case "com.tencent.ig":
            case "com.mobile.legends": return "Gaming";
            case "com.ss.android.ugc.trill":
            case "com.zhiliaoapp.musically":
            case "com.instagram.android": return "Suara";
            default: return "";
        }
    }
    private String foregroundPackage() {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return "";
            long now = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(now - 20000, now);
            UsageEvents.Event e = new UsageEvents.Event();
            String pkg = "";
            while (ev != null && ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED && e.getPackageName() != null) pkg = e.getPackageName();
            }
            return pkg;
        } catch (Throwable t) { return ""; }
    }
    private final Runnable usageTick = new Runnable() {
        @Override public void run() {
            try {
                if (usageAccessGranted(AudioService.this)) {
                    String pkg = foregroundPackage();
                    if (pkg != null && !pkg.isEmpty() && !pkg.equals(getPackageName())) {
                        Store.setLastApp(AudioService.this, pkg);
                        // v1.6.1: the per-app STATE decides everything.
                        // Normal (default, incl. never-assigned apps) =
                        // NO automatic switching; Otomatis = the built-in
                        // popular mapping applies; an explicit state =
                        // that quick profile applies while the app is up.
                        int st = Store.appState(AudioService.this, pkg);
                        String prof = "";
                        if (st == Store.APP_AUTO) {
                            String d = defaultAppProfile(pkg);
                            Store.setLastAppState(AudioService.this, st + "|" + d);
                            if (!d.isEmpty()) prof = "Suara".equals(d) ? "Podcast" : d;
                        } else if (st >= Store.APP_GAMING) {
                            prof = Store.APP_STATES[st];
                            Store.setLastAppState(AudioService.this, st + "|" + prof);
                        } else {
                            Store.setLastAppState(AudioService.this, st + "|");
                        }
                        if (!prof.isEmpty()) {
                            if (!pkg.equals(appliedAppPkg) || !appProfileActive) {
                                Profiles.applyProfile(AudioService.this, prof);
                                appliedAppPkg = pkg; appProfileActive = true;
                            }
                        } else if (appProfileActive) {
                            // Foreground app resolves to no profile (Normal,
                            // or Otomatis with no popular mapping): restore
                            // the output snapshot, like unmapped apps before.
                            Store.loadOutputSnapshot(AudioService.this, Store.outputType(AudioService.this));
                            AudioEngine.applyAll(AudioService.this);
                            appProfileActive = false; appliedAppPkg = "";
                        }
                    }
                }
            } catch (Throwable ignored) {}
            loop.postDelayed(this, 3000);
        }
    };

    // ------------------------------------------------ feature 10: hearing history
    // v1.6.0 fix: in v1.5.0 the Settings card stayed at zero because the
    // first sample only ran 60 s after start AND the record was gated
    // behind extra conditions. Now a sample is recorded whenever music
    // is active (isMusicActive alone decides), the first one immediately
    // at service start, then one per minute; recordHearingSample also
    // stamps the time so the UI can show "Sampel terakhir: HH:mm".
    private final Runnable hearTick = new Runnable() {
        @Override public void run() {
            try {
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null && am.isMusicActive()) {
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                    if (max > 0) Store.recordHearingSample(AudioService.this, cur * 100 / max);
                }
            } catch (Throwable ignored) {}
            loop.postDelayed(this, 60000);
        }
    };

    // ------------------------------------------------ feature 5: floating panel
    private void updateOverlay() {
        boolean want = Store.overlayOn(this) && FloatingPanel.canOverlay(this);
        if (want) {
            if (floatingPanel == null) floatingPanel = new FloatingPanel(this);
            if (!floatingPanel.isShown()) floatingPanel.show();
        } else {
            hideOverlay();
            if (Store.overlayOn(this) && !FloatingPanel.canOverlay(this)) Store.setOverlayOn(this, false);
        }
    }
    private void hideOverlay() {
        if (floatingPanel != null) { floatingPanel.hide(); floatingPanel = null; }
    }

    private void goForeground() {
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NOTIF_ID, n);
        } catch (Throwable t) {
            try { startForeground(NOTIF_ID, n); } catch (Throwable ignored) {}
        }
    }
    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "AudioKu", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription(Lang.tr(this, "Layanan latar menjaga efek tetap aktif walau aplikasi ditutup."));
            nm.createNotificationChannel(ch);
        }
        String[] modeNames = {"Otomatis", "Film", "Musik", "Game", "Suara"};
        int m = Math.max(0, Math.min(modeNames.length - 1, Store.mode(this)));
        String text = Lang.tr(this, "Mode aktif:") + " " + Lang.tr(this, modeNames[m])
                + " • " + Lang.tr(this, "Layanan latar menjaga efek tetap aktif walau aplikasi ditutup.");
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent off = new Intent(this, AudioService.class);
        off.setAction(ACTION_OFF);
        PendingIntent offPi = PendingIntent.getService(this, 2, off,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setContentTitle(Lang.tr(this, "Mesin AudioKu berjalan"))
         .setContentText(text)
         .setSmallIcon(android.R.drawable.ic_media_play)
         .setContentIntent(openPi)
         .setOngoing(true)
         .addAction(new Notification.Action.Builder(null, Lang.tr(this, "Matikan"), offPi).build())
         .addAction(new Notification.Action.Builder(null, Lang.tr(this, "Buka"), openPi).build());
        return b.build();
    }
}
