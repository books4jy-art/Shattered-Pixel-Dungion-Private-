package com.spdcanvas;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.content.Intent;

/**
 * When Android starts our GameActivity, this creates the game's own AndroidLauncher instead,
 * loaded from the installed game. The game then runs inside this app's window, where the mod
 * menu can be drawn over it.
 */
public class CanvasComponentFactory extends AppComponentFactory {

	@Override
	public Activity instantiateActivity(ClassLoader cl, String className, Intent intent)
			throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		boolean game = GameActivity.class.getName().equals(className);
		//the game's own other activities (its error screen) come from the game as well
		boolean gameOwn = className.startsWith("com.shatteredpixel.");
		if ((game || gameOwn) && GameLoader.loader != null) {
			try {
				Class<?> c = GameLoader.loader.loadClass(game ? GameLoader.LAUNCHER_CLASS : className);
				return (Activity) c.getDeclaredConstructor().newInstance();
			} catch (Throwable t) {
				GameLoader.lastError = t;
			}
		}
		return super.instantiateActivity(cl, className, intent);
	}
}
