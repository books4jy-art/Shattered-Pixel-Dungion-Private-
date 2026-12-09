package com.shatteredpixel.browser;

import org.teavm.jso.JSBody;

/** Reads whether the page asked for SPD God Mode (window.SPD_GOD_MODE, set by the God Mode site). */
public class GodModeFlag {

	@JSBody(script = "return !!(typeof window !== 'undefined' && window.SPD_GOD_MODE);")
	public static native boolean enabled();

	/** Whether the page is the SPD Labs site (window.SPD_LABS). */
	@JSBody(script = "return !!(typeof window !== 'undefined' && window.SPD_LABS);")
	public static native boolean labs();
}
