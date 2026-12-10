/*
 * SPD Labs: experimental tools for Shattered Pixel Dungeon, run inside the game.
 *
 * This code is loaded into the running game (by the SPD Labs app, or as an LSPosed/LSPatch
 * module) and uses the game's own classes directly. It only uses classes and members that the
 * official release build keeps, which build-labs.sh checks.
 */

package com.spdlabs;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bee;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mimic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Statue;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.VaultLaser;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.VaultSentry;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Wraith;
import com.shatteredpixel.shatteredpixeldungeon.items.Generator;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.Artifact;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.CrystalKey;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.GoldenKey;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.Key;
import com.shatteredpixel.shatteredpixeldungeon.journal.Notes;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.ExoticPotion;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ExoticScroll;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.Trinket;
import com.shatteredpixel.shatteredpixeldungeon.journal.Bestiary;
import com.shatteredpixel.shatteredpixeldungeon.journal.Catalog;
import com.shatteredpixel.shatteredpixeldungeon.levels.CavesBossLevel;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel;
import com.shatteredpixel.shatteredpixeldungeon.levels.builders.FigureEightBuilder;
import com.shatteredpixel.shatteredpixeldungeon.levels.builders.LoopBuilder;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.special.SpecialRoom;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.plants.Plant;
import com.shatteredpixel.shatteredpixeldungeon.scenes.CellSelector;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.shatteredpixel.shatteredpixeldungeon.tiles.TerrainFeaturesTilemap;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.Scene;
import com.watabou.noosa.TextureFilm;
import com.watabou.utils.Bundle;
import com.watabou.utils.PointF;
import com.watabou.utils.Reflection;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashSet;

public class Labs {

	public static final String NAME = "SPD Labs";

	public static boolean noDamage = false;
	public static boolean infiniteHealth = false;
	public static boolean showInfo = false;
	public static boolean showHitboxes = false;

	public static int giveLevel = 0;
	public static int giveAmount = 1;

	// ---- entry points for the app ----

	/** Opens the SPD Labs window, if a game is being played. Called on the game's render thread. */
	public static String open() {
		if (!inGame()) return "Start or continue a game first.";
		//the button opens and closes the window
		WndLabs open = WndLabs.current;
		if (open != null && open.parent != null) {
			open.hide();
			return null;
		}
		if (!idle()) return "busy";
		attach();
		if (gridSpawn != null) endGrid(false);
		GameScene.show(new WndLabs());
		return null;
	}

	/** Called a few times a second by the app: keeps the per-frame overlay attached to the game screen. */
	public static void tick() {
		if (inGame()) {
			attach();
			if (pendingMessage != null) {
				String m = pendingMessage;
				pendingMessage = null;
				if (m.startsWith("!")) GLog.w(m.substring(1));
				else GLog.p(m);
			}
		}
	}

	/** A message to show once the game screen is back (after a floor rebuild). */
	static volatile String pendingMessage;

	static boolean inGame() {
		Scene s = Game.scene();
		return s instanceof GameScene && Dungeon.hero != null && Dungeon.level != null;
	}

	/**
	 * True when the hero waits for input and the game's turn thread is parked: the only time the
	 * game itself changes its state from outside that thread, so the only time Labs does.
	 */
	static boolean idle() {
		Hero hero = Dungeon.hero;
		if (hero == null || !hero.ready || !hero.isAlive()) return false;
		try {
			Field f = GameScene.class.getDeclaredField("actorThread");
			f.setAccessible(true);
			Object t = f.get(null);
			if (t instanceof Thread) {
				Thread thread = (Thread) t;
				if (!thread.isAlive()) return true;
				//looked up by name, so the same code also builds for the browser (which has no thread states)
				Object state = Thread.class.getMethod("getState").invoke(thread);
				return "WAITING".equals(String.valueOf(state));
			}
		} catch (Throwable ignored) {
		}
		return true;
	}

	// ---- per-frame overlay: toggles, info box, hitboxes ----

	private static Overlay overlay;

	private static void attach() {
		Scene s = Game.scene();
		if (overlay != null && overlay.parent == s) return;
		//a new game screen (another floor): a grid that was being placed is gone
		gridSpawn = null;
		gridAnchor = -1;
		gridListener = null;
		overlay = new Overlay();
		s.add(overlay);
	}

	/** Lives in the game screen and runs every frame. */
	static class Overlay extends Group {

		private final ColorBlock infoBg;
		private final RenderedTextBlock info;
		private final ArrayList<ColorBlock> boxes = new ArrayList<>();
		private float infoTimer = 0;

		Overlay() {
			infoBg = new ColorBlock(1, 1, 0xB0101014);
			infoBg.camera = PixelScene.uiCamera;
			add(infoBg);
			info = PixelScene.renderTextBlock(6);
			info.camera = PixelScene.uiCamera;
			info.maxWidth(90);
			add(info);
		}

		@Override
		public void update() {
			super.update();
			try {
				step();
			} catch (Throwable ignored) {
				//the overlay must never stop the game
			}
		}

		private void step() {
			Hero hero = Dungeon.hero;
			if (hero == null || Dungeon.level == null) return;

			//cheats change the game, so only between turns
			if (idle()) {
				Invulnerability inv = hero.buff(Invulnerability.class);
				if (noDamage) {
					if (inv == null) Buff.affect(hero, Invulnerability.class, 1000000f);
				} else if (inv != null && inv.cooldown() > 1000f) {
					//only this toggle's long invulnerability, not a short one from the game (an ankh)
					inv.detach();
				}
				if (infiniteHealth && hero.HP < hero.HT) hero.HP = hero.HT;
			}

			info.visible = infoBg.visible = showInfo;
			if (showInfo && (infoTimer -= Game.elapsed) <= 0) {
				infoTimer = 0.4f;
				info.text(infoText());
				info.setPos(PixelScene.uiCamera.width - info.width() - 4, 26);
				infoBg.x = info.left() - 2;
				infoBg.y = info.top() - 2;
				infoBg.size(info.width() + 4, info.height() + 4);
			}

			int used = drawHitboxes(0);
			used = drawGrid(used);
			for (int i = used; i < boxes.size(); i++) boxes.get(i).visible = false;
			layoutGridButtons();
		}

		private RedButton confirm, cancel;

		/** The Confirm spawn and Cancel buttons, in the bottom right corner while a grid is being placed. */
		private void layoutGridButtons() {
			boolean on = gridSpawn != null;
			if (confirm == null) {
				if (!on) return;
				confirm = new RedButton("Confirm spawn", 8) {
					@Override
					protected void onClick() {
						confirmGrid();
					}
				};
				confirm.camera = PixelScene.uiCamera;
				add(confirm);
				cancel = new RedButton("Cancel", 8) {
					@Override
					protected void onClick() {
						endGrid(true);
					}
				};
				cancel.camera = PixelScene.uiCamera;
				add(cancel);
			}
			confirm.visible = confirm.active = cancel.visible = cancel.active = on;
			if (!on) return;
			confirm.enable(gridAnchor >= 0);
			float W = PixelScene.uiCamera.width, H = PixelScene.uiCamera.height;
			float cw = confirm.reqWidth() + 6, xw = cancel.reqWidth() + 6;
			float y = H - 52;
			confirm.setRect(W - cw - 2, y, cw, 18);
			cancel.setRect(confirm.left() - xw - 2, y, xw, 18);
		}

		/** Green on the tiles of the grid that will get a spawn, red on the ones that won't. */
		private int drawGrid(int used) {
			if (gridSpawn == null || gridAnchor < 0) return used;
			float sz = DungeonTilemap.SIZE;
			for (int cell : gridCells()) {
				boolean ok = gridCellOk(gridSpawn, cell);
				int fill = ok ? 0x5522DD44 : 0x55FF2020;
				int edge = ok ? 0xDD22DD44 : 0xDDFF2020;
				PointF p = DungeonTilemap.tileToWorld(cell);
				used = box(used, p.x, p.y, sz, sz, fill);
				used = box(used, p.x, p.y, sz, 1, edge);
				used = box(used, p.x, p.y + sz - 1, sz, 1, edge);
				used = box(used, p.x, p.y, 1, sz, edge);
				used = box(used, p.x + sz - 1, p.y, 1, sz, edge);
			}
			return used;
		}

		/** A red box on the tile of every enemy in sight, green for allies. */
		private int drawHitboxes(int used) {
			if (showHitboxes) {
				Level level = Dungeon.level;
				Mob[] mobs;
				try {
					mobs = level.mobs.toArray(new Mob[0]);
				} catch (Exception e) {
					return used; //the mob list changed mid-copy, try again next frame
				}
				for (Mob m : mobs) {
					if (m.pos < 0 || m.pos >= level.heroFOV.length || !level.heroFOV[m.pos]) continue;
					boolean ally = m.alignment == com.shatteredpixel.shatteredpixeldungeon.actors.Char.Alignment.ALLY;
					int fill = ally ? 0x4422DD44 : 0x44FF2020;
					int edge = ally ? 0xCC22DD44 : 0xCCFF2020;
					PointF p = DungeonTilemap.tileToWorld(m.pos);
					float sz = DungeonTilemap.SIZE;
					used = box(used, p.x, p.y, sz, sz, fill);
					used = box(used, p.x, p.y, sz, 1, edge);
					used = box(used, p.x, p.y + sz - 1, sz, 1, edge);
					used = box(used, p.x, p.y, 1, sz, edge);
					used = box(used, p.x + sz - 1, p.y, 1, sz, edge);
				}
			}
			return used;
		}

		private int box(int i, float x, float y, float w, float h, int color) {
			ColorBlock b;
			if (i < boxes.size()) {
				b = boxes.get(i);
			} else {
				b = new ColorBlock(1, 1, 0xFFFFFFFF);
				boxes.add(b);
				GameScene.effect(b);
			}
			b.visible = true;
			b.color(color & 0xFFFFFF);
			b.alpha(((color >>> 24) & 0xFF) / 255f);
			b.x = x;
			b.y = y;
			b.size(w, h);
			return i + 1;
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

	static String capital(String s) {
		return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	/** A message in the game log, in the green the game uses for good news. */
	static void say(String msg) {
		if (msg != null && msg.startsWith("!")) GLog.w(msg.substring(1));
		else if (msg != null && !msg.isEmpty()) GLog.p(msg);
		GameScene.updateItemDisplays = true;
	}

	/** Runs a change to the game only between turns. */
	static void act(Action a) {
		if (!idle()) {
			GLog.w("Wait for your turn, then try again.");
			return;
		}
		try {
			say(a.run());
		} catch (Throwable t) {
			GLog.w(NAME + ": that didn't work (" + t.getClass().getSimpleName() + ").");
		}
	}

	interface Action { String run(); }

	// ---- items ----

	static class Entry {
		final Class<?> cls;
		final String category;
		final Image icon;
		/** The game's small symbol for what a potion, scroll, stone or ring really is (null for other items). */
		Image mark;
		/** Its real name and description, even while the item is unidentified in this run. */
		String realName, realDesc;

		Entry(Class<?> cls, String category, Image icon) {
			this.cls = cls;
			this.category = category;
			this.icon = icon;
		}
	}

	static ArrayList<Entry> items() {
		ArrayList<Entry> out = new ArrayList<>();
		LinkedHashSet<Class<?>> seen = new LinkedHashSet<>();
		//the game's own item catalog (the journal's), in its order
		for (Catalog c : Catalog.values()) {
			String title;
			try {
				title = capital(c.title());
			} catch (Throwable t) {
				title = "Other";
			}
			for (Class<?> k : c.items()) addItem(out, seen, k, title);
		}
		//anything the item generator makes that the catalog doesn't list
		for (Generator.Category c : Generator.Category.values()) {
			if (c == Generator.Category.GOLD || c.classes == null) continue;
			for (Class<?> k : c.classes) addItem(out, seen, k, "Other");
		}
		for (Class<?> k : ExoticPotion.regToExo.values()) addItem(out, seen, k, "Other");
		for (Class<?> k : ExoticScroll.regToExo.values()) addItem(out, seen, k, "Other");
		return out;
	}

	private static void addItem(ArrayList<Entry> out, LinkedHashSet<Class<?>> seen, Class<?> k, String cat) {
		if (k == null || Modifier.isAbstract(k.getModifiers()) || !Item.class.isAssignableFrom(k) || !seen.add(k)) return;
		try {
			Item sample = (Item) Reflection.newInstance(k);
			if (sample == null) return;
			Entry e = new Entry(k, cat, new ItemSprite(sample));
			if (sample.icon != -1) {
				e.mark = new Image(Assets.Sprites.ITEM_ICONS);
				e.mark.frame(ItemSpriteSheet.Icons.film.get(sample.icon));
			}
			//read from the game's text, so looking doesn't identify the item for the rest of the run
			e.realName = capital(sample.trueName());
			String desc = Messages.get(k, "desc");
			if (desc == null || desc.isEmpty() || desc.startsWith("!!!")) desc = sample.desc();
			e.realDesc = desc;
			out.add(e);
		} catch (Throwable ignored) {
		}
	}

	static String give(Entry e) {
		Hero hero = Dungeon.hero;
		Item item = (Item) Reflection.newInstance(e.cls);
		if (item == null) return null;
		if (giveLevel > 0 && item.isUpgradable()) item.upgrade(giveLevel);
		//trinkets are upgraded with alchemy energy in the game, and only go up to +3
		String capped = "";
		if (giveLevel > 0 && item instanceof Trinket) {
			item.upgrade(Math.min(giveLevel, TRINKET_MAX));
			if (giveLevel > TRINKET_MAX) capped = " (trinkets only go up to +" + TRINKET_MAX + ")";
		}
		//artifacts grow by use in the game; their level shows as +0 to +10 whatever their real cap
		if (giveLevel > 0 && item instanceof Artifact) {
			((Artifact) item).transferUpgrade(Math.min(giveLevel, ARTIFACT_MAX));
			if (giveLevel > ARTIFACT_MAX) capped = " (artifacts only go up to +" + ARTIFACT_MAX + ")";
		}
		if (giveAmount > 1 && item.stackable) item.quantity(giveAmount);
		item.identify();
		String name = capital(item.name());
		if (item instanceof Key) {
			giveKey((Key) item);
			return "Added " + name + (item.quantity() > 1 ? " x" + item.quantity() : "") + " for this floor.";
		}
		if (item instanceof Trinket && item.level() > 0) name += " +" + item.level();
		if (item instanceof Artifact && item.visiblyUpgraded() > 0) name += " +" + item.visiblyUpgraded();
		if (!capped.isEmpty()) name += capped;
		if (item.collect()) return "Added " + name + ".";
		Heap heap = Dungeon.level.drop(item, hero.pos);
		if (heap != null && heap.sprite != null) heap.sprite.drop();
		return "Backpack full, dropped " + name + " at your feet.";
	}

	// ---- spawning: pick something, then tap tiles to place it ----

	interface Placer { String place(int cell); }

	static class Spawn {
		final String name;
		final String category;
		final Image icon;
		final Placer placer;
		/** Creatures can stand in doorways; traps, plants and objects can't go there. */
		boolean creature = false;

		Spawn(String name, String category, Image icon, Placer placer) {
			this.name = name;
			this.category = category;
			this.icon = icon;
			this.placer = placer;
			//big sprites (statues, bosses) are shrunk to fit a grid slot
			float w = icon.width(), h = icon.height();
			if (w > 16 || h > 16) {
				float k = 16f / Math.max(w, h);
				icon.scale.set(icon.scale.x * k, icon.scale.y * k);
			}
		}
	}

	static ArrayList<Spawn> spawns() {
		ArrayList<Spawn> out = new ArrayList<>();

		//everything in the game's own bestiary (the journal's), in its order and groups
		for (Bestiary cat : Bestiary.values()) {
			String title;
			try {
				title = capital(cat.title());
			} catch (Throwable t) {
				title = cat.name();
			}
			if (cat == Bestiary.BOSSES || cat == Bestiary.NEUTRAL || cat == Bestiary.ALLY || cat == Bestiary.QUEST) {
				title += " (experimental)";
			}
			for (Class<?> k : cat.entities()) {
				if (Modifier.isAbstract(k.getModifiers())) continue;
				try {
					if (Mob.class.isAssignableFrom(k)) {
						Mob sample = (Mob) Reflection.newInstance(k);
						if (sample == null) continue;
						//a mimic calls itself a chest until it's found out; show its real name
						if (sample instanceof Mimic) sample.alignment = Char.Alignment.ENEMY;
						Image icon = sample.sprite();
						if (icon == null) continue;
						Spawn sp = new Spawn(capital(sample.name()), title, icon, cell -> spawnMob(k, cell));
						sp.creature = true;
						out.add(sp);
					} else if (Trap.class.isAssignableFrom(k)) {
						Trap sample = (Trap) Reflection.newInstance(k);
						Image icon = sample == null ? null : TerrainFeaturesTilemap.getTrapVisual(sample);
						if (icon == null) continue;
						out.add(new Spawn(capital(sample.name()), title, icon, cell -> spawnTrap(k, cell)));
					} else if (Plant.class.isAssignableFrom(k)) {
						Plant sample = (Plant) Reflection.newInstance(k);
						Image icon = sample == null ? null : TerrainFeaturesTilemap.getPlantVisual(sample);
						if (icon == null) continue;
						out.add(new Spawn(capital(sample.name()), title, icon, cell -> spawnPlant(k, cell)));
					}
				} catch (Throwable ignored) {
				}
			}
		}

		out.add(new Spawn("Skeleton", "Objects", new ItemSprite(ItemSpriteSheet.BONES), cell -> spawnHeap(Heap.Type.SKELETON, cell)));
		out.add(new Spawn("Gravestone", "Objects", new ItemSprite(ItemSpriteSheet.TOMB), cell -> spawnHeap(Heap.Type.TOMB, cell)));
		out.add(new Spawn("Remains", "Objects", new ItemSprite(ItemSpriteSheet.REMAINS), cell -> spawnHeap(Heap.Type.REMAINS, cell)));
		out.add(new Spawn("Chest", "Objects", new ItemSprite(ItemSpriteSheet.CHEST), cell -> spawnHeap(Heap.Type.CHEST, cell)));
		out.add(new Spawn("Locked chest (and its key)", "Objects", new ItemSprite(ItemSpriteSheet.LOCKED_CHEST), cell -> spawnHeap(Heap.Type.LOCKED_CHEST, cell)));
		out.add(new Spawn("Crystal chest (and its key)", "Objects", new ItemSprite(ItemSpriteSheet.CRYSTAL_CHEST), cell -> spawnHeap(Heap.Type.CRYSTAL_CHEST, cell)));

		addTerrain(out, "Statue", Terrain.STATUE, DungeonTileSheet.FLAT_STATUE);
		addTerrain(out, "Barricade", Terrain.BARRICADE, DungeonTileSheet.FLAT_BARRICADE);
		addTerrain(out, "Bookshelf", Terrain.BOOKSHELF, DungeonTileSheet.FLAT_BOOKSHELF);
		addTerrain(out, "Tall grass", Terrain.HIGH_GRASS, DungeonTileSheet.FLAT_HIGH_GRASS);
		addTerrain(out, "Grass", Terrain.GRASS, DungeonTileSheet.GRASS);
		addTerrain(out, "Embers", Terrain.EMBERS, DungeonTileSheet.EMBERS);
		return out;
	}

	private static String spawnPlant(Class<?> k, int cell) {
		Level l = Dungeon.level;
		if (!freeFloor(cell) || l.heaps.get(cell) != null || l.traps.get(cell) != null
				|| l.map[cell] == Terrain.DOOR || l.map[cell] == Terrain.OPEN_DOOR) {
			return "!Pick an empty floor tile.";
		}
		//plants that grow from a seed are planted the game's way; the rest are put down directly
		Class<?> seedCls = Reflection.forName(k.getName() + "$Seed");
		Plant p;
		if (seedCls != null && Plant.Seed.class.isAssignableFrom(seedCls)) {
			p = l.plant((Plant.Seed) Reflection.newInstance(seedCls), cell);
		} else {
			Plant old = l.plants.get(cell);
			if (old != null) old.wither();
			p = (Plant) Reflection.newInstance(k);
			p.pos = cell;
			l.plants.put(cell, p);
			GameScene.plantSeed(cell);
		}
		if (p == null) return "!That can't grow there.";
		return "Planted " + capital(p.name()) + ".";
	}

	private static void addTerrain(ArrayList<Spawn> out, String name, int terrain, int tile) {
		Image icon = new Image(Dungeon.level.tilesTex());
		icon.frame(new TextureFilm(icon.texture, DungeonTilemap.SIZE, DungeonTilemap.SIZE).get(tile));
		out.add(new Spawn(name, "Objects", icon, cell -> spawnTerrain(terrain, cell)));
	}

	private static boolean freeFloor(int cell) {
		Level l = Dungeon.level;
		return cell >= 0 && cell < l.length() && l.passable[cell] && !l.solid[cell] && Actor.findChar(cell) == null;
	}

	/** Bosses that only work on their own boss floor (they crash the game anywhere else). */
	private static String bossFloorNeeded(Class<?> k) {
		String n = k.getSimpleName();
		String need = null, layout = null;
		if (n.equals("Tengu")) { need = "PrisonBossLevel"; layout = "Prison boss"; }
		else if (n.equals("DM300") || n.equals("Pylon")) { need = "CavesBossLevel"; layout = "Caves boss"; }
		else if (n.equals("DwarfKing")) { need = "CityBossLevel"; layout = "City boss"; }
		if (n.equals("VaultBossElemental")) {
			//its attacks are built around the arena of the vault quest
			return "!The Greater elemental only works in the vault it guards.";
		}
		if (need == null || Dungeon.level.getClass().getSimpleName().equals(need)) return null;
		return "!That boss only works on its own floor: rebuild this floor as " + layout + " (Levels tab) first.";
	}

	/**
	 * On the DM-300 floor, any boss dying clears the floor's pylon energy, which only exists once the
	 * fight has begun. Bosses spawned (or removed) before then would crash the game, so it's added empty.
	 */
	static void prepareForBossDeaths() {
		Level l = Dungeon.level;
		if (l instanceof CavesBossLevel && l.blobs.get(CavesBossLevel.PylonEnergy.class) == null) {
			GameScene.add(Blob.seed(l.entrance(), 0, CavesBossLevel.PylonEnergy.class));
		}
	}

	private static String spawnMob(Class<?> k, int cell) {
		String boss = bossFloorNeeded(k);
		if (boss != null) return boss;
		if (!freeFloor(cell)) return "!Pick an empty floor tile.";
		prepareForBossDeaths();
		Mob m;
		String note = "";
		if (Mimic.class.isAssignableFrom(k)) {
			//made the game's way: health for this depth, an item inside, and the reward for killing it.
			// It starts disguised as a chest, like a real mimic
			m = Mimic.spawnAt(cell, k, Generator.random());
			Mob named = (Mob) Reflection.newInstance(k);
			named.alignment = Char.Alignment.ENEMY;
			note = " It's disguised as a chest: hit it or try to open it.";
			GameScene.add(m);
			Dungeon.level.occupyCell(m);
			return "Spawned " + capital(named.name()) + "." + note;
		} else {
			m = (Mob) Reflection.newInstance(k);
			m.pos = cell;
			if (m instanceof Wraith) ((Wraith) m).adjustStats(Dungeon.scalingDepth());
			if (m instanceof Bee) ((Bee) m).spawn(Dungeon.scalingDepth());
			//statues fight with a weapon (and armored ones wear armor) that the game hands them when it makes one
			if (m instanceof Statue) ((Statue) m).createWeapon(true);
			//vault sentries normally get their aim from the vault room they're built in
			int w = Dungeon.level.width();
			if (m instanceof VaultSentry) {
				VaultSentry v = (VaultSentry) m;
				v.scanLength = 5f;
				v.scanWidth = 45f;
				v.scanDirs = new int[][]{{cell - w}, {cell + 1}, {cell + w}, {cell - 1}};
			}
			if (m instanceof VaultLaser) {
				VaultLaser v = (VaultLaser) m;
				v.laserDirs = new int[]{cell - w, cell + 1, cell + w, cell - 1};
				v.curCooldown = 2;
				v.afterShotCooldown = 3;
			}
			m.state = m.HUNTING;
		}
		//anything else that didn't get health of its own
		if (m.HT <= 0) m.HP = m.HT = 10 + 5 * Dungeon.scalingDepth();
		if (m.HP <= 0) m.HP = m.HT;
		GameScene.add(m);
		Dungeon.level.occupyCell(m);
		return "Spawned " + capital(m.name()) + "." + note;
	}

	private static String spawnTrap(Class<?> k, int cell) {
		Level l = Dungeon.level;
		if (!freeFloor(cell) || l.heaps.get(cell) != null || l.map[cell] == Terrain.DOOR || l.map[cell] == Terrain.OPEN_DOOR) {
			return "!Pick an empty floor tile.";
		}
		Trap t = (Trap) Reflection.newInstance(k);
		Level.set(cell, Terrain.TRAP);
		t.reveal();
		l.setTrap(t, cell);
		GameScene.updateMap(cell);
		return "Placed " + capital(t.name()) + ".";
	}

	private static String spawnHeap(Heap.Type type, int cell) {
		Level l = Dungeon.level;
		if (!freeFloor(cell) || l.heaps.get(cell) != null) return "!Pick an empty floor tile.";
		Item inside = Generator.random();
		Heap heap = l.drop(inside, cell);
		heap.type = type;
		if (heap.sprite != null) heap.sprite.view(heap);
		if (type == Heap.Type.LOCKED_CHEST) {
			giveKey(new GoldenKey(Dungeon.depth));
			return "Placed it, and added its golden key.";
		}
		if (type == Heap.Type.CRYSTAL_CHEST) {
			giveKey(new CrystalKey(Dungeon.depth));
			return "Placed it, and added its crystal key.";
		}
		return "Placed it.";
	}

	/**
	 * Keys live in the hero's journal (the key display), not the backpack, and only open locks on
	 * the floor they belong to: this one.
	 */
	static void giveKey(Key k) {
		k.depth = Dungeon.depth;
		Catalog.setSeen(k.getClass());
		Notes.add(k);
		GameScene.updateKeyDisplay();
	}

	private static String spawnTerrain(int terrain, int cell) {
		Level l = Dungeon.level;
		if (!freeFloor(cell) || l.heaps.get(cell) != null || l.traps.get(cell) != null) return "!Pick an empty floor tile.";
		Level.set(cell, terrain);
		GameScene.updateMap(cell);
		Dungeon.observe();
		return "Placed it.";
	}

	/** Lets the player tap one tile to place a spawn there (once). Tapping a tile it can't go on lets them try again. */
	static void startPlacing(Spawn s) {
		GLog.i(NAME + ": tap a tile to place " + s.name + ". Tap your hero to cancel.");
		GameScene.selectCell(new CellSelector.Listener() {

			//after a bad tap the game resets the tile picker (which reads as a cancel); that one is ignored
			private boolean retrying = false;
			private boolean done = false;

			@Override
			public void onSelect(Integer cell) {
				if (done) return;
				if (cell == null) {
					if (retrying) {
						retrying = false;
						return;
					}
					done = true;
					GLog.i(NAME + ": cancelled.");
					return;
				}
				if (Dungeon.hero == null || cell == Dungeon.hero.pos) {
					done = true;
					GLog.i(NAME + ": cancelled.");
					return;
				}
				String msg;
				try {
					msg = s.placer.place(cell);
				} catch (Throwable t) {
					msg = "!" + NAME + ": couldn't place that here (" + t.getClass().getSimpleName() + ").";
				}
				if (msg != null && msg.startsWith("!")) {
					GLog.w(msg.substring(1));
					//let them pick another tile
					retrying = true;
					final CellSelector.Listener again = this;
					Game.runOnRenderThread(() -> {
						retrying = false;
						if (!done && inGame()) GameScene.selectCell(again);
					});
					return;
				}
				done = true;
				if (msg != null) GLog.p(msg);
			}

			@Override
			public String prompt() {
				return "Place " + s.name + " (tap your hero to cancel)";
			}
		});
	}

	// ---- grid spawns: many copies at once, in an area the player places ----

	public static boolean gridMode = false;
	public static int gridW = 3, gridH = 3;
	static volatile Spawn gridSpawn;
	static volatile int gridAnchor = -1;
	private static CellSelector.Listener gridListener;

	/** The map tiles of the grid, centred on the tapped tile (tiles past the map's edge are left out). */
	static ArrayList<Integer> gridCells() {
		ArrayList<Integer> out = new ArrayList<>();
		Level l = Dungeon.level;
		int a = gridAnchor;
		if (l == null || a < 0 || a >= l.length()) return out;
		int w = l.width(), h = l.height();
		int x0 = a % w - (gridW - 1) / 2, y0 = a / w - (gridH - 1) / 2;
		for (int y = y0; y < y0 + gridH; y++) {
			for (int x = x0; x < x0 + gridW; x++) {
				if (x >= 0 && y >= 0 && x < w && y < h) out.add(x + y * w);
			}
		}
		return out;
	}

	/** An open floor tile with nobody and nothing on it (doorways only take creatures). */
	static boolean gridCellOk(Spawn s, int cell) {
		Level l = Dungeon.level;
		if (!freeFloor(cell)) return false;
		if (l.heaps.get(cell) != null || l.traps.get(cell) != null || l.plants.get(cell) != null) return false;
		if (!s.creature && (l.map[cell] == Terrain.DOOR || l.map[cell] == Terrain.OPEN_DOOR)) return false;
		return true;
	}

	/** Lets the player tap (and re-tap) where the grid goes, then press Confirm spawn. */
	static void startGrid(Spawn s) {
		attach();
		gridSpawn = s;
		gridAnchor = -1;
		GLog.i(NAME + ": tap where the " + gridW + "x" + gridH + " grid of " + s.name + " goes, then press Confirm spawn.");
		gridListener = new CellSelector.Listener() {
			@Override
			public void onSelect(Integer cell) {
				if (gridSpawn == null || gridListener != this) return;
				if (cell != null) gridAnchor = cell;
				//keep the tile picker going so the grid can be moved; a reset of the picker isn't a cancel
				final CellSelector.Listener me = this;
				Game.runOnRenderThread(() -> {
					if (gridSpawn != null && gridListener == me && inGame()) GameScene.selectCell(me);
				});
			}

			@Override
			public String prompt() {
				return "Tap to move the grid, then Confirm spawn";
			}
		};
		GameScene.selectCell(gridListener);
	}

	static void endGrid(boolean cancelled) {
		gridSpawn = null;
		gridAnchor = -1;
		gridListener = null;
		if (inGame()) GameScene.cancelCellSelector();
		if (cancelled) GLog.i(NAME + ": cancelled.");
	}

	static void confirmGrid() {
		Spawn s = gridSpawn;
		if (s == null || gridAnchor < 0) return;
		if (!idle()) {
			GLog.w("Wait for your turn, then try again.");
			return;
		}
		int placed = 0, skipped = 0;
		String firstError = null;
		for (int cell : gridCells()) {
			if (!gridCellOk(s, cell)) {
				skipped++;
				continue;
			}
			String msg;
			try {
				msg = s.placer.place(cell);
			} catch (Throwable t) {
				msg = "!couldn't place that here (" + t.getClass().getSimpleName() + ").";
			}
			if (msg != null && msg.startsWith("!")) {
				if (firstError == null) firstError = msg.substring(1);
				skipped++;
			} else {
				placed++;
			}
		}
		endGrid(false);
		if (placed == 0) {
			GLog.w(firstError != null ? firstError : "There was no free tile in the grid.");
		} else {
			GLog.p("Placed " + placed + " x " + s.name + (skipped > 0 ? " (" + skipped + " blocked tiles skipped)." : "."));
		}
		GameScene.updateItemDisplays = true;
	}

	// ---- levels: rebuild this floor in another layout, or go to any floor ----

	static class Layout {
		final String name;
		final String region;
		final Class<?> cls;
		final String tiles;
		final boolean boss;

		Layout(String name, String region, String cls, String tiles, boolean boss) {
			this.name = name;
			this.region = region;
			this.cls = Reflection.forName("com.shatteredpixel.shatteredpixeldungeon.levels." + cls);
			this.tiles = tiles;
			this.boss = boss;
		}
	}

	static ArrayList<Layout> layouts() {
		ArrayList<Layout> out = new ArrayList<>();
		out.add(new Layout("Sewers", "Sewers", "SewerLevel", Assets.Environment.TILES_SEWERS, false));
		out.add(new Layout("Sewers boss (Goo)", "Sewers", "SewerBossLevel", Assets.Environment.TILES_SEWERS, true));
		out.add(new Layout("Prison", "Prison", "PrisonLevel", Assets.Environment.TILES_PRISON, false));
		out.add(new Layout("Prison boss (Tengu)", "Prison", "PrisonBossLevel", Assets.Environment.TILES_PRISON, true));
		out.add(new Layout("Caves", "Caves", "CavesLevel", Assets.Environment.TILES_CAVES, false));
		out.add(new Layout("Caves boss (DM-300)", "Caves", "CavesBossLevel", Assets.Environment.TILES_CAVES, true));
		out.add(new Layout("Dwarven City", "City", "CityLevel", Assets.Environment.TILES_CITY, false));
		out.add(new Layout("City boss (Dwarf King)", "City", "CityBossLevel", Assets.Environment.TILES_CITY, true));
		out.add(new Layout("Demon Halls", "Halls", "HallsLevel", Assets.Environment.TILES_HALLS, false));
		out.add(new Layout("Halls boss (Yog-Dzewa)", "Halls", "HallsBossLevel", Assets.Environment.TILES_HALLS, true));
		out.add(new Layout("Amulet floor", "Halls", "LastLevel", Assets.Environment.TILES_HALLS, false));
		out.removeIf(l -> l.cls == null);
		return out;
	}

	static Image floorIcon(String tiles) {
		Image icon = new Image(tiles);
		icon.frame(new TextureFilm(icon.texture, DungeonTilemap.SIZE, DungeonTilemap.SIZE).get(DungeonTileSheet.FLOOR));
		return icon;
	}

	static String regionTiles(int depth) {
		if (depth <= 5) return Assets.Environment.TILES_SEWERS;
		if (depth <= 10) return Assets.Environment.TILES_PRISON;
		if (depth <= 15) return Assets.Environment.TILES_CAVES;
		if (depth <= 20) return Assets.Environment.TILES_CITY;
		return Assets.Environment.TILES_HALLS;
	}

	/**
	 * Rebuilds the current floor in another layout. Done while the game shows its loading screen,
	 * after the game screen (and its turn thread) has stopped, the way the game itself regenerates
	 * a floor.
	 */
	// floor types and map shapes for rebuilding a floor
	static final String[] FEELING_NAMES = {"Any", "Normal", "Overgrown", "Waterlogged", "Chasms", "Dark",
			"Large", "Dangerous", "Hidden"};
	static final Level.Feeling[] FEELINGS = {null, Level.Feeling.NONE, Level.Feeling.GRASS, Level.Feeling.WATER,
			Level.Feeling.CHASM, Level.Feeling.DARK, Level.Feeling.LARGE, Level.Feeling.TRAPS, Level.Feeling.SECRETS};
	static final String[] SHAPE_NAMES = {"Any", "Loop", "Figure eight"};
	static int feelingChoice = 0;
	static int shapeChoice = 0;

	/** Whether a floor type or shape can be picked for this layout here (the game gives types only to normal floors past floor 1). */
	static boolean canPickFeeling(Layout layout) {
		return !layout.boss && layout.cls != null && RegularLevel.class.isAssignableFrom(layout.cls)
				&& Dungeon.depth > 1 && !Dungeon.bossLevel() && Dungeon.branch == 0;
	}

	static boolean canPickShape(Layout layout) {
		return !layout.boss && layout.cls != null && RegularLevel.class.isAssignableFrom(layout.cls);
	}

	private static int shapeOf(Level level) {
		try {
			Field f = RegularLevel.class.getDeclaredField("builder");
			f.setAccessible(true);
			Object b = f.get(level);
			if (b instanceof LoopBuilder) return 1;
			if (b instanceof FigureEightBuilder) return 2;
		} catch (Throwable ignored) {
			//can't be read here (the browser version): any shape is taken
			return -1;
		}
		return 0;
	}

	/** Rebuilds the current floor with a layout: a new map each time, with the chosen floor type and shape if it can. */
	static void rebuild(Layout layout) {
		if (!idle()) {
			GLog.w("Wait for your turn, then try again.");
			return;
		}
		final Level.Feeling wantFeeling = canPickFeeling(layout) ? FEELINGS[feelingChoice] : null;
		final int wantShape = canPickShape(layout) ? shapeChoice : 0;
		String note = null;
		if (FEELINGS[feelingChoice] != null && wantFeeling == null) {
			note = layout.boss || !RegularLevel.class.isAssignableFrom(layout.cls)
					? "Floor types only work with the normal layouts."
					: "The game has no floor types on floor 1 or boss floors, so this one is a normal floor.";
		}
		if (shapeChoice != 0 && wantShape == 0) {
			note = (note == null ? "" : note + " ") + "Shapes only work with the normal layouts.";
		}
		final String extra = note;

		InterlevelScene.mode = InterlevelScene.Mode.NONE;
		Game.switchScene(InterlevelScene.class, new Game.SceneChangeCallback() {
			@Override
			public void beforeCreate() {
				Level oldLevel = Dungeon.level;
				int oldPos = Dungeon.hero.pos;
				Mob.holdAllies(Dungeon.level);
				SpecialRoom.resetPitRoom(Dungeon.depth + 1);
				Dungeon.level = null;
				Actor.clear();

				//every floor is built from a seed; a new one each time gives a new map. The floor's
				// own seed is put back afterwards, so other floors are not affected.
				long realSeed = Dungeon.seed;
				Bundle before = new Bundle();
				Dungeon.LimitedDrops.store(before);
				Generator.storeInBundle(before);
				java.util.Random rng = new java.util.Random();
				Level level = null;
				boolean matched = false;
				try {
					for (int tries = 0; tries < 150; tries++) {
						if (tries > 0) {
							//a discarded try mustn't use up the run's limited drops
							Dungeon.LimitedDrops.restore(before);
							Generator.restoreFromBundle(before);
						}
						Dungeon.seed = rng.nextLong() & 0xFFFFFFFFFFFFL;
						Level made;
						try {
							made = (Level) Reflection.newInstance(layout.cls);
							made.create();
						} catch (Throwable t) {
							//this seed didn't build: try another one
							continue;
						}
						level = made;
						matched = (wantFeeling == null || level.feeling == wantFeeling)
								&& (wantShape == 0 || shapeOf(level) == wantShape || shapeOf(level) == -1);
						if (matched) break;
					}
				} finally {
					Dungeon.seed = realSeed;
				}

				String msg = NAME + ": rebuilt as " + layout.name;
				if (wantFeeling != null || wantShape != 0) {
					msg += " (" + (wantFeeling != null ? FEELING_NAMES[feelingChoice] : "")
							+ (wantFeeling != null && wantShape != 0 ? ", " : "")
							+ (wantShape != 0 ? SHAPE_NAMES[shapeChoice].toLowerCase() : "") + ")";
				}
				msg += ".";
				if (!matched) msg = "!" + NAME + ": couldn't make that kind of floor this time, so you got a different one. Rebuild again to retry.";
				else if (extra != null) msg = "!" + msg + " " + extra;
				if (level == null) {
					//the layout wouldn't build at all: put the old floor back as it was
					Dungeon.LimitedDrops.restore(before);
					Generator.restoreFromBundle(before);
					pendingMessage = "!" + NAME + ": the game couldn't build " + layout.name + " here, so this floor wasn't changed.";
					Dungeon.switchLevel(oldLevel, oldPos);
					return;
				}
				pendingMessage = msg;

				Dungeon.switchLevel(level, level.entrance());
			}

			@Override
			public void afterCreate() {
			}
		});
	}

	/** Goes to any floor, through the game's own floor change. */
	static String goToFloor(int depth) {
		if (depth == Dungeon.depth && Dungeon.branch == 0) return "You're already on floor " + depth + ".";
		boolean down = depth > Dungeon.depth;
		Level level = Dungeon.level;
		LevelTransition t = new LevelTransition(level, Dungeon.hero.pos,
				down ? LevelTransition.Type.REGULAR_EXIT : LevelTransition.Type.REGULAR_ENTRANCE,
				depth, 0,
				down ? LevelTransition.Type.REGULAR_ENTRANCE : LevelTransition.Type.REGULAR_EXIT);
		Level.beforeTransition();
		InterlevelScene.curTransition = t;
		InterlevelScene.mode = down ? InterlevelScene.Mode.DESCEND : InterlevelScene.Mode.ASCEND;
		Game.switchScene(InterlevelScene.class);
		return null;
	}

	// ---- cheats ----

	static String heal() {
		Dungeon.hero.HP = Dungeon.hero.HT;
		return "Healed to full.";
	}

	static String levelUp(int levels) {
		Hero hero = Dungeon.hero;
		levels = Math.max(1, Math.min(levels, 100));
		for (int i = 0; i < levels; i++) hero.earnExp(Math.max(1, hero.maxExp() - hero.exp), Hero.class);
		return "Now level " + hero.lvl + ".";
	}

	static String addStrength(int n) {
		Dungeon.hero.STR = Math.max(1, Dungeon.hero.STR + n);
		return "Strength is now " + Dungeon.hero.STR + ".";
	}

	static String addGold(int n) {
		Dungeon.gold = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) Dungeon.gold + n));
		return "Gold: " + Dungeon.gold + ".";
	}

	static String addEnergy(int n) {
		Dungeon.energy = (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) Dungeon.energy + n));
		return "Alchemy energy: " + Dungeon.energy + ".";
	}

	static String feed() {
		Hunger h = Dungeon.hero.buff(Hunger.class);
		if (h == null) return "Your hero isn't hungry.";
		h.satisfy(Hunger.STARVING);
		return "Hunger filled.";
	}

	/** The highest level the game's trinkets have (their effects are only defined up to it). */
	static final int TRINKET_MAX = 3;

	/** Upgrades every trinket the hero carries by one level, up to +3. */
	static String upgradeTrinkets() {
		int up = 0, maxed = 0;
		for (Item i : Dungeon.hero.belongings) {
			if (!(i instanceof Trinket)) continue;
			if (i.level() >= TRINKET_MAX) {
				maxed++;
				continue;
			}
			i.upgrade();
			up++;
		}
		if (up == 0 && maxed == 0) return "!You aren't carrying a trinket.";
		if (up == 0) return "!Your trinkets are already at +" + TRINKET_MAX + ", the most they go.";
		return "Upgraded " + up + (up == 1 ? " trinket" : " trinkets") + " by one level"
				+ (maxed > 0 ? " (" + maxed + " already at +" + TRINKET_MAX + ")." : ".");
	}

	/** The highest level an artifact shows (it's always its own top level). */
	static final int ARTIFACT_MAX = 10;

	/** Upgrades every artifact the hero carries or wears by one of its own levels, up to its top level. */
	static String upgradeArtifacts() {
		int up = 0, maxed = 0;
		for (Item i : Dungeon.hero.belongings) {
			if (!(i instanceof Artifact)) continue;
			i.identify();
			if (i.visiblyUpgraded() >= ARTIFACT_MAX) {
				maxed++;
				continue;
			}
			i.upgrade();
			up++;
		}
		if (up == 0 && maxed == 0) return "!You don't have an artifact.";
		if (up == 0) return "!Your artifacts are already at +" + ARTIFACT_MAX + ", the most they go.";
		return "Upgraded " + up + (up == 1 ? " artifact" : " artifacts") + " by one level"
				+ (maxed > 0 ? " (" + maxed + " already at +" + ARTIFACT_MAX + ")." : ".");
	}

	static String identifyAll() {
		int n = 0;
		for (Item i : Dungeon.hero.belongings) {
			i.identify();
			n++;
		}
		return "Identified " + n + " items.";
	}

	static String killAllEnemies() {
		prepareForBossDeaths();
		int n = 0;
		for (Mob m : Dungeon.level.mobs.toArray(new Mob[0])) {
			if (m.alignment == com.shatteredpixel.shatteredpixeldungeon.actors.Char.Alignment.ENEMY) {
				m.die(null);
				n++;
			}
		}
		return n == 0 ? "No enemies on this floor." : "Removed " + n + " enemies.";
	}

	// ---- map ----

	static String revealMap() {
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

	static String revealTraps() {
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
}
