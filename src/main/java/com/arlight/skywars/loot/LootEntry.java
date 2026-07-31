package com.arlight.skywars.loot;

import org.bukkit.inventory.ItemStack;

public record LootEntry(String id, LootRarity rarity, int weight, int minAmount,
                        int maxAmount, ItemStack item) {
}
