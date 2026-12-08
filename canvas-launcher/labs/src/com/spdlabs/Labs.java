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
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.items.Generator;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.CrystalKey;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.GoldenKey;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.ExoticPotion;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ExoticScroll;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.special.SpecialRoom;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.scenes.CellSelector;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.shatteredpixel.shatteredpixeldungeon.tiles.TerrainFeaturesTilemap;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.Scene;
import com.watabou.noosa.TextureFilm;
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
		if (!idle()) return "busy";
		attach();
		GameScene.show(new WndLabs());
		return null;
	}

	/** Called a few times a second by the app: keeps the per-frame overlay attached to the game screen. */
	public static void tick() {
		if (inGame()) attach();
	}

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
				return !thread.isAlive() || thread.getState() == Thread.State.WAITING;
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

			drawHitboxes();
		}

		/** A red box on the tile of every enemy in sight, green for allies. */
		private void drawHitboxes() {
			int used = 0;
			if (showHitboxes) {
				Level level = Dungeon.level;
				Mob[] mobs;
				try {
					mobs = level.mobs.toArray(new Mob[0]);
				} catch (Exception e) {
					return; //the mob list changed mid-copy, try again next frame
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
			for (int i = used; i < boxes.size(); i++) boxes.get(i).visible = false;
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
		if (msg != null && !msg.isEmpty()) GLog.p(msg);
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

		Entry(Class<?> cls, String category, Image icon) {
			this.cls = cls;
			this.category = category;
			this.icon = icon;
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

	static ArrayList<Entry> items() {
		ArrayList<Entry> out = new ArrayList<>();
		LinkedHashSet<Class<?>> seen = new LinkedHashSet<>();
		for (Generator.Category c : Generator.Category.values()) {
			if (c == Generator.Category.GOLD || c.classes == null) continue;
			for (Class<?> k : c.classes) addItem(out, seen, k, categoryName(c));
		}
		for (Class<?> k : ExoticPotion.regToExo.values()) addItem(out, seen, k, "Exotic potions");
		for (Class<?> k : ExoticScroll.regToExo.values()) addItem(out, seen, k, "Exotic scrolls");
		for (String e : new String[]{
				"items.bags.VelvetPouch", "items.bags.ScrollHolder", "items.bags.PotionBandolier", "items.bags.MagicalHolster",
				"items.Ankh", "items.Stylus", "items.Torch", "items.Honeypot", "items.trinkets.TrinketCatalyst",
				"items.potions.elixirs.ElixirOfMight", "items.potions.elixirs.ElixirOfAquaticRejuvenation",
				"items.spells.MagicalInfusion", "items.spells.Alchemize"}) {
			addItem(out, seen, Reflection.forName("com.shatteredpixel.shatteredpixeldungeon." + e), "Other");
		}
		return out;
	}

	private static void addItem(ArrayList<Entry> out, LinkedHashSet<Class<?>> seen, Class<?> k, String cat) {
		if (k == null || Modifier.isAbstract(k.getModifiers()) || !Item.class.isAssignableFrom(k) || !seen.add(k)) return;
		try {
			Item sample = (Item) Reflection.newInstance(k);
			if (sample != null) out.add(new Entry(k, cat, new ItemSprite(sample)));
		} catch (Throwable ignored) {
		}
	}

	static String give(Entry e) {
		Hero hero = Dungeon.hero;
		Item item = (Item) Reflection.newInstance(e.cls);
		if (item == null) return null;
		if (giveLevel > 0 && item.isUpgradable()) item.upgrade(giveLevel);
		if (giveAmount > 1 && item.stackable) item.quantity(giveAmount);
		item.identify();
		String name = capital(item.name());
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

		Spawn(String name, String category, Image icon, Placer placer) {
			this.name = name;
			this.category = category;
			this.icon = icon;
			this.placer = placer;
		}
	}

	private static final String[] MOBS = {
			"Rat", "Albino", "Gnoll", "Crab", "HermitCrab", "Slime", "CausticSlime", "Snake", "Swarm", "FetidRat",
			"GnollTrickster", "GreatCrab",
			"Skeleton", "Thief", "Bandit", "DM100", "Guard", "Necromancer", "SpectralNecromancer",
			"Bat", "Brute", "ArmoredBrute", "Shaman$RedShaman", "Shaman$BlueShaman", "Shaman$PurpleShaman",
			"Spinner", "DM200", "DM201", "GnollGuard", "GnollSapper", "CrystalWisp", "CrystalGuardian",
			"Ghoul", "Elemental$FireElemental", "Elemental$FrostElemental", "Elemental$ShockElemental",
			"Elemental$ChaosElemental", "Monk", "Senior", "Warlock", "Golem",
			"Succubus", "Eye", "Scorpio", "Acidic", "RipperDemon", "DemonSpawner",
			"Wraith", "TormentedSpirit"
	};

	static ArrayList<Spawn> spawns() {
		ArrayList<Spawn> out = new ArrayList<>();

		for (String m : MOBS) {
			Class<?> k = Reflection.forName("com.shatteredpixel.shatteredpixeldungeon.actors.mobs." + m);
			if (k == null || !Mob.class.isAssignableFrom(k)) continue;
			try {
				Mob sample = (Mob) Reflection.newInstance(k);
				if (sample == null) continue;
				out.add(new Spawn(capital(sample.name()), "Enemies", sample.sprite(), cell -> spawnMob(k, cell)));
			} catch (Throwable ignored) {
			}
		}

		for (String t : new String[]{
				"AlarmTrap", "BlazingTrap", "BurningTrap", "ChillingTrap", "ConfusionTrap", "CorrosionTrap", "CursingTrap",
				"DisarmingTrap", "DisintegrationTrap", "DistortionTrap", "ExplosiveTrap", "FlashingTrap", "FlockTrap",
				"FrostTrap", "GatewayTrap", "GeyserTrap", "GrimTrap", "GrippingTrap", "GuardianTrap", "OozeTrap",
				"PitfallTrap", "PoisonDartTrap", "RockfallTrap", "ShockingTrap", "StormTrap", "SummoningTrap",
				"TeleportationTrap", "ToxicTrap", "WarpingTrap", "WeakeningTrap", "WornDartTrap"}) {
			Class<?> k = Reflection.forName("com.shatteredpixel.shatteredpixeldungeon.levels.traps." + t);
			if (k == null) continue;
			try {
				Trap sample = (Trap) Reflection.newInstance(k);
				Image icon = TerrainFeaturesTilemap.getTrapVisual(sample);
				if (icon == null) continue;
				out.add(new Spawn(capital(sample.name()), "Traps", icon, cell -> spawnTrap(k, cell)));
			} catch (Throwable ignored) {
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

	private static void addTerrain(ArrayList<Spawn> out, String name, int terrain, int tile) {
		Image icon = new Image(Dungeon.level.tilesTex());
		icon.frame(new TextureFilm(icon.texture, DungeonTilemap.SIZE, DungeonTilemap.SIZE).get(tile));
		out.add(new Spawn(name, "Objects", icon, cell -> spawnTerrain(terrain, cell)));
	}

	private static boolean freeFloor(int cell) {
		Level l = Dungeon.level;
		return cell >= 0 && cell < l.length() && l.passable[cell] && !l.solid[cell] && Actor.findChar(cell) == null;
	}

	private static String spawnMob(Class<?> k, int cell) {
		if (!freeFloor(cell)) return "!Pick an empty floor tile.";
		Mob m = (Mob) Reflection.newInstance(k);
		m.pos = cell;
		m.state = m.HUNTING;
		GameScene.add(m);
		Dungeon.level.occupyCell(m);
		return "Spawned " + capital(m.name()) + ".";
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
		if (type == Heap.Type.LOCKED_CHEST) new GoldenKey(Dungeon.depth).collect();
		if (type == Heap.Type.CRYSTAL_CHEST) new CrystalKey(Dungeon.depth).collect();
		return "Placed it.";
	}

	private static String spawnTerrain(int terrain, int cell) {
		Level l = Dungeon.level;
		if (!freeFloor(cell) || l.heaps.get(cell) != null || l.traps.get(cell) != null) return "!Pick an empty floor tile.";
		Level.set(cell, terrain);
		GameScene.updateMap(cell);
		Dungeon.observe();
		return "Placed it.";
	}

	/** Lets the player tap tiles to place a spawn, one after another, until they tap their hero. */
	static void startPlacing(Spawn s) {
		GLog.i(NAME + ": tap tiles to place " + s.name + ". Tap your hero to stop.");
		GameScene.selectCell(new CellSelector.Listener() {

			//after each tap the game resets the tile picker (which reads as a cancel); that one is ignored
			private boolean placing = false;
			private boolean done = false;

			@Override
			public void onSelect(Integer cell) {
				if (cell == null) {
					if (placing) {
						placing = false;
						return;
					}
					if (!done) GLog.i(NAME + ": stopped placing.");
					done = true;
					return;
				}
				if (Dungeon.hero == null || cell == Dungeon.hero.pos) {
					if (!done) GLog.i(NAME + ": stopped placing.");
					done = true;
					return;
				}
				try {
					String msg = s.placer.place(cell);
					if (msg != null && msg.startsWith("!")) GLog.w(msg.substring(1));
					else if (msg != null) GLog.p(msg);
				} catch (Throwable t) {
					GLog.w(NAME + ": couldn't place that here (" + t.getClass().getSimpleName() + ").");
				}
				placing = true;
				final CellSelector.Listener again = this;
				//keep placing: ask for the next tile once this tap is done
				Game.runOnRenderThread(() -> {
					placing = false;
					if (inGame()) GameScene.selectCell(again);
				});
			}

			@Override
			public String prompt() {
				return "Place " + s.name + " (tap your hero to stop)";
			}
		});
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
	static void rebuild(Layout layout) {
		if (!idle()) {
			GLog.w("Wait for your turn, then try again.");
			return;
		}
		InterlevelScene.mode = InterlevelScene.Mode.NONE;
		Game.switchScene(InterlevelScene.class, new Game.SceneChangeCallback() {
			@Override
			public void beforeCreate() {
				Mob.holdAllies(Dungeon.level);
				SpecialRoom.resetPitRoom(Dungeon.depth + 1);
				Dungeon.level = null;
				Actor.clear();
				Level level = (Level) Reflection.newInstance(layout.cls);
				level.create();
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

	static String identifyAll() {
		int n = 0;
		for (Item i : Dungeon.hero.belongings) {
			i.identify();
			n++;
		}
		return "Identified " + n + " items.";
	}

	static String killAllEnemies() {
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
