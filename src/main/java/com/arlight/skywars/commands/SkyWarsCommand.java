package com.arlight.skywars.commands;

import com.arlight.core.api.ArlightCoreAPI;
import com.arlight.skywars.ArlightSkyWarsPlugin;
import com.arlight.skywars.config.SkyWarsMap;
import com.arlight.skywars.loot.LootEntry;
import com.arlight.skywars.loot.LootRarity;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class SkyWarsCommand implements CommandExecutor, TabCompleter {
    private final ArlightSkyWarsPlugin plugin;

    public SkyWarsCommand(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("join")) {
            if (sender instanceof Player player) ArlightCoreAPI.joinQueue(player, "skywars");
            return true;
        }
        if (args[0].equalsIgnoreCase("leave")) {
            if (sender instanceof Player player) plugin.getGame().leave(player, false);
            return true;
        }
        if (args[0].equalsIgnoreCase("status")) {
            sender.sendMessage(ChatColor.AQUA + "SkyWars: " + ChatColor.WHITE + plugin.getGame().getState()
                    + ChatColor.GRAY + " | jugadores " + plugin.getGame().getPlayerCount() + "/" + plugin.getGame().getMaxPlayers()
                    + " | spawns " + plugin.getArenaConfig().getSpawns().size()
                    + " | cofres " + plugin.getArenaConfig().getChests().size()
                    + " | loot " + plugin.getLootManager().getEntries().size());
            return true;
        }
        if (args[0].equalsIgnoreCase("stats") && sender instanceof Player player) {
            sender.sendMessage(ChatColor.GOLD + "Tus estadísticas de combate SkyWars"
                    + ChatColor.GRAY + " | eliminaciones " + ChatColor.GREEN + plugin.getStats().kills(player.getUniqueId())
                    + ChatColor.GRAY + " | muertes " + ChatColor.RED + plugin.getStats().deaths(player.getUniqueId()));
            sender.sendMessage(ChatColor.GRAY + "Las partidas, victorias, derrotas, abandonos y rachas están en tu perfil del Core.");
            return true;
        }
        if (!sender.hasPermission("arlightskywars.admin")) {
            sender.sendMessage(ChatColor.RED + "No tienes permiso.");
            return true;
        }
        if (args[0].equalsIgnoreCase("start")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.RED + "El inicio de prueba debe ejecutarse dentro del juego.");
                return true;
            }
            if (plugin.getGame().forceStart(player)) {
                sender.sendMessage(ChatColor.GREEN + "SkyWars iniciado en modo de prueba individual.");
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            plugin.getConfig().options().copyDefaults(true);
            plugin.saveConfig();
            plugin.getLootManager().reload();
            plugin.getGame().refreshReadyState();
            sender.sendMessage(ChatColor.GREEN + "Configuración de SkyWars recargada.");
            return true;
        }
        if (args[0].equalsIgnoreCase("reset")) {
            if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
                sender.sendMessage(ChatColor.RED + "Confirma la reconstrucción con /sw reset confirm");
                return true;
            }
            plugin.getGame().forceReset();
            sender.sendMessage(ChatColor.GREEN + "Partida detenida, jugadores devueltos y arena restaurada.");
            return true;
        }
        if (args[0].equalsIgnoreCase("arena")) return arena(sender, args);
        if (args[0].equalsIgnoreCase("loot")) return loot(sender, args);
        help(sender);
        return true;
    }

    private boolean arena(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Este comando debe ejecutarse en el juego.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(ChatColor.YELLOW + "/sw arena <create|select|list|setworld|settemplate|snapshot|enable|setspectator|addspawn|addchest|info>");
            return true;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length < 3) sender.sendMessage(ChatColor.RED + "Uso: /sw arena create <id>");
                else sender.sendMessage(plugin.getArenaConfig().createMap(args[2], player.getWorld())
                        ? ChatColor.GREEN + "Mapa creado y seleccionado: " + args[2]
                        : ChatColor.RED + "Ya existe un mapa con ese ID.");
            }
            case "select" -> {
                if (args.length < 3) sender.sendMessage(ChatColor.RED + "Uso: /sw arena select <id>");
                else sender.sendMessage(plugin.getArenaConfig().selectEditingMap(args[2])
                        ? ChatColor.GREEN + "Ahora editas el mapa " + args[2] : ChatColor.RED + "Ese mapa no existe.");
            }
            case "list" -> sender.sendMessage(ChatColor.GOLD + "Mapas: " + plugin.getArenaConfig().getMaps().stream()
                    .map(map -> map.id() + (map.isReady() ? "§a✔" : "§c✘")).toList());
            case "setworld" -> {
                plugin.getArenaConfig().setWorld(plugin.getArenaConfig().getEditingMapId(), player.getWorld());
                sender.sendMessage(ChatColor.GREEN + "Mundo del mapa establecido en " + player.getWorld().getName());
            }
            case "settemplate" -> {
                if (args.length < 3) sender.sendMessage(ChatColor.RED + "Uso: /sw arena settemplate <mundo|none>");
                else { plugin.getArenaConfig().setTemplateWorld(plugin.getArenaConfig().getEditingMapId(), args[2].equalsIgnoreCase("none") ? "" : args[2]); sender.sendMessage(ChatColor.GREEN + "Mundo plantilla guardado."); }
            }
            case "snapshot" -> {
                SkyWarsMap map = plugin.getArenaConfig().getEditingMap();
                if (map == null) {
                    sender.sendMessage(ChatColor.RED + "No hay un mapa seleccionado.");
                    return true;
                }
                sender.sendMessage(ChatColor.AQUA + "Creando una copia limpia interna de " + map.id() + "...");
                plugin.getArenaResetManager().recreateInternalTemplate(map, success ->
                        sender.sendMessage(success
                                ? ChatColor.GREEN + "Plantilla limpia creada. La arena se regenerará completamente al terminar cada partida."
                                : ChatColor.RED + "No se pudo crear la plantilla. Asegúrate de que la arena esté vacía."));
            }
            case "enable" -> {
                if (args.length < 3) sender.sendMessage(ChatColor.RED + "Uso: /sw arena enable <true|false>");
                else { plugin.getArenaConfig().setEnabled(plugin.getArenaConfig().getEditingMapId(), Boolean.parseBoolean(args[2])); plugin.getGame().refreshReadyState(); sender.sendMessage(ChatColor.GREEN + "Estado actualizado."); }
            }
            case "setspectator" -> {
                plugin.getArenaConfig().setSpectatorSpawn(player.getLocation());
                sender.sendMessage(ChatColor.GREEN + "Spawn de espectadores establecido.");
            }
            case "addspawn" -> {
                int count = plugin.getArenaConfig().addSpawn(player.getLocation());
                plugin.getGame().refreshReadyState();
                sender.sendMessage(ChatColor.GREEN + "Spawn añadido. Total: " + count);
            }
            case "addchest" -> {
                if (!(player.getTargetBlockExact(6) != null
                        && player.getTargetBlockExact(6).getState() instanceof Container)) {
                    sender.sendMessage(ChatColor.RED + "Mira directamente un cofre, barril u otro contenedor cercano.");
                    return true;
                }
                int count = plugin.getArenaConfig().addChest(player.getTargetBlockExact(6).getLocation());
                sender.sendMessage(ChatColor.GREEN + "Contenedor añadido. Total: " + count);
            }
            case "info" -> {
                SkyWarsMap map = plugin.getArenaConfig().getEditingMap();
                sender.sendMessage(ChatColor.YELLOW + "Mapa: " + plugin.getArenaConfig().getEditingMapId()
                        + " | preparada: " + (map != null && map.isReady())
                        + " | spawns=" + plugin.getArenaConfig().getSpawns().size()
                        + " | cofres=" + plugin.getArenaConfig().getChests().size()
                        + " | plantilla=" + (plugin.getArenaResetManager().hasUsableTemplate(map) ? "lista" : "pendiente"));
            }
            default -> sender.sendMessage(ChatColor.RED + "Subcomando de arena desconocido.");
        }
        return true;
    }

    private boolean loot(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.YELLOW + "/sw loot <add|list|remove|clear|testfill>");
            return true;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "add" -> {
                if (!(sender instanceof Player player) || args.length < 3) {
                    sender.sendMessage(ChatColor.RED + "Uso: /sw loot add <rareza> [peso] [mínimo] [máximo]");
                    return true;
                }
                ItemStack held = player.getInventory().getItemInMainHand();
                if (held.getType() == Material.AIR) {
                    sender.sendMessage(ChatColor.RED + "Debes sostener el objeto que quieres guardar.");
                    return true;
                }
                try {
                    LootRarity rarity = LootRarity.parse(args[2]);
                    int weight = parse(args, 3, 1);
                    int min = parse(args, 4, 1);
                    int max = parse(args, 5, min);
                    LootEntry entry = plugin.getLootManager().add(held, rarity, weight, min, max);
                    sender.sendMessage(rarity.color() + "Loot añadido: " + entry.id() + ChatColor.GRAY
                            + " (" + rarity + ", peso=" + weight + ", cantidad=" + min + "-" + max + ")");
                } catch (IllegalArgumentException error) {
                    sender.sendMessage(ChatColor.RED + "Rareza o número inválido. Rarezas: " + Arrays.toString(LootRarity.values()));
                }
            }
            case "list" -> {
                sender.sendMessage(ChatColor.GOLD + "Loot configurado:");
                for (LootEntry entry : plugin.getLootManager().getEntries()) {
                    String name = entry.item().hasItemMeta() && entry.item().getItemMeta().hasDisplayName()
                            ? entry.item().getItemMeta().getDisplayName() : entry.item().getType().getKey().toString();
                    sender.sendMessage(entry.rarity().color() + entry.id() + ChatColor.GRAY + " | " + name
                            + " | peso " + entry.weight() + " | " + entry.minAmount() + "-" + entry.maxAmount());
                }
            }
            case "remove" -> {
                if (args.length < 3) sender.sendMessage(ChatColor.RED + "Uso: /sw loot remove <id>");
                else sender.sendMessage(plugin.getLootManager().remove(args[2])
                        ? ChatColor.GREEN + "Loot eliminado." : ChatColor.RED + "No existe ese ID.");
            }
            case "clear" -> {
                if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
                    sender.sendMessage(ChatColor.RED + "Confirma con /sw loot clear confirm");
                } else {
                    plugin.getLootManager().clear();
                    sender.sendMessage(ChatColor.GREEN + "Lista de loot vaciada.");
                }
            }
            case "testfill" -> {
                if (!(sender instanceof Player player) || player.getTargetBlockExact(6) == null
                        || !(player.getTargetBlockExact(6).getState() instanceof Container container)) {
                    sender.sendMessage(ChatColor.RED + "Mira un contenedor cercano.");
                } else {
                    plugin.getLootManager().fill(container.getInventory(),
                            plugin.getConfig().getInt("game.chests-per-container-min", 3),
                            plugin.getConfig().getInt("game.chests-per-container-max", 6));
                    sender.sendMessage(ChatColor.GREEN + "Contenedor rellenado para la prueba.");
                }
            }
            default -> sender.sendMessage(ChatColor.RED + "Subcomando de loot desconocido.");
        }
        return true;
    }

    private int parse(String[] args, int index, int fallback) {
        return args.length > index ? Integer.parseInt(args[index]) : fallback;
    }

    private void help(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "ArlightSkyWars 1.6.3");
        sender.sendMessage(ChatColor.YELLOW + "/sw join, /sw leave, /sw status, /sw stats");
        if (sender.hasPermission("arlightskywars.admin")) {
            sender.sendMessage(ChatColor.YELLOW + "/sw arena create|select|list|setworld|settemplate|snapshot|enable|setspectator|addspawn|addchest|info");
            sender.sendMessage(ChatColor.YELLOW + "/sw loot add <rareza> [peso] [min] [max]");
            sender.sendMessage(ChatColor.YELLOW + "/sw loot list|remove <id>|clear confirm|testfill");
            sender.sendMessage(ChatColor.YELLOW + "/sw start - inicia una prueba individual sin victoria automática");
            sender.sendMessage(ChatColor.YELLOW + "/sw reset confirm - detiene y regenera la arena");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) options.addAll(List.of("join", "leave", "status", "stats", "arena", "loot", "start", "reload", "reset"));
        else if (args.length == 2 && args[0].equalsIgnoreCase("reset")) options.add("confirm");
        else if (args.length == 2 && args[0].equalsIgnoreCase("arena")) options.addAll(List.of("create", "select", "list", "setworld", "settemplate", "snapshot", "enable", "setspectator", "addspawn", "addchest", "info"));
        else if (args.length == 3 && args[0].equalsIgnoreCase("arena") && args[1].equalsIgnoreCase("select")) options.addAll(plugin.getArenaConfig().getMaps().stream().map(map -> map.id()).toList());
        else if (args.length == 2 && args[0].equalsIgnoreCase("loot")) options.addAll(List.of("add", "list", "remove", "clear", "testfill"));
        else if (args.length == 3 && args[0].equalsIgnoreCase("loot") && args[1].equalsIgnoreCase("add")) {
            for (LootRarity rarity : LootRarity.values()) options.add(rarity.name());
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
