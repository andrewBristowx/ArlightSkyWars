package com.arlight.skywars.util;

import com.arlight.skywars.ArlightSkyWarsPlugin;
import com.arlight.skywars.game.GameState;
import com.arlight.core.api.ArlightCoreAPI;
import com.arlight.core.network.VisualScoreboardNetwork;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Scoreboard aislado de la partida; al salir devuelve el tablero que tenía el jugador. */
public final class SkyWarsScoreboard {
    private final ArlightSkyWarsPlugin plugin;
    private final Map<UUID, Scoreboard> previous = new HashMap<>();
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private BukkitTask task;

    public SkyWarsScoreboard(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 0L, 10L);
    }

    public void show(Player player) {
        if (!plugin.getConfig().getBoolean("scoreboard.enabled", true)) return;
        previous.putIfAbsent(player.getUniqueId(), player.getScoreboard());
        boards.computeIfAbsent(player.getUniqueId(), ignored -> newBoard());
        refresh(player);
    }

    public void hide(Player player) {
        Scoreboard old = previous.remove(player.getUniqueId());
        boards.remove(player.getUniqueId());
        try {
            ArlightCoreAPI.clearVisualScoreboard(player);
        } catch (Throwable ignored) {
            // ArlightCore es softdepend: el scoreboard vanilla sigue funcionando sin él.
        }
        if (old != null && player.isOnline()) player.setScoreboard(old);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
        for (UUID uuid : List.copyOf(boards.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) hide(player);
        }
        previous.clear();
        boards.clear();
    }

    private Scoreboard newBoard() {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective("arlight_skywars", "dummy",
                MinigameIcons.SWORDS + ChatColor.AQUA + "SKYWARS");
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        return board;
    }

    private void refreshAll() {
        for (UUID uuid : List.copyOf(boards.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !plugin.getGame().isParticipant(player)) {
                boards.remove(uuid);
                previous.remove(uuid);
            } else refresh(player);
        }
    }

    private void refresh(Player player) {
        Scoreboard board = boards.get(player.getUniqueId());
        if (board == null) return;
        Objective objective = board.getObjective("arlight_skywars");
        if (objective == null) return;
        for (String entry : board.getEntries()) board.resetScores(entry);

        GameState state = plugin.getGame().getState();
        String map = plugin.getGame().getActiveMap() == null ? "Por elegir" : plugin.getGame().getActiveMap().id();
        String phase = switch (state) {
            case WAITING -> "Esperando";
            case COUNTDOWN -> "Comienza en " + plugin.getGame().getCountdown() + "s";
            case CAGED -> "Jaulas: " + plugin.getGame().getCountdown() + "s";
            case PLAYING -> "En combate";
            case ENDING -> "Finalizando";
            default -> "Deshabilitado";
        };
        List<String> lines = new ArrayList<>();
        lines.add(ChatColor.DARK_GRAY + "────────────");
        lines.add(MinigameIcons.CLOCK + ChatColor.YELLOW + phase);
        // En la sala todavía no existen eliminaciones ni supervivientes: se muestran solo al comenzar.
        if (state == GameState.PLAYING || state == GameState.ENDING) {
            lines.add(MinigameIcons.PLAYERS + ChatColor.AQUA + "Vivos: " + ChatColor.WHITE + plugin.getGame().getAliveCount());
        }
        lines.add(ChatColor.GRAY + "Jugadores: " + ChatColor.WHITE + plugin.getGame().getPlayerCount());
        lines.add(MinigameIcons.STAR + ChatColor.LIGHT_PURPLE + "Mapa: " + ChatColor.WHITE + map);
        if (state == GameState.PLAYING || state == GameState.ENDING) {
            lines.add(MinigameIcons.SWORDS + ChatColor.RED + "Bajas: " + ChatColor.WHITE
                    + plugin.getStats().kills(player.getUniqueId()));
        }
        lines.add(ChatColor.GOLD + "holy.gg");
        lines.add(ChatColor.DARK_GRAY + "───────────");
        int score = lines.size();
        for (int i = 0; i < lines.size(); i++) {
            String unique = lines.get(i) + ChatColor.values()[i];
            objective.getScore(unique).setScore(score--);
        }
        try {
            if (ArlightCoreAPI.shouldCoverVanillaSidebar(player)) {
                Scoreboard old = previous.get(player.getUniqueId());
                if (old != null && player.getScoreboard() == board) player.setScoreboard(old);
            } else if (player.getScoreboard() != board) {
                player.setScoreboard(board);
            }
        } catch (Throwable ignored) {
            if (player.getScoreboard() != board) player.setScoreboard(board);
        }

        try {
            ArlightCoreAPI.showVisualScoreboard(
                    player,
                    "skywars",
                    "SKYWARS",
                    "holy.gg",
                    -1.0,
                    phase,
                    visualLines(state, phase, map, player)
            );
        } catch (Throwable ignored) {
            // Clientes sin ArlightChatClient y servidores sin Core usan el tablero vanilla.
        }
    }
    private List<VisualScoreboardNetwork.Line> visualLines(GameState state, String phase, String map, Player player) {
        List<VisualScoreboardNetwork.Line> result = new ArrayList<>();
        result.add(ArlightCoreAPI.visualLine("\uE305", "Fase", phase));
        if (state == GameState.PLAYING || state == GameState.ENDING) {
            result.add(ArlightCoreAPI.visualLine("\uE307", "Vivos",
                    Integer.toString(plugin.getGame().getAliveCount())));
        }
        result.add(ArlightCoreAPI.visualLine("", "Jugadores",
                Integer.toString(plugin.getGame().getPlayerCount())));
        result.add(ArlightCoreAPI.visualLine("\uE308", "Mapa", map));
        if (state == GameState.PLAYING || state == GameState.ENDING) {
            result.add(ArlightCoreAPI.visualLine("\uE306", "Bajas",
                    Integer.toString(plugin.getStats().kills(player.getUniqueId()))));
        }
        return result;
    }

}
