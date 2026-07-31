package com.arlight.skywars.config;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class ArenaConfig {
    private final JavaPlugin plugin;

    public ArenaConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        migrateLegacyArena();
    }

    public SkyWarsMap selectForMatch() {
        List<SkyWarsMap> ready = getMaps().stream().filter(SkyWarsMap::isReady).toList();
        if (ready.isEmpty()) return null;
        if (plugin.getConfig().getBoolean("maps.random-selection.enabled", false)) {
            return ready.get(ThreadLocalRandom.current().nextInt(ready.size()));
        }
        String preferred = plugin.getConfig().getString("maps.default-map", "principal");
        return ready.stream().filter(map -> map.id().equalsIgnoreCase(preferred)).findFirst().orElse(ready.getFirst());
    }

    public List<SkyWarsMap> getMaps() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("maps.available");
        if (section == null) return List.of();
        List<SkyWarsMap> result = new ArrayList<>();
        for (String id : section.getKeys(false)) result.add(readMap(id));
        return result;
    }

    public SkyWarsMap getEditingMap() {
        return readMap(plugin.getConfig().getString("maps.editing-map", "principal"));
    }

    public SkyWarsMap getMap(String id) { return readMap(id); }
    public String getEditingMapId() { return plugin.getConfig().getString("maps.editing-map", "principal"); }

    public boolean createMap(String id, World world) {
        String path = mapPath(id);
        if (plugin.getConfig().isConfigurationSection(path)) return false;
        plugin.getConfig().set(path + ".enabled", true);
        plugin.getConfig().set(path + ".world", world.getName());
        plugin.getConfig().set(path + ".template-world", "");
        plugin.getConfig().set(path + ".spawns", new ArrayList<>());
        plugin.getConfig().set(path + ".chests", new ArrayList<>());
        plugin.getConfig().set("maps.editing-map", id);
        plugin.saveConfig();
        return true;
    }

    public boolean selectEditingMap(String id) {
        if (!plugin.getConfig().isConfigurationSection(mapPath(id))) return false;
        plugin.getConfig().set("maps.editing-map", id);
        plugin.saveConfig();
        return true;
    }

    public void setEnabled(String id, boolean enabled) { setAndSave(mapPath(id) + ".enabled", enabled); }
    public void setWorld(String id, World world) { setAndSave(mapPath(id) + ".world", world.getName()); }
    public void setTemplateWorld(String id, String world) { setAndSave(mapPath(id) + ".template-world", world == null ? "" : world); }
    public void setSpectatorSpawn(Location location) { writeLocation(mapPath(getEditingMapId()) + ".spectator-spawn", location); }

    public int addSpawn(Location location) {
        String path = mapPath(getEditingMapId()) + ".spawns";
        List<Location> locations = readLocations(path);
        locations.add(location.clone());
        writeLocations(path, locations);
        return locations.size();
    }

    public int addChest(Location location) {
        String path = mapPath(getEditingMapId()) + ".chests";
        List<Location> locations = readLocations(path);
        Location block = new Location(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
        boolean exists = locations.stream().anyMatch(existing -> existing.getWorld().equals(block.getWorld())
                && existing.getBlockX() == block.getBlockX() && existing.getBlockY() == block.getBlockY()
                && existing.getBlockZ() == block.getBlockZ());
        if (!exists) locations.add(block);
        writeLocations(path, locations);
        return locations.size();
    }

    public boolean isReady() { return getMaps().stream().anyMatch(SkyWarsMap::isReady); }
    public List<Location> getSpawns() { SkyWarsMap map = getEditingMap(); return map == null ? List.of() : map.spawns(); }
    public List<Location> getChests() { SkyWarsMap map = getEditingMap(); return map == null ? List.of() : map.chests(); }
    public Location getSpectatorSpawn() { SkyWarsMap map = getEditingMap(); return map == null ? null : map.spectatorSpawn(); }
    public Location getWaitingLobby() { return readLocation(plugin.getConfig().getConfigurationSection("arena.waiting-lobby")); }

    private SkyWarsMap readMap(String id) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection(mapPath(id));
        if (section == null) return null;
        String worldName = section.getString("world", "");
        return new SkyWarsMap(id, section.getBoolean("enabled", true), worldName,
                section.getString("template-world", ""), readLocation(section.getConfigurationSection("spectator-spawn")),
                readLocations(mapPath(id) + ".spawns"), readLocations(mapPath(id) + ".chests"));
    }

    private void migrateLegacyArena() {
        List<Map<?, ?>> oldSpawns = plugin.getConfig().getMapList("arena.spawns");
        List<Map<?, ?>> oldChests = plugin.getConfig().getMapList("arena.chests");
        if (oldSpawns.isEmpty() || !plugin.getConfig().getMapList("maps.available.principal.spawns").isEmpty()) return;
        String world = oldSpawns.isEmpty() ? "skywars_arena" : String.valueOf(oldSpawns.getFirst().get("world"));
        plugin.getConfig().set("maps.available.principal.enabled", true);
        plugin.getConfig().set("maps.available.principal.world", world);
        plugin.getConfig().set("maps.available.principal.template-world", "");
        plugin.getConfig().set("maps.available.principal.spectator-spawn", plugin.getConfig().get("arena.spectator-spawn"));
        plugin.getConfig().set("maps.available.principal.spawns", oldSpawns);
        plugin.getConfig().set("maps.available.principal.chests", oldChests);
        plugin.saveConfig();
    }

    private String mapPath(String id) { return "maps.available." + id.toLowerCase().replaceAll("[^a-z0-9_-]", "_"); }
    private void setAndSave(String path, Object value) { plugin.getConfig().set(path, value); plugin.saveConfig(); }

    private List<Location> readLocations(String path) {
        List<Location> result = new ArrayList<>();
        for (Object raw : plugin.getConfig().getMapList(path)) {
            if (!(raw instanceof Map<?, ?> map)) continue;
            World world = Bukkit.getWorld(String.valueOf(map.get("world")));
            if (world == null) continue;
            result.add(new Location(world, number(map.get("x")), number(map.get("y")), number(map.get("z")),
                    (float) number(map.get("yaw")), (float) number(map.get("pitch"))));
        }
        return result;
    }

    private void writeLocations(String path, List<Location> locations) {
        List<Map<String, Object>> serialized = new ArrayList<>();
        for (Location location : locations) serialized.add(asMap(location));
        setAndSave(path, serialized);
    }
    private void writeLocation(String path, Location location) { setAndSave(path, asMap(location)); }
    private Map<String, Object> asMap(Location location) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("world", location.getWorld().getName()); map.put("x", location.getX()); map.put("y", location.getY()); map.put("z", location.getZ());
        map.put("yaw", location.getYaw()); map.put("pitch", location.getPitch()); return map;
    }
    private Location readLocation(ConfigurationSection section) {
        if (section == null || section.getString("world") == null) return null;
        World world = Bukkit.getWorld(section.getString("world")); if (world == null) return null;
        return new Location(world, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
    }
    private double number(Object value) { return value instanceof Number number ? number.doubleValue() : 0.0; }
}
