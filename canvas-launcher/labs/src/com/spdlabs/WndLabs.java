/*
 * SPD Labs: experimental tools for Shattered Pixel Dungeon, run inside the game.
 */

package com.spdlabs;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.CheckBox;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.ScrollingGridPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTabbed;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.watabou.noosa.BitmapText;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.ui.Component;

import java.util.ArrayList;

/** The SPD Labs window: a tabbed window like the game's own. */
public class WndLabs extends WndTabbed {

	private static final int BTN_H = 15;
	private static final int GAP = 2;
	private static final int GREY = 0xB4B4B4;

	private static int lastTab = 0;
	private static boolean lookFirst = false;

	private final Component[] panes;

	/** The Labs window on screen, if any (so the LABS button can close it again). */
	static WndLabs current;

	@Override
	public void destroy() {
		if (current == this) current = null;
		super.destroy();
	}

	public WndLabs() {
		super();
		current = this;

		int width = PixelScene.landscape() ? 210 : 130;
		int height = (int) Math.min(PixelScene.landscape() ? 150 : 210, PixelScene.uiCamera.height - 60);

		//sized first, then filled, like the game's journal: grids are scrolling areas that work out
		// where they sit on screen when they are laid out
		resize(width, height);

		panes = new Component[]{new ItemsPane(), new SpawnPane(), new LevelsPane(), new CheatsPane(), new ViewPane()};
		String[] names = {"Items", "Spawn", "Levels", "Cheats", "View"};
		for (int i = 0; i < panes.length; i++) {
			final int idx = i;
			add(panes[i]);
			panes[i].setRect(0, 0, width, height);
			add(new LabeledTab(names[i]) {
				@Override
				protected void select(boolean value) {
					super.select(value);
					panes[idx].visible = panes[idx].active = value;
					if (value) lastTab = idx;
				}
			});
		}

		layoutTabs();
		select(lastTab);
	}

	@Override
	public void offset(int xOffset, int yOffset) {
		super.offset(xOffset, yOffset);
		//the window moved (to make room for its tabs): lay the panes out again where they now are
		if (panes != null) for (Component p : panes) p.setRect(p.left(), p.top(), p.width(), p.height());
	}

	// ---- helpers ----

	private static RenderedTextBlock text(String s, int size, int color) {
		RenderedTextBlock t = PixelScene.renderTextBlock(s, size);
		t.hardlight(color);
		return t;
	}

	private static float column(float x, float width, float top, Component... items) {
		for (Component c : items) {
			if (c instanceof RenderedTextBlock) {
				((RenderedTextBlock) c).maxWidth((int) width);
				((RenderedTextBlock) c).setPos(x, top + 1);
				PixelScene.align(c);
			} else {
				c.setRect(x, top, width, BTN_H);
			}
			top = c.bottom() + GAP;
		}
		return top;
	}

	private void close() {
		hide();
	}

	private static RedButton action(String label, Labs.Action job) {
		return new RedButton(label, 8) {
			@Override
			protected void onClick() {
				Labs.act(job);
			}
		};
	}

	private interface Amount { String run(int n); }

	private static RedButton amountButton(String label, String title, String start, Amount job) {
		return new RedButton(label, 8) {
			@Override
			protected void onClick() {
				GameScene.show(new WndTextInput(title, "Type the amount:", start, 9, false, "Add", "Cancel") {
					@Override
					public void onSelect(boolean positive, String text) {
						if (!positive) return;
						final int n;
						try {
							n = Integer.parseInt(text.trim());
						} catch (NumberFormatException e) {
							GLog.w("That isn't a number.");
							return;
						}
						Labs.act(() -> job.run(n));
					}
				});
			}
		};
	}

	private static CheckBox toggle(String label, boolean on, Toggle t) {
		CheckBox box = new CheckBox(label) {
			@Override
			protected void onClick() {
				super.onClick();
				t.set(checked());
			}
		};
		box.checked(on);
		return box;
	}

	private interface Toggle { void set(boolean on); }

	// ---- Items ----

	private static class ItemsPane extends Component {

		private RenderedTextBlock lvlLabel, lvlValue, amtLabel, amtValue, hint;
		private RedButton lvlMinus, lvlPlus, amtMinus, amtPlus;
		private ScrollingGridPane grid;
		private CheckBox lookBox;

		@Override
		protected void createChildren() {
			lvlLabel = text("Upgrade", 8, Window.WHITE);
			lvlValue = text("+" + Labs.giveLevel, 8, Window.TITLE_COLOR);
			amtLabel = text("Amount", 8, Window.WHITE);
			amtValue = text("" + Labs.giveAmount, 8, Window.TITLE_COLOR);
			add(lvlLabel); add(lvlValue); add(amtLabel); add(amtValue);
			lvlMinus = step(-1, true); lvlPlus = step(1, true);
			amtMinus = step(-1, false); amtPlus = step(1, false);
			hint = text("Tap an item to put it in your backpack. The small symbol in a corner shows which potion, scroll, stone or ring it really is. Trinkets and artifacts take an upgrade too (up to +3 and +10).", 6, GREY);
			add(hint);
			lookBox = toggle("Tap to see what it is first", lookFirst, on -> lookFirst = on);
			add(lookBox);

			grid = new ScrollingGridPane();
			add(grid);
			//built fresh each time: a floor change clears the game's texture cache, which blanks kept icons
			ArrayList<Labs.Entry> items = Labs.items();
			String cat = null;
			for (Labs.Entry e : items) {
				if (!e.category.equals(cat)) {
					cat = e.category;
					grid.addHeader("_" + cat + "_");
				}
				ScrollingGridPane.GridItem slot = new ScrollingGridPane.GridItem(e.icon) {
					@Override
					public boolean onClick(float x, float y) {
						if (!inside(x, y)) return false;
						if (lookFirst) {
							GameScene.show(new WndOptions(new Image(e.icon), e.realName, e.realDesc, "Add to backpack") {
								@Override
								protected void onSelect(int index) {
									if (index == 0) Labs.act(() -> Labs.give(e));
								}
							});
						} else {
							Labs.act(() -> Labs.give(e));
						}
						return true;
					}
				};
				if (e.mark != null) slot.addSecondIcon(e.mark);
				grid.addItem(slot);
			}
		}

		private RedButton step(int delta, boolean level) {
			RedButton b = new RedButton(delta < 0 ? "-" : "+", 8) {
				@Override
				protected void onClick() {
					if (level) {
						Labs.giveLevel = Math.max(0, Math.min(15, Labs.giveLevel + delta));
						lvlValue.text("+" + Labs.giveLevel);
					} else {
						Labs.giveAmount = Math.max(1, Math.min(99, Labs.giveAmount + delta));
						amtValue.text("" + Labs.giveAmount);
					}
					layout();
				}
			};
			add(b);
			return b;
		}

		@Override
		protected void layout() {
			float top = y;
			top = stepperRow(top, lvlLabel, lvlMinus, lvlValue, lvlPlus);
			top = stepperRow(top, amtLabel, amtMinus, amtValue, amtPlus);
			hint.maxWidth((int) width);
			hint.setPos(x, top);
			top = hint.bottom() + GAP + 1;
			lookBox.setRect(x, top, width, 16);
			top = lookBox.bottom() + GAP;
			grid.setRect(x, top, width, y + height - top);
		}

		private float stepperRow(float top, RenderedTextBlock label, RedButton minus, RenderedTextBlock value, RedButton plus) {
			plus.setRect(x + width - 14, top, 14, 14);
			value.setPos(plus.left() - 22 + (22 - value.width()) / 2f, top + (14 - value.height()) / 2f);
			minus.setRect(plus.left() - 22 - 14, top, 14, 14);
			label.setPos(x, top + (14 - label.height()) / 2f);
			PixelScene.align(value);
			PixelScene.align(label);
			return top + 14 + GAP;
		}
	}

	// ---- Spawn: enemies, traps and objects, placed by tapping tiles ----

	private class SpawnPane extends Component {

		private RenderedTextBlock hint;
		private ScrollingGridPane grid;

		@Override
		protected void createChildren() {
			hint = text("Tap something, then tap a tile in the dungeon to place it there.", 6, GREY);
			add(hint);
			gridBox = toggle("Spawn in a grid", Labs.gridMode, on -> {
				Labs.gridMode = on;
				updateGrid();
			});
			add(gridBox);
			wLabel = text("Grid width", 8, Window.WHITE);
			wValue = text("", 8, Window.TITLE_COLOR);
			hLabel = text("Grid height", 8, Window.WHITE);
			hValue = text("", 8, Window.TITLE_COLOR);
			add(wLabel); add(wValue); add(hLabel); add(hValue);
			wMinus = size(-1, true); wPlus = size(1, true);
			hMinus = size(-1, false); hPlus = size(1, false);
			updateGrid();
			grid = new ScrollingGridPane();
			add(grid);
			String cat = null;
			for (Labs.Spawn s : Labs.spawns()) {
				if (!s.category.equals(cat)) {
					cat = s.category;
					grid.addHeader("_" + cat + "_");
				}
				grid.addItem(new ScrollingGridPane.GridItem(s.icon) {
					@Override
					public boolean onClick(float x, float y) {
						if (!inside(x, y)) return false;
						if (!Labs.idle()) {
							GLog.w("Wait for your turn, then try again.");
							return true;
						}
						close();
						if (Labs.gridMode) Labs.startGrid(s);
						else Labs.startPlacing(s);
						return true;
					}
				});
			}
		}

		private CheckBox gridBox;
		private RenderedTextBlock wLabel, wValue, hLabel, hValue;
		private RedButton wMinus, wPlus, hMinus, hPlus;

		private RedButton size(int delta, boolean w) {
			RedButton b = new RedButton(delta < 0 ? "-" : "+", 8) {
				@Override
				protected void onClick() {
					if (w) Labs.gridW = Math.max(1, Math.min(9, Labs.gridW + delta));
					else Labs.gridH = Math.max(1, Math.min(9, Labs.gridH + delta));
					updateGrid();
				}
			};
			add(b);
			return b;
		}

		private void updateGrid() {
			if (wValue == null) return;
			wValue.text("" + Labs.gridW);
			hValue.text("" + Labs.gridH);
			boolean on = Labs.gridMode;
			for (Gizmo g : new Gizmo[]{wLabel, wValue, hLabel, hValue, wMinus, wPlus, hMinus, hPlus}) {
				g.visible = g.active = on;
			}
			hint.text(on ? "Set the grid's size, tap something, then tap the dungeon to place the grid and press Confirm spawn."
					: "Tap something, then tap a tile in the dungeon to place it there.");
			if (grid != null) layout();
		}

		@Override
		protected void layout() {
			hint.maxWidth((int) width);
			hint.setPos(x, y);
			float top = hint.bottom() + GAP + 1;
			gridBox.setRect(x, top, width, 16);
			top = gridBox.bottom() + GAP;
			if (Labs.gridMode) {
				top = sizeRow(top, wLabel, wMinus, wValue, wPlus);
				top = sizeRow(top, hLabel, hMinus, hValue, hPlus);
			}
			grid.setRect(x, top, width, y + height - top);
		}

		private float sizeRow(float top, RenderedTextBlock label, RedButton minus, RenderedTextBlock value, RedButton plus) {
			plus.setRect(x + width - 14, top, 14, 14);
			value.setPos(plus.left() - 22 + (22 - value.width()) / 2f, top + (14 - value.height()) / 2f);
			minus.setRect(plus.left() - 22 - 14, top, 14, 14);
			label.setPos(x, top + (14 - label.height()) / 2f);
			PixelScene.align(value);
			PixelScene.align(label);
			return top + 14 + GAP;
		}
	}

	// ---- Levels: every layout, and every floor ----

	private class LevelsPane extends Component {

		private RenderedTextBlock hint;
		private RedButton type;
		private RedButton shape;
		private ScrollingGridPane grid;

		@Override
		protected void createChildren() {
			hint = text("Pick a floor type and shape, then tap a layout to rebuild this floor (a new map each time). Tap a floor number to go there.", 6, GREY);
			add(hint);
			type = new RedButton("", 6) {
				@Override
				protected void onClick() {
					GameScene.show(new WndOptions("Floor type",
							"The kind of floor to build when you rebuild with a normal layout. The game only has floor types past floor 1 and away from boss floors.",
							Labs.FEELING_NAMES) {
						@Override
						protected void onSelect(int index) {
							Labs.feelingChoice = index;
							updateChoices();
						}
					});
				}
			};
			add(type);
			shape = new RedButton("", 6) {
				@Override
				protected void onClick() {
					GameScene.show(new WndOptions("Map shape",
							"How the rooms are joined up when you rebuild with a normal layout: in one big loop, or in two loops that cross like an 8.",
							Labs.SHAPE_NAMES) {
						@Override
						protected void onSelect(int index) {
							Labs.shapeChoice = index;
							updateChoices();
						}
					});
				}
			};
			add(shape);
			updateChoices();
			grid = new ScrollingGridPane();
			add(grid);

			grid.addHeader("_Rebuild this floor as_", 7, true);
			String region = null;
			for (Labs.Layout l : Labs.layouts()) {
				if (!l.region.equals(region)) {
					region = l.region;
					grid.addHeader(region);
				}
				ScrollingGridPane.GridItem item = new ScrollingGridPane.GridItem(Labs.floorIcon(l.tiles)) {
					@Override
					public boolean onClick(float x, float y) {
						if (!inside(x, y)) return false;
						GLog.i(Labs.NAME + ": rebuilding this floor as " + l.name + ".");
						close();
						Labs.rebuild(l);
						return true;
					}
				};
				if (l.boss) item.addSecondIcon(Icons.get(Icons.SKULL));
				grid.addItem(item);
			}

			grid.addHeader("_Go to floor_", 7, true);
			for (int d = 1; d <= 26; d++) {
				final int depth = d;
				ScrollingGridPane.GridItem item = new ScrollingGridPane.GridItem(Labs.floorIcon(Labs.regionTiles(d))) {
					@Override
					public boolean onClick(float x, float y) {
						if (!inside(x, y)) return false;
						if (!Labs.idle()) {
							GLog.w("Wait for your turn, then try again.");
							return true;
						}
						if (depth == Dungeon.depth && Dungeon.branch == 0) {
							GLog.i("You're already on floor " + depth + ".");
							return true;
						}
						close();
						Labs.say(Labs.goToFloor(depth));
						return true;
					}
				};
				BitmapText num = new BitmapText(Integer.toString(d), PixelScene.pixelFont);
				num.measure();
				num.hardlight(depth == Dungeon.depth ? Window.TITLE_COLOR : 0xFFFFFF);
				item.addSecondIcon(num);
				grid.addItem(item);
			}
		}

		private void updateChoices() {
			type.text("Type: " + Labs.FEELING_NAMES[Labs.feelingChoice]);
			shape.text("Shape: " + Labs.SHAPE_NAMES[Labs.shapeChoice]);
		}

		@Override
		protected void layout() {
			hint.maxWidth((int) width);
			hint.setPos(x, y);
			float top = hint.bottom() + GAP + 1;
			float half = (width - GAP) / 2f;
			type.setRect(x, top, half, BTN_H);
			shape.setRect(x + half + GAP, top, half, BTN_H);
			top = type.bottom() + GAP + 1;
			grid.setRect(x, top, width, y + height - top);
		}
	}

	// ---- Cheats ----

	private static class CheatsPane extends Component {

		private Component[] rows;

		@Override
		protected void createChildren() {
			rows = new Component[]{
					toggle("No damage", Labs.noDamage, on -> Labs.noDamage = on),
					toggle("Infinite health", Labs.infiniteHealth, on -> Labs.infiniteHealth = on),
					text("Hero", 8, Window.TITLE_COLOR),
					amountButton("Add levels...", "Add levels", "1", Labs::levelUp),
					amountButton("Add strength...", "Add strength", "1", Labs::addStrength),
					action("Heal to full", Labs::heal),
					action("Fill hunger", Labs::feed),
					action("Identify everything", Labs::identifyAll),
					text("Resources", 8, Window.TITLE_COLOR),
					amountButton("Add gold...", "Add gold", "1000", Labs::addGold),
					amountButton("Add alchemy energy...", "Add alchemy energy", "100", Labs::addEnergy),
					action("Upgrade trinkets (+1)", Labs::upgradeTrinkets),
					action("Upgrade artifacts (+1)", Labs::upgradeArtifacts),
			};
			for (Component c : rows) add(c);
		}

		@Override
		protected void layout() {
			if (width >= 160) {
				float half = (width - 4) / 2f;
				column(x, half, y, rows[0], rows[1], rows[8], rows[9], rows[10], rows[11], rows[12]);
				column(x + half + 4, half, y, rows[2], rows[3], rows[4], rows[5], rows[6], rows[7]);
			} else {
				column(x, width, y, rows);
			}
		}
	}

	// ---- View: overlays, map and travel ----

	private class ViewPane extends Component {

		private Component[] rows;

		@Override
		protected void createChildren() {
			rows = new Component[]{
					toggle("Enemy hitboxes", Labs.showHitboxes, on -> Labs.showHitboxes = on),
					toggle("Info overlay", Labs.showInfo, on -> Labs.showInfo = on),
					text("This floor", 8, Window.TITLE_COLOR),
					action("Reveal the whole map", Labs::revealMap),
					action("Reveal hidden traps", Labs::revealTraps),
					action("Remove all enemies", Labs::killAllEnemies),
					text("Hitboxes mark the tile of every enemy in sight in red, allies in green. The info overlay shows your floor, health and gold, hidden traps, and the health of enemies in sight.", 6, GREY),
			};
			for (Component c : rows) add(c);
		}

		@Override
		protected void layout() {
			if (width >= 160) {
				float half = (width - 4) / 2f;
				column(x, half, y, rows[0], rows[1], rows[6]);
				column(x + half + 4, half, y, rows[2], rows[3], rows[4], rows[5]);
			} else {
				column(x, width, y, rows);
			}
		}
	}
}
