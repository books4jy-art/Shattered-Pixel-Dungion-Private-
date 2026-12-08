package com.spdcanvas;

import android.app.Activity;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Everything the mod menu does to the game. All of it runs on the game's render thread, between
 * frames, the same way the game changes its own state, so the game never sees a half-made change.
 */
public final class GameApi {

	private GameApi() {}

	private static final String P = "com.shatteredpixel.shatteredpixeldungeon.";
	private static final String DUNGEON = P + "Dungeon";
	private static final String GAME = "com.watabou.noosa.Game";
	private static final String GAME_SCENE = P + "scenes.GameScene";

	public interface Job {
		/** @return a message for the player, or null */
		String run() throws Exception;
	}

	/** A message for the player rather than a failure. */
	public static class Notice extends Exception {
		public Notice(String msg) { super(msg); }
	}

	/** Runs a job on the game's render thread, then hands its message (or error) to the UI thread. */
	public static void run(Activity a, Job job, Consumer<String> done) {
		try {
			Class<?> cb = Refl.cls("com.watabou.utils.Callback");
			InvocationHandler h = (proxy, m, args) -> {
				switch (m.getName()) {
					case "call":
						String msg;
						try {
							msg = job.run();
						} catch (Throwable t) {
							msg = describe(t);
						}
						final String result = msg;
						if (done != null) a.runOnUiThread(() -> done.accept(result));
						return null;
					case "hashCode": return System.identityHashCode(proxy);
					case "equals": return proxy == args[0];
					case "toString": return "SPDCanvasJob";
					default: return null;
				}
			};
			Object callback = Proxy.newProxyInstance(GameLoader.loader, new Class[]{cb}, h);
			Refl.scall(GAME, "runOnRenderThread", callback);
		} catch (Throwable t) {
			if (done != null) done.accept(describe(t));
		}
	}

	public static String describe(Throwable t) {
		while (t instanceof InvocationTargetException && t.getCause() != null) {
			t = t.getCause();
		}
		if (t instanceof Notice) return t.getMessage();
		return "Didn't work: " + t.getClass().getSimpleName() + (t.getMessage() != null ? " (" + t.getMessage() + ")" : "");
	}

	// ---- game state ----

	/** The hero, when a game is being played. */
	static Object hero() throws Exception {
		Object scene = Refl.scall(GAME, "scene");
		Object hero = Refl.sget(DUNGEON, "hero");
		if (hero == null || scene == null || !Refl.cls(GAME_SCENE).isInstance(scene)) {
			throw new Notice("Start or continue a game first.");
		}
		return hero;
	}

	static Object level() throws Exception {
		return Refl.sget(DUNGEON, "level");
	}

	// ---- items ----

	public static class Entry {
		public final Class<?> cls;
		public final String name;
		public final String category;

		Entry(Class<?> cls, String category) {
			this.cls = cls;
			this.category = category;
			this.name = prettyName(cls);
		}
	}

	static String prettyName(Class<?> c) {
		String n = c.getName();
		n = n.substring(n.lastIndexOf('.') + 1).replace('$', ' ');
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n.length(); i++) {
			char ch = n.charAt(i);
			if (i > 0 && Character.isUpperCase(ch) && n.charAt(i - 1) != ' ' && !Character.isUpperCase(n.charAt(i - 1))) sb.append(' ');
			sb.append(ch);
		}
		return sb.toString().replace(" Of ", " of ").replace(" The ", " the ");
	}

	static String prettyCategory(String enumName) {
		if (enumName.equals("WEP") || enumName.equals("WEAPON")) return "Weapon";
		if (enumName.equals("MIS") || enumName.equals("MISSILE")) return "Thrown weapon";
		String s = enumName.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	/** Every item the game can generate, plus exotic potions and scrolls and a few specials. */
	public static List<Entry> catalog() throws Exception {
		LinkedHashSet<Class<?>> seen = new LinkedHashSet<>();
		List<Entry> out = new ArrayList<>();
		Class<?> itemCls = Refl.cls(P + "items.Item");

		for (Object cat : Refl.cls(P + "items.Generator$Category").getEnumConstants()) {
			String name = ((Enum<?>) cat).name();
			if (name.equals("GOLD")) continue;
			Class<?>[] classes = (Class<?>[]) Refl.get(cat, "classes");
			if (classes == null) continue;
			for (Class<?> c : classes) add(out, seen, itemCls, c, prettyCategory(name.replaceAll("_T\\d$", "")));
		}
		for (String exo : new String[]{"items.potions.exotic.ExoticPotion", "items.scrolls.exotic.ExoticScroll"}) {
			try {
				Map<?, ?> map = (Map<?, ?>) Refl.sget(P + exo, "regToExo");
				for (Object c : map.values()) add(out, seen, itemCls, (Class<?>) c, exo.contains("Potion") ? "Exotic potion" : "Exotic scroll");
			} catch (Exception ignored) {
			}
		}
		String[] extras = {
				"items.bags.VelvetPouch", "items.bags.ScrollHolder", "items.bags.PotionBandolier", "items.bags.MagicalHolster",
				"items.Ankh", "items.Stylus", "items.Torch", "items.Honeypot", "items.trinkets.TrinketCatalyst",
				"items.potions.elixirs.ElixirOfMight", "items.potions.elixirs.ElixirOfAquaticRejuvenation",
				"items.spells.MagicalInfusion", "items.spells.Alchemize"
		};
		for (String e : extras) {
			try {
				add(out, seen, itemCls, Refl.cls(P + e), "Other");
			} catch (Exception ignored) {
				//not in this version of the game
			}
		}
		return out;
	}

	private static void add(List<Entry> out, LinkedHashSet<Class<?>> seen, Class<?> itemCls, Class<?> c, String cat) {
		if (c == null || Modifier.isAbstract(c.getModifiers()) || !itemCls.isAssignableFrom(c) || !seen.add(c)) return;
		out.add(new Entry(c, cat));
	}

	public static String give(Entry e, int upgrades, int amount) throws Exception {
		Object hero = hero();
		Object item = e.cls.getDeclaredConstructor().newInstance();
		if (upgrades > 0 && (Boolean) Refl.call(item, "isUpgradable")) Refl.call(item, "upgrade", upgrades);
		if (amount > 1 && (Boolean) Refl.get(item, "stackable")) Refl.call(item, "quantity", amount);
		Refl.call(item, "identify");
		String name = String.valueOf(Refl.call(item, "name"));
		if ((Boolean) Refl.call(item, "collect")) {
			return "Added: " + name;
		}
		Object heap = Refl.call(level(), "drop", item, Refl.getInt(hero, "pos"));
		try {
			Object sprite = heap == null ? null : Refl.get(heap, "sprite");
			if (sprite != null) Refl.call(sprite, "drop");
		} catch (Exception ignored) {
		}
		return "Backpack full, dropped at your feet: " + name;
	}

	// ---- cheats ----

	public static String heal() throws Exception {
		Object hero = hero();
		Refl.set(hero, "HP", Refl.getInt(hero, "HT"));
		return "Healed to full.";
	}

	/** Keeps the hero invulnerable and at full health while god mode is on. */
	public static String godTick(boolean on) throws Exception {
		Object hero = hero();
		Class<?> inv = Refl.cls(P + "actors.buffs.Invulnerability");
		Object buff = Refl.call(hero, "buff", inv);
		if (on) {
			Refl.set(hero, "HP", Refl.getInt(hero, "HT"));
			if (buff == null) Refl.scall(P + "actors.buffs.Buff", "affect", hero, inv, 1000000f);
		} else if (buff != null && ((Number) Refl.call(buff, "cooldown")).floatValue() > 1000f) {
			//only remove god mode's own long invulnerability, not a short one from the game (an ankh)
			Refl.call(buff, "detach");
		}
		return null;
	}

	public static String addGold(int amount) throws Exception {
		hero();
		Refl.sset(DUNGEON, "gold", ((Number) Refl.sget(DUNGEON, "gold")).intValue() + amount);
		return "+" + amount + " gold.";
	}

	public static String addEnergy(int amount) throws Exception {
		hero();
		Refl.sset(DUNGEON, "energy", ((Number) Refl.sget(DUNGEON, "energy")).intValue() + amount);
		return "+" + amount + " alchemy energy.";
	}

	public static String levelUp() throws Exception {
		Object hero = hero();
		int need = (Integer) Refl.call(hero, "maxExp") - Refl.getInt(hero, "exp");
		Refl.call(hero, "earnExp", Math.max(1, need), hero.getClass());
		return "Level up! Now level " + Refl.getInt(hero, "lvl") + ".";
	}

	public static String addStrength() throws Exception {
		Object hero = hero();
		Refl.set(hero, "STR", Refl.getInt(hero, "STR") + 1);
		return "Strength is now " + Refl.getInt(hero, "STR") + ".";
	}

	public static String feed() throws Exception {
		Object hero = hero();
		Object hunger = Refl.call(hero, "buff", Refl.cls(P + "actors.buffs.Hunger"));
		if (hunger == null) throw new Notice("Your hero isn't hungry.");
		Refl.call(hunger, "satisfy", 450f);
		return "Hunger filled.";
	}

	public static String identifyAll() throws Exception {
		Object hero = hero();
		int n = 0;
		for (Object item : (Iterable<?>) Refl.get(hero, "belongings")) {
			Refl.call(item, "identify");
			n++;
		}
		return "Identified " + n + " items.";
	}

	// ---- map and travel ----

	public static String revealMap() throws Exception {
		hero();
		Object level = level();
		int length = (Integer) Refl.call(level, "length");
		int[] map = (int[]) Refl.get(level, "map");
		boolean[] mapped = (boolean[]) Refl.get(level, "mapped");
		boolean[] discoverable = (boolean[]) Refl.get(level, "discoverable");
		int[] flags = (int[]) Refl.sget(P + "levels.Terrain", "flags");
		final int SECRET = 0x08; //Terrain.SECRET, a constant that release builds don't keep
		int secrets = 0;
		for (int i = 0; i < length; i++) {
			if (!discoverable[i]) continue;
			mapped[i] = true;
			if ((flags[map[i]] & SECRET) != 0) {
				Refl.call(level, "discover", i);
				secrets++;
			}
		}
		refreshMap();
		return secrets == 0 ? "Map revealed." : "Map revealed, " + secrets + " secret spots found.";
	}

	public static String revealTraps() throws Exception {
		hero();
		Object traps = Refl.get(level(), "traps");
		int n = 0;
		for (Object trap : (Collection<?>) Refl.call(traps, "valueList")) {
			if (!(Boolean) Refl.get(trap, "visible")) n++;
			Refl.call(trap, "reveal");
		}
		refreshMap();
		return n == 0 ? "No hidden traps on this floor." : "Revealed " + n + " hidden traps.";
	}

	private static void refreshMap() throws Exception {
		Refl.scall(GAME_SCENE, "updateMap");
		Refl.scall(GAME_SCENE, "updateFog");
		Refl.scall(DUNGEON, "observe");
	}

	public static String travel(boolean down) throws Exception {
		Object hero = hero();
		Object level = level();
		int depth = ((Number) Refl.sget(DUNGEON, "depth")).intValue();
		if (!down && depth <= 1) throw new Notice("You're already on the first floor.");
		Object type = Refl.enumValue(P + "levels.features.LevelTransition$Type", down ? "REGULAR_EXIT" : "REGULAR_ENTRANCE");
		Object transition = Refl.call(level, "getTransition", type);
		if (transition == null) throw new Notice("This floor has no stairs " + (down ? "down." : "up."));
		//boss floors lock their stairs until the boss is beaten
		if ((Boolean) Refl.get(level, "locked")) Refl.set(level, "locked", false);
		if (!(Boolean) Refl.call(level, "activateTransition", hero, transition)) {
			throw new Notice("The stairs can't be used right now.");
		}
		return null;
	}

	// ---- info overlay ----

	public static String info() throws Exception {
		Object hero;
		try {
			hero = hero();
		} catch (Notice n) {
			return null;
		}
		Object level = level();
		StringBuilder sb = new StringBuilder();
		sb.append("Floor ").append(Refl.sget(DUNGEON, "depth"))
				.append("   HP ").append(Refl.getInt(hero, "HP")).append('/').append(Refl.getInt(hero, "HT"))
				.append("   Gold ").append(Refl.sget(DUNGEON, "gold"));

		boolean[] fov = (boolean[]) Refl.get(level, "heroFOV");
		int hidden = 0;
		for (Object trap : (Collection<?>) Refl.call(Refl.get(level, "traps"), "valueList")) {
			if (!(Boolean) Refl.get(trap, "visible")) hidden++;
		}
		sb.append("\nHidden traps on floor: ").append(hidden);

		int shown = 0;
		for (Object mob : (Collection<?>) Refl.get(level, "mobs")) {
			int pos = Refl.getInt(mob, "pos");
			if (pos < 0 || pos >= fov.length || !fov[pos]) continue;
			if (shown++ == 0) sb.append("\nIn sight:");
			sb.append("\n  ").append(Refl.call(mob, "name")).append("  ")
					.append(Refl.getInt(mob, "HP")).append('/').append(Refl.getInt(mob, "HT"));
		}
		if (shown == 0) sb.append("\nNo enemies in sight");
		return sb.toString();
	}
}
