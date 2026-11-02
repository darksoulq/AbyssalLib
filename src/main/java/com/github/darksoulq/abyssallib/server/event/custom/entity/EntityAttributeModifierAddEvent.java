package com.github.darksoulq.abyssallib.server.event.custom.entity;

import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttribute;
import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * An event called when a new modifier is added to an entity's attribute.
 * This event is {@link Cancellable}, allowing listeners to prevent the modifier
 * from being applied or to swap the modifier for a different one.
 */
public class EntityAttributeModifierAddEvent extends Event implements Cancellable {

    /**
     * The handler list for this event. Required by Bukkit's event system.
     */
    private static final HandlerList handlers = new HandlerList();

    /**
     * The entity receiving the attribute modifier.
     */
    private final Entity entity;

    /**
     * The attribute to which the modifier is being added.
     */
    private final CustomAttribute attribute;

    /**
     * The modifier object containing the value and operation type.
     */
    private CustomAttributeModifier modifier;

    /**
     * The current cancellation state of this event.
     */
    private boolean isCancelled;

    /**
     * Constructs a new EntityAttributeModifierAddEvent.
     *
     * @param entity    The {@link Entity} receiving the modifier.
     * @param attribute The {@link CustomAttribute} instance being modified.
     * @param modifier  The {@link CustomAttributeModifier} object to be added.
     */
    public EntityAttributeModifierAddEvent(@NotNull Entity entity, @NotNull CustomAttribute attribute, @NotNull CustomAttributeModifier modifier) {
        this.entity = entity;
        this.attribute = attribute;
        this.modifier = modifier;
    }

    /**
     * Retrieves the entity involved in this event.
     *
     * @return The {@link Entity} receiving the modifier.
     */
    public @NotNull Entity getEntity() {
        return entity;
    }

    /**
     * Retrieves the specific attribute that the modifier is being applied to.
     *
     * @return The {@link CustomAttribute} definition.
     */
    public @NotNull CustomAttribute getAttribute() {
        return attribute;
    }

    /**
     * Retrieves the current modifier object that is proposed to be added.
     *
     * @return The {@link CustomAttributeModifier} instance.
     */
    public @NotNull CustomAttributeModifier getModifier() {
        return modifier;
    }

    /**
     * Sets a new modifier object to be added instead of the original one.
     *
     * @param modifier The replacement {@link CustomAttributeModifier} instance.
     */
    public void setModifier(@NotNull CustomAttributeModifier modifier) {
        this.modifier = modifier;
    }

    /**
     * Checks if the addition of the modifier has been cancelled.
     *
     * @return True if the event is cancelled.
     */
    @Override
    public boolean isCancelled() {
        return isCancelled;
    }

    /**
     * Sets the cancellation state of the event.
     *
     * @param v True to prevent the modifier from being added.
     */
    @Override
    public void setCancelled(boolean v) {
        this.isCancelled = v;
    }

    /**
     * Retrieves the list of handlers listening to this event instance.
     *
     * @return The {@link HandlerList} for this event.
     */
    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }

    /**
     * Provides a static method to retrieve the handler list, required by Bukkit.
     *
     * @return The static {@link HandlerList} for this event type.
     */
    public static HandlerList getHandlerList() {
        return handlers;
    }
}