package dev.nitrogenium.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.BooleanSupplier;

/** One class per method we ask {@link Own} about; none of them is ever made. */
public final class Samples {
	/** Blocks that do something to a body inside them. */
	static final Own TOUCH = new Own(Touch.class, BlockBehaviour.class);
	/** Bodies others can stand on or run into. */
	static final Own HARD = new Own(Hard.class, Entity.class);
	/** Bodies with a rule of their own for what they run into. */
	static final Own PICKY = new Own(Picky.class, Entity.class);
	/** Bodies that watch every block they are in. */
	static final Own WATCHES = new Own(Watches.class, Entity.class);
	/** Bodies whose box is not simply around their feet. */
	static final Own BOX = new Own(Box.class, Entity.class);
	/** Bodies that can stand on a liquid. */
	static final Own FLOATS = new Own(Floats.class, LivingEntity.class);

	private Samples() {
	}

	private abstract static class Touch extends Block {
		Touch(Properties p) {
			super(p);
		}

		@Override
		protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean inside) {
		}
	}

	abstract static class Signal extends Block {
		Signal(Properties p) {
			super(p);
		}

		@Override
		protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
			return 0;
		}
	}

	abstract static class Direct extends Block {
		Direct(Properties p) {
			super(p);
		}

		@Override
		protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
			return 0;
		}
	}

	abstract static class Shapes extends Block {
		Shapes(Properties p) {
			super(p);
		}

		@Override
		protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos from, BlockState other, RandomSource random) {
			return state;
		}
	}

	abstract static class Hears extends Block {
		Hears(Properties p) {
			super(p);
		}

		@Override
		protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, Orientation orientation, boolean moved) {
		}
	}

	private abstract static class Hard extends Entity {
		Hard(EntityType<?> t, Level l) {
			super(t, l);
		}

		@Override
		public boolean canBeCollidedWith(Entity other) {
			return false;
		}
	}

	private abstract static class Picky extends Entity {
		Picky(EntityType<?> t, Level l) {
			super(t, l);
		}

		@Override
		public boolean canCollideWith(Entity other) {
			return false;
		}
	}

	private abstract static class Watches extends Entity {
		Watches(EntityType<?> t, Level l) {
			super(t, l);
		}

		@Override
		protected void onInsideBlock(BlockState state, BooleanSupplier middle) {
		}
	}

	private abstract static class Box extends Entity {
		Box(EntityType<?> t, Level l) {
			super(t, l);
		}

		@Override
		protected AABB makeBoundingBox(Vec3 at) {
			return super.makeBoundingBox(at);
		}
	}

	private abstract static class Floats extends LivingEntity {
		Floats(EntityType<? extends LivingEntity> t, Level l) {
			super(t, l);
		}

		@Override
		public boolean canStandOnFluid(FluidState fluid) {
			return false;
		}
	}
}
