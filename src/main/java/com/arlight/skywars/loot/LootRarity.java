package com.arlight.skywars.loot;

import org.bukkit.ChatColor;

public enum LootRarity {
    COMMON(ChatColor.WHITE),
    UNCOMMON(ChatColor.GREEN),
    RARE(ChatColor.AQUA),
    EPIC(ChatColor.LIGHT_PURPLE),
    ULTRA_RARE(ChatColor.GOLD);

    private final ChatColor color;

    LootRarity(ChatColor color) {
        this.color = color;
    }

    public ChatColor color() {
        return color;
    }

    public static LootRarity parse(String text) {
        return valueOf(text.trim().toUpperCase().replace('-', '_'));
    }
}
