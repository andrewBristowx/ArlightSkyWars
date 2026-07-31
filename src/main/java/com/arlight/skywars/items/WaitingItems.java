package com.arlight.skywars.items;

import org.bukkit.ChatColor;
import com.arlight.skywars.util.MinigameIcons;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class WaitingItems {
    private final NamespacedKey actionKey;

    public WaitingItems(JavaPlugin plugin) {
        actionKey = new NamespacedKey(plugin, "waiting_action");
    }

    public void give(Player player) {
        clear(player);
        player.getInventory().setItem(0, item(Material.BOOK,
                MinigameIcons.INFO + ChatColor.AQUA + "Cómo jugar SkyWars",
                List.of(ChatColor.GRAY + "Reglas, loot y objetivo de la partida.", "", ChatColor.YELLOW + "Click derecho para abrir."), "help"));
        player.getInventory().setItem(8, item(Material.RED_BED,
                MinigameIcons.WARNING + ChatColor.RED + "Salir de SkyWars",
                List.of(ChatColor.GRAY + "Abandona la sala de espera", ChatColor.GRAY + "y recupera tus objetos del Core.", "", ChatColor.YELLOW + "Click derecho para salir."), "leave"));
        player.getInventory().setHeldItemSlot(0);
    }

    public void clear(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        player.setFireTicks(0);
        player.setFallDistance(0);
    }

    public String action(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
    }

    public boolean isWaitingItem(ItemStack item) {
        return action(item) != null;
    }

    private ItemStack item(Material material, String name, List<String> lore, String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }
}
