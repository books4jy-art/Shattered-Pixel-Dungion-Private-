package com.spdcanvas.xposed;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import com.spdcanvas.GameLoader;
import com.spdcanvas.ModMenu;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Entry point when SPD Labs is used as an Xposed module (LSPosed, or LSPatch without root).
 * It runs inside the official Shattered Pixel Dungeon app's own process: once the game's activity
 * is created, the same mod menu is attached on top of it, working on the game's real state and saves.
 */
public class ModEntry implements IXposedHookLoadPackage, IXposedHookZygoteInit {

	@Override
	public void initZygote(StartupParam param) {
		//where this module's APK is, to read the SPD Labs add-on from it inside the game's process
		com.spdcanvas.LabsLoader.modulePath = param.modulePath;
	}

	private static final Set<String> TARGETS = new HashSet<>(Arrays.asList(GameLoader.PACKAGES));

	@Override
	public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
		if (!TARGETS.contains(lp.packageName)) return;
		if (lp.processName != null && !lp.processName.equals(lp.packageName)) return; //main process only

		//the game's own classes, for the menu's reflection
		GameLoader.useInjected(lp.classLoader, lp.packageName);

		try {
			XposedHelpers.findAndHookMethod(GameLoader.LAUNCHER_CLASS, lp.classLoader, "onCreate", Bundle.class,
					new XC_MethodHook() {
						@Override
						protected void afterHookedMethod(MethodHookParam param) {
							attach((Activity) param.thisObject);
						}
					});
			XposedBridge.log("SPD Labs: hooked " + lp.packageName);
		} catch (Throwable t) {
			XposedBridge.log("SPD Labs: could not hook " + lp.packageName + ": " + t);
		}
	}

	private static ModMenu menu;
	private static boolean callbacksAdded = false;

	private static void attach(Activity a) {
		try {
			if (menu != null) menu.detach();
			menu = new ModMenu(a);
			menu.attach();
			if (!callbacksAdded) {
				callbacksAdded = true;
				a.getApplication().registerActivityLifecycleCallbacks(new Lifecycle());
			}
		} catch (Throwable t) {
			XposedBridge.log("SPD Labs: could not show the menu: " + t);
		}
	}

	/** Pauses the menu's timers with the game, and removes it when the game's activity closes. */
	private static class Lifecycle implements Application.ActivityLifecycleCallbacks {
		@Override public void onActivityResumed(Activity a) { if (menu != null && menu.isFor(a)) menu.onResume(); }
		@Override public void onActivityPaused(Activity a) { if (menu != null && menu.isFor(a)) menu.onPause(); }
		@Override public void onActivityDestroyed(Activity a) {
			if (menu != null && menu.isFor(a)) {
				menu.detach();
				menu = null;
			}
		}
		@Override public void onActivityCreated(Activity a, Bundle b) {}
		@Override public void onActivityStarted(Activity a) {}
		@Override public void onActivityStopped(Activity a) {}
		@Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
	}
}
