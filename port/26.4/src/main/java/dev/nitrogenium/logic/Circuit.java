package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a block state means to redstone, worked out once per state: whether it gives power and how much on each side,
 * whether power passes through it, whether it listens to its neighbours. Whatever depends on more than the state (a
 * comparator's memory, for one) is marked and asked from the game every time.
 */
public final class Circuit {
	/** Implemented by the game's block states. */
	public interface Holder {
		Circuit nitrogenium$circuit();
	}

	private static final Own SIGNAL = new Own(Samples.Signal.class, BlockBehaviour.class);
	private static final Own DIRECT = new Own(Samples.Direct.class, BlockBehaviour.class);
	private static final Own HEARS = new Own(Samples.Hears.class, BlockBehaviour.class);
	private static final Own SHAPES = new Own(Samples.Shapes.class, BlockBehaviour.class);
	private static final Direction[] SIDES = Direction.values();
	private static final byte ASK = -1;

	/** Bits of {@link #fact} for anything but dust. */
	static final int CONDUCTS = 1;
	static final int ASKS = 2;
	static final int SOURCE = 4;
	public static final int HEARS_BIT = 8;

	/**
	 * Goes up with every change of a block anywhere, except when dust only grows brighter or darker: what connects to
	 * what is the same as long as this number is.
	 */
	public static int structure;

	/** Implemented by the game's chunk sections: {@link #fact} of every block once the section has been asked often. */
	public interface Board {
		byte[] nitrogenium$board();
	}

	/** Changes something when a neighbour does. */
	public final boolean hears;
	/** Changes its shape with its neighbours. */
	public final boolean shapes;
	/** Dust: which ways it goes, as one number. */
	public final byte links;
	/** All of it in eight bits: below zero dust with its power, else the bits above. */
	public final byte fact;
	/** Redstone dust. */
	public final boolean wire;
	/** Gives power, or may do so. */
	public final boolean source;
	/** 1 lets power through, 0 does not, -1 the game has to say. */
	final byte conducts;
	private final byte[] weak;
	private final byte[] strong;

	private Circuit(BlockState s) {
		Class<?> type = s.getBlock().getClass();
		hears = HEARS.in(type);
		shapes = SHAPES.in(type);
		wire = s.getBlock() instanceof RedstoneWireBlock;
		byte c = ASK;
		try {
			Form.Probe p = new Form.Probe();
			boolean b = s.isRedstoneConductor(p.world, p.place);
			if (!p.asked) c = (byte) (b ? 1 : 0);
		} catch (Throwable t) {
			// asked every time
		}
		conducts = c;
		byte[] w = null, d = null;
		if (!wire && (SIGNAL.in(type) || DIRECT.in(type))) {
			w = new byte[6];
			d = new byte[6];
			// other mods' blocks may keep more than their state
			boolean known = type.getName().startsWith("net.minecraft.");
			for (Direction side : SIDES) {
				int i = side.ordinal();
				w[i] = known ? probe(s, side, false) : ASK;
				d[i] = known ? probe(s, side, true) : ASK;
			}
		}
		weak = w;
		strong = d;
		source = w != null;
		boolean dust = s.getBlock() == Blocks.REDSTONE_WIRE;
		links = dust ? (byte) (((s.getValue(RedstoneWireBlock.NORTH).ordinal() * 3 + s.getValue(RedstoneWireBlock.EAST).ordinal()) * 3 + s.getValue(RedstoneWireBlock.SOUTH).ordinal()) * 3 + s.getValue(RedstoneWireBlock.WEST).ordinal()) : -1;
		if (dust) fact = (byte) (0x80 | HEARS_BIT << 1 | s.getValue(RedstoneWireBlock.POWER));
		else fact = (byte) ((conducts == 1 ? CONDUCTS : conducts == 0 ? 0 : ASKS) | (source || wire ? SOURCE : 0) | (hears ? HEARS_BIT : 0));
	}

	/** Whether a change from one state to the other can matter to what connects to what. */
	public static void changed(BlockState from, BlockState to) {
		if (from != to) {
			byte a = of(from).links;
			if (a < 0 || a != of(to).links) structure++;
		}
	}

	public static Circuit make(BlockState s) {
		return new Circuit(s);
	}

	private static byte probe(BlockState s, Direction side, boolean strong) {
		try {
			Form.Probe p = new Form.Probe();
			int v = strong ? s.getDirectSignal(p.world, p.place, side) : s.getSignal(p.world, p.place, side);
			return p.asked || v < 0 || v > 127 ? ASK : (byte) v;
		} catch (Throwable t) {
			return ASK;
		}
	}

	public static Circuit of(BlockState s) {
		return ((Holder) (Object) s).nitrogenium$circuit();
	}

	public boolean conducts(BlockState s, Level level, int x, int y, int z) {
		return conducts == 1 || conducts == ASK && s.isRedstoneConductor(level, new BlockPos(x, y, z));
	}

	/** Dust gives power by its connections; here it counts as a source to be asked. */
	int weak(BlockState s, Level level, int x, int y, int z, Direction side) {
		if (weak == null) return wire ? s.getSignal(level, new BlockPos(x, y, z), side) : 0;
		int v = weak[side.ordinal()];
		return v != ASK ? v : s.getSignal(level, new BlockPos(x, y, z), side);
	}

	int strong(BlockState s, Level level, int x, int y, int z, Direction side) {
		if (strong == null) return wire ? s.getDirectSignal(level, new BlockPos(x, y, z), side) : 0;
		int v = strong[side.ordinal()];
		return v != ASK ? v : s.getDirectSignal(level, new BlockPos(x, y, z), side);
	}
}
