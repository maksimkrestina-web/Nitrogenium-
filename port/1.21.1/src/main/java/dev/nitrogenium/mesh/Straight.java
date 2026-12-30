package dev.nitrogenium.mesh;

import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.EncodingFormat;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;

import java.util.function.Consumer;

/**
 * Hands every quad on as soon as it is finished. The API of this version can only gather quads and copy them, which costs more than
 * the quads themselves; so this uses the loader's own renderer behind it. If that ever looks different {@link Emitted} gathers them.
 */
final class Straight extends MutableQuadViewImpl {
	private final Consumer<MutableQuadView> to;

	Straight(Consumer<MutableQuadView> to) {
		this.to = to;
		data = new int[EncodingFormat.TOTAL_STRIDE];
		clear();
	}

	@Override
	public void emitDirectly() {
		to.accept(this);
	}
}
