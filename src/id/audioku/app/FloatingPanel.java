package id.audioku.app;
// FEATURE_FLOATING_PANEL
import android.content.Context;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Floating bubble + mini panel (Sound-Assistant style), hosted by
 *  AudioService through WindowManager. The bubble can be dragged; a tap
 *  opens a small panel with the system-volume slider, quick-profile
 *  chips, booster-engine chips and a master toggle. Requires the
 *  SYSTEM_ALERT_WINDOW permission; when it is revoked the overlay is
 *  removed and the stored toggle is cleared honestly. */
public class FloatingPanel {
    private final Context ctx;
    private final WindowManager wm;
    private View bubble;
    private LinearLayout panel;
    private WindowManager.LayoutParams bubbleParams;
    private boolean panelOpen = false;

    public FloatingPanel(Context c) {
        ctx = c;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }
    public static boolean canOverlay(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }
    public boolean isShown() { return bubble != null; }

    public void show() {
        if (bubble != null || wm == null) return;
        if (!canOverlay(ctx)) { Store.setOverlayOn(ctx, false); return; }
        final Button b = new Button(ctx);
        b.setText("♪");
        b.setTextSize(18);
        b.setTextColor(Ui.DARKTXT);
        b.setBackground(Ui.bg(Ui.ACCENT, Ui.dp(ctx, 26), 0));
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        bubbleParams = new WindowManager.LayoutParams(Ui.dp(ctx, 52), Ui.dp(ctx, 52), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = Ui.dp(ctx, 8); bubbleParams.y = Ui.dp(ctx, 160);
        b.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY; private float rawX, rawY; private boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = bubbleParams.x; startY = bubbleParams.y;
                        rawX = e.getRawX(); rawY = e.getRawY(); moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - rawX), dy = (int) (e.getRawY() - rawY);
                        if (Math.abs(dx) + Math.abs(dy) > 12) moved = true;
                        bubbleParams.x = startX + dx; bubbleParams.y = startY + dy;
                        try { wm.updateViewLayout(b, bubbleParams); } catch (Throwable ignored) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) togglePanel();
                        return true;
                    default: return false;
                }
            }
        });
        bubble = b;
        try { wm.addView(bubble, bubbleParams); } catch (Throwable t) { bubble = null; Store.setOverlayOn(ctx, false); }
    }

    public void hide() {
        closePanel();
        if (bubble != null && wm != null) { try { wm.removeView(bubble); } catch (Throwable ignored) {} }
        bubble = null;
    }

    private void togglePanel() { if (panelOpen) closePanel(); else openPanel(); }

    private void openPanel() {
        if (panel != null || wm == null) return;
        panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.bg(Ui.CARD, Ui.dp(ctx, 16), 1));
        panel.setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 10));
        TextView title = Ui.tv(ctx, "AudioKu", 14, Ui.INK, true);
        panel.addView(title);
        // System volume slider
        final AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        final int max = am == null ? 1 : Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        final TextView volLabel = Ui.tv(ctx, Lang.tr(ctx, "Volume Sistem"), 12, Ui.MUTED, false);
        panel.addView(volLabel);
        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max);
        sb.setProgress(am == null ? 0 : am.getStreamVolume(AudioManager.STREAM_MUSIC));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (u && am != null) { try { am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0); } catch (Throwable ignored) {} }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        panel.addView(sb);
        // Quick profiles
        panel.addView(Ui.chipGrid(ctx, Profiles.QUICK, profileIndex(), i -> {
            Profiles.applyProfile(ctx, Profiles.QUICK[i]);
            refreshPanel();
        }));
        // Booster engines (display order matches the Tools card)
        String[] engines = {"Dinamis", "Kompresor", "Preamp EQ", "Loudness"};
        final int[] toStored = {AudioEngine.BOOST_DYNAMIC, AudioEngine.BOOST_COMPRESSOR, AudioEngine.BOOST_PREAMP, AudioEngine.BOOST_LOUDNESS};
        int stored = Store.boostEngine(ctx);
        int sel = stored == AudioEngine.BOOST_COMPRESSOR ? 1 : stored == AudioEngine.BOOST_PREAMP ? 2 : stored == AudioEngine.BOOST_LOUDNESS ? 3 : 0;
        panel.addView(Ui.chipGrid(ctx, engines, sel, i -> {
            Store.setBoostEngine(ctx, toStored[i]);
            AudioEngine.applyAll(ctx);
            refreshPanel();
        }));
        // Master toggle + close
        Button master = Ui.btn(ctx, Store.master(ctx) ? "Matikan" : "Aktif", Store.master(ctx));
        master.setOnClickListener(v -> {
            Store.setMaster(ctx, !Store.master(ctx));
            AudioEngine.applyAll(ctx);
            refreshPanel();
        });
        panel.addView(master);
        Button close = Ui.btn(ctx, "Berhenti", false);
        close.setText(Lang.tr(ctx, "Tutup"));
        close.setOnClickListener(v -> closePanel());
        panel.addView(close);
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams pp = new WindowManager.LayoutParams(Ui.dp(ctx, 280),
                WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        pp.gravity = Gravity.TOP | Gravity.START;
        pp.x = bubbleParams == null ? Ui.dp(ctx, 8) : bubbleParams.x;
        pp.y = (bubbleParams == null ? Ui.dp(ctx, 160) : bubbleParams.y) + Ui.dp(ctx, 56);
        try { wm.addView(panel, pp); panelOpen = true; } catch (Throwable t) { panel = null; panelOpen = false; }
    }
    private int profileIndex() {
        String cur = Store.lastProfile(ctx);
        for (int i = 0; i < Profiles.QUICK.length; i++) if (Profiles.QUICK[i].equals(cur)) return i;
        return -1;
    }
    private void refreshPanel() { closePanel(); openPanel(); }
    private void closePanel() {
        if (panel != null && wm != null) { try { wm.removeView(panel); } catch (Throwable ignored) {} }
        panel = null; panelOpen = false;
    }
}
