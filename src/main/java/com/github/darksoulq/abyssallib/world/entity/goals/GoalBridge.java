package com.github.darksoulq.abyssallib.world.entity.goals;

import com.destroystokyo.paper.entity.ai.GoalType;
import java.util.EnumSet;

public class GoalBridge<T extends org.bukkit.entity.Mob> extends net.minecraft.world.entity.ai.goal.Goal {
    private final CustomGoal<T> customGoal;

    public GoalBridge(CustomGoal<T> customGoal) {
        this.customGoal = customGoal;
        this.setFlags(this.mapFlags(customGoal.getTypes()));
    }

    private EnumSet<Flag> mapFlags(EnumSet<GoalType> types) {
        EnumSet<Flag> flags = EnumSet.noneOf(Flag.class);
        if (types.contains(GoalType.MOVE)) flags.add(Flag.MOVE);
        if (types.contains(GoalType.LOOK)) flags.add(Flag.LOOK);
        if (types.contains(GoalType.JUMP)) flags.add(Flag.JUMP);
        if (types.contains(GoalType.TARGET)) flags.add(Flag.TARGET);
        return flags;
    }

    @Override
    public boolean canUse() {
        return this.customGoal.shouldActivate();
    }

    @Override
    public boolean canContinueToUse() {
        return this.customGoal.shouldStayActive();
    }

    @Override
    public boolean isInterruptable() {
        return this.customGoal.isInterruptable();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return this.customGoal.requiresUpdateEveryTick();
    }

    @Override
    public void start() {
        this.customGoal.start();
    }

    @Override
    public void stop() {
        this.customGoal.stop();
    }

    @Override
    public void tick() {
        this.customGoal.tick();
    }

    public CustomGoal<T> getCustomGoal() {
        return this.customGoal;
    }
}