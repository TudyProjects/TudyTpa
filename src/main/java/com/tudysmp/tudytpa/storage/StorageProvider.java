package com.tudysmp.tudytpa.storage;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface StorageProvider {

    enum TpaMode {
        ALL, FRIENDS, OFF;

        public TpaMode next() {
            return switch (this) {
                case ALL -> FRIENDS;
                case FRIENDS -> OFF;
                case OFF -> ALL;
            };
        }

        public static TpaMode parse(String raw, boolean legacyEnabled) {
            if (raw != null && !raw.isBlank()) {
                try {
                    return TpaMode.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                }
            }
            return legacyEnabled ? ALL : OFF;
        }
    }

    record TpaPlayerState(TpaMode tpaMode, boolean autoAccept, boolean tpaMenuEnabled) {
        public static final TpaPlayerState DEFAULT = new TpaPlayerState(TpaMode.ALL, false, true);

        public boolean tpaEnabled() {
            return tpaMode != TpaMode.OFF;
        }
    }

    CompletableFuture<Void> init();

    CompletableFuture<Map<UUID, TpaPlayerState>> loadAll();

    CompletableFuture<Void> savePlayer(UUID uuid, TpaPlayerState state);

    void shutdown();
}
