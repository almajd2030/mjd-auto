package com.almajd.auto;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: turns the "يا مجد" listening service on and off. */
public class VoiceTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile t = getQsTile();
        if (t != null) {
            t.setState(VoiceService.running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            t.setLabel(VoiceService.running ? "مجد بيسمع" : "شغّل مجد");
            t.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        if (VoiceService.running) {
            VoiceService.stop(this);
        } else {
            VoiceService.start(this);
        }
        Tile t = getQsTile();
        if (t != null) {
            t.setState(VoiceService.running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            t.updateTile();
        }
    }
}
