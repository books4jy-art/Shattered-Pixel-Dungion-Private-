package com.spdcanvas;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;

/**
 * Small reflection helpers for reaching the game's classes, which live in the game's own class
 * loader. Shattered Pixel Dungeon keeps its class and member names in release builds, so they can
 * be looked up by name.
 */
public final class Refl {

	private Refl() {}

	private static final HashMap<String, Class<?>> classes = new HashMap<>();

	public static Class<?> cls(String name) throws ClassNotFoundException {
		Class<?> c = classes.get(name);
		if (c == null) {
			c = Class.forName(name, true, GameLoader.loader);
			classes.put(name, c);
		}
		return c;
	}

	private static Field field(Class<?> c, String name) throws NoSuchFieldException {
		for (Class<?> k = c; k != null; k = k.getSuperclass()) {
			try {
				Field f = k.getDeclaredField(name);
				f.setAccessible(true);
				return f;
			} catch (NoSuchFieldException ignored) {
			}
		}
		throw new NoSuchFieldException(c.getName() + "." + name);
	}

	public static Object get(Object o, String name) throws Exception {
		return field(o.getClass(), name).get(o);
	}

	public static void set(Object o, String name, Object value) throws Exception {
		field(o.getClass(), name).set(o, value);
	}

	public static int getInt(Object o, String name) throws Exception {
		return ((Number) get(o, name)).intValue();
	}

	public static Object sget(String cls, String name) throws Exception {
		return field(cls(cls), name).get(null);
	}

	public static void sset(String cls, String name, Object value) throws Exception {
		field(cls(cls), name).set(null, value);
	}

	private static Class<?> box(Class<?> p) {
		if (!p.isPrimitive()) return p;
		if (p == int.class) return Integer.class;
		if (p == float.class) return Float.class;
		if (p == boolean.class) return Boolean.class;
		if (p == long.class) return Long.class;
		if (p == double.class) return Double.class;
		if (p == short.class) return Short.class;
		if (p == byte.class) return Byte.class;
		if (p == char.class) return Character.class;
		return p;
	}

	private static Method method(Class<?> c, String name, Object[] args, boolean wantStatic) throws NoSuchMethodException {
		for (Class<?> k = c; k != null; k = k.getSuperclass()) {
			search:
			for (Method m : k.getDeclaredMethods()) {
				if (!m.getName().equals(name) || m.getParameterTypes().length != args.length) continue;
				if (wantStatic != Modifier.isStatic(m.getModifiers())) continue;
				Class<?>[] p = m.getParameterTypes();
				for (int i = 0; i < p.length; i++) {
					if (args[i] == null) {
						if (p[i].isPrimitive()) continue search;
					} else if (!box(p[i]).isInstance(args[i])) {
						continue search;
					}
				}
				m.setAccessible(true);
				return m;
			}
		}
		throw new NoSuchMethodException(c.getName() + "." + name + " with " + args.length + " arguments");
	}

	/** Calls an instance method, picking the overload that matches the arguments. */
	public static Object call(Object o, String name, Object... args) throws Exception {
		return method(o.getClass(), name, args, false).invoke(o, args);
	}

	/** Calls a static method. */
	public static Object scall(String cls, String name, Object... args) throws Exception {
		return method(cls(cls), name, args, true).invoke(null, args);
	}

	public static Object enumValue(String cls, String name) throws Exception {
		for (Object e : cls(cls).getEnumConstants()) {
			if (((Enum<?>) e).name().equals(name)) return e;
		}
		throw new NoSuchFieldException(cls + "." + name);
	}
}
