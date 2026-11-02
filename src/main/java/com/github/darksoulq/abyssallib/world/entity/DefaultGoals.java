package com.github.darksoulq.abyssallib.world.entity;

import com.destroystokyo.paper.entity.ai.Goal;
import com.github.darksoulq.abyssallib.world.entity.goals.CustomGoal;
import com.github.darksoulq.abyssallib.world.entity.goals.GoalBridge;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftMob;
import org.bukkit.entity.Mob;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

public class DefaultGoals {
    private final Map<Integer, Function<Mob, Goal<Mob>>> goals = new LinkedHashMap<>();

    public DefaultGoals addGoal(int priority, Function<Mob, Goal<Mob>> goal) {
        this.goals.put(priority, goal);
        return this;
    }

    public void apply(Mob mob) {
        Bukkit.getMobGoals().removeAllGoals(mob);
        net.minecraft.world.entity.Mob nmsMob = ((CraftMob) mob).getHandle();

        for (Map.Entry<Integer, Function<Mob, Goal<Mob>>> entry : this.goals.entrySet()) {
            Goal<Mob> appliedGoal = entry.getValue().apply(mob);
            if (appliedGoal instanceof CustomGoal<Mob> customGoal) {
                //? if <=26.1 .2 {
                /*nmsMob.goalSelector.addGoal(entry.getKey(), new GoalBridge<>(customGoal));
                *///?} else {
                nmsMob.getGoalSelector().addGoal(entry.getKey(), new GoalBridge<>(customGoal));
                //?}
            } else {
                Bukkit.getMobGoals().addGoal(mob, entry.getKey(), appliedGoal);
            }
        }
    }
}