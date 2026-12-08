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

	/**
	 * The game is in the middle of a turn. The game runs turns on its own thread, and only changes
	 * its state from elsewhere while the hero waits for input; the menu does the same.
	 */
	public static class Busy extends Notice {
		public Busy() { super("The game is busy, try again in a moment."); }
	}

	/** Returned by info() when the game is busy: keep showing the last info. */
	public static final String KEEP = "\u0000keep";

	private static final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

	/**
	 * Runs a job on the game's render thread, then hands its message (or error) to the UI thread.
	 * A job that finds the game mid-turn is tried again shortly (for a few seconds) when someone is
	 * waiting for its result, and skipped otherwise.
	 */
	public static void run(Activity a, Job job, Fn<String> done) {
		run(a, job, done, 0);
	}

	private static void run(Activity a, Job job, Fn<String> done, int attempt) {
		try {
			Class<?> cb = Refl.cls("com.watabou.utils.Callback");
			InvocationHandler h = (proxy, m, args) -> {
				switch (m.getName()) {
					case "call":
						String msg;
						try {
							msg = job.run();
						} catch (Busy b) {
							if (done != null && attempt < 40) {
								ui.postDelayed(() -> run(a, job, done, attempt + 1), 100);
								return null;
							}
							msg = done == null ? null : b.getMessage();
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
		//only touch the game while the hero waits for input and the game's turn thread is parked,
		// as the game itself does (GameScene only wakes that thread from this same render thread)
		if (!(Boolean) Refl.get(hero, "ready") || !turnThreadParked()) throw new Busy();
		return hero;
	}

	/** True when the game's turn thread is waiting (or not running), so the game can't change under us. */
	static boolean turnThreadParked() {
		try {
			Object t = Refl.sget(GAME_SCENE, "actorThread");
			if (!(t instanceof Thread)) return true;
			Thread thread = (Thread) t;
			return !thread.isAlive() || thread.getState() == Thread.State.WAITING;
		} catch (Exception e) {
			return true; //a game version without this thread runs turns on the render thread itself
		}
	}

	static Object level() throws Exception {
		return Refl.sget(DUNGEON, "level");
	}

	// ---- items ----

	public static class Entry {
		public final Class<?> cls;
		public final String category;
		public String name;
		//sprite in sprites/items.png: index, and its rectangle as fractions of the sheet
		public int image = -1;
		public float left, top, right, bottom;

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
		//making a copy of every item touches game state too, so wait for the turn thread like the rest
		if (!turnThreadParked()) throw new Busy();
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
		//each item's in-game name and sprite, read from a fresh copy of it
		Object film = null;
		try {
			film = Refl.sget(P + "sprites.ItemSpriteSheet", "film");
		} catch (Exception ignored) {
		}
		for (Entry e : out) {
			Object item;
			try {
				item = e.cls.getDeclaredConstructor().newInstance();
				e.image = Refl.getInt(item, "image");
			} catch (Throwable t) {
				continue; //keeps the class-based name and a blank slot
			}
			try {
				if (film != null) {
					Object r = Refl.call(film, "get", (Object) e.image);
					if (r != null) {
						e.left = ((Number) Refl.get(r, "left")).floatValue();
						e.top = ((Number) Refl.get(r, "top")).floatValue();
						e.right = ((Number) Refl.get(r, "right")).floatValue();
						e.bottom = ((Number) Refl.get(r, "bottom")).floatValue();
					}
				}
			} catch (Throwable ignored) {
				//the menu falls back to the sprite's whole 16x16 cell
			}
			try {
				Object name = Refl.call(item, "name");
				if (name != null && !String.valueOf(name).isEmpty()) e.name = capitalize(String.valueOf(name));
			} catch (Throwable ignored) {
			}
		}
		return out;
	}

	static String capitalize(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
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
		String name = capitalize(String.valueOf(Refl.call(item, "name")));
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

	/** "No damage": the game's own invulnerability, kept on for as long as the toggle is. */
	public static String noDamageTick(boolean on) throws Exception {
		Object hero = hero();
		Class<?> inv = Refl.cls(P + "actors.buffs.Invulnerability");
		Object buff = Refl.call(hero, "buff", inv);
		if (on) {
			if (buff == null) Refl.scall(P + "actors.buffs.Buff", "affect", hero, inv, 1000000f);
		} else if (buff != null && ((Number) Refl.call(buff, "cooldown")).floatValue() > 1000f) {
			//only removes this toggle's long invulnerability, not a short one from the game (an ankh)
			Refl.call(buff, "detach");
		}
		return null;
	}

	/** "Infinite health": health is put back to full a few times a second. */
	public static String infiniteHealthTick() throws Exception {
		Object hero = hero();
		int ht = Refl.getInt(hero, "HT");
		if (Refl.getInt(hero, "HP") < ht) Refl.set(hero, "HP", ht);
		return null;
	}

	public static String addGold(int amount) throws Exception {
		hero();
		int now = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) ((Number) Refl.sget(DUNGEON, "gold")).intValue() + amount));
		Refl.sset(DUNGEON, "gold", now);
		return "Gold: " + now + ".";
	}

	public static String addEnergy(int amount) throws Exception {
		hero();
		int now = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) ((Number) Refl.sget(DUNGEON, "energy")).intValue() + amount));
		Refl.sset(DUNGEON, "energy", now);
		return "Alchemy energy: " + now + ".";
	}

	public static String levelUp(int levels) throws Exception {
		Object hero = hero();
		levels = Math.max(1, Math.min(levels, 100));
		for (int i = 0; i < levels; i++) {
			int need = (Integer) Refl.call(hero, "maxExp") - Refl.getInt(hero, "exp");
			Refl.call(hero, "earnExp", Math.max(1, need), hero.getClass());
		}
		return "Now level " + Refl.getInt(hero, "lvl") + ".";
	}

	public static String addStrength(int amount) throws Exception {
		Object hero = hero();
		Refl.set(hero, "STR", Math.max(1, Refl.getInt(hero, "STR") + amount));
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

	// ---- hero unlocks ----

	/**
	 * Unlocks every hero, by adding their unlock badges to the game's saved list of earned badges
	 * (badges.dat, in this app's own storage). Returns null when it has nothing to do.
	 */
	public static String unlockAllHeroes() throws Exception {
		if (Refl.scall(GAME, "scene") == null) throw new Notice("not ready"); //the game's files aren't set up yet
		String badges = P + "Badges";
		Refl.scall(badges, "loadGlobal");
		@SuppressWarnings("unchecked")
		java.util.Set<Object> global = (java.util.Set<Object>) Refl.sget(badges, "global");
		int added = 0;
		for (String b : new String[]{"UNLOCK_MAGE", "UNLOCK_ROGUE", "UNLOCK_HUNTRESS", "UNLOCK_DUELIST", "UNLOCK_CLERIC"}) {
			try {
				if (global.add(Refl.enumValue(badges + "$Badge", b))) added++;
			} catch (NoSuchFieldException ignored) {
				//a hero this version of the game doesn't have
			}
		}
		if (added > 0) {
			Refl.sset(badges, "saveNeeded", true);
			Refl.scall(badges, "saveGlobal");
		}
		return added > 0 ? "All heroes unlocked." : "";
	}

	// ---- info overlay ----

	public static String info() throws Exception {
		Object hero;
		try {
			hero = hero();
		} catch (Busy b) {
			return KEEP;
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
