package com.tudysmp.tudytpa.listener;

import com.tudysmp.tudytpa.service.TpaService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class TpaListener implements Listener {

    private final TpaService tpaService;

    public TpaListener(TpaService tpaService) {
        this.tpaService = tpaService;
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.hasChangedBlock()) {
            tpaService.checkMovement(event.getPlayer(), event.getTo());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        tpaService.clearPlayer(event.getPlayer().getUniqueId());
    }
}
