package dev.nitrogenium.mixin.memory;

import dev.nitrogenium.memory.States;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** The values and the neighbours of a state out of one table for the whole block, see {@link States}. */
@Mixin(StateHolder.class)
public abstract class StateHolderMixin<O, S> implements States.Placed {
	@Shadow
	@Final
	protected O owner;
	@Shadow
	@Final
	@Mutable
	private Reference2ObjectArrayMap<Property<?>, Comparable<?>> values;
	/** Null: the game's own maps are in use. */
	@Unique
	private States nitrogenium$all;
	@Unique
	private Comparable<?>[] nitrogenium$mine;
	@Unique
	private int nitrogenium$at;

	@Override
	public Map<Property<?>, Comparable<?>> nitrogenium$first() {
		return values;
	}

	@Override
	public void nitrogenium$place(States all, int at, Comparable<?>[] mine) {
		nitrogenium$mine = mine;
		nitrogenium$at = at;
		nitrogenium$all = all;
		values = null;
	}

	/** Called for every state of a block, one after the other: the first call puts all of them in their places. */
	@Inject(method = "populateNeighbours", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$place(Map<Map<Property<?>, Comparable<?>>, S> all, CallbackInfo ci) {
		if (nitrogenium$all != null || States.line(all)) ci.cancel();
	}

	@Unique
	private Comparable<?> nitrogenium$get(Property<?> key) {
		States all = nitrogenium$all;
		if (all == null) return values.get(key);
		int k = all.find(key);
		return k < 0 ? null : nitrogenium$mine[k];
	}

	@Inject(method = "getProperties", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$names(CallbackInfoReturnable<Collection<Property<?>>> cir) {
		if (nitrogenium$all != null) cir.setReturnValue(nitrogenium$all.names());
	}

	/**
	 * @author Nitrogenium
	 * @reason one table for the whole block
	 */
	@Overwrite
	public <T extends Comparable<T>> boolean hasProperty(Property<T> key) {
		return nitrogenium$get(key) != null;
	}

	/**
	 * @author Nitrogenium
	 * @reason one table for the whole block
	 */
	@SuppressWarnings("unchecked")
	@Overwrite
	public <T extends Comparable<T>> T getValue(Property<T> key) {
		Comparable<?> v = nitrogenium$get(key);
		if (v == null) throw new IllegalArgumentException("Cannot get property " + key + " as it does not exist in " + owner);
		return (T) v;
	}

	/**
	 * @author Nitrogenium
	 * @reason one table for the whole block
	 */
	@SuppressWarnings("unchecked")
	@Overwrite
	public <T extends Comparable<T>> Optional<T> getOptionalValue(Property<T> key) {
		return Optional.ofNullable((T) nitrogenium$get(key));
	}

	@Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
	private <T extends Comparable<T>, V extends T> void nitrogenium$set(Property<T> key, V value, CallbackInfoReturnable<S> cir) {
		States all = nitrogenium$all;
		if (all == null) return;
		int k = all.find(key);
		if (k < 0) throw new IllegalArgumentException("Cannot set property " + key + " as it does not exist in " + owner);
		cir.setReturnValue(nitrogenium$with(all, k, key, value));
	}

	@SuppressWarnings("unchecked")
	@Inject(method = "trySetValue", at = @At("HEAD"), cancellable = true)
	private <T extends Comparable<T>, V extends T> void nitrogenium$trySet(Property<T> key, V value, CallbackInfoReturnable<S> cir) {
		States all = nitrogenium$all;
		if (all == null) return;
		int k = all.find(key);
		cir.setReturnValue(k < 0 ? (S) this : nitrogenium$with(all, k, key, value));
	}

	@SuppressWarnings("unchecked")
	@Unique
	private S nitrogenium$with(States all, int k, Property<?> key, Object value) {
		Comparable<?> now = nitrogenium$mine[k];
		if (now == value || now.equals(value)) return (S) this;
		Object to = all.with(nitrogenium$at, k, value);
		if (to == null) throw new IllegalArgumentException("Cannot set property " + key + " to " + value + " on " + owner + ", it is not an allowed value");
		return (S) to;
	}

	@Inject(method = "getValues", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$map(CallbackInfoReturnable<Map<Property<?>, Comparable<?>>> cir) {
		if (nitrogenium$all != null) cir.setReturnValue(nitrogenium$all.map(nitrogenium$mine));
	}
}
