package id.audioku.app;
// FEATURE_SPLASH FEATURE_SPLASH_3D_EQ_ANIMATION
import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** v1.6.0 splash / loading screen: themed full-screen background, the
 *  new 3D app icon, the AudioKu name, an animated 3D equalizer-bars
 *  view (glass-style bars with a reflection underneath, pure Canvas —
 *  no dependencies), and a small by-line. After ~1.4 s it hands over
 *  to MainActivity and finishes. The selected theme is honoured. */
public class SplashActivity extends Activity {
    /** Five animated equalizer bars with a glossy gradient fill and a
     *  faded mirror reflection below the baseline, like glass bars
     *  standing on a dark surface. */
    public class EqBarsView extends View {
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint refPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long t0 = System.currentTimeMillis();
        public EqBarsView(android.content.Context c) { super(c); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            double t = (System.currentTimeMillis() - t0) / 1000.0;
            int n = 5;
            float gap = w * 0.045f;
            float bw = (w - gap * (n + 1)) / n;
            float base = h * 0.62f;              // surface line
            float maxBar = h * 0.52f;
            float rad = bw * 0.30f;
            for (int i = 0; i < n; i++) {
                double ph = t * 2.4 + i * 0.9;
                float frac = (float) (0.45 + 0.38 * Math.sin(ph) + 0.17 * Math.sin(ph * 1.7 + 1.3));
                if (frac < 0.08f) frac = 0.08f; if (frac > 1f) frac = 1f;
                float bh = maxBar * frac;
                float x = gap + i * (bw + gap);
                RectF r = new RectF(x, base - bh, x + bw, base);
                barPaint.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                        Ui.ACCENT, Ui.BLUE, Shader.TileMode.CLAMP));
                cv.drawRoundRect(r, rad, rad, barPaint);
                // glossy top highlight
                refPaint.setShader(null);
                refPaint.setColor(android.graphics.Color.argb(70, 255, 255, 255));
                RectF hi = new RectF(x + bw * 0.18f, r.top + bh * 0.06f, x + bw * 0.42f, base - bh * 0.12f);
                cv.drawRoundRect(hi, rad * 0.5f, rad * 0.5f, refPaint);
                // reflection below the surface, fading out
                float rh = bh * 0.45f;
                RectF rr = new RectF(x, base + h * 0.03f, x + bw, base + h * 0.03f + rh);
                refPaint.setShader(new LinearGradient(0, rr.top, 0, rr.bottom,
                        android.graphics.Color.argb(90, 0, 160, 220),
                        android.graphics.Color.argb(0, 0, 160, 220), Shader.TileMode.CLAMP));
                cv.drawRoundRect(rr, rad, rad, refPaint);
            }
            postInvalidateDelayed(16); // ~60 fps while the splash is visible
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(Store.theme(this)); // splash honours the chosen theme
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackground(Ui.headerBg(this, Ui.HDR_END));
        root.setPadding(Ui.dp(this, 32), Ui.dp(this, 32), Ui.dp(this, 32), Ui.dp(this, 32));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        int isz = Ui.dp(this, 120);
        icon.setLayoutParams(new LinearLayout.LayoutParams(isz, isz));
        root.addView(icon);

        TextView name = new TextView(this);
        name.setText("AudioKu");
        name.setTextSize(30);
        name.setTextColor(Ui.INK);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.setMargins(0, Ui.dp(this, 18), 0, 0); name.setLayoutParams(np);
        root.addView(name);

        TextView sub = Ui.tv(this, "Mesin audio global perangkatmu  •  by Jawaadalah", 13, Ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(0, Ui.dp(this, 6), 0, 0); sub.setLayoutParams(sp);
        root.addView(sub);

        EqBarsView bars = new EqBarsView(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Ui.dp(this, 190), Ui.dp(this, 120));
        bp.setMargins(0, Ui.dp(this, 30), 0, 0); bars.setLayoutParams(bp);
        root.addView(bars);

        setContentView(root);
        new Handler(getMainLooper()).postDelayed(() -> {
            try { startActivity(new Intent(SplashActivity.this, MainActivity.class)); } catch (Throwable ignored) {}
            finish();
        }, 1400);
    }
}
