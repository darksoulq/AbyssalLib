package com.github.darksoulq.abyssallib.world.entity;

import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttribute;
import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttributeInstance;
import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttributeModifier;
import com.github.darksoulq.abyssallib.world.data.attribute.EntityAttributes;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DefaultAttributes {
    private final Map<Attribute, Double> attributes = new HashMap<>();
    private final Map<Attribute, List<AttributeModifier>> modifiers = new HashMap<>();

    private final Map<CustomAttribute, Double> customAttributes = new HashMap<>();
    private final Map<CustomAttribute, List<CustomAttributeModifier>> customModifiers = new HashMap<>();

    public DefaultAttributes set(Attribute attribute, double value) {
        attributes.put(attribute, value);
        return this;
    }

    public DefaultAttributes addModifier(Attribute attribute, AttributeModifier modifier) {
        modifiers.computeIfAbsent(attribute, k -> new ArrayList<>()).add(modifier);
        return this;
    }

    public DefaultAttributes set(CustomAttribute attribute, double value) {
        customAttributes.put(attribute, value);
        return this;
    }

    public DefaultAttributes addModifier(CustomAttribute attribute, CustomAttributeModifier modifier) {
        customModifiers.computeIfAbsent(attribute, k -> new ArrayList<>()).add(modifier);
        return this;
    }

    public void apply(LivingEntity entity) {
        for (Map.Entry<Attribute, Double> entry : attributes.entrySet()) {
            AttributeInstance instance = entity.getAttribute(entry.getKey());
            if (instance != null) {
                instance.setBaseValue(entry.getValue());
                for (AttributeModifier mod : instance.getModifiers()) {
                    instance.removeModifier(mod);
                }
            }
        }
        for (Map.Entry<Attribute, List<AttributeModifier>> entry : modifiers.entrySet()) {
            AttributeInstance instance = entity.getAttribute(entry.getKey());
            if (instance != null) {
                for (AttributeModifier modifier : entry.getValue()) {
                    instance.addModifier(modifier);
                }
            }
        }

        if (!customAttributes.isEmpty() || !customModifiers.isEmpty()) {
            EntityAttributes entityAttributes = EntityAttributes.of(entity);

            for (Map.Entry<CustomAttribute, Double> entry : customAttributes.entrySet()) {
                entityAttributes.setBaseValue(entry.getKey(), entry.getValue());
                CustomAttributeInstance customInstance = entityAttributes.getInstance(entry.getKey());
                if (customInstance != null) {
                    for (CustomAttributeModifier mod : customInstance.getModifiers()) {
                        entityAttributes.removeModifier(entry.getKey(), mod.key());
                    }
                }
            }

            for (Map.Entry<CustomAttribute, List<CustomAttributeModifier>> entry : customModifiers.entrySet()) {
                for (CustomAttributeModifier modifier : entry.getValue()) {
                    entityAttributes.addModifier(entry.getKey(), modifier);
                }
            }
        }
    }
}