package dev.nitrogenium.logic;

import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;

/** What sets the class of a body apart from the ordinary, as bits. */
public final class Kin {
	/** Runs into things by a rule of its own (boats, minecarts). */
	public static final int PICKY = 1;
	/** Others can stand on it or run into it (boats, shulkers). */
	public static final int HARD = 2;
	/** Watches every block it is in (ender pearls). */
	public static final int WATCHES = 4;
	/** Its box is not simply around its feet. */
	public static final int BOX = 8;
	/** Can stand on a liquid (striders). */
	public static final int FLOATS = 16;
	private static final int KNOWN = 1 << 30;

	private static final ClassValue<Integer> OF = new ClassValue<>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			int k = KNOWN;
			if (Samples.PICKY.in(type) || AbstractMinecart.class.isAssignableFrom(type)) k |= PICKY;
			if (Samples.HARD.in(type)) k |= HARD;
			if (Samples.WATCHES.in(type)) k |= WATCHES;
			if (Samples.BOX.in(type)) k |= BOX;
			if (net.minecraft.world.entity.LivingEntity.class.isAssignableFrom(type) && Samples.FLOATS.in(type)) k |= FLOATS;
			return k;
		}
	};

	private Kin() {
	}

	/** Never zero. */
	public static int of(Class<?> type) {
		return OF.get(type);
	}
}
