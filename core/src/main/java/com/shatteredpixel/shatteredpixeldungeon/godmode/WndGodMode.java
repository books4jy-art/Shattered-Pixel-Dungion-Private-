/*
 * SPD God Mode, the in-game mod menu, built with the game's own interface.
 */

package com.shatteredpixel.shatteredpixeldungeon.godmode;

import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.CheckBox;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.ScrollingGridPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTabbed;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.watabou.noosa.ui.Component;

import java.util.ArrayList;

/** The God Mode menu: a tabbed window like the game's own, with Items, Cheats, Map and Info. */
public class WndGodMode extends WndTabbed {

	private static final int BTN_H = 15;
	private static final int GAP = 2;

	private static int lastTab = 0;
	private static ArrayList<GodMode.Entry> catalog;

	private final Component[] panes;

	public WndGodMode() {
		super();

		int width = PixelScene.landscape() ? 200 : 124;
		int height = (int) Math.min(PixelScene.landscape() ? 150 : 210, PixelScene.uiCamera.height - 60);

		//sized first, then filled, like the game's journal window: the item grid is a scrolling area
		// that works out where it sits on screen when it is laid out
		resize(width, height);

		panes = new Component[]{new ItemsPane(), new CheatsPane(), new MapPane(), new InfoPane()};
		String[] names = {"Items", "Cheats", "Map", "Info"};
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

	private static RenderedTextBlock text(String s, int size, int color) {
		RenderedTextBlock t = PixelScene.renderTextBlock(s, size);
		t.hardlight(color);
		return t;
	}

	/** Lays out a column of components at full width, returns the bottom. */
	private static float column(Component pane, float top, Component... items) {
		return column(pane.left(), pane.width(), top, items);
	}

	private static float column(float x, float width, float top, Component... items) {
		for (Component c : items) {
			if (c instanceof RenderedTextBlock) {
				((RenderedTextBlock) c).maxWidth((int) width);
				((RenderedTextBlock) c).setPos(x, top + 1);
				PixelScene.align(c);
				top = c.bottom() + GAP;
			} else {
				c.setRect(x, top, width, BTN_H);
				top = c.bottom() + GAP;
			}
		}
		return top;
	}

	/** Asks for a number, then runs the cheat with it. */
	private interface Amount { String run(int n); }

	private static RedButton amountButton(String label, String title, String start, Amount job) {
		return new RedButton(label, 8) {
			@Override
			protected void onClick() {
				GameScene.show(new WndTextInput(title, "Type the amount:", start, 9, false, "Add", "Cancel") {
					@Override
					public void onSelect(boolean positive, String text) {
						if (!positive) return;
						try {
							GodMode.say(job.run(Integer.parseInt(text.trim())));
						} catch (NumberFormatException e) {
							GodMode.say("That isn't a number.");
						}
					}
				});
			}
		};
	}

	private interface Action { String run(); }

	private static RedButton action(String label, Action job) {
		return new RedButton(label, 8) {
			@Override
			protected void onClick() {
				GodMode.say(job.run());
			}
		};
	}

	// ---- Items: every item as a sprite, tap to add it ----

	private static class ItemsPane extends Component {

		private RenderedTextBlock lvlLabel, lvlValue, amtLabel, amtValue, hint;
		private RedButton lvlMinus, lvlPlus, amtMinus, amtPlus;
		private ScrollingGridPane grid;

		@Override
		protected void createChildren() {
			lvlLabel = text("Upgrade", 8, Window.WHITE);
			lvlValue = text("+" + GodMode.giveLevel, 8, Window.TITLE_COLOR);
			amtLabel = text("Amount", 8, Window.WHITE);
			amtValue = text("" + GodMode.giveAmount, 8, Window.TITLE_COLOR);
			add(lvlLabel); add(lvlValue); add(amtLabel); add(amtValue);
			lvlMinus = step(-1, true); lvlPlus = step(1, true);
			amtMinus = step(-1, false); amtPlus = step(1, false);
			hint = text("Tap an item to put it in your backpack.", 6, 0xB4B4B4);
			add(hint);

			grid = new ScrollingGridPane();
			add(grid);
			if (catalog == null) catalog = GodMode.catalog();
			String cat = null;
			for (GodMode.Entry e : catalog) {
				if (!e.category.equals(cat)) {
					cat = e.category;
					grid.addHeader("_" + cat + "_");
				}
				grid.addItem(new ScrollingGridPane.GridItem(new ItemSprite(e.sample)) {
					@Override
					public boolean onClick(float x, float y) {
						if (inside(x, y)) {
							GodMode.give(e);
							return true;
						}
						return false;
					}
				});
			}
		}

		private RedButton step(int delta, boolean level) {
			RedButton b = new RedButton(delta < 0 ? "-" : "+", 8) {
				@Override
				protected void onClick() {
					if (level) {
						GodMode.giveLevel = Math.max(0, Math.min(15, GodMode.giveLevel + delta));
						lvlValue.text("+" + GodMode.giveLevel);
					} else {
						GodMode.giveAmount = Math.max(1, Math.min(99, GodMode.giveAmount + delta));
						amtValue.text("" + GodMode.giveAmount);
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

	// ---- Cheats ----

	private static class CheatsPane extends Component {

		private Component[] rows;

		@Override
		protected void createChildren() {
			CheckBox noDamage = new CheckBox("No damage") {
				@Override
				protected void onClick() {
					super.onClick();
					GodMode.noDamage = checked();
				}
			};
			noDamage.checked(GodMode.noDamage);
			CheckBox infHealth = new CheckBox("Infinite health") {
				@Override
				protected void onClick() {
					super.onClick();
					GodMode.infiniteHealth = checked();
				}
			};
			infHealth.checked(GodMode.infiniteHealth);

			rows = new Component[]{
					noDamage,
					infHealth,
					text("Hero", 8, Window.TITLE_COLOR),
					amountButton("Add levels...", "Add levels", "1", GodMode::levelUp),
					amountButton("Add strength...", "Add strength", "1", GodMode::addStrength),
					action("Heal to full", GodMode::heal),
					action("Fill hunger", GodMode::feed),
					action("Identify everything", GodMode::identifyAll),
					text("Resources", 8, Window.TITLE_COLOR),
					amountButton("Add gold...", "Add gold", "1000", GodMode::addGold),
					amountButton("Add alchemy energy...", "Add alchemy energy", "100", GodMode::addEnergy),
			};
			for (Component c : rows) add(c);
		}

		@Override
		protected void layout() {
			if (width >= 160) {
				//wide screens: toggles and resources on the left, hero cheats on the right
				float half = (width - 4) / 2f;
				column(x, half, y, rows[0], rows[1], rows[8], rows[9], rows[10]);
				column(x + half + 4, half, y, rows[2], rows[3], rows[4], rows[5], rows[6], rows[7]);
			} else {
				column(this, y, rows);
			}
		}
	}

	// ---- Map ----

	private static class MapPane extends Component {

		private Component[] rows;

		@Override
		protected void createChildren() {
			rows = new Component[]{
					text("This floor", 8, Window.TITLE_COLOR),
					action("Reveal the whole map", GodMode::revealMap),
					action("Reveal hidden traps", GodMode::revealTraps),
					text("Travel", 8, Window.TITLE_COLOR),
					new RedButton("Go down a floor", 8) {
						@Override
						protected void onClick() {
							hideMenu();
							GodMode.say(GodMode.travel(true));
						}
					},
					new RedButton("Go up a floor", 8) {
						@Override
						protected void onClick() {
							hideMenu();
							GodMode.say(GodMode.travel(false));
						}
					},
					text("Travelling uses the floor's stairs from wherever you stand. On a boss floor, going down skips the boss.", 6, 0xB4B4B4),
			};
			for (Component c : rows) add(c);
		}

		private void hideMenu() {
			com.watabou.noosa.Group p = parent;
			while (p != null && !(p instanceof Window)) p = p.parent;
			if (p != null) ((Window) p).hide();
		}

		@Override
		protected void layout() {
			column(this, y, rows);
		}
	}

	// ---- Info ----

	private static class InfoPane extends Component {

		private Component[] rows;

		@Override
		protected void createChildren() {
			CheckBox box = new CheckBox("Info overlay") {
				@Override
				protected void onClick() {
					super.onClick();
					GodMode.showInfo = checked();
				}
			};
			box.checked(GodMode.showInfo);
			rows = new Component[]{
					box,
					text("A box in the top corner: your floor, health and gold, how many traps are still hidden, and the health of every enemy in sight.", 6, 0xB4B4B4),
			};
			for (Component c : rows) add(c);
		}

		@Override
		protected void layout() {
			column(this, y, rows);
		}
	}
}
