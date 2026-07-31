package com.arlight.skywars;

import com.arlight.core.api.ArlightCoreAPI;
import com.arlight.skywars.commands.SkyWarsCommand;
import com.arlight.skywars.config.ArenaConfig;
import com.arlight.skywars.game.SkyWarsGame;
import com.arlight.skywars.listeners.GameListener;
import com.arlight.skywars.items.WaitingItems;
import com.arlight.skywars.loot.LootManager;
import com.arlight.skywars.stats.SkyWarsStats;
import com.arlight.skywars.util.SkyWarsScoreboard;
import com.arlight.skywars.util.SkyWarsWaitingNetwork;
import com.arlight.skywars.util.ArenaResetManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class ArlightSkyWarsPlugin extends JavaPlugin {
    private ArenaConfig arenaConfig;
    private LootManager lootManager;
    private SkyWarsGame game;
    private SkyWarsProvider provider;
    private WaitingItems waitingItems;
    private SkyWarsStats stats;
    private SkyWarsScoreboard scoreboard;
    private SkyWarsWaitingNetwork waitingScreen;
    private ArenaResetManager arenaResetManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();
        arenaConfig = new ArenaConfig(this);
        lootManager = new LootManager(this);
        waitingItems = new WaitingItems(this);
        stats = new SkyWarsStats(this);
        game = new SkyWarsGame(this);
        scoreboard = new SkyWarsScoreboard(this);
        waitingScreen = new SkyWarsWaitingNetwork(this);
        arenaResetManager = new ArenaResetManager(this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, SkyWarsWaitingNetwork.CHANNEL);
        provider = new SkyWarsProvider(this);

        SkyWarsCommand command = new SkyWarsCommand(this);
        PluginCommand skywars = getCommand("skywars");
        if (skywars != null) {
            skywars.setExecutor(command);
            skywars.setTabCompleter(command);
        }
        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        ArlightCoreAPI.registerMinigame(provider);
        getLogger().info("ArlightSkyWars 1.6.3 habilitado con " + lootManager.getEntries().size() + " objetos de loot.");
    }

    @Override
    public void onDisable() {
        if (game != null) game.shutdown();
        if (scoreboard != null) scoreboard.shutdown();
        ArlightCoreAPI.unregisterMinigame("skywars");
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, SkyWarsWaitingNetwork.CHANNEL);
    }

    public ArenaConfig getArenaConfig() { return arenaConfig; }
    public LootManager getLootManager() { return lootManager; }
    public SkyWarsGame getGame() { return game; }
    public WaitingItems getWaitingItems() { return waitingItems; }
    public SkyWarsStats getStats() { return stats; }
    public SkyWarsScoreboard getScoreboard() { return scoreboard; }
    public SkyWarsWaitingNetwork getWaitingScreen() { return waitingScreen; }
    public ArenaResetManager getArenaResetManager() { return arenaResetManager; }
}
