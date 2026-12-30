package dev.nitrogenium.gen;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Names of blocks in saved chunks. Every section of every chunk lists its blocks by name and properties, and the game
 * takes each of them apart and puts it together again; the same few hundred come back all the time and are remembered.
 */
public final class StateMemo implements Codec<BlockState> {
	private static final int LIMIT = 20000;

	private final Codec<BlockState> from;
	private final ConcurrentHashMap<CompoundTag, BlockState> read = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<BlockState, CompoundTag> written = new ConcurrentHashMap<>();

	public StateMemo(Codec<BlockState> from) {
		this.from = from;
	}

	@SuppressWarnings("unchecked")
	public static <T> Codec<T> of(Codec<T> codec, T example) {
		return example instanceof BlockState && !(codec instanceof StateMemo) ? (Codec<T>) new StateMemo((Codec<BlockState>) codec) : codec;
	}

	@Override
	public <T> DataResult<Pair<BlockState, T>> decode(DynamicOps<T> ops, T input) {
		if (ops != NbtOps.INSTANCE || !(input instanceof CompoundTag t)) return from.decode(ops, input);
		BlockState s = read.get(t);
		if (s != null) return DataResult.success(Pair.of(s, input));
		DataResult<Pair<BlockState, T>> r = from.decode(ops, input);
		// only what was understood without a complaint
		r.result().ifPresent(p -> {
			if (read.size() < LIMIT) read.put(t.copy(), p.getFirst());
		});
		return r;
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T> DataResult<T> encode(BlockState state, DynamicOps<T> ops, T prefix) {
		if (ops != NbtOps.INSTANCE || !(prefix instanceof EndTag)) return from.encode(state, ops, prefix);
		CompoundTag t = written.get(state);
		if (t != null) return DataResult.success((T) t.copy());
		DataResult<T> r = from.encode(state, ops, prefix);
		r.result().ifPresent(v -> {
			if ((Tag) v instanceof CompoundTag c && written.size() < LIMIT) written.put(state, c.copy());
		});
		return r;
	}
}
