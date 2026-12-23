package com.tudysmp.tudytpa.storage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SqliteStorageProvider implements StorageProvider {

    private final SqliteDatabase database;

    public SqliteStorageProvider(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public CompletableFuture<Void> init() {
        return database.run(conn -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS tudytpa_players (
                            player_uuid      TEXT PRIMARY KEY,
                            tpa_enabled      INTEGER NOT NULL DEFAULT 1,
                            tpa_mode         TEXT NOT NULL DEFAULT 'ALL',
                            auto_accept      INTEGER NOT NULL DEFAULT 0,
                            tpa_menu_enabled INTEGER NOT NULL DEFAULT 1
                        )""");
                try {
                    st.executeUpdate("ALTER TABLE tudytpa_players ADD COLUMN tpa_menu_enabled INTEGER NOT NULL DEFAULT 1");
                } catch (SQLException ignored) {
                }
                try {
                    st.executeUpdate("ALTER TABLE tudytpa_players ADD COLUMN tpa_mode TEXT NOT NULL DEFAULT 'ALL'");
                } catch (SQLException ignored) {
                }
            }
        });
    }

    @Override
    public CompletableFuture<Map<UUID, TpaPlayerState>> loadAll() {
        return database.supply(conn -> {
            Map<UUID, TpaPlayerState> map = new HashMap<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT player_uuid, tpa_enabled, tpa_mode, auto_accept, tpa_menu_enabled FROM tudytpa_players")) {
                while (rs.next()) {
                    try {
                        TpaMode mode = TpaMode.parse(rs.getString("tpa_mode"), rs.getInt("tpa_enabled") != 0);
                        map.put(UUID.fromString(rs.getString("player_uuid")),
                                new TpaPlayerState(
                                        mode,
                                        rs.getInt("auto_accept") != 0,
                                        rs.getInt("tpa_menu_enabled") != 0
                                ));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            return map;
        });
    }

    @Override
    public CompletableFuture<Void> savePlayer(UUID uuid, TpaPlayerState state) {
        return database.run(conn -> {
            String sql = """
                    INSERT INTO tudytpa_players (player_uuid, tpa_enabled, tpa_mode, auto_accept, tpa_menu_enabled)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT(player_uuid) DO UPDATE SET
                        tpa_enabled = excluded.tpa_enabled,
                        tpa_mode = excluded.tpa_mode,
                        auto_accept = excluded.auto_accept,
                        tpa_menu_enabled = excluded.tpa_menu_enabled""";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                ps.setInt(2, state.tpaEnabled() ? 1 : 0);
                ps.setString(3, state.tpaMode().name());
                ps.setInt(4, state.autoAccept() ? 1 : 0);
                ps.setInt(5, state.tpaMenuEnabled() ? 1 : 0);
                ps.executeUpdate();
            }
        });
    }

    @Override
    public void shutdown() {
        database.close();
    }
}
