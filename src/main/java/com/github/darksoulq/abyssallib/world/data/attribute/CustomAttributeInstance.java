package com.github.darksoulq.abyssallib.world.data.attribute;

import net.kyori.adventure.key.Key;
import org.bukkit.attribute.AttributeModifier.Operation;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents an active instance of an attribute on a specific entity.
 * Manages the base value and all applied modifiers to compute the final value.
 */
public class CustomAttributeInstance {
    /**
     * The attribute definition this instance represents.
     */
    private final CustomAttribute attribute;
    /**
     * The current un-modified base value.
     */
    private double baseValue;
    /**
     * Map of active modifiers applied to this instance, indexed by their unique key.
     */
    private final Map<Key, CustomAttributeModifier> modifiers = new LinkedHashMap<>();

    /**
     * Constructs a new attribute instance for an entity.
     *
     * @param attribute The attribute definition.
     * @param baseValue The initial base value.
     */
    public CustomAttributeInstance(CustomAttribute attribute, double baseValue) {
        this.attribute = attribute;
        this.baseValue = baseValue;
    }

    /**
     * Retrieves the attribute definition associated with this instance.
     *
     * @return The {@link CustomAttribute}.
     */
    public CustomAttribute getAttribute() {
        return attribute;
    }

    /**
     * Retrieves the raw base value without applying any modifiers.
     *
     * @return The base value.
     */
    public double getBaseValue() {
        return baseValue;
    }

    /**
     * Sets the un-modified base value of this attribute instance.
     *
     * @param baseValue The new base value.
     */
    public void setBaseValue(double baseValue) {
        this.baseValue = baseValue;
    }

    /**
     * Adds a modifier to this attribute instance.
     *
     * @param modifier The {@link CustomAttributeModifier} to add.
     */
    public void addModifier(CustomAttributeModifier modifier) {
        modifiers.put(modifier.key(), modifier);
    }

    /**
     * Removes a specific modifier from this attribute instance using its key.
     *
     * @param key The unique {@link Key} of the modifier to remove.
     */
    public void removeModifier(Key key) {
        modifiers.remove(key);
    }

    /**
     * Retrieves a specific modifier applied to this instance.
     *
     * @param key The unique {@link Key} of the modifier.
     * @return The {@link CustomAttributeModifier}, or null if not found.
     */
    public CustomAttributeModifier getModifier(Key key) {
        return modifiers.get(key);
    }

    /**
     * Retrieves all active modifiers on this instance.
     *
     * @return A collection of {@link CustomAttributeModifier}s.
     */
    public Collection<CustomAttributeModifier> getModifiers() {
        return modifiers.values();
    }

    /**
     * Calculates and returns the final value of this attribute after applying all modifiers.
     *
     * @return The final computed value.
     */
    public double getValue() {
        double value = baseValue;

        for (CustomAttributeModifier mod : modifiers.values()) {
            if (mod.operation() == Operation.ADD_NUMBER) {
                value += mod.amount();
            }
        }

        double addedBase = value;

        for (CustomAttributeModifier mod : modifiers.values()) {
            if (mod.operation() == Operation.ADD_SCALAR) {
                addedBase += value * mod.amount();
            }
        }
        value = addedBase;

        for (CustomAttributeModifier mod : modifiers.values()) {
            if (mod.operation() == Operation.MULTIPLY_SCALAR_1) {
                value += value * mod.amount();
            }
        }

        return value;
    }
}