package dev.nitrogenium.cull;

import dev.nitrogenium.logic.Own;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.FrustumIntersection;

import java.util.Arrays;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Which bodies are in view. The game walks through all bodies of the world in every frame, asks each of them how far it
 * can be seen, lets its renderer make two boxes of it and holds them against the view. Where a body stands changes only
 * when the game ticks: what a frame needs lies here in rows of numbers, and a body out of view costs a few comparisons.
 * Bodies with rules of their own (beams, leashes, riders, large ones) are left to the game. Render thread only.
 */
public final class Crowd implements Iterable<Entity>, Iterator<Entity> {
	/** Half a block like the game, and what a body may have moved since the tick. */
	private static final double LOOSE = 0.75;
	private static final Own DISTANCE = new Own(Distance.class, Entity.class), FAR = new Own(Far.class, Entity.class);
	private static final Own SHOWN = new Own(Shown.class, EntityRenderer.class), CULLED = new Own(Culled.class, EntityRenderer.class), BOX = new Own(Box.class, EntityRenderer.class), LIVING_BOX = new Own(Box.class, LivingEntityRenderer.class);
	private static final Crowd ONE = new Crowd();
	private static final boolean TRUSTED = !FabricLoader.getInstance().isModLoaded("sodium");
	/** The body the game is asking about now, if there is no doubt that it is in view. */
	private static Entity sure;

	private Entity[] who = new Entity[256], seen = new Entity[256];
	private boolean[] plain = new boolean[256], known = new boolean[256];
	/** Lowest and highest corner, the place, how far it can be seen per unit of the game's scale. */
	private double[] at = new double[2560];
	private int count, shown, next;
	private Object world;
	private boolean stale = true;

	private Crowd() {
	}

	/** The bodies have moved, one has come or gone. */
	public static void stirred() {
		ONE.stale = true;
	}

	/** Whether the body the game asks about is in view without any doubt. */
	public static boolean sees(Entity e) {
		return sure == e && TRUSTED;
	}

	/** Those of the world that can be in view; the game still asks about each. */
	public static Iterable<Entity> of(Level world, Iterable<Entity> all, Frustum view, FrustumIntersection planes, double viewX, double viewY, double viewZ, double x, double y, double z, double scale) {
		sure = null;
		if (view.getClass() != Frustum.class) return all;
		ONE.look(world, all, planes, viewX, viewY, viewZ, x, y, z, scale);
		return ONE;
	}

	private void look(Level world, Iterable<Entity> all, FrustumIntersection planes, double viewX, double viewY, double viewZ, double x, double y, double z, double scale) {
		if (stale || this.world != world) gather(world, all);
		int n = 0;
		for (int i = 0, k = 0; i < count; i++, k += 10) {
			if (plain[i]) {
				double dx = at[k + 6] - x, dy = at[k + 7] - y, dz = at[k + 8] - z, far = at[k + 9] * scale;
				if (dx * dx + dy * dy + dz * dz >= far * far) continue;
				if (!planes.testAab((float) (at[k] - viewX), (float) (at[k + 1] - viewY), (float) (at[k + 2] - viewZ), (float) (at[k + 3] - viewX), (float) (at[k + 4] - viewY), (float) (at[k + 5] - viewZ))) continue;
			}
			seen[n] = who[i];
			known[n++] = plain[i];
		}
		if (n < shown) Arrays.fill(seen, n, shown, null);
		shown = n;
	}

	private void gather(Level world, Iterable<Entity> all) {
		this.world = world;
		stale = false;
		Minecraft client = Minecraft.getInstance();
		EntityRenderDispatcher renderers = client.getEntityRenderDispatcher();
		Entity camera = client.getCameraEntity();
		int n = 0;
		for (Entity e : all) {
			if (n == who.length) {
				int more = n * 2;
				who = Arrays.copyOf(who, more);
				seen = Arrays.copyOf(seen, more);
				plain = Arrays.copyOf(plain, more);
				known = Arrays.copyOf(known, more);
				at = Arrays.copyOf(at, more * 10);
			}
			who[n] = e;
			AABB b = e.getBoundingBox();
			double size = b.getSize();
			boolean p = plain[n] = size > 0 && e != camera && e != client.player && plain(e, renderers.getRenderer(e));
			if (p) {
				int k = n * 10;
				// between two ticks it is drawn somewhere between its last place and this one
				double lx = e.xo - e.getX(), ly = e.yo - e.getY(), lz = e.zo - e.getZ();
				at[k] = b.minX + Math.min(0, lx) - LOOSE;
				at[k + 1] = b.minY + Math.min(0, ly) - LOOSE;
				at[k + 2] = b.minZ + Math.min(0, lz) - LOOSE;
				at[k + 3] = b.maxX + Math.max(0, lx) + LOOSE;
				at[k + 4] = b.maxY + Math.max(0, ly) + LOOSE;
				at[k + 5] = b.maxZ + Math.max(0, lz) + LOOSE;
				at[k + 6] = e.getX();
				at[k + 7] = e.getY();
				at[k + 8] = e.getZ();
				at[k + 9] = size * 64.0;
			}
			n++;
		}
		if (n < count) Arrays.fill(who, n, count, null);
		count = n;
	}

	/** Whether nothing but its box and its place decides if a body is drawn. */
	private static boolean plain(Entity e, EntityRenderer<?, ?> renderer) {
		Class<?> kind = e.getClass(), drawn = renderer.getClass();
		if (DISTANCE.in(kind) || FAR.in(kind) || SHOWN.in(drawn) || CULLED.in(drawn)) return false;
		if (e instanceof LivingEntity l && renderer instanceof LivingEntityRenderer<?, ?, ?>) {
			if (LIVING_BOX.in(drawn) || l.getItemBySlot(EquipmentSlot.HEAD).is(Items.DRAGON_HEAD)) return false;
		} else if (BOX.in(drawn)) {
			return false;
		}
		return e.getPassengers().isEmpty() && !(e instanceof Leashable l && l.getLeashHolder() != null);
	}

	@Override
	public Iterator<Entity> iterator() {
		next = 0;
		return this;
	}

	@Override
	public boolean hasNext() {
		if (next < shown) return true;
		sure = null;
		return false;
	}

	@Override
	public Entity next() {
		if (next >= shown) throw new NoSuchElementException();
		Entity e = seen[next];
		sure = known[next++] ? e : null;
		return e;
	}

	private abstract static class Distance extends Entity {
		Distance(EntityType<?> type, Level level) {
			super(type, level);
		}

		@Override
		public boolean shouldRender(double x, double y, double z) {
			return true;
		}
	}

	private abstract static class Far extends Entity {
		Far(EntityType<?> type, Level level) {
			super(type, level);
		}

		@Override
		public boolean shouldRenderAtSqrDistance(double far) {
			return true;
		}
	}

	private abstract static class Shown extends EntityRenderer<Entity, EntityRenderState> {
		Shown(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public boolean shouldRender(Entity e, Frustum view, double x, double y, double z, float part) {
			return true;
		}
	}

	private abstract static class Culled extends EntityRenderer<Entity, EntityRenderState> {
		Culled(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		protected boolean affectedByCulling(Entity e) {
			return true;
		}
	}

	private abstract static class Box extends EntityRenderer<Entity, EntityRenderState> {
		Box(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		protected AABB getBoundingBoxForCulling(Entity e, float part) {
			return null;
		}
	}
}
