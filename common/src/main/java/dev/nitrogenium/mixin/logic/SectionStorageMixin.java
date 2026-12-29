package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.logic.Haunts;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** See {@link Haunts}. */
@Mixin(SectionStorage.class)
public abstract class SectionStorageMixin implements Haunts {
	@Unique
	private static final Object[] nitrogenium$none = {};
	@Shadow
	@Final
	protected LevelHeightAccessor levelHeightAccessor;
	@Unique
	private final Long2ObjectOpenHashMap<Object[]> nitrogenium$columns = new Long2ObjectOpenHashMap<>();

	@Shadow
	protected abstract Optional<?> getOrLoad(long section);

	@Override
	public Object[] nitrogenium$column(int x, int z) {
		long key = ChunkPos.asLong(x, z);
		Object[] c = nitrogenium$columns.get(key);
		if (c != null) return c;
		List<Object> all = null;
		for (int y = levelHeightAccessor.getMinSectionY(); y <= levelHeightAccessor.getMaxSectionY(); y++) {
			Optional<?> o = getOrLoad(SectionPos.asLong(x, y, z));
			if (o.isEmpty()) continue;
			if (all == null) all = new ArrayList<>(4);
			all.add(o.get());
		}
		c = all == null ? nitrogenium$none : all.toArray();
		nitrogenium$columns.put(key, c);
		return c;
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;put(JLjava/lang/Object;)Ljava/lang/Object;", remap = false))
	private Object nitrogenium$put(Long2ObjectMap<Object> map, long section, Object value, Operation<Object> original) {
		nitrogenium$columns.remove(ChunkPos.asLong(SectionPos.x(section), SectionPos.z(section)));
		return original.call(map, section, value);
	}
}
