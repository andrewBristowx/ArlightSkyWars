package com.arlight.skywars.game;

import com.arlight.core.api.ArlightCoreAPI;
import com.arlight.core.api.PodiumEntry;
import com.arlight.core.api.PodiumStat;
import com.arlight.core.api.UniversalPodiumResult;
import com.arlight.skywars.ArlightSkyWarsPlugin;
import com.arlight.skywars.config.SkyWarsMap;
import com.arlight.skywars.util.MinigameIcons;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class SkyWarsGame {
    private final ArlightSkyWarsPlugin plugin;
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Set<UUID> fallProtected = new LinkedHashSet<>();
    private final Set<UUID> pendingLobbyReturn = new LinkedHashSet<>();
    private final Set<UUID> originalEntities = new LinkedHashSet<>();
    private final Map<String, BlockState> originalBlocks = new LinkedHashMap<>();
    private final List<UUID> eliminationOrder = new ArrayList<>();
    private final Map<UUID, Integer> killsThisMatch = new LinkedHashMap<>();
    private final Map<UUID, Long> eliminatedAt = new LinkedHashMap<>();
    private final Map<UUID, UniversalPodiumResult> pendingPodiums = new LinkedHashMap<>();
    private long matchStartedAt;
    private GameState state;
    private SkyWarsMap activeMap;
    private BukkitTask countdownTask;
    private BukkitTask matchTimeoutTask;
    private int countdown;
    private boolean testMode;
    private boolean resetting;
    private boolean templatePreparing;

    public SkyWarsGame(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
        state = plugin.getArenaConfig().isReady() ? GameState.WAITING : GameState.DISABLED;
    }

    public boolean join(Player player) {
        if (state != GameState.WAITING && state != GameState.COUNTDOWN) return reject(player, "SkyWars no acepta jugadores ahora mismo.");
        if (participants.size() >= getMaxPlayers()) return reject(player, "La sala está llena.");
        if (!ArlightCoreAPI.beginMinigameSession(player, "skywars")) return reject(player, "Ya estás dentro de otro minijuego.");
        participants.add(player.getUniqueId());
        pendingLobbyReturn.remove(player.getUniqueId());
        prepareWaitingPlayer(player);
        plugin.getScoreboard().show(player);
        refreshWaitingScreens();
        broadcast(MinigameIcons.PLAYERS + ChatColor.AQUA + player.getName()
                + ChatColor.YELLOW + " se unió a SkyWars "
                + ChatColor.GRAY + "(" + participants.size() + "/" + getMaxPlayers() + ")");
        evaluateCountdown();
        return true;
    }

    private boolean reject(Player player, String message) {
        player.sendMessage(MinigameIcons.CROSS + ChatColor.RED + message);
        return false;
    }

    public void leave(Player player, boolean disconnected) {
        UUID uuid = player.getUniqueId();
        if (!participants.remove(uuid)) return;
        boolean wasAlive = alive.remove(uuid);
        fallProtected.remove(uuid);
        plugin.getWaitingScreen().hide(player);
        if (!disconnected) {
            plugin.getWaitingItems().clear(player);
            if (state == GameState.PLAYING || state == GameState.ENDING) {
                if (wasAlive) player.sendMessage(MinigameIcons.WARNING
                        + ChatColor.RED + "Has abandonado la partida.");
                ArlightCoreAPI.endMinigameSession(player);
            } else ArlightCoreAPI.cancelMinigameSession(player);
            returnToLobby(player);
        }
        plugin.getScoreboard().hide(player);
        if (state == GameState.WAITING || state == GameState.COUNTDOWN) refreshWaitingScreens();
        if (state == GameState.COUNTDOWN) evaluateCountdown();
        if (state == GameState.CAGED && participants.size() < requiredPlayers()) { abortCages(); return; }
        if (testMode && participants.isEmpty()) { forceReset(); return; }
        if (state == GameState.PLAYING) checkWinner();
    }

    public void eliminate(Player player, Player killer, String reason) {
        if (state != GameState.PLAYING || !alive.remove(player.getUniqueId())) return;
        fallProtected.remove(player.getUniqueId());
        plugin.getStats().addDeath(player.getUniqueId());
        eliminationOrder.add(player.getUniqueId());
        eliminatedAt.put(player.getUniqueId(), System.currentTimeMillis());
        if (killer != null && !killer.equals(player) && alive.contains(killer.getUniqueId())) {
            plugin.getStats().addKill(killer.getUniqueId());
            killsThisMatch.merge(killer.getUniqueId(), 1, Integer::sum);
        }
        if (!player.isDead()) makeSpectator(player);
        broadcast(MinigameIcons.CROSS + ChatColor.RED + player.getName()
                + ChatColor.GRAY + " fue eliminado" + (reason == null ? "." : " " + reason));
        checkWinner();
    }

    public void makeSpectator(Player player) {
        plugin.getWaitingItems().clear(player);
        player.setGameMode(GameMode.SPECTATOR);
        Location spectator = getSpectatorSpawn();
        if (spectator != null) player.teleport(spectator);
    }

    public void shutdown() {
        cancelTask();
        for (Player player : onlineParticipants()) {
            plugin.getWaitingItems().clear(player);
            plugin.getWaitingScreen().hide(player);
            ArlightCoreAPI.endMinigameSession(player);
            returnToLobby(player);
            plugin.getScoreboard().hide(player);
        }
        resetState();
    }

    public void forceReset() {
        GameState previousState = state;
        List<Player> players = onlineParticipants();
        for (Player player : players) {
            plugin.getWaitingItems().clear(player);
            plugin.getWaitingScreen().hide(player);
            if (previousState == GameState.PLAYING || previousState == GameState.ENDING) {
                ArlightCoreAPI.endMinigameSession(player);
            } else {
                ArlightCoreAPI.cancelMinigameSession(player);
            }
            returnToLobby(player);
            plugin.getScoreboard().hide(player);
        }
        participants.clear();
        alive.clear();
        fallProtected.clear();
        resetArenaAfterMatch();
    }

    /** Inicia una partida administrativa con una sola persona sin declarar ganador automático. */
    public boolean forceStart(Player player) {
        if (player == null || !player.isOnline()) return false;
        if (state != GameState.WAITING && state != GameState.COUNTDOWN) {
            return reject(player, "La partida no puede iniciarse durante " + state + ".");
        }
        if (!isParticipant(player) && !join(player)) return false;
        testMode = true;
        cancelTask();
        state = GameState.WAITING;
        prepareCages();
        player.sendMessage(MinigameIcons.INFO + ChatColor.YELLOW
                + "Modo de prueba activado: no ganarás automáticamente estando solo. Usa /sw reset confirm al terminar.");
        return true;
    }

    private void evaluateCountdown() {
        if (participants.size() < requiredPlayers()) {
            if (countdownTask != null) { cancelTask(); state = GameState.WAITING;
                broadcast(MinigameIcons.WARNING + ChatColor.RED
                        + "Cuenta regresiva cancelada: faltan jugadores."); }
            return;
        }
        if (countdownTask != null) return;
        state = GameState.COUNTDOWN;
        countdown = plugin.getConfig().getInt("game.countdown-seconds", 20);
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (participants.size() < requiredPlayers()) { evaluateCountdown(); return; }
            if (countdown <= 0) { cancelTask(); prepareCages(); return; }
            if (countdown <= 5 || countdown % 10 == 0) {
                broadcast(MinigameIcons.CLOCK + ChatColor.YELLOW + "SkyWars comienza en "
                        + ChatColor.GOLD + countdown + ChatColor.YELLOW + " segundos.");
                onlineParticipants().forEach(player -> player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f));
            }
            countdown--;
        }, 0L, 20L);
    }

    private void prepareCages() {
        if (activeMap == null) activeMap = plugin.getArenaConfig().selectForMatch();
        List<Player> players = onlineParticipants();
        if (activeMap == null || players.size() < requiredPlayers() || activeMap.spawns().size() < players.size()) {
            broadcast(MinigameIcons.CROSS + ChatColor.RED
                    + "Ningún mapa habilitado tiene suficientes spawns; inicio cancelado.");
            cancelAndReturn(players); resetState(); return;
        }

        if (plugin.getArenaResetManager().isEnabled()
                && !plugin.getArenaResetManager().hasUsableTemplate(activeMap)) {
            if (templatePreparing) return;
            templatePreparing = true;
            state = GameState.COUNTDOWN;
            broadcast(MinigameIcons.INFO + ChatColor.AQUA
                    + "Preparando una copia limpia del mapa para su regeneración automática...");
            plugin.getArenaResetManager().ensureTemplate(activeMap, success -> {
                templatePreparing = false;
                if (!success) {
                    broadcast(MinigameIcons.CROSS + ChatColor.RED
                            + "No se pudo preparar la plantilla limpia de SkyWars.");
                    cancelAndReturn(onlineParticipants());
                    resetState();
                    return;
                }
                prepareCages();
            });
            return;
        }

        players.forEach(player -> plugin.getWaitingScreen().hide(player));
        state = GameState.CAGED;
        Material material = resolveCageMaterial();
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            plugin.getWaitingItems().clear(player);
            normalize(player);
            clearMatchEffects(player);
            player.setGameMode(GameMode.ADVENTURE);
            Location spawn = activeMap.spawns().get(i).clone();
            buildCage(spawn, material);
            player.teleport(spawn);
        }
        countdown = Math.max(1, plugin.getConfig().getInt("game.cage-countdown-seconds", 5));
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (participants.size() < requiredPlayers()) { abortCages(); return; }
            if (countdown <= 0) { cancelTask(); releaseCages(); return; }
            onlineParticipants().forEach(player -> { player.sendTitle(ChatColor.GOLD + String.valueOf(countdown), ChatColor.YELLOW + "Prepárate", 0, 22, 0); player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.2f); });
            countdown--;
        }, 0L, 20L);
    }

    private void releaseCages() {
        restoreArenaBlocks(); // solo las jaulas; comienza un registro limpio del mapa
        state = GameState.PLAYING;
        matchStartedAt = System.currentTimeMillis();
        alive.clear();
        eliminationOrder.clear();
        killsThisMatch.clear();
        eliminatedAt.clear();
        pendingPodiums.clear();
        originalEntities.clear();
        if (!activeMap.spawns().isEmpty()) activeMap.spawns().getFirst().getWorld().getEntities()
                .forEach(entity -> originalEntities.add(entity.getUniqueId()));
        for (Location chest : activeMap.chests()) trackBlock(chest.getBlock().getState());
        plugin.getLootManager().fillAll(activeMap.chests(), plugin.getConfig().getInt("game.chests-per-container-min", 3), plugin.getConfig().getInt("game.chests-per-container-max", 6));
        for (Player player : onlineParticipants()) {
            plugin.getWaitingItems().clear(player);
            plugin.getWaitingScreen().hide(player);
            alive.add(player.getUniqueId()); fallProtected.add(player.getUniqueId());
            ArlightCoreAPI.markMinigameStarted(player);
            player.setGameMode(GameMode.SURVIVAL);
            player.sendTitle(MinigameIcons.SWORDS + ChatColor.GOLD + "¡A LUCHAR!",
                    ChatColor.GREEN + "Sobrevive hasta el final", 5, 35, 10);
            player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
        }
        long ticks = Math.max(1, plugin.getConfig().getInt("game.release-fall-protection-seconds", 8)) * 20L;
        Bukkit.getScheduler().runTaskLater(plugin, fallProtected::clear, ticks);
        int maxSeconds = plugin.getConfig().getInt("game.max-duration-seconds", 900);
        if (maxSeconds > 0) matchTimeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (state != GameState.PLAYING) return;
            alive.clear();
            broadcast(MinigameIcons.CLOCK + ChatColor.YELLOW + "Se agotó el tiempo máximo de la partida.");
            checkWinner();
        }, (long) maxSeconds * 20L);
        broadcast(MinigameIcons.SWORDS + ChatColor.GREEN + "¡Las jaulas se abrieron! Mapa: "
                + ChatColor.AQUA + activeMap.id());
    }

    public boolean consumeFallProtection(Player player) { return fallProtected.remove(player.getUniqueId()); }

    private void abortCages() {
        cancelTask(); broadcast(MinigameIcons.WARNING + ChatColor.RED
                + "Inicio cancelado: faltan jugadores.");
        List<Player> players = onlineParticipants();
        cancelAndReturn(players); resetState();
    }

    private void checkWinner() {
        if (state != GameState.PLAYING || alive.size() > 1) return;
        // En /sw start de prueba una sola persona puede recorrer todas las funciones sin ganar al instante.
        if (testMode && alive.size() <= 1) return;
        state = GameState.ENDING;
        Player winner = alive.isEmpty() ? null : Bukkit.getPlayer(alive.iterator().next());
        if (winner != null) { ArlightCoreAPI.addWinXp(winner);
            broadcast(MinigameIcons.TROPHY + ChatColor.GOLD + winner.getName()
                    + ChatColor.YELLOW + " ganó SkyWars.");
            winner.sendTitle(MinigameIcons.TROPHY + ChatColor.GOLD + "¡VICTORIA!",
                    ChatColor.YELLOW + "Has ganado SkyWars", 10, 60, 10); }
        else broadcast(MinigameIcons.INFO + ChatColor.YELLOW + "La partida terminó sin ganador.");
        Bukkit.getScheduler().runTaskLater(plugin, this::finishMatch, Math.max(1, plugin.getConfig().getInt("game.ending-seconds", 6)) * 20L);
    }

    private void finishMatch() {
        List<Player> players = onlineParticipants();
        List<UUID> ranking = buildFinalRanking();
        pendingPodiums.clear();
        for (Player player : players) {
            pendingPodiums.put(player.getUniqueId(), createUniversalPodium(ranking, player.getUniqueId()));
        }
        // Limpiar antes de que Core restaure inventario y teletransporte al lobby global.
        players.forEach(player -> {
            plugin.getWaitingItems().clear(player);
            plugin.getWaitingScreen().hide(player);
            if (!player.isDead()) normalize(player);
        });
        participants.clear();
        alive.clear();
        fallProtected.clear();
        players.forEach(player -> {
            ArlightCoreAPI.endMinigameSession(player);
            returnToLobby(player);
            plugin.getScoreboard().hide(player);
        });
        resetArenaAfterMatch();
    }

    private List<UUID> buildFinalRanking() {
        List<UUID> ranking = new ArrayList<>();
        ranking.addAll(alive);
        for (int i = eliminationOrder.size() - 1; i >= 0; i--) {
            UUID id = eliminationOrder.get(i);
            if (!ranking.contains(id)) ranking.add(id);
        }
        for (UUID id : participants) if (!ranking.contains(id)) ranking.add(id);
        return ranking;
    }

    private UniversalPodiumResult createUniversalPodium(List<UUID> ranking, UUID viewerId) {
        List<PodiumEntry> podium = new ArrayList<>();
        for (int i = 0; i < Math.min(3, ranking.size()); i++) {
            UUID id = ranking.get(i);
            podium.add(new PodiumEntry(i + 1, id, playerName(id), null, List.of(
                    new PodiumStat("swords", "Eliminaciones", String.valueOf(killsThisMatch.getOrDefault(id, 0))),
                    new PodiumStat("clock", "Supervivencia", formatDuration(survivalSeconds(id))),
                    new PodiumStat("trophy", "Puesto", "#" + (i + 1))
            )));
        }
        int place = ranking.indexOf(viewerId) + 1;
        List<PodiumStat> stats = List.of(
                new PodiumStat("trophy", "Puesto", place <= 0 ? "—" : "#" + place),
                new PodiumStat("swords", "Eliminaciones", String.valueOf(killsThisMatch.getOrDefault(viewerId, 0))),
                new PodiumStat("clock", "Tiempo vivo", formatDuration(survivalSeconds(viewerId))),
                new PodiumStat("info", "Mapa", activeMap == null ? "—" : activeMap.id())
        );
        return new UniversalPodiumResult("skywars", "SkyWars",
                activeMap == null ? "skywars" : activeMap.id(), "El último superviviente",
                280, "sw join", place, podium, stats);
    }

    private long survivalSeconds(UUID id) {
        long end = eliminatedAt.getOrDefault(id, System.currentTimeMillis());
        return matchStartedAt <= 0L ? 0L : Math.max(0L, (end - matchStartedAt) / 1000L);
    }

    private String formatDuration(long seconds) {
        return String.format("%02d:%02d", seconds / 60L, seconds % 60L);
    }

    private String playerName(UUID id) {
        Player online = Bukkit.getPlayer(id);
        if (online != null) return online.getName();
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name == null ? id.toString().substring(0, 8) : name;
    }

    private void showPendingPodiums() {
        if (pendingPodiums.isEmpty()) return;
        Map<UUID, UniversalPodiumResult> results = new LinkedHashMap<>(pendingPodiums);
        pendingPodiums.clear();
        Bukkit.getScheduler().runTaskLater(plugin, () -> results.forEach((id, result) -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline()) ArlightCoreAPI.showUniversalPodium(player, result);
        }), 8L);
    }

    /**
     * Si existe template-world, descarga y sustituye la carpeta completa del mapa.
     * Sin plantilla conserva la restauración puntual de bloques como respaldo.
     */
    private void resetArenaAfterMatch() {
        cancelTask();
        cancelMatchTimeout();
        SkyWarsMap mapToReset = activeMap;
        if (plugin.getArenaResetManager().canReset(mapToReset)) {
            resetting = true;
            state = GameState.ENDING;
            waitForArenaToEmpty(mapToReset, 0);
            return;
        }
        resetState();
    }


    private void waitForArenaToEmpty(SkyWarsMap mapToReset, int attempt) {
        org.bukkit.World world = mapToReset == null ? null : Bukkit.getWorld(mapToReset.worldName());
        if (world == null || world.getPlayers().isEmpty()) {
            originalBlocks.clear();
            originalEntities.clear();
            plugin.getArenaResetManager().reset(mapToReset, success -> {
                if (!success) plugin.getLogger().warning(
                        "La regeneración completa falló; revisa template-world antes de la próxima partida.");
                clearStateAfterReset();
            });
            return;
        }
        if (attempt >= 40) {
            plugin.getLogger().warning("No se pudo vaciar la arena en 10 segundos; se usará la restauración de respaldo.");
            resetState();
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> waitForArenaToEmpty(mapToReset, attempt + 1), 5L);
    }

    private void clearStateAfterReset() {
        participants.clear();
        alive.clear();
        fallProtected.clear();
        originalBlocks.clear();
        originalEntities.clear();
        activeMap = null;
        testMode = false;
        resetting = false;
        templatePreparing = false;
        state = plugin.getArenaConfig().isReady() ? GameState.WAITING : GameState.DISABLED;
        showPendingPodiums();
    }

    private void resetState() {
        cancelTask();
        cancelMatchTimeout();
        restoreArenaBlocks();
        removeSpawnedEntities();
        participants.clear();
        alive.clear();
        fallProtected.clear();
        activeMap = null;
        testMode = false;
        resetting = false;
        templatePreparing = false;
        state = plugin.getArenaConfig().isReady() ? GameState.WAITING : GameState.DISABLED;
        showPendingPodiums();
    }

    private void prepareWaitingPlayer(Player player) {
        if (!plugin.getConfig().getBoolean("waiting.use-core-lobby", true)) { Location lobby = plugin.getArenaConfig().getWaitingLobby(); if (lobby != null) player.teleport(lobby); }
        normalize(player); player.setGameMode(GameMode.ADVENTURE); plugin.getWaitingItems().give(player);
    }

    private void normalize(Player player) {
        double max = player.getAttribute(Attribute.GENERIC_MAX_HEALTH) == null ? 20 : player.getAttribute(Attribute.GENERIC_MAX_HEALTH).getValue();
        player.setHealth(Math.min(max, max)); player.setFoodLevel(20); player.setSaturation(20); player.setFireTicks(0); player.setFallDistance(0);
    }

    private void returnToLobby(Player player) {
        if (player == null || !player.isOnline()) return;
        if (player.isDead()) {
            pendingLobbyReturn.add(player.getUniqueId());
            try {
                player.spigot().respawn();
            } catch (Throwable ignored) {
                // El evento de respawn normal completará el retorno si Arclight no permite forzarlo.
            }
            return;
        }
        normalize(player);
        clearMatchEffects(player);
        player.setGameMode(GameMode.ADVENTURE);
        Location destination = getReturnLocation();
        if (destination != null) player.teleport(destination);
    }

    public Location getReturnLocation() {
        if (plugin.getConfig().getBoolean("return.use-core-lobby", true)) {
            Plugin core = Bukkit.getPluginManager().getPlugin("ArlightCore");
            if (core != null) try {
                Object value = core.getClass().getMethod("getLobbySpawn").invoke(core);
                if (value instanceof Location location && location.getWorld() != null) return location.clone();
            } catch (ReflectiveOperationException ignored) {
                // Compatible con versiones antiguas de Core que no exponían getLobbySpawn().
            }
        }
        Location waiting = plugin.getArenaConfig().getWaitingLobby();
        if (waiting != null) return waiting;
        String worldName = plugin.getConfig().getString("return.fallback-world", "legos");
        if (Bukkit.getWorld(worldName) != null) return Bukkit.getWorld(worldName).getSpawnLocation();
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    public boolean isPendingLobbyReturn(Player player) {
        return player != null && pendingLobbyReturn.contains(player.getUniqueId());
    }

    public void completePendingLobbyReturn(Player player) {
        if (player == null || !pendingLobbyReturn.remove(player.getUniqueId())) return;
        returnToLobby(player);
    }

    private void clearMatchEffects(Player player) {
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        player.setAbsorptionAmount(0.0);
        player.setArrowsInBody(0);
    }

    private Material resolveCageMaterial() {
        Material material = Material.matchMaterial(plugin.getConfig().getString("cage.material", "GLASS"));
        return material == null || !material.isBlock() || material.isAir() ? Material.GLASS : material;
    }

    private void buildCage(Location center, Material material) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = -1; y <= 3; y++) {
            boolean shell = y == -1 || y == 3 || x == -1 || x == 1 || z == -1 || z == 1;
            Block block = center.getWorld().getBlockAt(center.getBlockX() + x, center.getBlockY() + y, center.getBlockZ() + z);
            trackBlock(block.getState()); block.setType(shell ? material : Material.AIR, false);
        }
    }

    public void trackBlock(BlockState blockState) {
        if ((state != GameState.PLAYING && state != GameState.CAGED) || blockState == null) return;
        if (activeMap != null && !blockState.getWorld().getName().equals(activeMap.worldName())) return;
        if (!isInsideArena(blockState.getLocation())) return;
        String key = blockState.getWorld().getUID() + ":" + blockState.getX() + ":" + blockState.getY() + ":" + blockState.getZ();
        originalBlocks.putIfAbsent(key, blockState);
    }

    private void restoreArenaBlocks() {
        List<BlockState> states = new ArrayList<>(originalBlocks.values());
        for (int i = states.size() - 1; i >= 0; i--) try {
            BlockState state = states.get(i);
            if (!state.getChunk().isLoaded()) state.getChunk().load();
            state.update(true, false);
        }
        catch (Exception error) { plugin.getLogger().warning("No se pudo restaurar un bloque: " + error.getMessage()); }
        originalBlocks.clear();
    }

    private void removeSpawnedEntities() {
        if (activeMap == null || activeMap.spawns().isEmpty()) { originalEntities.clear(); return; }
        for (Entity entity : new ArrayList<>(activeMap.spawns().getFirst().getWorld().getEntities())) {
            if (!(entity instanceof Player) && isInsideArena(entity.getLocation())
                    && !originalEntities.contains(entity.getUniqueId())) entity.remove();
        }
        originalEntities.clear();
    }

    private boolean isInsideArena(Location location) {
        if (activeMap == null || location == null || location.getWorld() == null
                || !location.getWorld().getName().equals(activeMap.worldName())) return false;
        double radius = Math.max(16.0, plugin.getConfig().getDouble("game.cleanup-radius", 256.0));
        double radiusSquared = radius * radius;
        for (Location spawn : activeMap.spawns()) {
            double dx = location.getX() - spawn.getX();
            double dz = location.getZ() - spawn.getZ();
            if (dx * dx + dz * dz <= radiusSquared) return true;
        }
        return activeMap.spectatorSpawn() != null
                && horizontalDistanceSquared(location, activeMap.spectatorSpawn()) <= radiusSquared;
    }

    private double horizontalDistanceSquared(Location first, Location second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return dx * dx + dz * dz;
    }

    private void refreshWaitingScreens() {
        if (state != GameState.WAITING && state != GameState.COUNTDOWN) return;
        SkyWarsMap preview = activeMap != null ? activeMap : plugin.getArenaConfig().selectForMatch();
        String mapName = preview == null ? "Por elegir" : preview.id();
        int current = participants.size();
        int maximum = getMaxPlayers();
        for (Player participant : onlineParticipants()) {
            plugin.getWaitingScreen().update(participant, current, maximum, mapName);
        }
    }

    private void cancelAndReturn(List<Player> players) {
        players.forEach(player -> {
            plugin.getWaitingItems().clear(player);
            plugin.getWaitingScreen().hide(player);
            ArlightCoreAPI.cancelMinigameSession(player);
            returnToLobby(player);
            plugin.getScoreboard().hide(player);
        });
    }
    private void cancelTask() { if (countdownTask != null) { countdownTask.cancel(); countdownTask = null; } }
    private void cancelMatchTimeout() { if (matchTimeoutTask != null) { matchTimeoutTask.cancel(); matchTimeoutTask = null; } }
    private int getMinPlayers() { return plugin.getConfig().getInt("game.min-players", 2); }
    private int requiredPlayers() { return testMode ? 1 : getMinPlayers(); }
    private List<Player> onlineParticipants() { List<Player> result = new ArrayList<>(); for (UUID uuid : participants) { Player p = Bukkit.getPlayer(uuid); if (p != null) result.add(p); } return result; }
    private void broadcast(String message) { onlineParticipants().forEach(player -> player.sendMessage(ChatColor.DARK_AQUA + "[SkyWars] " + message)); }
    private Location getSpectatorSpawn() { return activeMap == null ? plugin.getArenaConfig().getSpectatorSpawn() : activeMap.spectatorSpawn(); }

    public boolean isParticipant(Player player) { return participants.contains(player.getUniqueId()); }
    public boolean isAlive(Player player) { return alive.contains(player.getUniqueId()); }
    public int getPlayerCount() { return participants.size(); }
    public int getAliveCount() { return alive.size(); }
    public int getMaxPlayers() { int configured = plugin.getConfig().getInt("game.max-players", 12); int largest = plugin.getArenaConfig().getMaps().stream().filter(SkyWarsMap::isReady).mapToInt(m -> m.spawns().size()).max().orElse(0); return largest == 0 ? configured : Math.min(configured, largest); }
    public GameState getState() { return state; }
    public int getCountdown() { return countdown; }
    public SkyWarsMap getActiveMap() { return activeMap; }
    public boolean isTestMode() { return testMode; }
    public boolean isResetting() { return resetting; }
    public void refreshReadyState() { if (state == GameState.DISABLED && plugin.getArenaConfig().isReady()) state = GameState.WAITING; }
}
