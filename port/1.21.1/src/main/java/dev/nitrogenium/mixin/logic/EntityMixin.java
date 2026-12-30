package dev.nitrogenium.mixin.logic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.nitrogenium.logic.Folk;
import dev.nitrogenium.logic.Kin;
import dev.nitrogenium.logic.Marks;
import dev.nitrogenium.logic.Resident;
import dev.nitrogenium.logic.Walls;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/**
 * Moving, touching blocks and swimming, with what is known about the surroundings: a mob on dry land does not look for
 * water in the blocks around it, and one with nothing to touch nearby does not walk through its own box every tick.
 */
@Mixin(Entity.class)
public abstract class EntityMixin implements Resident {
	@Unique
	private int nitrogenium$kin;
	@Unique
	private Folk nitrogenium$home;
	@Unique
	private int nitrogenium$place;
	/** The box that was just found dry: the game asks for lava and then for water. */
	@Unique
	private AABB nitrogenium$dryBox;
	@Unique
	private long nitrogenium$dryAt;

	@Shadow
	private Level level;
	@Shadow
	private AABB bb;
	@Shadow
	private Vec3 position;
	@Shadow
	private EntityDimensions dimensions;
	@Shadow
	public boolean noPhysics;
	@Shadow
	protected Object2DoubleMap<TagKey<Fluid>> fluidHeight;

	@Shadow
	public abstract double getEyeY();

	@Override
	public int nitrogenium$kin() {
		int k = nitrogenium$kin;
		return k != 0 ? k : (nitrogenium$kin = Kin.of(getClass()));
	}

	@Override
	public Folk nitrogenium$home() {
		return nitrogenium$home;
	}

	@Override
	public int nitrogenium$place() {
		return nitrogenium$place;
	}

	@Override
	public void nitrogenium$settle(Folk home, int place) {
		nitrogenium$home = home;
		nitrogenium$place = place;
	}

	@Inject(method = "setBoundingBox", at = @At("TAIL"))
	private void nitrogenium$box(AABB b, CallbackInfo ci) {
		Folk home = nitrogenium$home;
		if (home != null) home.put(nitrogenium$place, b);
	}

	@Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$collide(Vec3 v, CallbackInfoReturnable<Vec3> cir) {
		Vec3 r = Walls.of(level).collide((Entity) (Object) this, v);
		if (r != null) cir.setReturnValue(r);
	}

	/** Nothing around does anything to a body: the walk through the blocks would change nothing. */
	@Inject(method = "checkInsideBlocks", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$touch(CallbackInfo ci) {
		if ((nitrogenium$kin() & Kin.WATCHES) != 0) return;
		AABB b = bb;
		Walls w = Walls.of(level);
		int m = w.marks(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
		if (m > 0 && (m & Marks.TOUCH) != 0) m = w.marksIn(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
		if (m >= 0 && (m & Marks.TOUCH) == 0) ci.cancel();
	}

	/** After every step the game walks through the blocks around once more, for fire and lava. */
	@WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockStatesIfLoaded(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
	private Stream<BlockState> nitrogenium$fire(Level level, AABB b, Operation<Stream<BlockState>> original) {
		Walls w = Walls.of(level);
		int m = w.marks(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
		if (m > 0 && (m & Marks.BURNS) != 0) m = w.marksIn(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
		return m >= 0 && (m & Marks.BURNS) == 0 ? Stream.empty() : original.call(level, b);
	}

	@Inject(method = "updateFluidHeightAndDoFluidPushing", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$dry(TagKey<Fluid> kind, double push, CallbackInfoReturnable<Boolean> cir) {
		AABB b = bb;
		long now = level.getGameTime();
		if (nitrogenium$dryBox == b && nitrogenium$dryAt == now) {
			nitrogenium$dryBox = null;
		} else {
			Walls w = Walls.of(level);
			int m = w.marks(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
			if (m > 0 && (m & Marks.FLUID) != 0) m = w.marksIn(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
			if (m < 0 || (m & Marks.FLUID) != 0) return;
			nitrogenium$dryBox = b;
			nitrogenium$dryAt = now;
		}
		fluidHeight.put(kind, 0.0);
		cir.setReturnValue(false);
	}

	/** The same question as the game's, asked with three loops instead of a stream. */
	@Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$inWall(CallbackInfoReturnable<Boolean> cir) {
		if (noPhysics) return;
		float w = dimensions.width() * 0.8F;
		double x = position.x, y = getEyeY(), z = position.z;
		double x0 = x - w / 2.0, y0 = y - 1.0E-6 / 2.0, z0 = z - w / 2.0, x1 = x + w / 2.0, y1 = y + 1.0E-6 / 2.0, z1 = z + w / 2.0;
		int m = Walls.of(level).marks(x0, y0, z0, x1, y1, z1);
		if (m >= 0 && (m & (Marks.SOLID | Marks.LIQUID)) == 0) {
			cir.setReturnValue(false);
			return;
		}
		int ex = Mth.floor(x1), ey = Mth.floor(y1), ez = Mth.floor(z1);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int bz = Mth.floor(z0); bz <= ez; bz++) {
			for (int by = Mth.floor(y0); by <= ey; by++) {
				for (int bx = Mth.floor(x0); bx <= ex; bx++) {
					BlockState s = level.getBlockState(p.set(bx, by, bz));
					if (!s.isAir() && s.isSuffocating(level, p)
							&& Shapes.joinIsNotEmpty(s.getCollisionShape(level, p).move(p.getX(), p.getY(), p.getZ()), Shapes.create(new AABB(x0, y0, z0, x1, y1, z1)), BooleanOp.AND)) {
						cir.setReturnValue(true);
						return;
					}
				}
			}
		}
		cir.setReturnValue(false);
	}
}
