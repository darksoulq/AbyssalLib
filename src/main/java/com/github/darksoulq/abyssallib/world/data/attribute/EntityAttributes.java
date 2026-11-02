package com.github.darksoulq.abyssallib.world.data.attribute;

import com.github.darksoulq.abyssallib.server.event.EventBus;
import com.github.darksoulq.abyssallib.server.event.custom.entity.EntityAttributeChangeEvent;
import com.github.darksoulq.abyssallib.server.event.custom.entity.EntityAttributeModifierAddEvent;
import com.github.darksoulq.abyssallib.server.event.custom.entity.EntityAttributeModifierRemoveEvent;
import com.github.darksoulq.abyssallib.server.registry.Registries;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class EntityAttributes {

    private static final Map<UUID, EntityAttributes> CACHE = new HashMap<>();

    private final UUID uuid;
    private LivingEntity entity;

    private final Map<Key, CustomAttributeInstance> instances = new HashMap<>();

    private EntityAttributes(UUID uuid) {
        this.uuid = uuid;
        Entity e = Bukkit.getEntity(uuid);
        if (e instanceof LivingEntity le) {
            this.entity = le;
        }
    }

    private EntityAttributes(LivingEntity entity) {
        this.uuid = entity.getUniqueId();
        this.entity = entity;
    }

    public static EntityAttributes of(LivingEntity entity) {
        EntityAttributes attrs = CACHE.get(entity.getUniqueId());
        if (attrs == null) {
            attrs = new EntityAttributes(entity);
            CACHE.put(entity.getUniqueId(), attrs);
        } else {
            attrs.entity = entity;
        }
        return attrs;
    }

    public static EntityAttributes of(UUID uuid) {
        EntityAttributes attrs = CACHE.get(uuid);
        if (attrs == null) {
            attrs = new EntityAttributes(uuid);
            CACHE.put(uuid, attrs);
        } else if (attrs.entity == null) {
            Entity e = Bukkit.getEntity(uuid);
            if (e instanceof LivingEntity le) {
                attrs.entity = le;
            }
        }
        return attrs;
    }

    private void validate(CustomAttribute attr) {
        if (Registries.ATTRIBUTES.get(attr.key().asString()) == null) {
            throw new IllegalArgumentException("Cannot interact with unregistered attribute: " + attr.key().asString());
        }
    }

    public CustomAttributeInstance getInstance(CustomAttribute attr) {
        validate(attr);
        return instances.computeIfAbsent(attr.key(), k -> {
            double base = attr.defaultValue();
            if (entity != null) {
                NamespacedKey nsk = NamespacedKey.fromString(attr.key().asString());
                if (nsk != null) {
                    Double stored = entity.getPersistentDataContainer().get(nsk, PersistentDataType.DOUBLE);
                    if (stored != null) {
                        base = stored;
                    }
                }
            }
            return new CustomAttributeInstance(attr, base);
        });
    }

    public void setBaseValue(CustomAttribute attr, double value) {
        validate(attr);
        if (entity != null) {
            double oldBase = getBaseValue(attr);
            EntityAttributeChangeEvent event = EventBus.post(new EntityAttributeChangeEvent(entity, attr, oldBase, value));
            if (event.isCancelled()) {
                return;
            }
            value = event.getNewValue();

            NamespacedKey nsk = NamespacedKey.fromString(attr.key().asString());
            if (nsk != null) {
                entity.getPersistentDataContainer().set(nsk, PersistentDataType.DOUBLE, value);
            }
        }

        getInstance(attr).setBaseValue(value);
    }

    public void addModifier(CustomAttribute attr, CustomAttributeModifier modifier) {
        validate(attr);
        CustomAttributeModifier modObj = modifier;

        if (entity != null) {
            EntityAttributeModifierAddEvent event = EventBus.post(new EntityAttributeModifierAddEvent(entity, attr, modObj));
            if (event.isCancelled()) {
                return;
            }
            modObj = event.getModifier();
        }

        getInstance(attr).addModifier(modObj);
    }

    public void removeModifier(CustomAttribute attr, Key id) {
        validate(attr);
        CustomAttributeInstance instance = getInstance(attr);
        CustomAttributeModifier existing = instance.getModifier(id);

        if (existing == null) {
            return;
        }

        if (entity != null) {
            EntityAttributeModifierRemoveEvent event = EventBus.post(new EntityAttributeModifierRemoveEvent(entity, attr, existing));
            if (event.isCancelled()) {
                return;
            }
        }

        instance.removeModifier(id);
    }

    public boolean has(CustomAttribute attr) {
        validate(attr);
        if (instances.containsKey(attr.key())) return true;

        if (entity != null) {
            NamespacedKey nsk = NamespacedKey.fromString(attr.key().asString());
            if (nsk != null) {
                return entity.getPersistentDataContainer().has(nsk, PersistentDataType.DOUBLE);
            }
        }
        return false;
    }

    public double getBaseValue(CustomAttribute attr) {
        return getInstance(attr).getBaseValue();
    }

    public double getValue(CustomAttribute attr) {
        return getInstance(attr).getValue();
    }

    public Map<String, Double> getAllAttributes() {
        Map<String, Double> result = new HashMap<>();
        if (entity != null) {
            PersistentDataContainer pdc = entity.getPersistentDataContainer();
            for (NamespacedKey key : pdc.getKeys()) {
                String kStr = key.asString();
                if (Registries.ATTRIBUTES.get(kStr) != null) {
                    Double val = pdc.get(key, PersistentDataType.DOUBLE);
                    if (val != null) {
                        result.put(kStr, val);
                    }
                }
            }
        }
        return result;
    }

    public void delete() {
        CACHE.remove(uuid);
        instances.clear();

        if (entity != null) {
            PersistentDataContainer pdc = entity.getPersistentDataContainer();
            for (NamespacedKey key : pdc.getKeys()) {
                if (Registries.ATTRIBUTES.get(key.asString()) != null) {
                    pdc.remove(key);
                }
            }
        }
        entity = null;
    }

    public void unload() {
        CACHE.remove(uuid);
        instances.clear();
        entity = null;
    }

    public static void unloadIfCached(UUID uuid) {
        EntityAttributes attrs = CACHE.remove(uuid);
        if (attrs != null) {
            attrs.instances.clear();
            attrs.entity = null;
        }
    }

    public static void unloadAll() {
        for (EntityAttributes attrs : CACHE.values()) {
            attrs.instances.clear();
            attrs.entity = null;
        }
        CACHE.clear();
    }
}