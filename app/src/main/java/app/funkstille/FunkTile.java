package app.funkstille;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class FunkTile extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        Store.setMaster(this, !Store.master(this));
        Vpn.apply(this);
        FunkWidget.refresh(this);
        update();
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = Store.master(this) && !Store.blocked(this).isEmpty();
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("FunkStille");
        t.updateTile();
    }
}
