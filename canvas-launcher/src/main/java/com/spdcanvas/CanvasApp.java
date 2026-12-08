package com.spdcanvas;

import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

/**
 * Sets the game up as its activity is created: gives it its assets, the real game version, and
 * attaches the mod menu.
 */
public class CanvasApp extends Application implements Application.ActivityLifecycleCallbacks {

	public static final String TAG = "SPDCanvas";
	public static final String PREFS = "spdcanvas";

	private ModMenu menu;

	public static final String CRASH_FILE = "spd-god-mode-crash.txt";

	@Override
	public void onCreate() {
		super.onCreate();
		registerActivityLifecycleCallbacks(this);

		//if the game crashes, keep what happened so the launcher can show it the next time
		final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
			try {
				java.io.StringWriter sw = new java.io.StringWriter();
				java.io.PrintWriter pw = new java.io.PrintWriter(sw);
				pw.println("Thread: " + thread.getName());
				pw.println("Game: " + GameLoader.pkg + (GameLoader.info != null ? " " + GameLoader.info.versionName : ""));
				error.printStackTrace(pw);
				pw.flush();
				try (java.io.FileOutputStream out = openFileOutput(CRASH_FILE, MODE_PRIVATE)) {
					out.write(sw.toString().getBytes("UTF-8"));
				}
			} catch (Throwable ignored) {
			}
			if (previous != null) previous.uncaughtException(thread, error);
		});

		//if Android brings the game back after closing this app's process, load it again first
		String pkg = prefs().getString("pkg", null);
		if (pkg != null) {
			try {
				GameLoader.prepare(this, pkg);
			} catch (Throwable t) {
				GameLoader.lastError = t;
				Log.w(TAG, "could not load " + pkg, t);
			}
		}
	}

	public SharedPreferences prefs() {
		return getSharedPreferences(PREFS, MODE_PRIVATE);
	}

	@Override
	public void onActivityPreCreated(Activity a, Bundle b) {
		if (!GameLoader.isGameActivity(a)) return;
		try {
			GameLoader.addGameAssets(a);
		} catch (Throwable t) {
			GameLoader.lastError = t;
			Log.e(TAG, "could not add the game's assets", t);
		}
	}

	@Override
	public void onActivityPostCreated(Activity a, Bundle b) {
		if (!GameLoader.isGameActivity(a)) return;
		//the game reads its version from this app's package, give it the real one
		// (saves and update checks depend on it). Its renderer has not started yet at this point.
		try {
			Refl.sset("com.watabou.noosa.Game", "version", GameLoader.info.versionName);
			Refl.sset("com.watabou.noosa.Game", "versionCode", (int) GameLoader.info.getLongVersionCode());
		} catch (Throwable t) {
			Log.w(TAG, "could not set the game version", t);
		}
		//in this app's own copy of the game every hero is available from the start.
		// (only here: the official app's own unlocks are never touched)
		ModMenu.unlockHeroes = true;
		if (menu != null) menu.detach();
		menu = new ModMenu(a);
		menu.attach();
	}

	@Override
	public void onActivityResumed(Activity a) {
		if (menu != null && menu.activity == a) menu.onResume();
	}

	@Override
	public void onActivityPaused(Activity a) {
		if (menu != null && menu.activity == a) menu.onPause();
	}

	@Override
	public void onActivityDestroyed(Activity a) {
		if (menu != null && menu.activity == a) {
			menu.detach();
			menu = null;
		}
	}

	@Override public void onActivityCreated(Activity a, Bundle b) {}
	@Override public void onActivityStarted(Activity a) {}
	@Override public void onActivityStopped(Activity a) {}
	@Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
}
