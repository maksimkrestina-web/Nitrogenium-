package dev.nitrogenium.logic;

import java.util.concurrent.atomic.AtomicInteger;

/** Implemented by the game's attributes (speed, health, step height): each has a number. */
public interface Trait {
	AtomicInteger NUMBERS = new AtomicInteger();

	int nitrogenium$number();
}
