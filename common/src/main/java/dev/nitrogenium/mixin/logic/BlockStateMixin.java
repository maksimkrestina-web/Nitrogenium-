package dev.nitrogenium.mixin.logic;

import dev.nitrogenium.logic.Circuit;
import dev.nitrogenium.logic.Form;
import dev.nitrogenium.logic.Marks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A place for what moving bodies and redstone have to know about the state. */
@Mixin(BlockState.class)
public abstract class BlockStateMixin implements Marks.Holder, Circuit.Holder {
	@Unique
	private Form nitrogenium$form;
	@Unique
	private int nitrogenium$marks;
	@Unique
	private Circuit nitrogenium$circuit;

	@Override
	public Circuit nitrogenium$circuit() {
		Circuit c = nitrogenium$circuit;
		return c != null ? c : (nitrogenium$circuit = Circuit.make((BlockState) (Object) this));
	}

	@Override
	public Form nitrogenium$form() {
		Form f = nitrogenium$form;
		return f != null ? f : (nitrogenium$form = Form.of((BlockState) (Object) this));
	}

	@Override
	public int nitrogenium$marks() {
		int m = nitrogenium$marks;
		return m != 0 ? m : (nitrogenium$marks = Marks.make((BlockState) (Object) this, nitrogenium$form()));
	}
}
