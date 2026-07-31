package com.arlight.skywars.config;

import org.bukkit.Location;

import java.util.List;

public record SkyWarsMap(String id, boolean enabled, String worldName, String templateWorld,
                         Location spectatorSpawn, List<Location> spawns, List<Location> chests) {
    public boolean isReady() {
        return enabled && worldName != null && !worldName.isBlank() && spawns.size() >= 2;
    }
}
