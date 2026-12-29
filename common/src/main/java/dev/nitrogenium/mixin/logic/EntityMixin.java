package dev.nitrogenium.mixin.logic;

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
import net.minecraft.world.entity.InsideBlockEffectApplier;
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

import java.util.List;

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

	@Shadow
	public abstract int getRemainingFireTicks();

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
	@Inject(method = "checkInsideBlocks(Ljava/util/List;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;)V", at = @At("HEAD"), cancellable = true)
	private void nitrogenium$touch(List<Entity.Movement> moves, InsideBlockEffectApplier.StepBasedCollector effects, CallbackInfo ci) {
		if ((nitrogenium$kin() & (Kin.WATCHES | Kin.BOX)) != 0) return;
		AABB b = bb;
		Vec3 p = position;
		double x0 = b.minX, y0 = b.minY, z0 = b.minZ, x1 = b.maxX, y1 = b.maxY, z1 = b.maxZ;
		double ax = 0.0, ay = 0.0, az = 0.0, bx = 0.0, by = 0.0, bz = 0.0;
		for (int i = 0; i < moves.size(); i++) {
			Entity.Movement m = moves.get(i);
			Vec3 f = m.from(), t = m.to();
			ax = Math.min(ax, Math.min(f.x, t.x) - p.x);
			ay = Math.min(ay, Math.min(f.y, t.y) - p.y);
			az = Math.min(az, Math.min(f.z, t.z) - p.z);
			bx = Math.max(bx, Math.max(f.x, t.x) - p.x);
			by = Math.max(by, Math.max(f.y, t.y) - p.y);
			bz = Math.max(bz, Math.max(f.z, t.z) - p.z);
		}
		x0 += ax - 1.0E-3;
		y0 += ay - 1.0E-3;
		z0 += az - 1.0E-3;
		x1 += bx + 1.0E-3;
		y1 += by + 1.0E-3;
		z1 += bz + 1.0E-3;
		// water only puts out fires
		int matters = getRemainingFireTicks() > 0 ? Marks.TOUCH | Marks.FLUID : Marks.TOUCH | Marks.BURNS;
		Walls w = Walls.of(level);
		int m = w.marks(x0, y0, z0, x1, y1, z1);
		if (m > 0 && (m & matters) != 0) m = w.marksIn(x0, y0, z0, x1, y1, z1);
		if (m >= 0 && (m & matters) == 0) ci.cancel();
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
							&& Shapes.joinIsNotEmpty(s.getCollisionShape(level, p).move(p), Shapes.create(new AABB(x0, y0, z0, x1, y1, z1)), BooleanOp.AND)) {
						cir.setReturnValue(true);
						return;
					}
				}
			}
		}
		cir.setReturnValue(false);
	}
}
