package com.github.darksoulq.abyssallib.world.entity;

import com.github.darksoulq.abyssallib.server.event.ActionResult;
import com.github.darksoulq.abyssallib.server.event.EventBus;
import com.github.darksoulq.abyssallib.server.event.custom.entity.CustomEntitySpawnEvent;
import com.github.darksoulq.abyssallib.server.util.hook.FMMHook;
import com.github.darksoulq.abyssallib.world.data.loot.LootTable;
import com.github.darksoulq.abyssallib.world.entity.internal.EntityManager;
import com.github.darksoulq.abyssallib.world.entity.sound.MobSounds;
import com.github.darksoulq.abyssallib.world.util.CTag;
import net.kyori.adventure.key.Key;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiPredicate;

public abstract class CustomEntity {

    private final Key id;
    private final EntityType baseType;
    private final SpawnCategory category;
    private final SpawnSettings spawnSettings;

    public CustomEntity(Key id, EntityType baseType, SpawnCategory category, SpawnSettings spawnSettings) {
        this.id = id;
        this.baseType = baseType;
        this.category = category;
        this.spawnSettings = spawnSettings;
    }

    public Key getId() {
        return id;
    }

    public EntityType getBaseType() {
        return baseType;
    }

    public SpawnCategory getCategory() {
        return category;
    }

    public SpawnSettings getSpawnSettings() {
        return spawnSettings;
    }

    public String getModelId() {
        return null;
    }

    public DefaultAttributes getAttributes() {
        return null;
    }

    public DefaultGoals getGoals() {
        return null;
    }

    public MobSounds getSounds() {
        return null;
    }

    public LootTable getLootTable() {
        return null;
    }

    public int getExpToDrop(@Nullable Entity killer) {
        return 0;
    }

    public void onSpawn(LivingEntity entity, CustomEntitySpawnEvent.SpawnReason reason) {}

    public ActionResult onDeath(LivingEntity entity, DamageSource damageSource) {
        return ActionResult.PASS;
    }

    public void onUnload(LivingEntity entity) {}

    public void onLoad(LivingEntity entity) {}

    public LivingEntity spawn(Location loc, CustomEntitySpawnEvent.SpawnReason reason) {
        Class<? extends Entity> clazz = baseType.getEntityClass();
        if (clazz == null || !LivingEntity.class.isAssignableFrom(clazz)) return null;

        LivingEntity living = (LivingEntity) loc.getWorld().spawn(loc, clazz, entity -> {
            LivingEntity l = (LivingEntity) entity;
            l.setSilent(true);
            EntityManager.mark(l, this);

            DefaultAttributes attrs = getAttributes();
            if (attrs != null) attrs.apply(l);
        });

        CustomEntitySpawnEvent event = EventBus.post(new CustomEntitySpawnEvent(this, living, reason));
        if (event.isCancelled()) {
            living.remove();
            return null;
        }

        onSpawn(living, reason);
        return living;
    }

    public void spawnFromInstance(Entity nativeEntity) {
        if (!(nativeEntity instanceof LivingEntity living)) return;

        living.setSilent(true);
        EntityManager.mark(living, this);

        DefaultAttributes attrs = getAttributes();
        if (attrs != null) attrs.apply(living);

        if (living instanceof Mob mob) {
            org.bukkit.Bukkit.getMobGoals().removeAllGoals(mob);
            DefaultGoals goals = getGoals();
            if (goals != null) goals.apply(mob);
        }

        FMMHook.applyModel(living, this);
        onLoad(living);
        EntityManager.increment(living.getWorld(), category);

        CustomEntitySpawnEvent event = EventBus.post(new CustomEntitySpawnEvent(this, living, CustomEntitySpawnEvent.SpawnReason.NATURAL));
        if (event.isCancelled()) {
            living.remove();
            return;
        }

        onSpawn(living, CustomEntitySpawnEvent.SpawnReason.NATURAL);
    }

    public static CustomEntity resolve(Entity entity) {
        return EntityManager.resolve(entity);
    }

    public static CTag getCTag(LivingEntity entity) {
        CustomData dta = ((CraftLivingEntity) entity).getHandle().get(DataComponents.CUSTOM_DATA);
        if (dta == null) dta = CustomData.EMPTY;
        CompoundTag tag = dta.copyTag();
        if (tag.getCompound("CustomData").isPresent()) {
            return new CTag(tag.getCompound("CustomData").get());
        }
        tag.put("CustomData", new CompoundTag());
        return new CTag(tag.getCompound("CustomData").get());
    }

    public static void setCTag(LivingEntity entity, CTag container) {
        CustomData data = ((CraftLivingEntity) entity).getHandle().get(DataComponents.CUSTOM_DATA);
        if (data == null) data = CustomData.EMPTY;
        CompoundTag tag = data.copyTag();
        tag.put("CustomData", container.toVanilla());
        ((CraftLivingEntity) entity).getHandle().setComponent(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static class SpawnSettings {
        public final int weight;
        public final int minPack;
        public final int maxPack;
        public final int minY;
        public final int maxY;
        public final int minLight;
        public final int maxLight;
        public final boolean requireSkyDarkness;
        public final boolean requireSkyAccess;
        public final SpawnPlacement placement;
        public final HeightMap heightMap;
        public final Set<NamespacedKey> biomes;
        public final BiPredicate<World, Location> canSpawn;

        private SpawnSettings(Builder builder) {
            this.weight = Math.max(0, builder.weight);
            this.minPack = Math.max(1, builder.minPack);
            this.maxPack = Math.max(this.minPack, builder.maxPack);
            this.minY = builder.minY;
            this.maxY = builder.maxY;
            this.minLight = builder.minLight;
            this.maxLight = builder.maxLight;
            this.requireSkyDarkness = builder.requireSkyDarkness;
            this.requireSkyAccess = builder.requireSkyAccess;
            this.placement = builder.placement;
            this.heightMap = builder.heightMap;
            this.biomes = builder.biomes;
            this.canSpawn = builder.canSpawn;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private int weight = 1;
            private int minPack = 1;
            private int maxPack = 1;
            private int minY = -64;
            private int maxY = 320;
            private int minLight = 0;
            private int maxLight = 15;
            private boolean requireSkyDarkness;
            private boolean requireSkyAccess;
            private SpawnPlacement placement = SpawnPlacement.ON_GROUND;
            private HeightMap heightMap = HeightMap.MOTION_BLOCKING_NO_LEAVES;
            private final Set<NamespacedKey> biomes = new HashSet<>();
            private BiPredicate<World, Location> canSpawn;

            public Builder weight(int weight) {
                this.weight = weight;
                return this;
            }

            public Builder pack(int min, int max) {
                this.minPack = min;
                this.maxPack = max;
                return this;
            }

            public Builder placement(SpawnPlacement placement) {
                this.placement = placement;
                return this;
            }

            public Builder heightRange(int minY, int maxY) {
                this.minY = minY;
                this.maxY = maxY;
                return this;
            }

            public Builder heightMap(HeightMap map) {
                this.heightMap = map;
                return this;
            }

            public Builder light(int min, int max) {
                this.minLight = min;
                this.maxLight = max;
                return this;
            }

            public Builder nightOnly() {
                this.requireSkyDarkness = true;
                this.maxLight = Math.min(this.maxLight, 7);
                return this;
            }

            public Builder requireSkyAccess() {
                this.requireSkyAccess = true;
                return this;
            }

            public Builder biome(NamespacedKey biome) {
                this.biomes.add(biome);
                return this;
            }

            public Builder biomes(Collection<NamespacedKey> biomes) {
                this.biomes.addAll(biomes);
                return this;
            }

            public Builder canSpawn(BiPredicate<World, Location> predicate) {
                this.canSpawn = predicate;
                return this;
            }

            public Builder groundMob() {
                this.placement = SpawnPlacement.ON_GROUND;
                this.heightMap = HeightMap.MOTION_BLOCKING_NO_LEAVES;
                return this;
            }

            public Builder waterMob() {
                this.placement = SpawnPlacement.IN_WATER;
                this.heightMap = HeightMap.OCEAN_FLOOR;
                return this;
            }

            public Builder lavaMob() {
                this.placement = SpawnPlacement.IN_LAVA;
                this.heightMap = HeightMap.MOTION_BLOCKING;
                return this;
            }

            public SpawnSettings build() {
                return new SpawnSettings(this);
            }
        }
    }

    public enum SpawnPlacement {
        ON_GROUND,
        IN_WATER,
        IN_LAVA
    }
}