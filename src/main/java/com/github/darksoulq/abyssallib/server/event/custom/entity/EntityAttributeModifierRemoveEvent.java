package com.github.darksoulq.abyssallib.server.event.custom.entity;

import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttribute;
import com.github.darksoulq.abyssallib.world.data.attribute.CustomAttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * An event called when an existing modifier is being removed from an entity's attribute.
 * This event is {@link Cancellable}, allowing listeners to prevent the removal of
 * the modifier.
 */
public class EntityAttributeModifierRemoveEvent extends Event implements Cancellable {

    /**
     * The handler list for this event. Required by Bukkit's event system.
     */
    private static final HandlerList handlers = new HandlerList();

    /**
     * The entity from which the modifier is being removed.
     */
    private final Entity entity;

    /**
     * The attribute that the modifier is currently attached to.
     */
    private final CustomAttribute attribute;

    /**
     * The specific modifier object that is slated for removal.
     */
    private final CustomAttributeModifier modifier;

    /**
     * The current cancellation state of this event.
     */
    private boolean isCancelled;

    /**
     * Constructs a new EntityAttributeModifierRemoveEvent.
     *
     * @param entity    The {@link Entity} losing the modifier.
     * @param attribute The {@link CustomAttribute} instance being updated.
     * @param modifier  The {@link CustomAttributeModifier} instance that was found and is being removed.
     */
    public EntityAttributeModifierRemoveEvent(@NotNull Entity entity, @NotNull CustomAttribute attribute, @NotNull CustomAttributeModifier modifier) {
        this.entity = entity;
        this.attribute = attribute;
        this.modifier = modifier;
    }

    /**
     * Retrieves the entity involved in this event.
     *
     * @return The {@link Entity} whose attribute is being updated.
     */
    public @NotNull Entity getEntity() {
        return entity;
    }

    /**
     * Retrieves the specific attribute that the modifier is currently influencing.
     *
     * @return The {@link CustomAttribute} definition.
     */
    public @NotNull CustomAttribute getAttribute() {
        return attribute;
    }

    /**
     * Retrieves the modifier instance that is being removed.
     *
     * @return The {@link CustomAttributeModifier} instance.
     */
    public @NotNull CustomAttributeModifier getModifier() {
        return modifier;
    }

    /**
     * Checks whether the removal of this modifier has been cancelled.
     *
     * @return True if the removal is prevented.
     */
    @Override
    public boolean isCancelled() {
        return isCancelled;
    }

    /**
     * Sets the cancellation state of the event.
     *
     * @param v True to cancel the removal, keeping the modifier active.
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