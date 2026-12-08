package com.spdcanvas;

/** A one-argument callback (java.util.function.Consumer needs Android 7, the game supports older). */
public interface Fn<T> {
	void accept(T value);
}
