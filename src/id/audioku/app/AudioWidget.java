package id.audioku.app;
// FEATURE_APP_WIDGET
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Home-screen widget: shows the active profile and offers two actions —
 *  master on/off and next profile — delivered as broadcasts to this
 *  provider, applied through the same engine path as the app UI. */
public class AudioWidget extends AppWidgetProvider {
    public static final String ACTION_TOGGLE_MASTER = "id.audioku.app.WIDGET_TOGGLE_MASTER";
    public static final String ACTION_NEXT_PROFILE = "id.audioku.app.WIDGET_NEXT_PROFILE";

    @Override public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, buildViews(c));
    }
    @Override public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        if (intent == null || intent.getAction() == null) return;
        if (ACTION_TOGGLE_MASTER.equals(intent.getAction())) {
            Store.setMaster(c, !Store.master(c));
            AudioEngine.applyAll(c);
            AudioService.start(c);
            refreshAll(c);
        } else if (ACTION_NEXT_PROFILE.equals(intent.getAction())) {
            AudioService.start(c);
            Profiles.applyProfile(c, Profiles.nextProfile(c));
            refreshAll(c);
        }
    }
    public static void refreshAll(Context c) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(c, AudioWidget.class));
            for (int id : ids) mgr.updateAppWidget(id, buildViews(c));
        } catch (Throwable ignored) {}
    }
    private static RemoteViews buildViews(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_audio);
        String p = Store.lastProfile(c);
        String label = "AudioKu • " + (p == null || p.isEmpty() ? Lang.tr(c, "Profil Cepat") : Lang.tr(c, p))
                + " • " + (Store.master(c) ? Lang.tr(c, "Aktif") : Lang.tr(c, "Nonaktif"));
        v.setTextViewText(R.id.widget_profile, label);
        v.setTextViewText(R.id.widget_master, Lang.tr(c, Store.master(c) ? "Matikan" : "Aktif"));
        v.setTextViewText(R.id.widget_next, Lang.tr(c, "Profil Berikutnya"));
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.widget_profile, PendingIntent.getActivity(c, 11, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent tm = new Intent(c, AudioWidget.class); tm.setAction(ACTION_TOGGLE_MASTER);
        v.setOnClickPendingIntent(R.id.widget_master, PendingIntent.getBroadcast(c, 12, tm,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent np = new Intent(c, AudioWidget.class); np.setAction(ACTION_NEXT_PROFILE);
        v.setOnClickPendingIntent(R.id.widget_next, PendingIntent.getBroadcast(c, 13, np,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
