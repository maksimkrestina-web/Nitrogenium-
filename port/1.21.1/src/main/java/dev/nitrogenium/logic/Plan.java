package dev.nitrogenium.logic;

import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The behaviours of a mob in the order the game tries them, laid out flat. */
public final class Plan {
	public final Activity[] activities;
	public final BehaviorControl<?>[][] behaviors;
	/** Whether the activity of a group is going on. */
	public final boolean[] on;
	public final BehaviorControl<?>[] running;

	public Plan(Iterable<? extends Map<Activity, ? extends Set<? extends BehaviorControl<?>>>> priorities, Set<Activity> active) {
		List<Activity> a = new ArrayList<>();
		List<BehaviorControl<?>[]> b = new ArrayList<>();
		int n = 0;
		for (Map<Activity, ? extends Set<? extends BehaviorControl<?>>> m : priorities) {
			for (Map.Entry<Activity, ? extends Set<? extends BehaviorControl<?>>> e : m.entrySet()) {
				a.add(e.getKey());
				b.add(e.getValue().toArray(new BehaviorControl<?>[0]));
				n += e.getValue().size();
			}
		}
		activities = a.toArray(new Activity[0]);
		behaviors = b.toArray(new BehaviorControl<?>[0][]);
		on = new boolean[activities.length];
		running = new BehaviorControl<?>[n];
		update(active);
	}

	public void update(Set<Activity> active) {
		for (int i = 0; i < on.length; i++) on[i] = active.contains(activities[i]);
	}
}
