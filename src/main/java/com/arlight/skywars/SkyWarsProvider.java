package com.arlight.skywars;

import com.arlight.core.api.MinigameProvider;
import com.arlight.core.api.MinigameStatus;
import com.arlight.skywars.game.GameState;
import org.bukkit.ChatColor;
import com.arlight.skywars.util.MinigameIcons;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class SkyWarsProvider implements MinigameProvider {
    private final ArlightSkyWarsPlugin plugin;

    public SkyWarsProvider(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override public String getId() { return "skywars"; }
    @Override public String getCategory() { return "skywars"; }
    @Override public String getDisplayName() {
        return MinigameIcons.SWORDS + ChatColor.AQUA + "SkyWars";
    }

    @Override
    public ItemStack getIcon() {
        ItemStack icon = new ItemStack(Material.BOW);
        ItemMeta meta = icon.getItemMeta();
        meta.setDisplayName(MinigameIcons.SWORDS + ChatColor.AQUA + "SkyWars");
        meta.setLore(List.of(ChatColor.GRAY + "Combate en islas flotantes",
                MinigameIcons.PLAYERS + ChatColor.YELLOW + "Click para unirte"));
        icon.setItemMeta(meta);
        return icon;
    }

    @Override
    public MinigameStatus getStatus() {
        return switch (plugin.getGame().getState()) {
            case WAITING -> MinigameStatus.WAITING;
            case COUNTDOWN -> MinigameStatus.WAITING;
            case CAGED -> MinigameStatus.IN_PROGRESS;
            case PLAYING -> MinigameStatus.IN_PROGRESS;
            case ENDING -> MinigameStatus.RESTARTING;
            case DISABLED -> MinigameStatus.DISABLED;
        };
    }

    @Override
    public void join(Player player) {
        if (!plugin.getGame().join(player)) {
            throw new IllegalStateException("La arena rechazó el ingreso del jugador");
        }
    }
    @Override public void leave(Player player) { plugin.getGame().leave(player, false); }
    @Override public void handleDisconnect(Player player) { plugin.getGame().leave(player, true); }
    @Override public void cleanupAfterRecovery(Player player) { player.setGameMode(org.bukkit.GameMode.SURVIVAL); }
    @Override public boolean isPlaying(Player player) { return plugin.getGame().isParticipant(player); }
    @Override public int getCurrentPlayers() { return plugin.getGame().getPlayerCount(); }
    @Override public int getMaxPlayers() { return plugin.getGame().getMaxPlayers(); }
}
