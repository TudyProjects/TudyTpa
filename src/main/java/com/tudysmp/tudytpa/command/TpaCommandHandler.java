package com.tudysmp.tudytpa.command;

import com.tudysmp.tudytpa.TudyTpaPlugin;
import com.tudysmp.tudytpa.service.MessageService;
import com.tudysmp.tudytpa.service.SoundService;
import com.tudysmp.tudytpa.service.TpaService;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TpaCommandHandler implements TabExecutor {

    private final TudyTpaPlugin plugin;
    private final TpaService tpaService;
    private final MessageService messageService;
    private final SoundService soundService;

    public TpaCommandHandler(
            TudyTpaPlugin plugin,
            TpaService tpaService,
            MessageService messageService,
            SoundService soundService
    ) {
        this.plugin = plugin;
        this.tpaService = tpaService;
        this.messageService = messageService;
        this.soundService = soundService;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);

        if ("tudytpa".equals(cmd)) {
            if (!sender.hasPermission("tudytpa.admin")) {
                messageService.send(sender, "no-permission");
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                plugin.reloadPluginConfigs();
                messageService.send(sender, "reloaded");
                return true;
            }
            sender.sendMessage(messageService.parse("<aqua>Kullanım: <white>/tudytpa reload</white></aqua>"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            messageService.send(sender, "only-players");
            return true;
        }

        switch (cmd) {
            case "tpa" -> {
                if (args.length < 1) {
                    messageService.send(player, "usage-tpa");
                    return true;
                }
                Player target = findOnline(args[0]);
                if (target == null) {
                    messageService.send(player, "player-not-found", Placeholder.unparsed("target", args[0]));
                    soundService.play(player, "error");
                    return true;
                }
                tpaService.openSendConfirmDialog(player, target, TpaService.RequestType.TPA);
            }
            case "tpahere" -> {
                if (args.length < 1) {
                    messageService.send(player, "usage-tpahere");
                    return true;
                }
                Player target = findOnline(args[0]);
                if (target == null) {
                    messageService.send(player, "player-not-found", Placeholder.unparsed("target", args[0]));
                    soundService.play(player, "error");
                    return true;
                }
                tpaService.openSendConfirmDialog(player, target, TpaService.RequestType.TPA_HERE);
            }
            case "tphere" -> {
                if (!player.hasPermission("tudytpa.tphere")) {
                    messageService.send(player, "no-permission");
                    return true;
                }
                if (args.length < 1) {
                    messageService.send(player, "usage-tphere");
                    return true;
                }
                Player target = findOnline(args[0]);
                if (target == null) {
                    messageService.send(player, "player-not-found", Placeholder.unparsed("target", args[0]));
                    soundService.play(player, "error");
                    return true;
                }
                target.teleportAsync(player.getLocation()).thenAccept(ok -> {
                    if (Boolean.TRUE.equals(ok)) {
                        player.getScheduler().run(plugin, t -> {
                            messageService.send(player, "tphere-success", Placeholder.unparsed("target", target.getName()));
                            soundService.play(player, "teleport-success");
                        }, null);
                    }
                });
            }
            case "tpaccept" -> tpaService.acceptRequest(player, args.length >= 1 ? args[0] : null);
            case "tpdeny" -> tpaService.denyRequest(player, args.length >= 1 ? args[0] : null);
            case "tpcancel" -> tpaService.cancelOutgoing(player, args.length >= 1 ? args[0] : null);
            case "tptoggle" -> {
                var mode = tpaService.cycleTpaMode(player.getUniqueId());
                switch (mode) {
                    case ALL -> player.sendActionBar(messageService.parse("<gray>Işınlanma istekleri: <green>Herkes</green></gray>"));
                    case FRIENDS -> player.sendActionBar(messageService.parse("<gray>Işınlanma istekleri: <aqua>Sadece Arkadaşlar</aqua></gray>"));
                    case OFF -> player.sendActionBar(messageService.parse("<gray>Işınlanma istekleri: <red>Kapalı</red></gray>"));
                }
            }
            case "tpauto" -> {
                boolean enabled = tpaService.toggleAutoAccept(player.getUniqueId());
                messageService.send(player, enabled ? "tpauto-enabled" : "tpauto-disabled");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private Player findOnline(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        return exact != null ? exact : Bukkit.getPlayer(name);
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if ("tudytpa".equals(cmd)) {
            if (args.length == 1 && sender.hasPermission("tudytpa.admin")) {
                return "reload".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("reload") : List.of();
            }
            return List.of();
        }
        if (!(sender instanceof Player player) || args.length != 1) {
            return List.of();
        }

        String lower = args[0].toLowerCase(Locale.ROOT);
        if ("tpaccept".equals(cmd) || "tpdeny".equals(cmd)) {
            List<String> list = new ArrayList<>();
            for (String n : tpaService.getIncomingSenderNames(player.getUniqueId())) {
                if (n.toLowerCase(Locale.ROOT).startsWith(lower)) {
                    list.add(n);
                }
            }
            return list;
        }
        if ("tpa".equals(cmd) || "tpahere".equals(cmd) || "tphere".equals(cmd) || "tpcancel".equals(cmd)) {
            List<String> list = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(player) && online.getName().toLowerCase(Locale.ROOT).startsWith(lower)) {
                    list.add(online.getName());
                }
            }
            return list;
        }
        return List.of();
    }
}
