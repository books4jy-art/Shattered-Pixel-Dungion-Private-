package com.spdcanvas;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * The overlay drawn on top of the game: a small draggable MOD button that opens a panel with
 * four tabs (Items, Cheats, Map, Info), plus an optional info box in the corner.
 * Plain Android views over the game's surface; the game itself is not changed.
 */
public class ModMenu {

	private static final int BG = 0xEE1C1B22;
	private static final int PANEL_EDGE = 0xFF4A4858;
	private static final int BUTTON = 0xFF34323F;
	private static final int BUTTON_ON = 0xFF6B5A1E;
	private static final int TEXT = 0xFFE8E2D0;
	private static final int DIM = 0xFFA8A296;
	private static final int ACCENT = 0xFFE0B040;

	final Activity activity;
	private final Handler handler = new Handler(Looper.getMainLooper());

	private FrameLayout layer;
	private TextView fab;
	private LinearLayout panel;
	private LinearLayout body;
	private TextView infoBox;
	private final TextView[] tabs = new TextView[4];
	private int tab = 0;

	//state that lasts while the game is open
	private static boolean godMode = false;
	private static boolean showInfo = false;
	private static int giveLevel = 0;
	private static int giveAmount = 1;
	private static String search = "";
	private static List<GameApi.Entry> catalog;

	private boolean resumed = true;

	ModMenu(Activity a) {
		activity = a;
	}

	private int dp(float v) {
		return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, activity.getResources().getDisplayMetrics());
	}

	private GradientDrawable box(int color, float radius, int stroke) {
		GradientDrawable d = new GradientDrawable();
		d.setColor(color);
		d.setCornerRadius(dp(radius));
		if (stroke != 0) d.setStroke(dp(1), stroke);
		return d;
	}

	private void toast(String msg) {
		if (msg != null && !msg.isEmpty()) Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
	}

	// ---- setup ----

	@SuppressLint("ClickableViewAccessibility")
	void attach() {
		ViewGroup content = activity.findViewById(android.R.id.content);
		if (content == null) return;

		//a full-screen layer that only takes touches on its own views, the rest reach the game
		layer = new FrameLayout(activity);
		content.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

		infoBox = new TextView(activity);
		infoBox.setTextColor(TEXT);
		infoBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
		infoBox.setTypeface(Typeface.MONOSPACE);
		infoBox.setBackground(box(0xB0101014, 8, 0));
		infoBox.setPadding(dp(8), dp(6), dp(8), dp(6));
		infoBox.setVisibility(View.GONE);
		FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
		ip.setMargins(dp(8), dp(56), dp(8), dp(8));
		layer.addView(infoBox, ip);

		buildPanel();

		fab = new TextView(activity);
		fab.setText("MOD");
		fab.setTextColor(0xFF1C1B22);
		fab.setTypeface(Typeface.DEFAULT_BOLD);
		fab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
		fab.setGravity(Gravity.CENTER);
		fab.setBackground(box(ACCENT, 24, 0xFF8A6A10));
		fab.setAlpha(0.85f);
		fab.setElevation(dp(6));
		FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP | Gravity.START);
		fp.setMargins(dp(12), dp(120), 0, 0);
		layer.addView(fab, fp);
		fab.setOnTouchListener(new FabDrag());

		showInfo(showInfo);
		handler.post(ticker);
	}

	void detach() {
		handler.removeCallbacksAndMessages(null);
		if (layer != null && layer.getParent() instanceof ViewGroup) {
			((ViewGroup) layer.getParent()).removeView(layer);
		}
		layer = null;
	}

	void onResume() {
		resumed = true;
	}

	void onPause() {
		resumed = false;
	}

	//god mode and the info box are refreshed a few times a second while the game is in front
	private final Runnable ticker = new Runnable() {
		@Override
		public void run() {
			if (layer == null) return;
			if (resumed) {
				//also turns god mode's invulnerability off in a game saved while it was on
				final boolean god = godMode;
				GameApi.run(activity, () -> GameApi.godTick(god), null);
				if (showInfo) GameApi.run(activity, GameApi::info, text -> {
					if (infoBox == null) return;
					if (text == null || text.startsWith("Didn't work")) {
						infoBox.setVisibility(View.GONE);
					} else {
						infoBox.setText(text);
						infoBox.setVisibility(View.VISIBLE);
					}
				});
			}
			handler.postDelayed(this, 400);
		}
	};

	/** Moves the MOD button when dragged, opens or closes the panel when tapped. */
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
					if (Math.abs(dx) + Math.abs(dy) > dp(8)) moved = true;
					if (moved) {
						v.setTranslationX(clamp(startX + dx, -dp(12), layer.getWidth() - dp(64)));
						v.setTranslationY(clamp(startY + dy, -dp(120), layer.getHeight() - dp(172)));
					}
					return true;
				case MotionEvent.ACTION_UP:
					if (!moved) togglePanel();
					return true;
			}
			return false;
		}
	}

	private static float clamp(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	// ---- panel ----

	private void buildPanel() {
		DisplayMetrics dm = activity.getResources().getDisplayMetrics();
		int w = Math.min(dp(380), dm.widthPixels - dp(24));
		int h = Math.min(dp(540), dm.heightPixels - dp(48));

		panel = new LinearLayout(activity);
		panel.setOrientation(LinearLayout.VERTICAL);
		panel.setBackground(box(BG, 12, PANEL_EDGE));
		panel.setPadding(dp(10), dp(10), dp(10), dp(10));
		panel.setElevation(dp(8));
		panel.setClickable(true); //keeps taps on the panel from reaching the game
		panel.setVisibility(View.GONE);

		LinearLayout head = new LinearLayout(activity);
		head.setGravity(Gravity.CENTER_VERTICAL);
		TextView title = label("SPD Canvas", 16, ACCENT);
		title.setTypeface(Typeface.DEFAULT_BOLD);
		head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		TextView close = button("Close", v -> togglePanel());
		head.addView(close);
		panel.addView(head);

		LinearLayout tabRow = new LinearLayout(activity);
		String[] names = {"Items", "Cheats", "Map", "Info"};
		for (int i = 0; i < names.length; i++) {
			final int idx = i;
			tabs[i] = button(names[i], v -> showTab(idx));
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			lp.setMargins(i == 0 ? 0 : dp(4), dp(8), 0, dp(8));
			tabRow.addView(tabs[i], lp);
		}
		panel.addView(tabRow);

		ScrollView scroll = new ScrollView(activity);
		body = new LinearLayout(activity);
		body.setOrientation(LinearLayout.VERTICAL);
		scroll.addView(body);
		panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

		FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(w, h, Gravity.CENTER);
		layer.addView(panel, pp);
		showTab(0);
	}

	private void togglePanel() {
		boolean open = panel.getVisibility() != View.VISIBLE;
		panel.setVisibility(open ? View.VISIBLE : View.GONE);
		if (!open) hideKeyboard();
		else showTab(tab);
	}

	private void hideKeyboard() {
		InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
		if (imm != null && panel != null) imm.hideSoftInputFromWindow(panel.getWindowToken(), 0);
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
		for (int i = 0; i < tabs.length; i++) {
			tabs[i].setBackground(box(i == idx ? BUTTON_ON : BUTTON, 6, 0));
		}
		body.removeAllViews();
		hideKeyboard();
		switch (idx) {
			case 0: itemsTab(); break;
			case 1: cheatsTab(); break;
			case 2: mapTab(); break;
			case 3: infoTab(); break;
		}
	}

	// ---- small view helpers ----

	private TextView label(String s, float sp, int color) {
		TextView t = new TextView(activity);
		t.setText(s);
		t.setTextColor(color);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
		return t;
	}

	private TextView button(String s, View.OnClickListener l) {
		TextView b = label(s, 14, TEXT);
		b.setGravity(Gravity.CENTER);
		b.setPadding(dp(10), dp(9), dp(10), dp(9));
		b.setBackground(box(BUTTON, 6, 0));
		b.setOnClickListener(l);
		return b;
	}

	private void addRow(View v) {
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.setMargins(0, 0, 0, dp(6));
		body.addView(v, lp);
	}

	private void section(String s) {
		TextView t = label(s, 13, DIM);
		t.setPadding(0, dp(6), 0, dp(4));
		body.addView(t);
	}

	/** A button that runs a game action and shows its result. */
	private void action(String text, GameApi.Job job) {
		addRow(button(text, v -> GameApi.run(activity, job, this::toast)));
	}

	/** "Label  [-] value [+]" stepper. */
	private interface IntSetter { void set(int v); }

	private View stepper(String name, int value, int min, int max, String prefix, IntSetter setter) {
		LinearLayout row = new LinearLayout(activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.addView(label(name, 14, TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		final int[] v = {value};
		TextView shown = label(prefix + value, 15, ACCENT);
		shown.setGravity(Gravity.CENTER);
		shown.setMinWidth(dp(48));
		TextView minus = button("−", x -> { v[0] = Math.max(min, v[0] - 1); shown.setText(prefix + v[0]); setter.set(v[0]); });
		TextView plus = button("+", x -> { v[0] = Math.min(max, v[0] + 1); shown.setText(prefix + v[0]); setter.set(v[0]); });
		row.addView(minus, new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT));
		row.addView(shown);
		row.addView(plus, new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT));
		return row;
	}

	// ---- tabs ----

	private LinearLayout itemList;

	private void itemsTab() {
		EditText field = new EditText(activity);
		field.setHint("Search items");
		field.setText(search);
		field.setSingleLine(true);
		field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
		field.setTextColor(TEXT);
		field.setHintTextColor(DIM);
		field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
		field.setBackground(box(0xFF2A2933, 6, PANEL_EDGE));
		field.setPadding(dp(10), dp(8), dp(10), dp(8));
		field.addTextChangedListener(new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
			@Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
			@Override public void afterTextChanged(Editable s) {
				search = s.toString();
				fillItems();
			}
		});
		addRow(field);
		addRow(stepper("Upgrade level", giveLevel, 0, 15, "+", v -> giveLevel = v));
		addRow(stepper("Amount (stackable items)", giveAmount, 1, 99, "", v -> giveAmount = v));

		itemList = new LinearLayout(activity);
		itemList.setOrientation(LinearLayout.VERTICAL);
		addRow(itemList);

		if (catalog == null) {
			itemList.addView(label("Loading items…", 14, DIM));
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
		if (itemList == null) return;
		itemList.removeAllViews();
		if (catalog == null) return;
		String q = search.trim().toLowerCase(Locale.ROOT);
		int shown = 0;
		String lastCat = null;
		for (GameApi.Entry e : catalog) {
			if (!q.isEmpty() && !e.name.toLowerCase(Locale.ROOT).contains(q) && !e.category.toLowerCase(Locale.ROOT).contains(q)) continue;
			if (shown >= 120) {
				itemList.addView(label("…search to see more", 13, DIM));
				break;
			}
			if (!e.category.equals(lastCat)) {
				TextView c = label(e.category, 13, DIM);
				c.setPadding(0, dp(8), 0, dp(4));
				itemList.addView(c);
				lastCat = e.category;
			}
			TextView b = button(e.name, v -> GameApi.run(activity, () -> GameApi.give(e, giveLevel, giveAmount), this::toast));
			b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			lp.setMargins(0, 0, 0, dp(4));
			itemList.addView(b, lp);
			shown++;
		}
		if (shown == 0) itemList.addView(label("No items match.", 14, DIM));
	}

	private void cheatsTab() {
		TextView god = button(godLabel(), null);
		god.setBackground(box(godMode ? BUTTON_ON : BUTTON, 6, 0));
		god.setOnClickListener(v -> {
			godMode = !godMode;
			god.setText(godLabel());
			god.setBackground(box(godMode ? BUTTON_ON : BUTTON, 6, 0));
			final boolean on = godMode;
			GameApi.run(activity, () -> GameApi.godTick(on), this::toast);
		});
		addRow(god);
		TextView note = label("Enemies can't hurt you and health stays full. Shown in game as a golden glow.", 12, DIM);
		note.setPadding(0, 0, 0, dp(6));
		body.addView(note);

		section("Hero");
		action("Heal to full", GameApi::heal);
		action("Level up", GameApi::levelUp);
		action("+1 strength", GameApi::addStrength);
		action("Fill hunger", GameApi::feed);
		action("Identify everything you carry", GameApi::identifyAll);

		section("Resources");
		action("+1000 gold", () -> GameApi.addGold(1000));
		action("+100 alchemy energy", () -> GameApi.addEnergy(100));
	}

	private String godLabel() {
		return "God mode: " + (godMode ? "ON" : "off");
	}

	private void mapTab() {
		section("This floor");
		action("Reveal the whole map (and secret doors)", GameApi::revealMap);
		action("Reveal hidden traps", GameApi::revealTraps);
		section("Travel");
		action("Go down a floor", () -> GameApi.travel(true));
		action("Go up a floor", () -> GameApi.travel(false));
		TextView note = label("Travelling uses the floor's stairs, wherever you are standing. On a boss floor it skips the boss.", 12, DIM);
		note.setPadding(0, dp(4), 0, 0);
		body.addView(note);
	}

	private void infoTab() {
		TextView toggle = button(infoLabel(), null);
		toggle.setBackground(box(showInfo ? BUTTON_ON : BUTTON, 6, 0));
		toggle.setOnClickListener(v -> {
			showInfo(!showInfo);
			toggle.setText(infoLabel());
			toggle.setBackground(box(showInfo ? BUTTON_ON : BUTTON, 6, 0));
		});
		addRow(toggle);
		TextView note = label("Shows a box in the top corner with your floor, health and gold, how many traps are still hidden, and the health of every enemy in sight.", 12, DIM);
		body.addView(note);
	}

	private String infoLabel() {
		return "Info overlay: " + (showInfo ? "ON" : "off");
	}

	private void showInfo(boolean on) {
		showInfo = on;
		if (!on && infoBox != null) infoBox.setVisibility(View.GONE);
	}
}
