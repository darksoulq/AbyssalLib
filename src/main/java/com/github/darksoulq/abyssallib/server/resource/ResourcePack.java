package com.github.darksoulq.abyssallib.server.resource;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.common.util.FileUtils;
import com.github.darksoulq.abyssallib.server.command.internal.ReloadCommand;
import com.github.darksoulq.abyssallib.server.event.EventBus;
import com.github.darksoulq.abyssallib.server.event.custom.server.ResourcePackCompileEvent;
import com.github.darksoulq.abyssallib.server.event.custom.server.ResourcePackGenerateEvent;
import com.github.darksoulq.abyssallib.server.registry.Registries;
import com.github.darksoulq.abyssallib.server.resource.asset.Icon;
import com.github.darksoulq.abyssallib.server.resource.asset.Model;
import com.github.darksoulq.abyssallib.server.resource.asset.PackMcMeta;
import com.github.darksoulq.abyssallib.server.resource.asset.Texture;
import com.github.darksoulq.abyssallib.server.resource.asset.definition.Selector;
import com.github.darksoulq.abyssallib.server.scheduler.Clock;
import com.github.darksoulq.abyssallib.server.util.HookConstants;
import com.github.darksoulq.abyssallib.world.item.Item;
import com.github.darksoulq.abyssallib.world.item.component.builtin.ItemModel;
import com.github.darksoulq.abyssallib.world.item.internal.GuiItem;
import com.magmaguy.resourcepackmanager.api.ResourcePackManagerAPI;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.resource.ResourcePackInfo;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 - Handles creation, namespacing, and compilation of a resource pack.
 * <p>
 - Output is written to a ZIP at
 - {@code pluginFolder/pack/output.zip}.
 */
public class ResourcePack {
    public static final Set<String> EXTERNAL_CACHE = ConcurrentHashMap.newKeySet();

    /**
     - Plugin that owns this pack.
     */
    private final Plugin plugin;

    /**
     - The pluginid.
     */
    private final String pluginId;

    /**
     - Output path:
     - {@code <plugin>/pack/resourcepack.zip}
     */
    private final Path outputFile;

    /**
     - The icon to use for the pack (can remain null)
     */
    private Icon icon = null;

    /**
     - The McMeta file of the pack (can be null)
     */
    private PackMcMeta mcMeta = null;

    /**
     - Files to write into the zip.
     */
    private final Map<String, byte[]> files = new TreeMap<>();

    /**
     - Namespace containers for assets.
     */
    private final Map<String, Namespace> namespaces = new HashMap<>();

    /**
     - Tracks UUIDs for registered packs (used by the sending server).
     */
    public static final Map<String, UUID> UUID_MAP = new ConcurrentHashMap<>();

    /**
     - Tracks SHA1 hashes of compiled packs.
     */
    public static final Map<String, String> HASH_MAP = new ConcurrentHashMap<>();

    /**
     - Creates a new resource pack instance.
     * <p>
     - @param plugin   Owning plugin
     - @param pluginId The modid
     */
    public ResourcePack(@NotNull Plugin plugin, @NotNull String pluginId) {
        this.plugin = plugin;
        this.pluginId = pluginId;
        this.outputFile = plugin.getDataFolder().toPath().resolve("pack").resolve("resourcepack.zip");

        UUID_MAP.put(pluginId, UUID.randomUUID());
    }

    public void scan() {
        List<String> paths = FileUtils.getFilePathList(plugin, "resourcepack/");

        paths.sort((a, b) -> {
            boolean aJson = a.endsWith(".json");
            boolean bJson = b.endsWith(".json");
            if (aJson && !bJson) return -1;
            if (!aJson && bJson) return 1;
            return a.compareTo(b);
        });

        for (String path : paths) {
            String relative = path.substring("resourcepack/".length());
            int slash = relative.indexOf('/');
            if (slash == -1) {
                if (relative.equals("pack.mcmeta")) {
                    byte[] data = loadResource(path);
                    if (data != null) mcmeta(new PackMcMeta(data));
                } else if (relative.equals("pack.png")) {
                    byte[] data = loadResource(path);
                    if (data != null) icon(data);
                }
                continue;
            }

            String nsName = relative.substring(0, slash);
            String assetPath = relative.substring(slash + 1);

            byte[] data = loadResource(path);
            if (data == null) continue;

            namespace(nsName).loadFromScan(assetPath, data);
        }
    }

    private byte[] loadResource(String path) {
        try (InputStream in = plugin.getResource(path)) {
            if (in != null) return in.readAllBytes();
        } catch (Exception ignored) {}
        return null;
    }

    /**
     - Returns or creates a namespace container.
     * <p>
     - @param namespace Domain (e.g. {@code myplugin})
     - @return Namespace container
     */
    public @NotNull Namespace namespace(@NotNull String namespace) {
        return namespaces.computeIfAbsent(namespace, ns -> new Namespace(ns, this));
    }

    /**
     - Sets the Icon for the pack.
     * <p>
     - @param data The icon image data
     */
    public void icon(byte[] data) {
        this.icon = new Icon(data);
    }

    /**
     - Autoloads the Icon for this pack from
     - {@code resourcepack/pack.png}
     */
    public void icon() {
        this.icon = new Icon(plugin);
    }

    /**
     - Sets the pack.mcmeta of this resourcepack
     * <p>
     - @param mcmeta The PackMcMeta instance
     */
    public void mcmeta(PackMcMeta mcmeta) {
        this.mcMeta = mcmeta;
    }

    /**
     - @return All namespaces in this pack
     */
    public @NotNull Collection<Namespace> getNamespaces() {
        return namespaces.values();
    }

    /**
     - @return Final path to the compiled ZIP
     */
    public @NotNull Path getOutputFile() {
        return outputFile;
    }

    /**
     - @return Owning plugin
     */
    public @NotNull Plugin getPlugin() {
        return plugin;
    }

    /**
     - Compiles and zips the pack contents asynchronously.
     * <p>
     - @param override whether to generate zip if it has been generated before
     */
    public void compile(boolean override) {
        if (!override && outputFile.toFile().exists()) {
            EventBus.post(new ResourcePackCompileEvent(pluginId, this));
            HASH_MAP.put(pluginId, FileUtils.sha1(outputFile));
            for (Namespace ns : namespaces.values()) {
                Item icon = new Item(Key.key(ns.getNamespace(), "plugin_icon"), Material.GRASS_BLOCK);
                if (ns.getIcon() == null) {
                    icon.setData(new ItemModel(NamespacedKey.fromString("apple")));
                }
                Registries.ITEMS.register(icon.getId().toString(), icon);
                EventBus.post(new ResourcePackGenerateEvent(pluginId, outputFile.toFile()));
            }
            return;
        }
        files.clear();

        for (Namespace ns : namespaces.values()) {
            Item icon = new GuiItem(Key.key(ns.getNamespace(), "plugin_icon"));
            Texture nsIcon = ns.getIcon();
            if (nsIcon == null) {
                icon.setData(new ItemModel(NamespacedKey.fromString("apple")));
            } else {
                nsIcon.emit(files);
                Model model = ns.model("plugin_icon", false);
                model.parent("builtin/generated");
                model.texture("layer0", nsIcon);
                Selector.Model sel = new Selector.Model(model);
                ns.itemDefinition("plugin_icon", sel);
            }
            Registries.ITEMS.register(icon.getId().toString(), icon);
            ns.emit(files);
        }

        if (mcMeta != null) {
            mcMeta.emit(files);
        } else {
            put("pack.mcmeta", generatePackMeta());
        }
        if (icon != null) icon.emit(files);

        try {
            Files.createDirectories(outputFile.getParent());
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(outputFile))) {
                boolean compress = AbyssalLib.CONFIG.rp.compress.get();
                zip.setLevel(compress ? Deflater.BEST_COMPRESSION : Deflater.DEFAULT_COMPRESSION);

                for (Map.Entry<String, byte[]> entry : files.entrySet()) {
                    byte[] data = entry.getValue();
                    if (compress && (entry.getKey().endsWith(".json") || entry.getKey().endsWith(".mcmeta"))) {
                        data = PackCompressor.minifyJson(data);
                    }
                    zip.putNextEntry(new ZipEntry(entry.getKey()));
                    zip.write(data);
                    zip.closeEntry();
                }
            }

            HASH_MAP.put(pluginId, FileUtils.sha1(outputFile));
            EventBus.post(new ResourcePackGenerateEvent(pluginId, outputFile.toFile()));

        } catch (IOException e) {
            throw new RuntimeException("Failed to write resource pack: " + outputFile, e);
        }
    }

    /**
     - Compiles and registers the pack for sending to players.
     * <p>
     - @param override whether to generate zip if it has been generated before.
     */
    public void register(boolean override) {
        compile(override);
        AbyssalLib.PACK_SERVER.registerResourcePack(pluginId, outputFile);
        if (HookConstants.isEnabled(HookConstants.Plugin.RSPM)) {
            registerWithRspm(0);
        }
    }

    /**
     - Registers this pack with ResourcePackManager.
     * <p>
     - @param attempt the current attempt number (0-indexed)
     */
    private void registerWithRspm(int attempt) {
        final int maxAttempts = 100;
        try {
            ResourcePackManagerAPI.registerLocalResourcePack(
                plugin.getName(),
                plugin.getName() + "/pack/resourcepack.zip",
                false,
                true,
                true,
                null
            );
        } catch (Throwable t) {
            if (attempt >= maxAttempts) {
                AbyssalLib.LOGGER.warning(
                    "Failed to register resource pack with ResourcePackManager after "
                        + maxAttempts + " attempts; giving up. Pack will still be served "
                        + "via AbyssalLib's built-in pack server. Last error: " + t);
                return;
            }
            final int next = attempt + 1;
            AbyssalLib.SCHEDULER.schedule(() -> registerWithRspm(next))
                .after(20, Clock.TICKS)
                .once();
        }
    }

    public void unregister() {
        if (AbyssalLib.PACK_SERVER.isEnabled()) {
            AbyssalLib.PACK_SERVER.unregisterResourcePack(pluginId);
        }
    }

    /**
     - Resends pack to either a list of players or whole server depending on argument
     - Resends to everyone if RSPM is being used instead of builtin server
     * <p>
     - @param players The players to send to, or null if to whole server
     */
    public void resend(@Nullable List<Player> players) {
        if (!HASH_MAP.containsKey(pluginId) || !UUID_MAP.containsKey(pluginId)) return;
        if (AbyssalLib.PACK_SERVER.isEnabled()) {
            Collection<? extends Player> targets = players != null ? players : Bukkit.getOnlinePlayers();
            if (AbyssalLib.CONFIG.rp.merge.get()) {
                AbyssalLib.PACK_SERVER.buildMergedPack();
                if (!AbyssalLib.PACK_SERVER.isMergedReady()) return;
                for (Player p : targets) {
                    String hostOverride = ReloadCommand.getHostOverride(p.getAddress(), p.getVirtualHost());
                    p.sendResourcePacks(ResourcePackInfo.resourcePackInfo()
                        .id(AbyssalLib.PACK_SERVER.getMergedPackUuid())
                        .uri(URI.create(AbyssalLib.PACK_SERVER.getUrl(PackServer.MERGED_PACK_ID, hostOverride)))
                        .hash(AbyssalLib.PACK_SERVER.getMergedPackHash()));
                }
            } else {
                for (Player p : targets) {
                    String hostOverride = ReloadCommand.getHostOverride(p.getAddress(), p.getVirtualHost());
                    p.sendResourcePacks(ResourcePackInfo.resourcePackInfo()
                        .id(UUID_MAP.get(pluginId))
                        .uri(URI.create(AbyssalLib.PACK_SERVER.getUrl(pluginId, hostOverride)))
                        .hash(HASH_MAP.get(pluginId)));
                }
            }
        } else if (HookConstants.isEnabled(HookConstants.Plugin.RSPM)) {
            ResourcePackManagerAPI.reloadResourcePack();
        }
    }

    /**
     - Adds a raw binary file to the pack.
     * <p>
     - @param path Pack-relative path
     - @param data File data
     */
    protected void put(@NotNull String path, byte @NotNull [] data) {
        files.put(path, data);
    }

    /**
     - Adds a UTF-8 text file to the pack.
     * <p>
     - @param path Pack-relative path
     - @param text File content
     */
    protected void put(@NotNull String path, @NotNull String text) {
        files.put(path, text.getBytes(StandardCharsets.UTF_8));
    }

    /**
     - Builds the default
     - {@code pack.mcmeta} file as a string.
     * <p>
     - @return JSON content of pack.mcmeta
     */
    private @NotNull String generatePackMeta() {
        return "{\n  \"pack\": {\n    \"pack_format\": 55,\n    \"description\": \"" + pluginId + " internal Resource Pack\"\n  }\n}";
    }
}