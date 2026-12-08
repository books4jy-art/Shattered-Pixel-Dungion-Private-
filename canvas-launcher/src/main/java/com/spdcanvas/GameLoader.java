package com.spdcanvas;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import dalvik.system.PathClassLoader;

/**
 * Finds the installed Shattered Pixel Dungeon app and loads its code, native libraries and
 * assets into this process, the way Canvas does for Sky. The game's APK is read, never changed.
 */
public final class GameLoader {

	//the game's own launcher activity, which is created in place of our GameActivity
	public static final String LAUNCHER_CLASS = "com.shatteredpixel.shatteredpixeldungeon.android.AndroidLauncher";

	//apps the launcher can run, the official one first
	public static final String[] PACKAGES = {
			"com.shatteredpixel.shatteredpixeldungeon",
			"com.shatteredpixel.shatteredpixeldungeon.custom",
			"com.shatteredpixel.shatteredpixeldungeon.indev"
	};

	public static ClassLoader loader;
	public static String pkg;
	public static PackageInfo info;
	public static Throwable lastError;

	private GameLoader() {}

	public static List<PackageInfo> installedGames(Context c) {
		List<PackageInfo> out = new ArrayList<>();
		PackageManager pm = c.getPackageManager();
		for (String p : PACKAGES) {
			try {
				out.add(pm.getPackageInfo(p, 0));
			} catch (PackageManager.NameNotFoundException ignored) {
			}
		}
		return out;
	}

	private static List<String> apks(ApplicationInfo ai) {
		List<String> list = new ArrayList<>();
		list.add(ai.sourceDir);
		//Play Store installs can split the app into several APKs (native libraries, densities...)
		if (ai.splitSourceDirs != null) {
			for (String s : ai.splitSourceDirs) list.add(s);
		}
		return list;
	}

	/** Loads the game's code. A process can only hold one game, switching needs a restart. */
	public static synchronized void prepare(Context c, String packageName) throws Exception {
		if (loader != null) {
			if (packageName.equals(pkg)) return;
			throw new IllegalStateException("Another game is already loaded, close SPD God Mode fully and open it again to switch.");
		}
		PackageInfo pi = c.getPackageManager().getPackageInfo(packageName, 0);
		ApplicationInfo ai = pi.applicationInfo;
		List<String> apks = apks(ai);

		StringBuilder libs = new StringBuilder();
		if (ai.nativeLibraryDir != null) libs.append(ai.nativeLibraryDir);
		//native libraries kept uncompressed inside the APKs are loaded straight from them
		for (String apk : apks) {
			for (String abi : Build.SUPPORTED_ABIS) {
				if (libs.length() > 0) libs.append(File.pathSeparator);
				libs.append(apk).append("!/lib/").append(abi);
			}
		}

		//the game only sees the platform classes, not ours, so it runs exactly as it would on its own
		ClassLoader boot = ClassLoader.getSystemClassLoader().getParent();
		ClassLoader cl = new PathClassLoader(String.join(File.pathSeparator, apks), libs.toString(), boot);
		cl.loadClass(LAUNCHER_CLASS); //fails early if this is not a compatible build

		loader = cl;
		pkg = packageName;
		info = pi;
	}

	/** Gives an activity the game's assets (fonts, sprites, music...), on top of its own resources. */
	public static void addGameAssets(Activity a) throws Exception {
		ResourcesLoader rl = new ResourcesLoader();
		for (String apk : apks(info.applicationInfo)) {
			try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(new File(apk), ParcelFileDescriptor.MODE_READ_ONLY)) {
				rl.addProvider(ResourcesProvider.loadFromApk(pfd));
			}
		}
		a.getResources().addLoaders(rl);
	}

	/** Running inside the game's own app as an Xposed module: use the game's class loader as is. */
	public static synchronized void useInjected(ClassLoader gameLoader, String packageName) {
		loader = gameLoader;
		pkg = packageName;
	}

	public static boolean isGameActivity(Activity a) {
		return loader != null && a.getClass().getClassLoader() == loader;
	}

	public static String gameName() {
		if (info == null) return "Shattered Pixel Dungeon";
		return "Shattered Pixel Dungeon " + info.versionName;
	}
}
