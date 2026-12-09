package id.audioku.app;
// FEATURE_QS_TILE
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: a tap cycles to the next quick profile and
 *  applies it through the same path as the app UI. The tile label shows
 *  the active profile and its state mirrors the master switch. */
public class QsTileService extends TileService {
    @Override public void onStartListening() { super.onStartListening(); updateTile(); }
    @Override public void onTileAdded() { super.onTileAdded(); updateTile(); }
    @Override public void onClick() {
        super.onClick();
        try {
            AudioService.start(this);
            String next = Profiles.nextProfile(this);
            Profiles.applyProfile(this, next);
        } catch (Throwable ignored) {}
        updateTile();
    }
    private void updateTile() {
        Tile t = getQsTile();
        if (t == null) return;
        String p = Store.lastProfile(this);
        t.setLabel("AudioKu");
        try { t.setSubtitle(p == null || p.isEmpty() ? Lang.tr(this, "Profil Cepat") : Lang.tr(this, p)); } catch (Throwable ignored) {}
        t.setState(Store.master(this) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
