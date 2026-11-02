package com.github.darksoulq.abyssallib.world.entity.internal;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.common.config.internal.PluginConfig;
import com.github.darksoulq.abyssallib.server.event.custom.entity.CustomEntitySpawnEvent;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.github.darksoulq.abyssallib.world.entity.SpawnCategory;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class NaturalSpawner implements Runnable {

    public static void start() {
        if (AbyssalLib.CONFIG.features.enableNaturalSpawning.get()) {
            Bukkit.getScheduler().runTaskTimer(AbyssalLib.getInstance(), new NaturalSpawner(), 200L, 20L);
        }
    }

    @Override
    public void run() {
        for (World world : Bukkit.getWorlds()) {
            List<Player> players = world.getPlayers();
            if (players.isEmpty()) continue;

            for (SpawnCategory category : SpawnCategory.values()) {
                List<CustomEntity> pool = NaturalSpawnRegistry.get(category);
                if (pool.isEmpty()) continue;

                int limit = getLimit(category, players.size());
                if (EntityManager.getCount(world, category) >= limit) continue;

                Player player = players.get(ThreadLocalRandom.current().nextInt(players.size()));
                Location loc = player.getLocation();

                int cx = (loc.getBlockX() >> 4) + ThreadLocalRandom.current().nextInt(-5, 6);
                int cz = (loc.getBlockZ() >> 4) + ThreadLocalRandom.current().nextInt(-5, 6);

                if (!world.isChunkLoaded(cx, cz)) continue;

                attemptSpawn(world, cx, cz, category, pool, players);
            }
        }
    }

    private void attemptSpawn(World world, int cx, int cz, SpawnCategory category, List<CustomEntity> pool, List<Player> players) {
        CustomEntity proto = weightedRandom(pool);
        if (proto == null || proto.getSpawnSettings() == null) return;

        CustomEntity.SpawnSettings s = proto.getSpawnSettings();
        Location base = findSpawnLocation(world, cx, cz, s, players);
        if (base == null) return;

        NamespacedKey biome = getBiomeKey(base);
        if (!s.biomes.isEmpty() && !s.biomes.contains(biome)) return;

        int packSize = ThreadLocalRandom.current().nextInt(s.minPack, s.maxPack + 1);

        proto.spawn(base, CustomEntitySpawnEvent.SpawnReason.NATURAL);

        for (int i = 1; i < packSize; i++) {
            int offX = base.getBlockX() + ThreadLocalRandom.current().nextInt(-8, 9);
            int offZ = base.getBlockZ() + ThreadLocalRandom.current().nextInt(-8, 9);

            if (!world.isChunkLoaded(offX >> 4, offZ >> 4)) continue;

            Location packLoc = getAccurateLocation(world, offX, offZ, s, players);
            if (packLoc != null) {
                proto.spawn(packLoc, CustomEntitySpawnEvent.SpawnReason.NATURAL);
            }
        }
    }

    private Location findSpawnLocation(World world, int cx, int cz, CustomEntity.SpawnSettings s, List<Player> players) {
        for (int attempt = 0; attempt < 5; attempt++) {
            int x = (cx << 4) + ThreadLocalRandom.current().nextInt(16);
            int z = (cz << 4) + ThreadLocalRandom.current().nextInt(16);
            Location loc = getAccurateLocation(world, x, z, s, players);
            if (loc != null) return loc;
        }
        return null;
    }

    private Location getAccurateLocation(World world, int x, int z, CustomEntity.SpawnSettings s, List<Player> players) {
        int y = world.getHighestBlockYAt(x, z, s.heightMap);

        if (s.placement == CustomEntity.SpawnPlacement.ON_GROUND) {
            int minYCheck = Math.max(s.minY, y - 10);
            while (y > minYCheck && !world.getBlockAt(x, y - 1, z).getType().isSolid()) {
                y--;
            }
        }

        if (y < s.minY || y > s.maxY) return null;

        Location loc = new Location(world, x + 0.5, y, z + 0.5);
        if (isValidSpawn(s, world, loc, players)) return loc;
        return null;
    }

    private boolean isValidSpawn(CustomEntity.SpawnSettings s, World world, Location loc, List<Player> players) {
        Block block = loc.getBlock();
        Block below = block.getRelative(0, -1, 0);
        int light = block.getLightLevel();

        if (light < s.minLight || light > s.maxLight) return false;
        if (s.requireSkyDarkness && world.getTime() < 13000) return false;
        if (s.requireSkyAccess && block.getLightFromSky() <= 0) return false;

        boolean valid = true;
        switch (s.placement) {
            case ON_GROUND -> {
                if (!below.getType().isSolid()) valid = false;
                for (int i = 0; i < 2; i++) {
                    if (!block.getRelative(0, i, 0).isPassable()) valid = false;
                }
                if (block.isLiquid() || block.getRelative(0, 1, 0).isLiquid()) valid = false;
            }
            case IN_WATER -> {
                if (block.getType() != Material.WATER || block.getRelative(0, 1, 0).getType() != Material.WATER) valid = false;
            }
            case IN_LAVA -> {
                if (block.getType() != Material.LAVA || !block.getRelative(0, 1, 0).isPassable()) valid = false;
            }
        }

        if (!valid) return false;

        for (Player p : players) {
            if (p.getWorld().equals(world) && p.getLocation().distanceSquared(loc) < 2304) {
                return false;
            }
        }
        return s.canSpawn == null || s.canSpawn.test(world, loc);
    }

    private int getLimit(SpawnCategory cat, int playerCount) {
        PluginConfig.SpawnLimits l = AbyssalLib.CONFIG.spawnLimits;
        int base = switch (cat) {
            case MONSTER -> l.monster.get();
            case CREATURE -> l.creature.get();
            case AMBIENT -> l.ambient.get();
            case WATER_CREATURE -> l.waterCreature.get();
            case WATER_AMBIENT -> l.waterAmbient.get();
        };
        return Math.max(1, base * playerCount / 2);
    }

    private NamespacedKey getBiomeKey(Location loc) {
        Biome biome = loc.getBlock().getBiome();
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME).getKey(biome);
    }

    private CustomEntity weightedRandom(List<CustomEntity> list) {
        int total = list.stream().mapToInt(e -> e.getSpawnSettings() != null ? e.getSpawnSettings().weight : 0).sum();
        int roll = ThreadLocalRandom.current().nextInt(total);
        int cur = 0;

        for (CustomEntity e : list) {
            if (e.getSpawnSettings() == null) continue;
            cur += e.getSpawnSettings().weight;
            if (roll < cur) return e;
        }
        return list.isEmpty() ? null : list.get(0);
    }
}