package dev.nitrogenium.render.vertex;

/** A picture that knows whether it is either there or not at every point, nothing in between: sides with it need no order. */
public interface SolidSprite {
	boolean nitrogenium$solid();
}
