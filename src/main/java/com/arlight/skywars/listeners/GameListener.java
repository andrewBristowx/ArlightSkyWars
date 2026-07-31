package com.arlight.skywars.listeners;

import com.arlight.skywars.ArlightSkyWarsPlugin;
import com.arlight.skywars.game.GameState;
import com.arlight.skywars.gui.HelpGUI;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

public final class GameListener implements Listener {
    private final ArlightSkyWarsPlugin plugin;

    public GameListener(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !plugin.getGame().isParticipant(player)) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && plugin.getGame().consumeFallProtection(player)) {
            event.setCancelled(true);
            return;
        }
        if (plugin.getGame().getState() != GameState.PLAYING || !plugin.getGame().isAlive(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !plugin.getGame().isParticipant(victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player player) attacker = player;
        else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player player) attacker = player;
        if (attacker == null || !plugin.getGame().isAlive(attacker)) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!plugin.getGame().isParticipant(player)) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        // Evita que una muerte justo al terminar la partida borre el inventario
        // que ArlightCore restaurará al jugador en el lobby.
        event.setKeepInventory(true);
        plugin.getGame().eliminate(player, player.getKiller(), "y quedó fuera.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (plugin.getGame().isParticipant(event.getPlayer())) plugin.getGame().leave(event.getPlayer(), true);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (plugin.getGame().isPendingLobbyReturn(player)) {
            if (plugin.getGame().getReturnLocation() != null) event.setRespawnLocation(plugin.getGame().getReturnLocation());
            Bukkit.getScheduler().runTask(plugin, () -> plugin.getGame().completePendingLobbyReturn(player));
            return;
        }
        if (!plugin.getGame().isParticipant(player) || plugin.getGame().isAlive(player)) return;
        if (plugin.getGame().getActiveMap() != null && plugin.getGame().getActiveMap().spectatorSpawn() != null) {
            event.setRespawnLocation(plugin.getGame().getActiveMap().spectatorSpawn());
        }
        Bukkit.getScheduler().runTask(plugin, () -> plugin.getGame().makeSpectator(player));
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING
                && plugin.getGame().isAlive(event.getPlayer()) && event.getTo() != null
                && event.getTo().getY() <= plugin.getConfig().getDouble("game.void-elimination-y", -64.0)) {
            plugin.getGame().eliminate(event.getPlayer(), null, "cayó al vacío.");
            return;
        }
        if (plugin.getGame().getState() != GameState.CAGED
                || !plugin.getGame().isParticipant(event.getPlayer()) || event.getTo() == null) return;
        if (event.getFrom().getX() == event.getTo().getX()
                && event.getFrom().getY() == event.getTo().getY()
                && event.getFrom().getZ() == event.getTo().getZ()) return;
        var locked = event.getFrom().clone();
        locked.setYaw(event.getTo().getYaw());
        locked.setPitch(event.getTo().getPitch());
        event.setTo(locked);
    }

    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && plugin.getGame().isParticipant(player)
                && (plugin.getGame().getState() == GameState.CAGED || !plugin.getGame().isAlive(player))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onWaitingItem(PlayerInteractEvent event) {
        if (!plugin.getGame().isParticipant(event.getPlayer())) return;
        String action = plugin.getWaitingItems().action(event.getItem());
        if (action == null) return;
        event.setCancelled(true);
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (action.equals("help")) HelpGUI.open(event.getPlayer());
        else if (action.equals("leave")) plugin.getGame().leave(event.getPlayer(), false);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getView().getTitle().equals(HelpGUI.TITLE)) {
            event.setCancelled(true);
            if (event.getRawSlot() == 22) player.closeInventory();
            return;
        }
        GameState state = plugin.getGame().getState();
        if (plugin.getGame().isParticipant(player)
                && (state == GameState.WAITING || state == GameState.COUNTDOWN)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTitle().equals(HelpGUI.TITLE)) {
            event.setCancelled(true);
            return;
        }
        if (event.getWhoClicked() instanceof Player player && plugin.getGame().isParticipant(player)) {
            GameState state = plugin.getGame().getState();
            if (state == GameState.WAITING || state == GameState.COUNTDOWN) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.getWaitingItems().isWaitingItem(event.getItemDrop().getItemStack())
                || (plugin.getGame().isParticipant(event.getPlayer()) && !plugin.getGame().isAlive(event.getPlayer()))) event.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (plugin.getWaitingItems().isWaitingItem(event.getMainHandItem())
                || plugin.getWaitingItems().isWaitingItem(event.getOffHandItem())) event.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (plugin.getGame().isParticipant(event.getPlayer())
                && (plugin.getGame().getState() != GameState.PLAYING || !plugin.getGame().isAlive(event.getPlayer()))) {
            event.setCancelled(true);
        } else if (plugin.getGame().isParticipant(event.getPlayer())) {
            plugin.getGame().trackBlock(event.getBlock().getState());
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (plugin.getGame().isParticipant(event.getPlayer())
                && (plugin.getGame().getState() != GameState.PLAYING || !plugin.getGame().isAlive(event.getPlayer()))) {
            event.setCancelled(true);
        } else if (plugin.getGame().isParticipant(event.getPlayer())) {
            plugin.getGame().trackBlock(event.getBlockReplacedState());
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        if (plugin.getGame().getState() != GameState.PLAYING) return;
        event.blockList().forEach(block -> plugin.getGame().trackBlock(block.getState()));
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) {
        if (plugin.getGame().getState() != GameState.PLAYING) return;
        event.blockList().forEach(block -> plugin.getGame().trackBlock(block.getState()));
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && plugin.getGame().isParticipant(player)
                && (!plugin.getGame().isAlive(player) || plugin.getGame().getState() != GameState.PLAYING)) event.setCancelled(true);
    }

    @EventHandler
    public void onBurn(BlockBurnEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING) plugin.getGame().trackBlock(event.getBlock().getState());
    }

    @EventHandler
    public void onSpread(BlockSpreadEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING) plugin.getGame().trackBlock(event.getBlock().getState());
    }

    @EventHandler
    public void onFlow(BlockFromToEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING) {
            plugin.getGame().trackBlock(event.getBlock().getState());
            plugin.getGame().trackBlock(event.getToBlock().getState());
        }
    }

    @EventHandler
    public void onFade(BlockFadeEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING) plugin.getGame().trackBlock(event.getBlock().getState());
    }

    @EventHandler
    public void onIgnite(BlockIgniteEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING) plugin.getGame().trackBlock(event.getBlock().getState());
    }

    @EventHandler
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (plugin.getGame().getState() == GameState.PLAYING) plugin.getGame().trackBlock(event.getBlock().getState());
    }

    @EventHandler
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (plugin.getGame().getState() != GameState.PLAYING) return;
        event.getBlocks().forEach(block -> {
            plugin.getGame().trackBlock(block.getState());
            plugin.getGame().trackBlock(block.getRelative(event.getDirection()).getState());
        });
    }

    @EventHandler
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (plugin.getGame().getState() != GameState.PLAYING) return;
        event.getBlocks().forEach(block -> {
            plugin.getGame().trackBlock(block.getState());
            plugin.getGame().trackBlock(block.getRelative(event.getDirection()).getState());
        });
    }
}
