package com.github.darksoulq.abyssallib.server.resource;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.common.util.Either;
import com.github.darksoulq.abyssallib.common.util.FileUtils;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.zip.ZipFile;

public class PackServer {
    public static final String MERGED_PACK_ID = "merged";

    private String protocol;
    private String host;
    private int port;
    private HttpServer server;
    private ExecutorService executor;
    private final Map<String, Path> registeredPaths = new ConcurrentHashMap<>();
    private volatile Path mergedPackPath;
    private volatile UUID mergedPackUuid;
    private volatile String mergedPackHash;
    private boolean enabled = false;

    public void start(String protocol, String host, int port) {
        try {
            this.protocol = protocol;
            this.host = host;
            this.port = port;

            if ("https".equalsIgnoreCase(protocol)) {
                HttpsServer httpsServer = HttpsServer.create(new InetSocketAddress(port), 0);
                try {
                    SSLContext sslContext = SSLContext.getDefault();
                    httpsServer.setHttpsConfigurator(new HttpsConfigurator(sslContext));
                    server = httpsServer;
                } catch (Exception e) {
                    AbyssalLib.LOGGER.log(Level.SEVERE, "Failed to initialize HTTPS SSLContext", e);
                    return;
                }
            } else {
                server = HttpServer.create(new InetSocketAddress(port), 0);
            }

            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                try (exchange) {
                    String[] parts = path.split("/");

                    if (parts.length != 3 || !parts[2].equals("resourcepack.zip")) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }

                    String pluginId = parts[1];
                    Path file = MERGED_PACK_ID.equals(pluginId) ? mergedPackPath : registeredPaths.get(pluginId);

                    if (file == null || !Files.exists(file)) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }

                    long size = Files.size(file);
                    exchange.getResponseHeaders().add("Content-Type", "application/zip");
                    exchange.sendResponseHeaders(200, size);

                    try (OutputStream os = exchange.getResponseBody()) {
                        Files.copy(file, os);
                    }
                } catch (IOException ignored) {
                }
            });

            this.executor = Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors() * 2));
            server.setExecutor(this.executor);
            server.start();
            this.enabled = true;
        } catch (IOException e) {
            AbyssalLib.LOGGER.log(Level.SEVERE, "Failed to start pack server on " + protocol + "://" + host + ":" + port, e);
        }
    }

    public void loadThirdPartyPacks() {
        int loaded = 0;
        ResourcePack.EXTERNAL_CACHE.clear();
        registeredPaths.keySet().removeIf(id -> id.startsWith("external_"));
        ResourcePack.UUID_MAP.keySet().removeIf(id -> id.startsWith("external_"));
        ResourcePack.HASH_MAP.keySet().removeIf(id -> id.startsWith("external_"));

        for (Either<Map<String, Boolean>, String> entry : AbyssalLib.CONFIG.rp.externalPacks.get()) {
            String value = entry.fold(
                map -> map.keySet().iterator().next(),
                str -> str
            );
            boolean compress = entry.fold(
                map -> map.values().iterator().next(),
                str -> AbyssalLib.CONFIG.rp.compress.get()
            );

            String packId = "external_" + loaded;
            Path path = Path.of(value);
            if (!Files.exists(path) || !Files.isRegularFile(path)) continue;
            if (!value.toLowerCase(Locale.ROOT).endsWith(".zip")) continue;
            try (ZipFile ignored = new ZipFile(path.toFile())) {
            } catch (Exception e) {
                continue;
            }

            if (compress) {
                PackCompressor.processExternalPack(path);
            }

            String hash = FileUtils.sha1(path);
            registeredPaths.put(packId, path);
            ResourcePack.EXTERNAL_CACHE.add(packId);
            ResourcePack.UUID_MAP.put(packId, UUID.randomUUID());
            ResourcePack.HASH_MAP.put(packId, hash);
            loaded++;
        }
    }

    public void buildMergedPack() {
        if (!AbyssalLib.CONFIG.rp.merge.get()) {
            this.mergedPackPath = null;
            this.mergedPackUuid = null;
            this.mergedPackHash = null;
            return;
        }
        if (registeredPaths.isEmpty()) return;

        List<String> priority = PackMerger.syncPriorityList(registeredPaths.keySet());
        Path output = AbyssalLib.getInstance().getDataFolder().toPath().resolve("pack").resolve("merged.zip");
        try {
            PackMerger.merge(priority, registeredPaths, output);
            this.mergedPackPath = output;
            this.mergedPackHash = FileUtils.sha1(output);
            this.mergedPackUuid = UUID.randomUUID();
        } catch (IOException e) {
            AbyssalLib.LOGGER.log(Level.SEVERE, "Failed to build merged resource pack", e);
        }
    }

    public boolean isMergedReady() {
        return AbyssalLib.CONFIG.rp.merge.get() && mergedPackPath != null && mergedPackUuid != null && mergedPackHash != null;
    }

    public UUID getMergedPackUuid() {
        return mergedPackUuid;
    }

    public String getMergedPackHash() {
        return mergedPackHash;
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void registerResourcePack(String pluginid, Path resourcePackFile) {
        registeredPaths.put(pluginid, resourcePackFile);
    }

    public void unregisterResourcePack(String pluginid) {
        registeredPaths.remove(pluginid);
    }

    public String getUrl(String pluginId) {
        return getUrl(pluginId, null);
    }

    public String getUrl(String pluginId, String hostOverride) {
        String targetHost = hostOverride != null ? hostOverride : this.host;
        return protocol + "://" + targetHost + ":" + port + "/" + pluginId + "/resourcepack.zip";
    }

    public Path getPath(String pluginId) {
        return registeredPaths.get(pluginId);
    }

    public Set<String> registeredPluginIDs() {
        return registeredPaths.keySet();
    }
}