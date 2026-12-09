/*
 * SPD God Mode, the in-game mod menu, built with the game's own interface.
 */

package com.shatteredpixel.shatteredpixeldungeon.godmode;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.items.Generator;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.ExoticPotion;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ExoticScroll;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.utils.Reflection;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashSet;

/**
 * SPD God Mode for the web version: a MOD button in the game that opens {@link WndGodMode}, the
 * cheats it keeps on (no damage, infinite health), and the info box. Off unless {@link #enabled}
 * is set when the game starts (the God Mode site does this).
 */
public class GodMode {

	public static boolean enabled = false;
	/** The SPD Labs site: the button opens the SPD Labs window instead. */
	public static boolean labs = false;

	public static boolean noDamage = false;
	public static boolean infiniteHealth = false;
	public static boolean showInfo = false;

	public static int giveLevel = 0;
	public static int giveAmount = 1;

	// ---- MOD button and info box, added to the game screen ----

	private static RenderedTextBlock info;
	private static ColorBlock infoBg;
	private static float infoTimer = 0;

	/** Adds the MOD button (and info box) to a new game screen. */
	public static void attach(GameScene scene, float top) {
		if (!enabled) return;
		RedButton mod = new RedButton(labs ? "LABS" : "MOD", 6) {
			@Override
			protected void onClick() {
				if (labs) {
					String msg = com.spdlabs.Labs.open();
					if ("busy".equals(msg)) GLog.w("Wait for your turn, then tap LABS again.");
					else if (msg != null) GLog.w(msg);
					return;
				}
				GameScene.show(new WndGodMode());
			}
		};
		mod.camera = PixelScene.uiCamera;
		mod.setRect(2, top, 22, 16);
		scene.add(mod);

		infoBg = new ColorBlock(1, 1, 0xB0101014);
		infoBg.camera = PixelScene.uiCamera;
		infoBg.visible = false;
		scene.add(infoBg);
		info = PixelScene.renderTextBlock(6);
		info.camera = PixelScene.uiCamera;
		info.maxWidth(90);
		info.visible = false;
		scene.add(info);
		infoTimer = 0;
	}

	/** Called every frame by the game screen: keeps the toggles applied and the info box current. */
	public static void update() {
		if (!enabled) return;
		if (labs) {
			//SPD Labs runs its own toggles and overlay
			com.spdlabs.Labs.tick();
			return;
		}
		Hero hero = Dungeon.hero;
		if (hero == null || !hero.isAlive()) return;

		Invulnerability inv = hero.buff(Invulnerability.class);
		if (noDamage) {
			if (inv == null) Buff.affect(hero, Invulnerability.class, 1000000f);
		} else if (inv != null && inv.cooldown() > 1000f) {
			//only this toggle's long invulnerability, not a short one from the game (an ankh)
			inv.detach();
		}
		if (infiniteHealth && hero.HP < hero.HT) hero.HP = hero.HT;

		if (info != null) {
			info.visible = infoBg.visible = showInfo;
			if (showInfo && (infoTimer -= Game.elapsed) <= 0) {
				infoTimer = 0.4f;
				info.text(infoText());
				float w = PixelScene.uiCamera.width;
				info.setPos(w - info.width() - 4, 26);
				infoBg.x = info.left() - 2;
				infoBg.y = info.top() - 2;
				infoBg.size(info.width() + 4, info.height() + 4);
			}
		}
	}

	private static String infoText() {
		Hero hero = Dungeon.hero;
		Level level = Dungeon.level;
		StringBuilder sb = new StringBuilder();
		sb.append("Floor ").append(Dungeon.depth).append("  HP ").append(hero.HP).append('/').append(hero.HT)
				.append("  Gold ").append(Dungeon.gold);
		int hidden = 0;
		for (Trap t : level.traps.valueList()) if (!t.visible) hidden++;
		sb.append("\nHidden traps: ").append(hidden);
		int shown = 0;
		for (Mob m : level.mobs.toArray(new Mob[0])) {
			if (m.pos < 0 || m.pos >= level.heroFOV.length || !level.heroFOV[m.pos]) continue;
			sb.append(shown++ == 0 ? "\nIn sight:" : "").append("\n ").append(capital(m.name()))
					.append(' ').append(m.HP).append('/').append(m.HT);
		}
		if (shown == 0) sb.append("\nNo enemies in sight");
		return sb.toString();
	}

	private static String capital(String s) {
		return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	// ---- items ----

	public static class Entry {
		public final Class<? extends Item> cls;
		public final String category;
		public final Item sample;

		Entry(Class<? extends Item> cls, String category, Item sample) {
			this.cls = cls;
			this.category = category;
			this.sample = sample;
		}
	}

	private static String categoryName(Generator.Category c) {
		String n = c.name().replaceAll("_T\\d$", "");
		switch (n) {
			case "WEP": case "WEAPON": return "Weapons";
			case "MIS": case "MISSILE": return "Thrown weapons";
			case "TRINKET": return "Trinkets";
			case "ARMOR": return "Armor";
			case "WAND": return "Wands";
			case "RING": return "Rings";
			case "ARTIFACT": return "Artifacts";
			case "FOOD": return "Food";
			case "POTION": return "Potions";
			case "SEED": return "Seeds";
			case "SCROLL": return "Scrolls";
			case "STONE": return "Runestones";
			default: return capital(n.toLowerCase());
		}
	}

	@SuppressWarnings("unchecked")
	public static ArrayList<Entry> catalog() {
		ArrayList<Entry> out = new ArrayList<>();
		LinkedHashSet<Class<?>> seen = new LinkedHashSet<>();
		for (Generator.Category c : Generator.Category.values()) {
			if (c == Generator.Category.GOLD || c.classes == null) continue;
			for (Class<?> k : c.classes) add(out, seen, k, categoryName(c));
		}
		for (Class<?> k : ExoticPotion.regToExo.values()) add(out, seen, k, "Exotic potions");
		for (Class<?> k : ExoticScroll.regToExo.values()) add(out, seen, k, "Exotic scrolls");
		String[] extras = {
				"items.bags.VelvetPouch", "items.bags.ScrollHolder", "items.bags.PotionBandolier", "items.bags.MagicalHolster",
				"items.Ankh", "items.Stylus", "items.Torch", "items.Honeypot", "items.trinkets.TrinketCatalyst",
				"items.potions.elixirs.ElixirOfMight", "items.potions.elixirs.ElixirOfAquaticRejuvenation",
				"items.spells.MagicalInfusion", "items.spells.Alchemize"
		};
		for (String e : extras) {
			Class<?> k = Reflection.forName("com.shatteredpixel.shatteredpixeldungeon." + e);
			if (k != null) add(out, seen, k, "Other");
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static void add(ArrayList<Entry> out, LinkedHashSet<Class<?>> seen, Class<?> k, String cat) {
		if (k == null || Modifier.isAbstract(k.getModifiers()) || !Item.class.isAssignableFrom(k) || !seen.add(k)) return;
		Item sample = (Item) Reflection.newInstance(k);
		if (sample != null) out.add(new Entry((Class<? extends Item>) k, cat, sample));
	}

	public static void give(Entry e) {
		Hero hero = Dungeon.hero;
		if (hero == null || !hero.isAlive()) return;
		Item item = Reflection.newInstance(e.cls);
		if (item == null) return;
		if (giveLevel > 0 && item.isUpgradable()) item.upgrade(giveLevel);
		if (giveAmount > 1 && item.stackable) item.quantity(giveAmount);
		item.identify();
		String name = capital(item.name());
		GameScene.updateItemDisplays = true;
		if (item.collect()) {
			GLog.p("God Mode: added " + name + ".");
		} else {
			Heap heap = Dungeon.level.drop(item, hero.pos);
			if (heap != null && heap.sprite != null) heap.sprite.drop();
			GLog.w("God Mode: backpack full, dropped " + name + " at your feet.");
		}
	}

	// ---- cheats ----

	public static String heal() {
		Dungeon.hero.HP = Dungeon.hero.HT;
		return "Healed to full.";
	}

	public static String levelUp(int levels) {
		Hero hero = Dungeon.hero;
		levels = Math.max(1, Math.min(levels, 100));
		for (int i = 0; i < levels; i++) {
			hero.earnExp(Math.max(1, hero.maxExp() - hero.exp), Hero.class);
		}
		return "Now level " + hero.lvl + ".";
	}

	public static String addStrength(int n) {
		Dungeon.hero.STR = Math.max(1, Dungeon.hero.STR + n);
		return "Strength is now " + Dungeon.hero.STR + ".";
	}

	public static String addGold(int n) {
		Dungeon.gold = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) Dungeon.gold + n));
		return "Gold: " + Dungeon.gold + ".";
	}

	public static String addEnergy(int n) {
		Dungeon.energy = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) Dungeon.energy + n));
		return "Alchemy energy: " + Dungeon.energy + ".";
	}

	public static String feed() {
		Hunger h = Dungeon.hero.buff(Hunger.class);
		if (h == null) return "Your hero isn't hungry.";
		h.satisfy(Hunger.STARVING);
		return "Hunger filled.";
	}

	public static String identifyAll() {
		int n = 0;
		for (Item i : Dungeon.hero.belongings) {
			i.identify();
			n++;
		}
		return "Identified " + n + " items.";
	}

	// ---- map and travel ----

	public static String revealMap() {
		Level level = Dungeon.level;
		int secrets = 0;
		for (int i = 0; i < level.length(); i++) {
			if (!level.discoverable[i]) continue;
			level.mapped[i] = true;
			if ((Terrain.flags[level.map[i]] & Terrain.SECRET) != 0) {
				level.discover(i);
				secrets++;
			}
		}
		refreshMap();
		return secrets == 0 ? "Map revealed." : "Map revealed, " + secrets + " secret spots found.";
	}

	public static String revealTraps() {
		int n = 0;
		for (Trap t : Dungeon.level.traps.valueList()) {
			if (!t.visible) n++;
			t.reveal();
		}
		refreshMap();
		return n == 0 ? "No hidden traps on this floor." : "Revealed " + n + " hidden traps.";
	}

	private static void refreshMap() {
		GameScene.updateMap();
		GameScene.updateFog();
		Dungeon.observe();
	}

	public static String travel(boolean down) {
		if (!down && Dungeon.depth <= 1) return "You're already on the first floor.";
		Level level = Dungeon.level;
		LevelTransition t = level.getTransition(down ? LevelTransition.Type.REGULAR_EXIT : LevelTransition.Type.REGULAR_ENTRANCE);
		if (t == null) return "This floor has no stairs " + (down ? "down." : "up.");
		//boss floors lock their stairs until the boss is beaten
		level.locked = false;
		return level.activateTransition(Dungeon.hero, t) ? null : "The stairs can't be used right now.";
	}

	/** A status message in the game's log, in the God Mode colour. Also refreshes the backpack and gold shown. */
	public static void say(String msg) {
		if (msg != null && !msg.isEmpty()) GLog.p(msg);
		GameScene.updateItemDisplays = true;
	}
}
