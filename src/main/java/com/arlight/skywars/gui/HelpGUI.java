package com.arlight.skywars.gui;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import com.arlight.skywars.util.MinigameIcons;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class HelpGUI {
    public static final String TITLE = ChatColor.DARK_AQUA + "Cómo jugar SkyWars";

    private HelpGUI() {
    }

    public static void open(Player player) {
        Inventory menu = Bukkit.createInventory(null, 27, TITLE);
        menu.setItem(10, item(Material.ENDER_EYE, MinigameIcons.TROPHY + ChatColor.GOLD + "Objetivo",
                ChatColor.GRAY + "Sé el último jugador con vida.",
                ChatColor.GRAY + "Caer al vacío también te elimina."));
        menu.setItem(12, item(Material.CHEST, MinigameIcons.STAR + ChatColor.YELLOW + "Cofres y rarezas",
                ChatColor.GRAY + "Explora tu isla y abre cofres.",
                ChatColor.WHITE + "Común " + ChatColor.GRAY + "→ " + ChatColor.GOLD + "Ultra raro"));
        menu.setItem(14, item(Material.BOW, MinigameIcons.SWORDS + ChatColor.AQUA + "Combate",
                ChatColor.GRAY + "Construye puentes y combate.",
                ChatColor.GRAY + "Las jaulas se abren al llegar a cero."));
        menu.setItem(16, item(Material.RED_BED, MinigameIcons.WARNING + ChatColor.RED + "Abandonar",
                ChatColor.GRAY + "Usa la cama roja para salir.",
                ChatColor.GRAY + "Tus objetos del Core serán restaurados."));
        menu.setItem(22, item(Material.BARRIER, MinigameIcons.CROSS + ChatColor.RED + "Cerrar",
                ChatColor.GRAY + "Click para cerrar este menú."));
        player.openInventory(menu);
    }

    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(List.of(lore));
        item.setItemMeta(meta);
        return item;
    }
}
