package com.arlight.skywars.util;

import com.arlight.skywars.ArlightSkyWarsPlugin;
import com.arlight.skywars.config.SkyWarsMap;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Restaura el mundo completo de SkyWars desde una copia limpia.
 *
 * Si el mapa no tiene template-world, crea automáticamente una plantilla interna en
 * plugins/ArlightSkyWars/templates/<mapa>. La copia se prepara antes de la primera partida,
 * cuando la arena aún está limpia.
 */
public final class ArenaResetManager {
    private static final Set<String> SKIPPED_FILES = Set.of("uid.dat", "session.lock");
    private final ArlightSkyWarsPlugin plugin;

    public ArenaResetManager(ArlightSkyWarsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("arena-reset.enabled", true);
    }

    public boolean canReset(SkyWarsMap map) {
        return isEnabled() && map != null && resolveTemplateSource(map) != null;
    }

    public boolean hasUsableTemplate(SkyWarsMap map) {
        return resolveTemplateSource(map) != null;
    }

    /**
     * Garantiza una plantilla antes de iniciar una partida. Si no existe, crea una copia
     * interna de la arena actual. El callback siempre se ejecuta en el hilo principal.
     */
    public void ensureTemplate(SkyWarsMap map, Consumer<Boolean> completion) {
        if (!isEnabled()) {
            completion.accept(true);
            return;
        }
        if (hasUsableTemplate(map)) {
            completion.accept(true);
            return;
        }
        if (!plugin.getConfig().getBoolean("arena-reset.auto-create-template", true)) {
            plugin.getLogger().severe("El mapa " + safeMapId(map)
                    + " no tiene plantilla y auto-create-template está desactivado.");
            completion.accept(false);
            return;
        }
        recreateInternalTemplate(map, completion);
    }

    /** Crea o reemplaza la plantilla interna con el estado actual limpio de la arena. */
    public void recreateInternalTemplate(SkyWarsMap map, Consumer<Boolean> completion) {
        if (map == null) {
            completion.accept(false);
            return;
        }
        World world = Bukkit.getWorld(map.worldName());
        if (world == null) {
            plugin.getLogger().severe("No se puede crear la plantilla: el mundo "
                    + map.worldName() + " no está cargado.");
            completion.accept(false);
            return;
        }
        if (!world.getPlayers().isEmpty()) {
            plugin.getLogger().warning("No se creó la plantilla de " + map.id()
                    + " porque todavía hay jugadores dentro de la arena.");
            completion.accept(false);
            return;
        }

        world.save();
        Path source = world.getWorldFolder().toPath().toAbsolutePath().normalize();
        Path target = internalTemplatePath(map);
        Path staging = target.resolveSibling(target.getFileName() + ".__new");

        plugin.getLogger().info("Creando plantilla limpia automática para " + map.id() + "...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean success = false;
            try {
                deleteTree(staging);
                copyTree(source, staging);
                replaceDirectory(staging, target);
                Files.deleteIfExists(target.resolve("uid.dat"));
                Files.deleteIfExists(target.resolve("session.lock"));
                success = true;
            } catch (Exception error) {
                plugin.getLogger().severe("Falló la creación de plantilla de " + map.id()
                        + ": " + error.getMessage());
                try { deleteTree(staging); } catch (IOException ignored) { }
            }
            boolean result = success;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (result) plugin.getLogger().info("Plantilla limpia preparada para " + map.id() + ".");
                completion.accept(result);
            });
        });
    }

    /**
     * Copia primero la plantilla a una carpeta temporal válida, descarga el mundo sin guardar
     * cambios y luego sustituye la carpeta completa. Así una copia fallida no destruye la arena.
     */
    public void reset(SkyWarsMap map, Consumer<Boolean> completion) {
        if (!isEnabled() || map == null) {
            completion.accept(false);
            return;
        }

        Path source = resolveTemplateSource(map);
        if (source == null) {
            plugin.getLogger().severe("No existe una plantilla utilizable para " + map.id() + ".");
            completion.accept(false);
            return;
        }

        String worldName = map.worldName();
        Path container = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
        Path target = container.resolve(worldName).normalize();
        Path staging = container.resolve(worldName + ".__arlight_new").normalize();
        if (!target.startsWith(container) || !staging.startsWith(container)
                || source.equals(target) || source.equals(staging)) {
            plugin.getLogger().severe("Ruta de plantilla inválida para " + map.id() + ".");
            completion.accept(false);
            return;
        }

        plugin.getLogger().info("Preparando copia limpia para regenerar " + worldName + "...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean staged = false;
            try {
                deleteTree(staging);
                copyTree(source, staging);
                staged = Files.isDirectory(staging);
            } catch (Exception error) {
                plugin.getLogger().severe("No se pudo preparar la copia limpia de " + worldName
                        + ": " + error.getMessage());
                try { deleteTree(staging); } catch (IOException ignored) { }
            }
            boolean prepared = staged;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!prepared) {
                    completion.accept(false);
                    return;
                }
                unloadAndSwap(map, target, staging, completion);
            });
        });
    }

    private void unloadAndSwap(SkyWarsMap map, Path target, Path staging,
                               Consumer<Boolean> completion) {
        World world = Bukkit.getWorld(map.worldName());
        if (world != null && !world.getPlayers().isEmpty()) {
            plugin.getLogger().severe("No se puede regenerar " + map.worldName()
                    + ": todavía contiene jugadores.");
            cleanupAsync(staging);
            completion.accept(false);
            return;
        }
        if (world != null && !Bukkit.unloadWorld(world, false)) {
            plugin.getLogger().severe("Bukkit no pudo descargar el mundo " + map.worldName() + ".");
            cleanupAsync(staging);
            completion.accept(false);
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean swapped = false;
            try {
                deleteTree(target);
                moveDirectory(staging, target);
                Files.deleteIfExists(target.resolve("uid.dat"));
                Files.deleteIfExists(target.resolve("session.lock"));
                swapped = true;
            } catch (Exception error) {
                plugin.getLogger().severe("Falló la sustitución completa de " + map.worldName()
                        + ": " + error.getMessage());
            }
            boolean success = swapped;
            Bukkit.getScheduler().runTask(plugin, () -> {
                World loaded = reloadWorld(map.worldName());
                boolean complete = success && loaded != null;
                if (complete) plugin.getLogger().info("Arena " + map.worldName()
                        + " regenerada completamente desde su plantilla limpia.");
                completion.accept(complete);
            });
        });
    }

    private Path resolveTemplateSource(SkyWarsMap map) {
        if (map == null) return null;
        Path container = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
        String configured = map.templateWorld();
        if (configured != null && !configured.isBlank()) {
            Path external = container.resolve(configured).normalize();
            if (external.startsWith(container) && Files.isDirectory(external)) return external;
        }
        Path internal = internalTemplatePath(map);
        return Files.isDirectory(internal) ? internal : null;
    }

    private Path internalTemplatePath(SkyWarsMap map) {
        String folder = plugin.getConfig().getString("arena-reset.template-directory", "templates");
        String safeFolder = folder == null || folder.isBlank() ? "templates" : folder;
        String id = map.id().toLowerCase().replaceAll("[^a-z0-9_-]", "_");
        return plugin.getDataFolder().toPath().resolve(safeFolder).resolve(id)
                .toAbsolutePath().normalize();
    }

    private String safeMapId(SkyWarsMap map) {
        return map == null ? "desconocido" : map.id();
    }

    private World reloadWorld(String worldName) {
        try {
            return Bukkit.createWorld(new WorldCreator(worldName));
        } catch (Exception error) {
            plugin.getLogger().severe("No se pudo volver a cargar " + worldName
                    + ": " + error.getMessage());
            return null;
        }
    }

    private void cleanupAsync(Path path) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try { deleteTree(path); } catch (IOException ignored) { }
        });
    }

    private void replaceDirectory(Path staging, Path target) throws IOException {
        deleteTree(target);
        moveDirectory(staging, target);
    }

    private void moveDirectory(Path source, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void deleteTree(Path root) throws IOException {
        if (root == null || !Files.exists(root)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) throw exc;
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void copyTree(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source)) throw new IOException("No existe la carpeta plantilla " + source);
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Path relative = source.relativize(dir);
                Files.createDirectories(target.resolve(relative));
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (SKIPPED_FILES.contains(file.getFileName().toString())) return FileVisitResult.CONTINUE;
                Path destination = target.resolve(source.relativize(file));
                Files.createDirectories(destination.getParent());
                Files.copy(file, destination, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
