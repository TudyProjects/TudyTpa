package com.tudysmp.tudytpa;

import com.tudysmp.tudytpa.command.TpaCommandHandler;
import com.tudysmp.tudytpa.listener.TpaListener;
import com.tudysmp.tudytpa.service.MessageService;
import com.tudysmp.tudytpa.service.SoundService;
import com.tudysmp.tudytpa.service.TpaService;
import com.tudysmp.tudytpa.storage.StorageFactory;
import com.tudysmp.tudytpa.storage.StorageProvider;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.UUID;

public final class TudyTpaPlugin extends JavaPlugin {

    private StorageProvider storageProvider;
    private MessageService messageService;
    private TpaService tpaService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();

        this.messageService = new MessageService(this);
        SoundService soundService = new SoundService(this);
        this.storageProvider = StorageFactory.create(this, "data/tudytpa.db");
        this.tpaService = new TpaService(this, storageProvider, messageService, soundService);
        this.tpaService.loadAllAsync();

        getServer().getPluginManager().registerEvents(new TpaListener(tpaService), this);

        TpaCommandHandler handler = new TpaCommandHandler(this, tpaService, messageService, soundService);
        for (String cmdName : List.of("tpa", "tpahere", "tphere", "tpaccept", "tpdeny", "tpcancel", "tptoggle", "tpauto", "tudytpa")) {
            PluginCommand cmd = getCommand(cmdName);
            if (cmd != null) {
                cmd.setExecutor(handler);
                cmd.setTabCompleter(handler);
            }
        }

                new com.tudysmp.tudytpa.util.UpdateChecker(this).checkAsync();
getComponentLogger().info(Component.text("TudyTpa başarıyla yüklendi! (Depolama: SQLite)", NamedTextColor.AQUA));
    }

    @Override
    public void onDisable() {
        if (storageProvider != null) {
            storageProvider.shutdown();
        }
    }

    public void reloadPluginConfigs() {
        reloadConfig();
        if (messageService != null) {
            messageService.reload();
        }
    }

    public String getTpaMode(UUID uuid) {
        return tpaService == null ? "ALL" : tpaService.getTpaMode(uuid).name();
    }

    public String cycleTpaMode(UUID uuid) {
        return tpaService == null ? "ALL" : tpaService.cycleTpaMode(uuid).name();
    }

    public boolean isTpaEnabled(UUID uuid) {
        return tpaService == null || tpaService.isTpaEnabled(uuid);
    }

    public boolean toggleTpa(UUID uuid) {
        return tpaService != null && tpaService.toggleTpa(uuid);
    }

    public boolean isTpaMenuEnabled(UUID uuid) {
        return tpaService == null || tpaService.isTpaMenuEnabled(uuid);
    }

    public boolean toggleTpaMenu(UUID uuid) {
        return tpaService != null && tpaService.toggleTpaMenu(uuid);
    }

    public boolean isAutoAccept(UUID uuid) {
        return tpaService != null && tpaService.isAutoAccept(uuid);
    }

    public boolean toggleAutoAccept(UUID uuid) {
        return tpaService != null && tpaService.toggleAutoAccept(uuid);
    }
}
