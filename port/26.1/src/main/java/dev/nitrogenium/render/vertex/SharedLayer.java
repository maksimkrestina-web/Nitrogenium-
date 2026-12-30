package dev.nitrogenium.render.vertex;

/** One layer of an item that every item of its kind uses in every frame, instead of filling one of its own each time. */
public interface SharedLayer {
	boolean nitrogenium$shared();

	/** From now on this layer belongs to everybody: nobody can empty it. */
	void nitrogenium$share(PackedQuads quads);

	/** Of the state of one item. */
	interface Holder {
		/** The next layer of this item is {@code layer}. */
		void nitrogenium$put(SharedLayer layer);
	}
}
