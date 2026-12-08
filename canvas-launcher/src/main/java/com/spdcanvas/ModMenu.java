package com.spdcanvas;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * The overlay drawn on top of the game: a MOD button that opens a tabbed window styled like the
 * game's own (its window frame, red buttons, tabs, checkboxes, pixel font and item sprites), plus
 * an optional info box. Plain Android views over the game's surface; the game is not changed.
 */
public class ModMenu {

	final Activity activity;
	private final Handler handler = new Handler(Looper.getMainLooper());
	private PixelArt art;
	private int s; //screen pixels per game pixel

	private FrameLayout layer;
	private TextView fab, infoBox, toastView;
	private LinearLayout wnd, tabRow;
	private LinearLayout body;
	private ScrollView scroll;
	private int wndW, wndH; //in game pixels
	private int tab = 0;

	//settings that last while the launcher is open
	private static boolean noDamage = false;
	private static boolean infiniteHealth = false;
	private static boolean showInfo = false;
	private static int giveLevel = 0;
	private static int giveAmount = 1;
	private static String search = "";
	private static String goldText = "1000", energyText = "100", levelText = "1", strText = "1";
	private static List<GameApi.Entry> catalog;

	private boolean resumed = true;

	/** Set in launcher mode: unlock every hero in SPD God Mode's own saves, once the game is running. */
	public static boolean unlockHeroes = false;
	private static boolean heroesDone = false;

	public ModMenu(Activity a) {
		activity = a;
	}

	private int px(float gamePixels) {
		return Math.round(gamePixels * s);
	}

	// ---- setup ----

	@SuppressLint("ClickableViewAccessibility")
	public void attach() {
		ViewGroup content = activity.findViewById(android.R.id.content);
		if (content == null) return;
		art = new PixelArt(activity);
		s = art.s;

		//a full-screen layer that only takes touches on its own views, the rest reach the game
		layer = new FrameLayout(activity);
		content.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

		infoBox = text("", 6, PixelArt.WHITE);
		infoBox.setBackground(art.toast());
		infoBox.setVisibility(View.GONE);
		FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
		int screenH = activity.getResources().getDisplayMetrics().heightPixels;
		//clear of the game's own buttons, which are drawn at the game's larger scale
		ip.setMargins(px(2), screenH / 9, px(2), 0);
		layer.addView(infoBox, ip);

		buildWindow();

		toastView = text("", 7, PixelArt.WHITE);
		toastView.setBackground(art.toast());
		toastView.setGravity(Gravity.CENTER);
		toastView.setVisibility(View.GONE);
		FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
		//just above the game's toolbar (about 30 of the game's pixels tall), below the menu window
		tp.setMargins(px(8), 0, px(8), 30 * art.game);
		layer.addView(toastView, tp);

		//the MOD button keeps the game's own scale and its original place
		int g = art.game;
		fab = new TextView(activity);
		fab.setText("MOD");
		art.style(fab, 6, PixelArt.WHITE, g);
		fab.setGravity(Gravity.CENTER);
		fab.setBackground(art.redButton(g));
		fab.setPadding(0, 0, 0, 0);
		FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(22 * g, 16 * g, Gravity.TOP | Gravity.START);
		fp.setMargins(2 * g, 40 * g, 0, 0);
		layer.addView(fab, fp);
		fab.setOnTouchListener(new FabDrag());
		fab.setOnClickListener(v -> toggleWindow());

		handler.post(ticker);
	}

	public void detach() {
		handler.removeCallbacksAndMessages(null);
		if (layer != null && layer.getParent() instanceof ViewGroup) {
			((ViewGroup) layer.getParent()).removeView(layer);
		}
		layer = null;
	}

	public void onResume() { resumed = true; }

	public boolean isFor(Activity a) { return activity == a; }

	public void onPause() { resumed = false; }

	private final Runnable ticker = new Runnable() {
		@Override
		public void run() {
			if (layer == null) return;
			if (resumed) {
				//also turns "No damage" off in a game that was saved while it was on
				final boolean nd = noDamage;
				GameApi.run(activity, () -> GameApi.noDamageTick(nd), null);
				if (infiniteHealth) GameApi.run(activity, GameApi::infiniteHealthTick, null);
				if (unlockHeroes && !heroesDone) {
					heroesDone = true; //one try per tick at most, retried below until the game is ready
					GameApi.run(activity, GameApi::unlockAllHeroes, msg -> {
						if (msg != null && (msg.equals("not ready") || msg.startsWith("Didn't work"))) heroesDone = false;
						else toast(msg);
					});
				}
				if (showInfo) GameApi.run(activity, GameApi::info, text -> {
					if (infoBox == null || GameApi.KEEP.equals(text)) return;
					boolean ok = text != null && !text.startsWith("Didn't work");
					infoBox.setVisibility(ok ? View.VISIBLE : View.GONE);
					if (ok) infoBox.setText(text);
				});
			}
			handler.postDelayed(this, 300);
		}
	};

	private final Runnable hideToast = () -> { if (toastView != null) toastView.setVisibility(View.GONE); };

	/** A message in the game's toast style. */
	private void toast(String msg) {
		if (msg == null || msg.isEmpty() || toastView == null) return;
		toastView.setText(msg);
		toastView.setVisibility(View.VISIBLE);
		toastView.bringToFront();
		handler.removeCallbacks(hideToast);
		handler.postDelayed(hideToast, 2500);
	}

	/** Moves the MOD button when dragged, opens or closes the window when tapped. */
	private class FabDrag implements View.OnTouchListener {
		float downX, downY, startX, startY;
		boolean moved;

		@Override
		public boolean onTouch(View v, MotionEvent e) {
			switch (e.getActionMasked()) {
				case MotionEvent.ACTION_DOWN:
					downX = e.getRawX(); downY = e.getRawY();
					startX = v.getTranslationX(); startY = v.getTranslationY();
					moved = false;
					return true;
				case MotionEvent.ACTION_MOVE:
					float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
					if (Math.abs(dx) + Math.abs(dy) > px(3)) moved = true;
					if (moved) {
						v.setTranslationX(clamp(startX + dx, -2 * art.game, layer.getWidth() - 24 * art.game));
						int top = ((FrameLayout.LayoutParams) v.getLayoutParams()).topMargin;
						v.setTranslationY(clamp(startY + dy, -top, layer.getHeight() - top - 16 * art.game));
					}
					return true;
				case MotionEvent.ACTION_UP:
					if (!moved) v.performClick();
					return true;
			}
			return false;
		}
	}

	private static float clamp(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	// ---- window, like the game's tabbed windows ----

	private void buildWindow() {
		DisplayMetrics dm = activity.getResources().getDisplayMetrics();
		int screenW = dm.widthPixels / s, screenH = dm.heightPixels / s;
		boolean landscape = screenW > screenH;
		//80% of the window's original size (150x260, or 220x170 in landscape, at the game's scale).
		// The menu's pixel scale is rounded to whole pixels, so the size in its pixels is worked out from that
		float k = PixelArt.MENU_SIZE * art.game / s;
		wndW = Math.min(screenW - 8, Math.round((landscape ? 220 : 150) * k));
		wndH = Math.min(screenH - 40, Math.round((landscape ? 170 : 260) * k));

		wnd = new LinearLayout(activity);
		wnd.setOrientation(LinearLayout.VERTICAL);
		wnd.setVisibility(View.GONE);
		wnd.setClickable(true); //taps on the window never reach the game

		LinearLayout window = new LinearLayout(activity);
		window.setOrientation(LinearLayout.VERTICAL);
		window.setBackground(art.window());

		LinearLayout head = new LinearLayout(activity);
		head.setGravity(Gravity.CENTER_VERTICAL);
		TextView title = text("SPD God Mode", 9, PixelArt.TITLE);
		head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		TextView close = redButton("X", v -> toggleWindow());
		head.addView(close, new LinearLayout.LayoutParams(px(14), px(14)));
		LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hp.setMargins(0, 0, 0, px(3));
		window.addView(head, hp);

		scroll = new ScrollView(activity);
		scroll.setVerticalScrollBarEnabled(false);
		body = new LinearLayout(activity);
		body.setOrientation(LinearLayout.VERTICAL);
		scroll.addView(body);
		window.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
		wnd.addView(window, new LinearLayout.LayoutParams(px(wndW), px(wndH)));

		//tabs hang under the window, as in the game
		tabRow = new LinearLayout(activity);
		wnd.addView(tabRow, new LinearLayout.LayoutParams(px(wndW), ViewGroup.LayoutParams.WRAP_CONTENT));

		layer.addView(wnd, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
		showTab(0);
	}

	private void buildTabs() {
		tabRow.removeAllViews();
		String[] names = {"Items", "Cheats", "Map", "Info"};
		for (int i = 0; i < names.length; i++) {
			final int idx = i;
			TextView t = text(names[i], 7, i == tab ? PixelArt.TITLE : PixelArt.WHITE);
			t.setGravity(Gravity.CENTER);
			t.setBackground(i == tab ? art.tabSelected() : art.tabUnselected());
			//the tab art's margins are for stretching, not for the text inside it
			t.setPadding(px(3), px(i == tab ? 3 : 1), px(3), px(1));
			t.setOnClickListener(v -> showTab(idx));
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(i == tab ? 18 : 15), 1);
			lp.setMargins(i == 0 ? px(3) : px(1), -px(3), i == names.length - 1 ? px(3) : 0, 0);
			tabRow.addView(t, lp);
		}
	}

	private void toggleWindow() {
		boolean open = wnd.getVisibility() != View.VISIBLE;
		wnd.setVisibility(open ? View.VISIBLE : View.GONE);
		if (open) {
			wnd.bringToFront();
			toastView.bringToFront();
			showTab(tab);
		} else {
			hideKeyboard();
		}
	}

	private void hideKeyboard() {
		InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
		if (imm != null && layer != null) imm.hideSoftInputFromWindow(layer.getWindowToken(), 0);
		View f = activity.getCurrentFocus();
		if (f != null) f.clearFocus();
		//give keyboard focus back to the game's view, so it hears keys and the back button again
		ViewGroup content = activity.findViewById(android.R.id.content);
		if (content != null) {
			for (int i = 0; i < content.getChildCount(); i++) {
				View c = content.getChildAt(i);
				if (c instanceof SurfaceView) c.requestFocus();
			}
		}
	}

	private void showTab(int idx) {
		tab = idx;
		buildTabs();
		body.removeAllViews();
		scroll.scrollTo(0, 0);
		switch (idx) {
			case 0: itemsTab(); break;
			case 1: cheatsTab(); break;
			case 2: mapTab(); break;
			case 3: infoTab(); break;
		}
	}

	// ---- widgets in the game's style ----

	private TextView text(String str, int size, int color) {
		TextView t = new TextView(activity);
		t.setText(str);
		art.style(t, size, color);
		return t;
	}

	private TextView redButton(String str, View.OnClickListener l) {
		TextView b = text(str, 8, PixelArt.WHITE);
		b.setGravity(Gravity.CENTER);
		b.setBackground(art.redButton());
		b.setPadding(px(4), px(3), px(4), px(3));
		b.setMinHeight(px(16));
		b.setOnClickListener(l);
		return b;
	}

	/** A red button with the game's checkbox icon, like the game's settings toggles. */
	private View checkBox(String str, boolean on, Fn<Boolean> changed) {
		LinearLayout row = new LinearLayout(activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setBackground(art.redButton());
		row.setPadding(px(4), px(2), px(4), px(2));
		row.setMinimumHeight(px(18));
		row.addView(text(str, 8, PixelArt.WHITE), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		ImageView box = new ImageView(activity);
		box.setImageDrawable(on ? art.checked() : art.unchecked());
		row.addView(box, new LinearLayout.LayoutParams(px(12), px(12)));
		final boolean[] state = {on};
		row.setOnClickListener(v -> {
			state[0] = !state[0];
			box.setImageDrawable(state[0] ? art.checked() : art.unchecked());
			changed.accept(state[0]);
		});
		return row;
	}

	private EditText numberField(String value, Fn<String> changed) {
		EditText f = new EditText(activity);
		art.style(f, 8, PixelArt.WHITE);
		f.setText(value);
		f.setSingleLine(true);
		f.setGravity(Gravity.CENTER);
		f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
		f.setImeOptions(EditorInfo.IME_ACTION_DONE);
		f.setSelectAllOnFocus(true);
		f.setBackground(art.toast());
		f.setPadding(px(3), px(2), px(3), px(2));
		f.addTextChangedListener(watcher(changed));
		return f;
	}

	private static TextWatcher watcher(Fn<String> changed) {
		return new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
			@Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
			@Override public void afterTextChanged(Editable e) { changed.accept(e.toString()); }
		};
	}

	private void add(View v, int topMargin) {
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.setMargins(0, px(topMargin), 0, 0);
		body.addView(v, lp);
	}

	private void section(String str) {
		add(text(str, 8, PixelArt.TITLE), 5);
	}

	private void note(String str) {
		add(text(str, 6, PixelArt.GREY), 2);
	}

	/** A button that runs a game action and shows its result. */
	private void action(String str, GameApi.Job job) {
		add(redButton(str, v -> GameApi.run(activity, job, this::toast)), 2);
	}

	private interface Amount { String run(int n) throws Exception; }

	/** "Label [amount] [button]": the player types the amount. */
	private void amountRow(String label, String value, Fn<String> keep, String button, Amount job) {
		LinearLayout row = new LinearLayout(activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.addView(text(label, 8, PixelArt.WHITE), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		EditText field = numberField(value, keep);
		LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(px(40), px(16));
		fp.setMargins(px(2), 0, px(2), 0);
		row.addView(field, fp);
		row.addView(redButton(button, v -> {
			int n;
			try {
				n = Integer.parseInt(field.getText().toString().trim());
			} catch (NumberFormatException e) {
				toast("Type a number first.");
				return;
			}
			hideKeyboard();
			GameApi.run(activity, () -> job.run(n), this::toast);
		}), new LinearLayout.LayoutParams(px(34), ViewGroup.LayoutParams.WRAP_CONTENT));
		add(row, 3);
	}

	private interface IntSetter { void set(int v); }

	/** "Label  [-] value [+]". */
	private View stepper(String name, int value, int min, int max, String prefix, IntSetter setter) {
		LinearLayout row = new LinearLayout(activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.addView(text(name, 8, PixelArt.WHITE), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		final int[] v = {value};
		TextView shown = text(prefix + value, 8, PixelArt.TITLE);
		shown.setGravity(Gravity.CENTER);
		TextView minus = redButton("-", x -> { v[0] = Math.max(min, v[0] - 1); shown.setText(prefix + v[0]); setter.set(v[0]); });
		TextView plus = redButton("+", x -> { v[0] = Math.min(max, v[0] + 1); shown.setText(prefix + v[0]); setter.set(v[0]); });
		row.addView(minus, new LinearLayout.LayoutParams(px(16), px(16)));
		row.addView(shown, new LinearLayout.LayoutParams(px(22), ViewGroup.LayoutParams.WRAP_CONTENT));
		row.addView(plus, new LinearLayout.LayoutParams(px(16), px(16)));
		return row;
	}

	// ---- Items: every item as a sprite, like the backpack ----

	private LinearLayout itemGrid;
	private static final int SLOT = 21; //a 16 pixel sprite in a backpack-style slot, and a 1 pixel gap

	private void itemsTab() {
		EditText field = new EditText(activity);
		art.style(field, 8, PixelArt.WHITE);
		field.setHint("Search");
		field.setHintTextColor(PixelArt.GREY);
		field.setText(search);
		field.setSingleLine(true);
		field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
		field.setImeOptions(EditorInfo.IME_ACTION_DONE);
		field.setBackground(art.toast());
		field.setPadding(px(4), px(3), px(4), px(3));
		field.addTextChangedListener(watcher(str -> { search = str; fillItems(); }));
		add(field, 0);
		add(stepper("Upgrade", giveLevel, 0, 15, "+", v -> giveLevel = v), 3);
		add(stepper("Amount", giveAmount, 1, 99, "", v -> giveAmount = v), 2);
		note("Tap an item to put it in your backpack. Hold it to see its name.");

		itemGrid = new LinearLayout(activity);
		itemGrid.setOrientation(LinearLayout.VERTICAL);
		add(itemGrid, 2);

		if (catalog == null) {
			itemGrid.addView(text("Loading items...", 7, PixelArt.GREY));
			GameApi.run(activity, () -> {
				catalog = GameApi.catalog();
				return null;
			}, msg -> {
				if (msg != null) toast(msg);
				fillItems();
			});
		} else {
			fillItems();
		}
	}

	private void fillItems() {
		if (itemGrid == null) return;
		itemGrid.removeAllViews();
		if (catalog == null) return;
		String q = search.trim().toLowerCase(Locale.ROOT);
		int inner = wndW - 12; //inside the window frame
		int cols = Math.max(1, inner / SLOT);
		String cat = null;
		LinearLayout row = null;
		int inRow = 0, shown = 0;
		for (GameApi.Entry e : catalog) {
			if (!q.isEmpty() && !e.name.toLowerCase(Locale.ROOT).contains(q) && !e.category.toLowerCase(Locale.ROOT).contains(q)) continue;
			if (!e.category.equals(cat)) {
				cat = e.category;
				TextView h = text(cat, 7, PixelArt.TITLE);
				h.setPadding(0, px(4), 0, px(2));
				itemGrid.addView(h);
				row = null;
			}
			if (row == null || inRow == cols) {
				row = new LinearLayout(activity);
				itemGrid.addView(row);
				inRow = 0;
			}
			row.addView(slot(e), new LinearLayout.LayoutParams(px(SLOT - 1), px(SLOT - 1)));
			View gap = new View(activity);
			row.addView(gap, new LinearLayout.LayoutParams(px(1), px(SLOT - 1)));
			inRow++;
			shown++;
			if (inRow == cols) {
				View vgap = new View(activity);
				itemGrid.addView(vgap, new LinearLayout.LayoutParams(1, px(1)));
			}
		}
		if (shown == 0) itemGrid.addView(text("No items match.", 7, PixelArt.GREY));
	}

	private View slot(GameApi.Entry e) {
		FrameLayout slot = new FrameLayout(activity);
		slot.setBackground(new ColorDrawable(PixelArt.SLOT));
		Bitmap sprite = art.sprite(e);
		if (sprite != null) {
			ImageView img = new ImageView(activity);
			img.setImageBitmap(sprite);
			img.setScaleType(ImageView.ScaleType.CENTER);
			slot.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		} else {
			TextView t = text(e.name.substring(0, 1), 8, PixelArt.WHITE);
			t.setGravity(Gravity.CENTER);
			slot.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}
		slot.setContentDescription(e.name);
		slot.setOnClickListener(v -> {
			v.animate().cancel();
			v.setAlpha(0.5f);
			v.animate().alpha(1f).setDuration(200).start();
			GameApi.run(activity, () -> GameApi.give(e, giveLevel, giveAmount), this::toast);
		});
		slot.setOnLongClickListener(v -> { toast(e.name); return true; });
		return slot;
	}

	// ---- Cheats ----

	private void cheatsTab() {
		add(checkBox("No damage", noDamage, on -> noDamage = on), 0);
		add(checkBox("Infinite health", infiniteHealth, on -> {
			infiniteHealth = on;
			if (on) GameApi.run(activity, GameApi::infiniteHealthTick, null);
		}), 2);
		note("No damage: nothing can hurt you (a golden glow). Infinite health: health refills to full all the time.");

		section("Hero");
		amountRow("Levels", levelText, t -> levelText = t, "Add", GameApi::levelUp);
		amountRow("Strength", strText, t -> strText = t, "Add", GameApi::addStrength);
		action("Heal to full", GameApi::heal);
		action("Fill hunger", GameApi::feed);
		action("Identify everything you carry", GameApi::identifyAll);

		section("Resources");
		amountRow("Gold", goldText, t -> goldText = t, "Add", GameApi::addGold);
		amountRow("Alchemy energy", energyText, t -> energyText = t, "Add", GameApi::addEnergy);
	}

	// ---- Map ----

	private void mapTab() {
		section("This floor");
		action("Reveal the whole map", GameApi::revealMap);
		note("Also finds secret doors.");
		action("Reveal hidden traps", GameApi::revealTraps);
		section("Travel");
		action("Go down a floor", () -> GameApi.travel(true));
		action("Go up a floor", () -> GameApi.travel(false));
		note("Uses the floor's stairs from wherever you stand. On a boss floor, going down skips the boss.");
	}

	// ---- Info ----

	private void infoTab() {
		add(checkBox("Info overlay", showInfo, on -> {
			showInfo = on;
			if (!on && infoBox != null) infoBox.setVisibility(View.GONE);
		}), 0);
		note("A box in the top corner: your floor, health and gold, how many traps are still hidden, and the health of every enemy in sight.");
	}
}
