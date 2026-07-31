package com.arlight.skywars.util;

import com.arlight.skywars.ArlightSkyWarsPlugin;
import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Envía la pantalla persistente de sala únicamente a participantes de SkyWars. */
public final class SkyWarsWaitingNetwork {
    public static final String CHANNEL = "arlightskywars:waiting";
    private final ArlightSkyWarsPlugin plugin;

    public SkyWarsWaitingNetwork(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    public void show(Player player, int players, int maxPlayers, String map) {
        if (player == null || !player.isOnline()
                || !plugin.getConfig().getBoolean("waiting-screen.enabled", true)) return;
        send(player, "SHOW|" + players + "|" + maxPlayers + "|" + safe(map));
    }

    public void update(Player player, int players, int maxPlayers, String map) {
        if (player == null || !player.isOnline()
                || !plugin.getConfig().getBoolean("waiting-screen.enabled", true)) return;
        send(player, "UPDATE|" + players + "|" + maxPlayers + "|" + safe(map));
    }

    public void hide(Player player) {
        if (player != null && player.isOnline()) send(player, "HIDE");
    }

    private void send(Player player, String command) {
        if (player == null || !player.isOnline()) return;

        // NeoForge registra este canal como un payload con STRING_UTF8.
        // El codec espera longitud VarInt + texto UTF-8.
        byte[] text = command.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream payload = new ByteArrayOutputStream(text.length + 5);
        writeVarInt(payload, text.length);
        payload.writeBytes(text);
        player.sendPluginMessage(plugin, CHANNEL, payload.toByteArray());
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value) {
        while ((value & -128) != 0) {
            out.write(value & 127 | 128);
            value >>>= 7;
        }
        out.write(value);
    }

    private String safe(String value) {
        return value == null ? "Por elegir" : value.replace('|', '/');
    }
}
