package com.arlight.skywars.loot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class LootManager {
    private final JavaPlugin plugin;
    private final Random random = new Random();
    private final List<LootEntry> entries = new ArrayList<>();
    private final Map<LootRarity, Integer> rarityWeights = new EnumMap<>(LootRarity.class);

    public LootManager(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        entries.clear();
        rarityWeights.clear();
        FileConfiguration config = plugin.getConfig();
        for (LootRarity rarity : LootRarity.values()) {
            rarityWeights.put(rarity, Math.max(0, config.getInt("loot.rarity-weights." + rarity.name(), 1)));
        }
        for (Map<?, ?> map : config.getMapList("loot.entries")) {
            try {
                String id = String.valueOf(map.get("id"));
                // Migra configuraciones de 1.2.1: los defaults ahora se generan
                // en memoria y no se vuelven a guardar como Base64 en el YAML.
                if (id.startsWith("default_")) continue;
                LootRarity rarity = LootRarity.parse(String.valueOf(map.get("rarity")));
                int weight = integer(map.get("weight"), 1);
                int min = integer(map.get("min"), 1);
                int max = integer(map.get("max"), min);
                byte[] bytes = Base64.getDecoder().decode(String.valueOf(map.get("item")));
                ItemStack item = ItemStack.deserializeBytes(bytes);
                entries.add(new LootEntry(id, rarity, Math.max(1, weight), Math.max(1, min), Math.max(min, max), item));
            } catch (Exception error) {
                plugin.getLogger().warning("Entrada de loot inválida: " + error.getMessage());
            }
        }
        if (config.getBoolean("loot.include-defaults", true)) {
            createDefaultLoot();
        }
    }

    public LootEntry add(ItemStack source, LootRarity rarity, int weight, int min, int max) {
        ItemStack stored = source.clone();
        stored.setAmount(1);
        LootEntry entry = new LootEntry(UUID.randomUUID().toString().substring(0, 8), rarity,
                Math.max(1, weight), Math.max(1, min), Math.max(min, max), stored);
        entries.add(entry);
        save();
        return entry;
    }

    public boolean remove(String id) {
        if (id.toLowerCase().startsWith("default_")) return false;
        boolean changed = entries.removeIf(entry -> entry.id().equalsIgnoreCase(id));
        if (changed) save();
        return changed;
    }

    public void clear() {
        // Vacía solamente los objetos personalizados. Los predeterminados se
        // controlan globalmente con loot.include-defaults.
        entries.removeIf(entry -> !entry.id().startsWith("default_"));
        save();
    }

    public List<LootEntry> getEntries() {
        return List.copyOf(entries);
    }

    public void fillAll(List<Location> chestLocations, int minItems, int maxItems) {
        for (Location location : chestLocations) {
            if (!location.getChunk().isLoaded()) location.getChunk().load();
            if (location.getBlock().getState() instanceof Container container) {
                fill(container.getInventory(), minItems, maxItems);
            } else {
                plugin.getLogger().warning("Ya no existe un contenedor de SkyWars en " + format(location));
            }
        }
    }

    public void fill(Inventory inventory, int minItems, int maxItems) {
        inventory.clear();
        if (entries.isEmpty()) return;
        int target = minItems + random.nextInt(Math.max(1, maxItems - minItems + 1));
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) slots.add(slot);
        Collections.shuffle(slots, random);
        for (int index = 0; index < Math.min(target, slots.size()); index++) {
            LootEntry entry = chooseEntry();
            if (entry == null) break;
            ItemStack item = entry.item().clone();
            int amount = entry.minAmount() + random.nextInt(entry.maxAmount() - entry.minAmount() + 1);
            item.setAmount(Math.min(amount, item.getMaxStackSize()));
            inventory.setItem(slots.get(index), item);
        }
    }

    private LootEntry chooseEntry() {
        List<LootEntry> available = entries.stream().filter(entry -> rarityWeights.getOrDefault(entry.rarity(), 0) > 0).toList();
        int total = available.stream().mapToInt(entry -> rarityWeights.get(entry.rarity()) * entry.weight()).sum();
        if (total <= 0) return null;
        int roll = random.nextInt(total);
        for (LootEntry entry : available) {
            roll -= rarityWeights.get(entry.rarity()) * entry.weight();
            if (roll < 0) return entry;
        }
        return available.get(available.size() - 1);
    }

    /**
     * Botín vanilla equilibrado generado en memoria. Convive con todas las
     * entradas personalizadas guardadas en loot.entries.
     */
    private void createDefaultLoot() {
        // Bloques y comida común.
        addDefault(Material.COBBLESTONE, LootRarity.COMMON, 10, 12, 32);
        addDefault(Material.OAK_PLANKS, LootRarity.COMMON, 10, 12, 32);
        addDefault(Material.STONE_BRICKS, LootRarity.COMMON, 8, 8, 24);
        addDefault(Material.BREAD, LootRarity.COMMON, 8, 2, 5);
        addDefault(Material.COOKED_BEEF, LootRarity.COMMON, 7, 2, 5);
        addDefault(Material.APPLE, LootRarity.COMMON, 6, 1, 4);
        addDefault(Material.STONE_SWORD, LootRarity.COMMON, 5, 1, 1);
        addDefault(Material.STONE_PICKAXE, LootRarity.COMMON, 4, 1, 1);
        addDefault(Material.LEATHER_HELMET, LootRarity.COMMON, 3, 1, 1);
        addDefault(Material.LEATHER_CHESTPLATE, LootRarity.COMMON, 3, 1, 1);
        addDefault(Material.LEATHER_LEGGINGS, LootRarity.COMMON, 3, 1, 1);
        addDefault(Material.LEATHER_BOOTS, LootRarity.COMMON, 3, 1, 1);

        // Equipo intermedio y utilidades.
        addDefault(Material.IRON_SWORD, LootRarity.UNCOMMON, 6, 1, 1);
        addDefault(Material.IRON_PICKAXE, LootRarity.UNCOMMON, 4, 1, 1);
        addDefault(Material.BOW, LootRarity.UNCOMMON, 5, 1, 1);
        addDefault(Material.ARROW, LootRarity.UNCOMMON, 8, 4, 12);
        addDefault(Material.SHIELD, LootRarity.UNCOMMON, 4, 1, 1);
        addDefault(Material.CHAINMAIL_HELMET, LootRarity.UNCOMMON, 4, 1, 1);
        addDefault(Material.CHAINMAIL_CHESTPLATE, LootRarity.UNCOMMON, 4, 1, 1);
        addDefault(Material.CHAINMAIL_LEGGINGS, LootRarity.UNCOMMON, 4, 1, 1);
        addDefault(Material.CHAINMAIL_BOOTS, LootRarity.UNCOMMON, 4, 1, 1);
        addDefault(Material.SNOWBALL, LootRarity.UNCOMMON, 7, 4, 12);
        addDefault(Material.EGG, LootRarity.UNCOMMON, 6, 4, 10);

        // Objetos raros.
        addDefault(Material.DIAMOND_SWORD, LootRarity.RARE, 3, 1, 1);
        addDefault(Material.IRON_HELMET, LootRarity.RARE, 5, 1, 1);
        addDefault(Material.IRON_CHESTPLATE, LootRarity.RARE, 4, 1, 1);
        addDefault(Material.IRON_LEGGINGS, LootRarity.RARE, 4, 1, 1);
        addDefault(Material.IRON_BOOTS, LootRarity.RARE, 5, 1, 1);
        addDefault(Material.GOLDEN_APPLE, LootRarity.RARE, 3, 1, 2);
        addDefault(Material.ENDER_PEARL, LootRarity.RARE, 3, 1, 2);
        addDefault(Material.WATER_BUCKET, LootRarity.RARE, 3, 1, 1);
        addDefault(Material.LAVA_BUCKET, LootRarity.RARE, 2, 1, 1);
        addDefault(Material.COBWEB, LootRarity.RARE, 3, 1, 3);

        // Equipo final poco frecuente.
        addDefault(Material.DIAMOND_HELMET, LootRarity.EPIC, 2, 1, 1);
        addDefault(Material.DIAMOND_CHESTPLATE, LootRarity.EPIC, 1, 1, 1);
        addDefault(Material.DIAMOND_LEGGINGS, LootRarity.EPIC, 1, 1, 1);
        addDefault(Material.DIAMOND_BOOTS, LootRarity.EPIC, 2, 1, 1);
        addDefault(Material.CROSSBOW, LootRarity.EPIC, 2, 1, 1);
        addDefault(Material.ENDER_PEARL, LootRarity.EPIC, 3, 2, 4);
        addDefault(Material.TNT, LootRarity.EPIC, 2, 1, 3);

        // Premios excepcionales. Los objetos de mods pueden agregarse a esta
        // misma rareza sosteniéndolos y usando /sw loot add ULTRA_RARE.
        addDefault(Material.NETHERITE_SWORD, LootRarity.ULTRA_RARE, 1, 1, 1);
        addDefault(Material.ENCHANTED_GOLDEN_APPLE, LootRarity.ULTRA_RARE, 1, 1, 1);
        addDefault(Material.TOTEM_OF_UNDYING, LootRarity.ULTRA_RARE, 1, 1, 1);
    }

    private void addDefault(Material material, LootRarity rarity, int weight, int min, int max) {
        entries.add(new LootEntry("default_" + material.name().toLowerCase(), rarity, weight, min, max,
                new ItemStack(material)));
    }

    private void save() {
        List<Map<String, Object>> serialized = new ArrayList<>();
        for (LootEntry entry : entries) {
            if (entry.id().startsWith("default_")) continue;
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", entry.id());
            map.put("rarity", entry.rarity().name());
            map.put("weight", entry.weight());
            map.put("min", entry.minAmount());
            map.put("max", entry.maxAmount());
            map.put("item", Base64.getEncoder().encodeToString(entry.item().serializeAsBytes()));
            serialized.add(map);
        }
        plugin.getConfig().set("loot.entries", serialized);
        plugin.saveConfig();
    }

    private int integer(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private String format(Location location) {
        return location.getWorld().getName() + " " + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
    }
}
