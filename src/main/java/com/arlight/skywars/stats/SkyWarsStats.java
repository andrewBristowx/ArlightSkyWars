package com.arlight.skywars.stats;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/** Contadores exclusivos de SkyWars que todavía no forman parte de la API global del Core. */
public final class SkyWarsStats {
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    public SkyWarsStats(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public void addKill(UUID uuid) { add(uuid, "kills"); }
    public void addDeath(UUID uuid) { add(uuid, "deaths"); }
    public int kills(UUID uuid) { return data.getInt(uuid + ".kills"); }
    public int deaths(UUID uuid) { return data.getInt(uuid + ".deaths"); }

    private void add(UUID uuid, String field) {
        String path = uuid + "." + field;
        data.set(path, data.getInt(path) + 1);
        try { data.save(file); }
        catch (IOException error) { plugin.getLogger().warning("No se pudieron guardar las estadísticas SkyWars: " + error.getMessage()); }
    }
}
