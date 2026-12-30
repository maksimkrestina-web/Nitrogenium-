package dev.nitrogenium.gen;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * The rules of several mods in one. TerraBlender, which most mods with biomes of their own build upon, lets a block ask the
 * rules of the mod its biome comes from, and if these have nothing to say, the usual ones. Which mod that is is known
 * beforehand, so such rules can be looked through like any others.
 */
final class Mixed<R> {
	private static final String TYPE = "terrablender.worldgen.surface.NamespacedSurfaceRuleSource";
	private static Class<?> type;
	private static Method usual, special;

	final R base;
	/** by the name of the mod */
	final Map<String, R> others;

	private Mixed(R base, Map<String, R> others) {
		this.base = base;
		this.others = others;
	}

	/** null: these are not mixed. */
	@SuppressWarnings("unchecked")
	static <R> Mixed<R> of(R rule) {
		Class<?> c = rule.getClass();
		if (c != type && !c.getName().equals(TYPE)) return null;
		try {
			if (c != type) {
				usual = c.getMethod("base");
				special = c.getMethod("sources");
				type = c;
			}
			return usual.invoke(rule) instanceof Object b && special.invoke(rule) instanceof Map<?, ?> m ? new Mixed<>((R) b, (Map<String, R>) m) : null;
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	/** The rules that come before the usual ones in a biome; null: none. */
	R own(Holder<Biome> biome) {
		String name = biome.getRegisteredName();
		int i = name.indexOf(':');
		return i < 0 ? null : others.get(name.substring(0, i));
	}
}
