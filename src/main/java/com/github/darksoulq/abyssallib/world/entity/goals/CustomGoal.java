package com.github.darksoulq.abyssallib.world.entity.goals;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import com.github.darksoulq.abyssallib.AbyssalLib;
import net.minecraft.util.Mth;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Mob;

import java.util.EnumSet;

public abstract class CustomGoal<T extends Mob> implements Goal<T> {
    private final GoalKey<T> key;
    private final EnumSet<GoalType> types;

    public CustomGoal(Class<T> mobClass, String keyName, EnumSet<GoalType> types) {
        this.key = GoalKey.of(mobClass, new NamespacedKey(AbyssalLib.PLUGIN_ID, keyName));
        this.types = types;
    }

    @Override
    public GoalKey<T> getKey() {
        return this.key;
    }

    @Override
    public EnumSet<GoalType> getTypes() {
        return this.types;
    }

    public boolean requiresUpdateEveryTick() {
        return false;
    }

    public boolean isInterruptable() {
        return true;
    }

    protected int adjustedTickDelay(int ticks) {
        return this.requiresUpdateEveryTick() ? ticks : reducedTickDelay(ticks);
    }

    protected static int reducedTickDelay(int ticks) {
        return Mth.positiveCeilDiv(ticks, 2);
    }
}