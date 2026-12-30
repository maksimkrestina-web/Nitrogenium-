package dev.nitrogenium.mixin.logic;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.EnumSet;
import java.util.Set;

/** What a mob does next: the same goals in the same order, in a row instead of a hash set, their controls as bits. */
@Mixin(GoalSelector.class)
public abstract class GoalSelectorMixin {
	@Unique
	private static final WrappedGoal[] nitrogenium$none = {};
	@Unique
	private static final Goal.Flag[] nitrogenium$flags = Goal.Flag.values();
	@Shadow
	@Final
	private Set<WrappedGoal> availableGoals;
	@Shadow
	@Final
	private EnumSet<Goal.Flag> disabledFlags;
	@Unique
	private WrappedGoal[] nitrogenium$all = nitrogenium$none;
	/** Who holds a control. */
	@Unique
	private final WrappedGoal[] nitrogenium$holds = new WrappedGoal[nitrogenium$flags.length];

	@Shadow
	public abstract void tickRunningGoals(boolean all);

	/** The goals in a row; made again when one was added (it is the last then) or taken away. */
	@Unique
	private WrappedGoal[] nitrogenium$all() {
		WrappedGoal[] a = nitrogenium$all;
		Set<WrappedGoal> s = availableGoals;
		int n = s.size();
		if (a.length == n && (n == 0 || s instanceof ObjectLinkedOpenHashSet<WrappedGoal> l && l.last() == a[n - 1])) return a;
		return nitrogenium$all = s.toArray(nitrogenium$none);
	}

	@Unique
	private static int nitrogenium$mask(EnumSet<Goal.Flag> set) {
		int m = 0;
		if (!set.isEmpty()) for (int i = 0; i < nitrogenium$flags.length; i++) if (set.contains(nitrogenium$flags[i])) m |= 1 << i;
		return m;
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$tick(CallbackInfo ci) {
		ci.cancel();
		WrappedGoal[] all = nitrogenium$all();
		for (WrappedGoal g : all) {
			if (g.isRunning() && (!disabledFlags.isEmpty() && (nitrogenium$mask(g.getFlags()) & nitrogenium$mask(disabledFlags)) != 0 || !g.canContinueToUse())) g.stop();
		}
		WrappedGoal[] holds = nitrogenium$holds;
		for (int i = 0; i < holds.length; i++) if (holds[i] != null && !holds[i].isRunning()) holds[i] = null;
		all = nitrogenium$all();
		search:
		for (WrappedGoal g : all) {
			if (g.isRunning()) continue;
			int m = nitrogenium$mask(g.getFlags());
			if (!disabledFlags.isEmpty() && (m & nitrogenium$mask(disabledFlags)) != 0) continue;
			for (int i = 0; i < holds.length; i++) {
				if ((m & 1 << i) != 0 && !(holds[i] == null ? g.getPriority() < Integer.MAX_VALUE : holds[i].canBeReplacedBy(g))) continue search;
			}
			if (!g.canUse()) continue;
			for (int i = 0; i < holds.length; i++) {
				if ((m & 1 << i) == 0) continue;
				if (holds[i] != null) holds[i].stop();
				holds[i] = g;
			}
			g.start();
		}
		tickRunningGoals(true);
	}

	@Inject(method = "tickRunningGoals", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$running(boolean every, CallbackInfo ci) {
		ci.cancel();
		for (WrappedGoal g : nitrogenium$all()) if (g.isRunning() && (every || g.requiresUpdateEveryTick())) g.tick();
	}
}
