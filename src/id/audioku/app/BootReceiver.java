package id.audioku.app;
// FEATURE_BOOT_RECEIVER
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the audio engine service after reboot when the master switch is on. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        try { if (Store.master(c)) AudioService.start(c); } catch (Throwable ignored) {}
    }
}
