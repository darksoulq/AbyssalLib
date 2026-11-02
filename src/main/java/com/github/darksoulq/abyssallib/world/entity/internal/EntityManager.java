package com.github.darksoulq.abyssallib.world.entity.internal;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.server.registry.Registries;
import com.github.darksoulq.abyssallib.world.entity.CustomEntity;
import com.github.darksoulq.abyssallib.world.entity.SpawnCategory;
import com.github.darksoulq.abyssallib.world.entity.sound.MobSoundType;
import com.github.darksoulq.abyssallib.world.entity.sound.MobSounds;
import com.github.darksoulq.abyssallib.world.entity.sound.SoundEntry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class EntityManager {

    private static final NamespacedKey ENTITY_ID_KEY = new NamespacedKey(AbyssalLib.getInstance(), "custom_entity_id");
    private static final Map<World, Map<SpawnCategory, Integer>> CATEGORY_COUNTS = new ConcurrentHashMap<>();
    private static final Map<UUID, CustomEntity> ACTIVE_ENTITIES = new ConcurrentHashMap<>();

    private static final Map<UUID, Long> IDLE_COOLDOWNS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> STEP_COOLDOWNS = new ConcurrentHashMap<>();
    private static final Map<UUID, Location> LAST_LOCATIONS = new ConcurrentHashMap<>();

    public static void load() {
        NaturalSpawnRegistry.load();
        NaturalSpawner.start();
        startSoundTicker();
    }

    public static void mark(LivingEntity entity, CustomEntity customEntity) {
        entity.getPersistentDataContainer().set(ENTITY_ID_KEY, PersistentDataType.STRING, customEntity.getId().asString());
        ACTIVE_ENTITIES.put(entity.getUniqueId(), customEntity);
    }

    public static void unmark(LivingEntity entity) {
        UUID uuid = entity.getUniqueId();
        ACTIVE_ENTITIES.remove(uuid);
        IDLE_COOLDOWNS.remove(uuid);
        STEP_COOLDOWNS.remove(uuid);
        LAST_LOCATIONS.remove(uuid);
    }

    public static CustomEntity resolve(Entity entity) {
        CustomEntity active = ACTIVE_ENTITIES.get(entity.getUniqueId());
        if (active != null) return active;
        if (!(entity instanceof LivingEntity living)) return null;
        String id = living.getPersistentDataContainer().get(ENTITY_ID_KEY, PersistentDataType.STRING);
        if (id == null) return null;
        CustomEntity resolved = Registries.ENTITIES.get(id);
        if (resolved != null) {
            ACTIVE_ENTITIES.put(entity.getUniqueId(), resolved);
        }
        return resolved;
    }

    public static void increment(World world, SpawnCategory category) {
        CATEGORY_COUNTS.computeIfAbsent(world, k -> new ConcurrentHashMap<>()).merge(category, 1, Integer::sum);
    }

    public static void decrement(World world, SpawnCategory category) {
        Map<SpawnCategory, Integer> map = CATEGORY_COUNTS.get(world);
        if (map != null) map.merge(category, -1, (a, b) -> Math.max(0, a + b));
    }

    public static int getCount(World world, SpawnCategory category) {
        Map<SpawnCategory, Integer> map = CATEGORY_COUNTS.get(world);
        return map == null ? 0 : map.getOrDefault(category, 0);
    }

    private static void startSoundTicker() {
        new BukkitRunnable() {
            @Override
            public void run() {
                long now = System.currentTimeMillis();
                for (Map.Entry<UUID, CustomEntity> entry : ACTIVE_ENTITIES.entrySet()) {
                    UUID uuid = entry.getKey();
                    CustomEntity custom = entry.getValue();
                    Entity entity = Bukkit.getEntity(uuid);

                    if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()) {
                        continue;
                    }

                    MobSounds sounds = custom.getSounds();
                    if (sounds == null) continue;

                    long lastIdle = IDLE_COOLDOWNS.getOrDefault(uuid, 0L);
                    if (now - lastIdle > 4000L && ThreadLocalRandom.current().nextDouble() < 0.02) {
                        SoundEntry idle = sounds.get(MobSoundType.IDLE);
                        if (idle != null) {
                            living.getWorld().playSound(living.getLocation(), idle.sound().asString(), SoundCategory.HOSTILE, idle.volume(), idle.pitch());
                        }
                        IDLE_COOLDOWNS.put(uuid, now);
                    }

                    Location current = living.getLocation();
                    Location last = LAST_LOCATIONS.get(uuid);

                    if (last != null && last.getWorld().equals(current.getWorld())) {
                        double dist = last.distanceSquared(current);
                        long lastStep = STEP_COOLDOWNS.getOrDefault(uuid, 0L);

                        if (dist > 0.6 && now - lastStep > 400L) {
                            SoundEntry step = sounds.get(MobSoundType.STEP);
                            if (step != null) {
                                living.getWorld().playSound(living.getLocation(), step.sound().asString(), SoundCategory.HOSTILE, step.volume(), step.pitch());
                            }
                            LAST_LOCATIONS.put(uuid, current);
                            STEP_COOLDOWNS.put(uuid, now);
                        } else if (dist > 0.6) {
                            LAST_LOCATIONS.put(uuid, current);
                        }
                    } else if (last == null || !last.getWorld().equals(current.getWorld())) {
                        LAST_LOCATIONS.put(uuid, current);
                    }
                }
            }
        }.runTaskTimer(AbyssalLib.getInstance(), 20L, 5L);
    }
}