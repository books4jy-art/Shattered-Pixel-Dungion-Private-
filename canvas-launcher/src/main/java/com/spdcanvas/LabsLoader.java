package com.spdcanvas;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import dalvik.system.DexClassLoader;

/**
 * Loads the SPD Labs add-on (assets/labs.dex, built from labs/src) on top of the running game's
 * own classes, so the add-on can open real in-game windows and use the game's tile picking,
 * sprites and drawing. The game itself is not changed.
 */
public final class LabsLoader {

	public static final String LABS = "com.spdlabs.Labs";

	public static ClassLoader loader;

	/** This app's APK, for reading the add-on when running as a module inside the game's process. */
	public static String modulePath;

	private LabsLoader() {}

	public static synchronized ClassLoader get(Context context) throws Exception {
		if (loader != null) return loader;
		if (GameLoader.loader == null) throw new IllegalStateException("The game isn't loaded.");

		byte[] dex = readDex();
		//a fresh name per version of the add-on: Android only loads read-only dex files
		File dir = new File(context.getCodeCacheDir(), "spdlabs");
		if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("Can't make " + dir);
		File file = new File(dir, "labs-" + dex.length + "-" + java.util.Arrays.hashCode(dex) + ".dex");
		if (!file.exists()) {
			File tmp = new File(dir, "labs.tmp");
			try (FileOutputStream out = new FileOutputStream(tmp)) {
				out.write(dex);
			}
			if (!tmp.renameTo(file)) throw new IllegalStateException("Can't write " + file);
		}
		file.setWritable(false);
		file.setReadOnly();

		loader = new DexClassLoader(file.getAbsolutePath(), dir.getAbsolutePath(), null, GameLoader.loader);
		return loader;
	}

	private static byte[] readDex() throws Exception {
		InputStream in = LabsLoader.class.getClassLoader().getResourceAsStream("assets/labs.dex");
		ZipFile zip = null;
		if (in == null && modulePath != null) {
			zip = new ZipFile(modulePath);
			ZipEntry e = zip.getEntry("assets/labs.dex");
			if (e != null) in = zip.getInputStream(e);
		}
		if (in == null) throw new IllegalStateException("The SPD Labs add-on is missing from the app.");
		try {
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
			return out.toByteArray();
		} finally {
			in.close();
			if (zip != null) zip.close();
		}
	}

	/** Calls a static method of the add-on with no arguments (on the game's render thread). */
	public static Object call(String method) throws Exception {
		Class<?> c = Class.forName(LABS, true, loader);
		return c.getMethod(method).invoke(null);
	}
}
