package com.tudysmp.tudytpa.service;

import com.tudysmp.tudytpa.storage.StorageProvider;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@SuppressWarnings("UnstableApiUsage")
public final class TpaService {

    public enum RequestType {
        TPA,
        TPA_HERE
    }

    public record TpaRequest(
            UUID senderId,
            String senderName,
            UUID targetId,
            String targetName,
            RequestType type,
            long createdAt,
            ScheduledTask expiryTask
    ) {}

    private record PendingTeleport(Location startLocation, ScheduledTask task) {}

    private final JavaPlugin plugin;
    private final StorageProvider storageProvider;
    private final MessageService messageService;
    private final SoundService soundService;

    private final Map<UUID, StorageProvider.TpaPlayerState> states = new ConcurrentHashMap<>();
    // targetId -> (senderId -> TpaRequest)
    private final Map<UUID, Map<UUID, TpaRequest>> incoming = new ConcurrentHashMap<>();
    private final Map<UUID, PendingTeleport> pendingTeleports = new ConcurrentHashMap<>();

    public TpaService(
            JavaPlugin plugin,
            StorageProvider storageProvider,
            MessageService messageService,
            SoundService soundService
    ) {
        this.plugin = plugin;
        this.storageProvider = storageProvider;
        this.messageService = messageService;
        this.soundService = soundService;
    }

    public void loadAllAsync() {
        storageProvider.init()
                .thenCompose(v -> storageProvider.loadAll())
                .thenAccept(states::putAll);
    }

    public StorageProvider.TpaMode getTpaMode(UUID uuid) {
        return states.getOrDefault(uuid, StorageProvider.TpaPlayerState.DEFAULT).tpaMode();
    }

    public boolean isTpaEnabled(UUID uuid) {
        return getTpaMode(uuid) != StorageProvider.TpaMode.OFF;
    }

    public boolean isAutoAccept(UUID uuid) {
        return states.getOrDefault(uuid, StorageProvider.TpaPlayerState.DEFAULT).autoAccept();
    }

    public boolean isTpaMenuEnabled(UUID uuid) {
        return states.getOrDefault(uuid, StorageProvider.TpaPlayerState.DEFAULT).tpaMenuEnabled();
    }

    public StorageProvider.TpaMode cycleTpaMode(UUID uuid) {
        StorageProvider.TpaPlayerState cur = states.getOrDefault(uuid, StorageProvider.TpaPlayerState.DEFAULT);
        StorageProvider.TpaMode nextMode = cur.tpaMode().next();
        StorageProvider.TpaPlayerState next = new StorageProvider.TpaPlayerState(nextMode, cur.autoAccept(), cur.tpaMenuEnabled());
        states.put(uuid, next);
        storageProvider.savePlayer(uuid, next);
        return nextMode;
    }

    public boolean toggleTpa(UUID uuid) {
        return cycleTpaMode(uuid) != StorageProvider.TpaMode.OFF;
    }

    public boolean toggleAutoAccept(UUID uuid) {
        StorageProvider.TpaPlayerState cur = states.getOrDefault(uuid, StorageProvider.TpaPlayerState.DEFAULT);
        StorageProvider.TpaPlayerState next = new StorageProvider.TpaPlayerState(cur.tpaMode(), !cur.autoAccept(), cur.tpaMenuEnabled());
        states.put(uuid, next);
        storageProvider.savePlayer(uuid, next);
        return next.autoAccept();
    }

    public boolean toggleTpaMenu(UUID uuid) {
        StorageProvider.TpaPlayerState cur = states.getOrDefault(uuid, StorageProvider.TpaPlayerState.DEFAULT);
        StorageProvider.TpaPlayerState next = new StorageProvider.TpaPlayerState(cur.tpaMode(), cur.autoAccept(), !cur.tpaMenuEnabled());
        states.put(uuid, next);
        storageProvider.savePlayer(uuid, next);
        return next.tpaMenuEnabled();
    }

    private boolean canReceiveRequestFrom(Player sender, Player target) {
        if (sender.hasPermission("tudytpa.bypass.toggle")) {
            return true;
        }
        if (isBlockedBy(target.getUniqueId(), sender.getUniqueId())) {
            sender.sendActionBar(messageService.parse(
                    "<gray><white>" + target.getName() + "</white> oyuncusuna ışınlanma isteği gönderemezsin.</gray>"
            ));
            soundService.play(sender, "error");
            return false;
        }
        StorageProvider.TpaMode mode = getTpaMode(target.getUniqueId());
        if (mode == StorageProvider.TpaMode.OFF) {
            messageService.send(sender, "target-tpa-disabled", Placeholder.unparsed("target", target.getName()));
            soundService.play(sender, "error");
            return false;
        }
        if (mode == StorageProvider.TpaMode.FRIENDS && !areFriends(target.getUniqueId(), sender.getUniqueId())) {
            sender.sendActionBar(messageService.parse(
                    "<gray><white>" + target.getName() + "</white> sadece arkadaşlarından ışınlanma isteği kabul ediyor.</gray>"
            ));
            soundService.play(sender, "error");
            return false;
        }
        return true;
    }

    private boolean isBlockedBy(UUID blocker, UUID blocked) {
        org.bukkit.plugin.Plugin blockPlugin = Bukkit.getPluginManager().getPlugin("TudyBlock");
        if (blockPlugin == null || !blockPlugin.isEnabled()) {
            return false;
        }
        try {
            java.lang.reflect.Method m = blockPlugin.getClass().getMethod("isBlocked", UUID.class, UUID.class);
            Object res = m.invoke(blockPlugin, blocker, blocked);
            return Boolean.TRUE.equals(res);
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private boolean areFriends(UUID a, UUID b) {
        org.bukkit.plugin.Plugin friendsPlugin = Bukkit.getPluginManager().getPlugin("TudyFriends");
        if (friendsPlugin == null || !friendsPlugin.isEnabled()) {
            return false;
        }
        try {
            java.lang.reflect.Method m = friendsPlugin.getClass().getMethod("areFriends", UUID.class, UUID.class);
            Object res = m.invoke(friendsPlugin, a, b);
            return Boolean.TRUE.equals(res);
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    public void openSendConfirmDialog(Player sender, Player target, RequestType type) {
        if (sender.getUniqueId().equals(target.getUniqueId())) {
            messageService.send(sender, "cannot-tpa-self");
            soundService.play(sender, "error");
            return;
        }
        if (!canReceiveRequestFrom(sender, target)) {
            return;
        }

        String titlePath = type == RequestType.TPA ? "dialog.confirm-tpa-title" : "dialog.confirm-tpahere-title";
        String bodyPath = type == RequestType.TPA ? "dialog.confirm-tpa-body" : "dialog.confirm-tpahere-body";

        Component title = messageService.parse(
                messageService.getString(titlePath, "<aqua>ᴛᴇʟᴇᴘᴏʀᴛ ʀᴇǫᴜᴇꜱᴛ</aqua>"),
                Placeholder.unparsed("target", target.getName())
        );
        Component body = messageService.parse(
                messageService.getString(bodyPath, "<gray>Send a teleport request to <white><target></white>?</gray>"),
                Placeholder.unparsed("target", target.getName())
        );
        Component yesLabel = messageService.parse(messageService.getString("dialog.yes-button", "<green>Yes</green>"));
        Component noLabel = messageService.parse(messageService.getString("dialog.no-button", "<red>No</red>"));

        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(target);
            skull.setItemMeta(meta);
        }

        UUID targetId = target.getUniqueId();

        ActionButton noButton = ActionButton.builder(noLabel)
                .width(140)
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player p) {
                                p.getScheduler().run(plugin, t -> p.closeDialog(), null);
                            }
                        },
                        ClickCallback.Options.builder().uses(1).build()
                ))
                .build();

        ActionButton yesButton = ActionButton.builder(yesLabel)
                .width(140)
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player p) {
                                p.getScheduler().run(plugin, t -> {
                                    p.closeDialog();
                                    Player liveTarget = Bukkit.getPlayer(targetId);
                                    if (liveTarget == null || !liveTarget.isOnline()) {
                                        messageService.send(p, "player-not-found", Placeholder.unparsed("target", target.getName()));
                                        soundService.play(p, "error");
                                        return;
                                    }
                                    sendRequest(p, liveTarget, type);
                                }, null);
                            }
                        },
                        ClickCallback.Options.builder().uses(1).build()
                ))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(
                                DialogBody.item(skull)
                                        .description(DialogBody.plainMessage(Component.text(target.getName(), NamedTextColor.WHITE)))
                                        .showTooltip(false)
                                        .showDecorations(false)
                                        .build(),
                                DialogBody.plainMessage(body)
                        ))
                        .build())
                .type(DialogType.confirmation(yesButton, noButton))
        );

        sender.showDialog(dialog);
    }

    public void sendRequest(Player sender, Player target, RequestType type) {
        UUID senderId = sender.getUniqueId();
        UUID targetId = target.getUniqueId();

        if (!canReceiveRequestFrom(sender, target)) {
            return;
        }

        // Auto-accept check
        if (isAutoAccept(targetId)) {
            messageService.send(sender, "request-accepted-other", Placeholder.unparsed("target", target.getName()));
            messageService.send(target, "request-accepted-self", Placeholder.unparsed("sender", sender.getName()));
            startTeleport(type == RequestType.TPA ? sender : target, type == RequestType.TPA ? target : sender);
            return;
        }

        Map<UUID, TpaRequest> targetMap = incoming.computeIfAbsent(targetId, k -> new ConcurrentHashMap<>());
        if (targetMap.containsKey(senderId)) {
            messageService.send(sender, "request-already-sent", Placeholder.unparsed("target", target.getName()));
            soundService.play(sender, "error");
            return;
        }

        long timeoutSec = Math.max(10L, plugin.getConfig().getLong("request.timeout-seconds", 60L));
        String senderName = sender.getName();
        String targetName = target.getName();

        ScheduledTask expiryTask = plugin.getServer().getAsyncScheduler().runDelayed(plugin, task -> {
            Map<UUID, TpaRequest> map = incoming.get(targetId);
            if (map != null && map.remove(senderId) != null) {
                Player onlineSender = Bukkit.getPlayer(senderId);
                if (onlineSender != null) {
                    messageService.send(onlineSender, "request-expired-sender", Placeholder.unparsed("target", targetName));
                }
                Player onlineTarget = Bukkit.getPlayer(targetId);
                if (onlineTarget != null) {
                    messageService.send(onlineTarget, "request-expired-target", Placeholder.unparsed("sender", senderName));
                }
            }
        }, timeoutSec, TimeUnit.SECONDS);

        targetMap.put(senderId, new TpaRequest(senderId, senderName, targetId, targetName, type, System.currentTimeMillis(), expiryTask));

        messageService.send(sender, "request-sent", Placeholder.unparsed("target", targetName));
        soundService.play(sender, "request-sent");

        String receivedKey = type == RequestType.TPA ? "request-received-tpa" : "request-received-tpahere";
        messageService.send(target, receivedKey, Placeholder.unparsed("sender", senderName));

        Component acceptBtn = messageService.parse(messageService.getRawText("button-accept", "<green>[Kabul Et]</green>"))
                .clickEvent(ClickEvent.runCommand("/tpaccept " + senderName))
                .hoverEvent(HoverEvent.showText(Component.text("Kabul etmek için tıkla", NamedTextColor.GREEN)));
        Component denyBtn = messageService.parse(messageService.getRawText("button-deny", "<red>[Reddet]</red>"))
                .clickEvent(ClickEvent.runCommand("/tpdeny " + senderName))
                .hoverEvent(HoverEvent.showText(Component.text("Reddetmek için tıkla", NamedTextColor.RED)));

        target.sendMessage(Component.text("  ").append(acceptBtn).append(Component.text("  ")).append(denyBtn));
        soundService.play(target, "request-received");

        if (isTpaMenuEnabled(targetId)) {
            openIncomingAcceptDialog(target, sender, type);
        }
    }

    private void openIncomingAcceptDialog(Player target, Player sender, RequestType type) {
        String titlePath = type == RequestType.TPA ? "dialog.incoming-tpa-title" : "dialog.incoming-tpahere-title";
        String bodyPath = type == RequestType.TPA ? "dialog.incoming-tpa-body" : "dialog.incoming-tpahere-body";

        Component title = messageService.parse(
                messageService.getString(titlePath, "<aqua>ɪɴᴄᴏᴍɪɴɢ ᴛᴇʟᴇᴘᴏʀᴛ ʀᴇǫᴜᴇꜱᴛ</aqua>"),
                Placeholder.unparsed("sender", sender.getName())
        );
        Component body = messageService.parse(
                messageService.getString(bodyPath, "<gray><white><sender></white> wants to teleport to you. Accept?</gray>"),
                Placeholder.unparsed("sender", sender.getName())
        );
        Component acceptLabel = messageService.parse(messageService.getString("dialog.accept-button", "<green>Accept</green>"));
        Component denyLabel = messageService.parse(messageService.getString("dialog.deny-button", "<red>Deny</red>"));

        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(sender);
            skull.setItemMeta(meta);
        }

        String senderName = sender.getName();

        ActionButton denyButton = ActionButton.builder(denyLabel)
                .width(140)
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player p) {
                                p.getScheduler().run(plugin, t -> {
                                    p.closeDialog();
                                    denyRequest(p, senderName);
                                }, null);
                            }
                        },
                        ClickCallback.Options.builder().uses(1).build()
                ))
                .build();

        ActionButton acceptButton = ActionButton.builder(acceptLabel)
                .width(140)
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (audience instanceof Player p) {
                                p.getScheduler().run(plugin, t -> {
                                    p.closeDialog();
                                    acceptRequest(p, senderName);
                                }, null);
                            }
                        },
                        ClickCallback.Options.builder().uses(1).build()
                ))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(
                                DialogBody.item(skull)
                                        .description(DialogBody.plainMessage(Component.text(senderName, NamedTextColor.WHITE)))
                                        .showTooltip(false)
                                        .showDecorations(false)
                                        .build(),
                                DialogBody.plainMessage(body)
                        ))
                        .build())
                .type(DialogType.confirmation(acceptButton, denyButton))
        );

        target.getScheduler().run(plugin, t -> {
            if (target.isOnline()) {
                target.showDialog(dialog);
            }
        }, null);
    }

    public void acceptRequest(Player target, String senderNameFilter) {
        TpaRequest req = popIncomingRequest(target.getUniqueId(), senderNameFilter);
        if (req == null) {
            messageService.send(target, "no-pending-request");
            soundService.play(target, "error");
            return;
        }

        Player sender = Bukkit.getPlayer(req.senderId());
        if (sender == null || !sender.isOnline()) {
            messageService.send(target, "player-not-found", Placeholder.unparsed("target", req.senderName()));
            soundService.play(target, "error");
            return;
        }

        messageService.send(target, "request-accepted-self", Placeholder.unparsed("sender", sender.getName()));
        messageService.send(sender, "request-accepted-other", Placeholder.unparsed("target", target.getName()));

        Player mover = req.type() == RequestType.TPA ? sender : target;
        Player destination = req.type() == RequestType.TPA ? target : sender;
        startTeleport(mover, destination);
    }

    public void denyRequest(Player target, String senderNameFilter) {
        TpaRequest req = popIncomingRequest(target.getUniqueId(), senderNameFilter);
        if (req == null) {
            messageService.send(target, "no-pending-request");
            soundService.play(target, "error");
            return;
        }

        messageService.send(target, "request-denied-self", Placeholder.unparsed("sender", req.senderName()));
        Player sender = Bukkit.getPlayer(req.senderId());
        if (sender != null && sender.isOnline()) {
            messageService.send(sender, "request-denied-other", Placeholder.unparsed("target", target.getName()));
        }
    }

    public void cancelOutgoing(Player sender, String targetNameFilter) {
        UUID senderId = sender.getUniqueId();
        boolean cancelledAny = false;

        for (Map.Entry<UUID, Map<UUID, TpaRequest>> entry : incoming.entrySet()) {
            Map<UUID, TpaRequest> targetMap = entry.getValue();
            TpaRequest req = targetMap.get(senderId);
            if (req == null) {
                continue;
            }
            if (targetNameFilter != null && !req.targetName().equalsIgnoreCase(targetNameFilter)) {
                continue;
            }
            if (targetMap.remove(senderId) != null) {
                req.expiryTask().cancel();
                cancelledAny = true;
                Player onlineTarget = Bukkit.getPlayer(req.targetId());
                if (onlineTarget != null && onlineTarget.isOnline()) {
                    messageService.send(onlineTarget, "request-cancelled-target", Placeholder.unparsed("sender", sender.getName()));
                }
            }
        }

        if (cancelledAny) {
            messageService.send(sender, "request-cancelled-sender");
        } else {
            messageService.send(sender, "no-outgoing-request");
            soundService.play(sender, "error");
        }
    }

    private int resolveWarmupSeconds(Player player) {
        String bypassPerm = plugin.getConfig().getString("teleport.bypass-permission", "tudytpa.bypass.warmup");
        if ((bypassPerm != null && !bypassPerm.isBlank() && player.hasPermission(bypassPerm))
                || player.hasPermission("tudytpa.delay.0")) {
            return 0;
        }
        int best = Integer.MAX_VALUE;
        String prefix = "tudytpa.delay.";
        for (org.bukkit.permissions.PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission().toLowerCase(java.util.Locale.ROOT);
            if (perm.startsWith(prefix)) {
                try {
                    int val = Math.max(0, Integer.parseInt(perm.substring(prefix.length())));
                    best = Math.min(best, val);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (best != Integer.MAX_VALUE) {
            return best;
        }
        return Math.max(0, plugin.getConfig().getInt("teleport.warmup-seconds", 5));
    }

    public void startTeleport(Player mover, Player destination) {
        UUID moverId = mover.getUniqueId();
        cancelTeleportSilently(moverId);

        int warmup = resolveWarmupSeconds(mover);

        if (warmup == 0) {
            executeTeleport(mover, destination);
            return;
        }

        Location startLoc = mover.getLocation().clone();
        AtomicInteger remaining = new AtomicInteger(warmup);

        ScheduledTask task = mover.getScheduler().runAtFixedRate(plugin, scheduledTask -> {
            if (!mover.isOnline() || !destination.isOnline()) {
                cancelTeleportSilently(moverId);
                return;
            }
            if (plugin.getConfig().getBoolean("teleport.cancel-on-move", true) && hasMovedBlock(startLoc, mover.getLocation())) {
                cancelTeleportWithMessage(mover);
                return;
            }
            int sec = remaining.getAndDecrement();
            if (sec <= 0) {
                cancelTeleportSilently(moverId);
                executeTeleport(mover, destination);
                return;
            }
            messageService.send(mover, "teleport-warmup", Placeholder.unparsed("seconds", String.valueOf(sec)));
            soundService.play(mover, "teleport-tick");
        }, () -> pendingTeleports.remove(moverId), 1L, 20L);

        if (task != null) {
            pendingTeleports.put(moverId, new PendingTeleport(startLoc, task));
        }
    }

    private void executeTeleport(Player mover, Player destination) {
        Location destLoc = destination.getLocation();
        mover.teleportAsync(destLoc).thenAccept(ok -> {
            if (Boolean.TRUE.equals(ok) && mover.isOnline()) {
                mover.getScheduler().run(plugin, t -> {
                    messageService.send(mover, "teleport-success", Placeholder.unparsed("target", destination.getName()));
                    soundService.play(mover, "teleport-success");
                }, null);
            }
        });
    }

    public void checkMovement(Player player, Location to) {
        if (!plugin.getConfig().getBoolean("teleport.cancel-on-move", true)) {
            return;
        }
        PendingTeleport pt = pendingTeleports.get(player.getUniqueId());
        if (pt != null && hasMovedBlock(pt.startLocation(), to)) {
            cancelTeleportWithMessage(player);
        }
    }

    public void cancelTeleportSilently(UUID uuid) {
        PendingTeleport pt = pendingTeleports.remove(uuid);
        if (pt != null) {
            pt.task().cancel();
        }
    }

    private void cancelTeleportWithMessage(Player player) {
        PendingTeleport pt = pendingTeleports.remove(player.getUniqueId());
        if (pt != null) {
            pt.task().cancel();
            messageService.send(player, "teleport-cancelled");
            soundService.play(player, "teleport-cancel");
        }
    }

    public List<String> getIncomingSenderNames(UUID targetId) {
        Map<UUID, TpaRequest> map = incoming.get(targetId);
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>(map.size());
        for (TpaRequest req : map.values()) {
            names.add(req.senderName());
        }
        return names;
    }

    public void clearPlayer(UUID uuid) {
        cancelTeleportSilently(uuid);
        Map<UUID, TpaRequest> removed = incoming.remove(uuid);
        if (removed != null) {
            for (TpaRequest req : removed.values()) {
                req.expiryTask().cancel();
            }
        }
    }

    private TpaRequest popIncomingRequest(UUID targetId, String senderNameFilter) {
        Map<UUID, TpaRequest> map = incoming.get(targetId);
        if (map == null || map.isEmpty()) {
            return null;
        }
        TpaRequest chosen = null;
        for (TpaRequest req : map.values()) {
            if (senderNameFilter != null) {
                if (req.senderName().equalsIgnoreCase(senderNameFilter)) {
                    chosen = req;
                    break;
                }
            } else if (chosen == null || req.createdAt() > chosen.createdAt()) {
                chosen = req;
            }
        }
        if (chosen != null) {
            map.remove(chosen.senderId());
            chosen.expiryTask().cancel();
        }
        return chosen;
    }

    private boolean hasMovedBlock(Location a, Location b) {
        if (a.getWorld() == null || b.getWorld() == null || !a.getWorld().equals(b.getWorld())) {
            return true;
        }
        return a.getBlockX() != b.getBlockX()
                || a.getBlockY() != b.getBlockY()
                || a.getBlockZ() != b.getBlockZ();
    }
}
