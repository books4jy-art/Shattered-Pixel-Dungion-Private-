package com.spdcanvas;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

/** The first screen: pick the installed game and start it with the mod menu. */
public class LauncherActivity extends Activity {

	private static final int BG = 0xFF1C1B22;
	private static final int TEXT = 0xFFE8E2D0;
	private static final int DIM = 0xFFA8A296;
	private static final int ACCENT = 0xFFE0B040;

	private String chosen;

	private int dp(float v) {
		return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
	}

	private TextView text(String s, float sp, int color) {
		TextView t = new TextView(this);
		t.setText(s);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
		t.setTextColor(color);
		t.setLineSpacing(0, 1.15f);
		return t;
	}

	/** Set by the app icon's "Settings" shortcut, to show this screen instead of starting the game. */
	public static final String EXTRA_SETTINGS = "com.spdcanvas.SETTINGS";

	private boolean showing = false;
	private String lastCrash;

	/** What went wrong if the game crashed last time, read once and then cleared. */
	private String takeCrash() {
		java.io.File f = new java.io.File(getFilesDir(), CanvasApp.CRASH_FILE);
		if (!f.exists()) return null;
		try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
			byte[] b = new byte[(int) Math.min(f.length(), 64 * 1024)];
			int n = in.read(b);
			return n > 0 ? new String(b, 0, n, "UTF-8") : null;
		} catch (Exception e) {
			return null;
		} finally {
			f.delete();
		}
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		lastCrash = takeCrash();
		//like Canvas: opening the app goes straight into the game. This screen only shows when asked
		// for, when no game is installed, or when the game couldn't start (with what went wrong)
		if (savedInstanceState == null && !getIntent().hasExtra(EXTRA_SETTINGS)
				&& GameLoader.lastError == null && lastCrash == null) {
			String pkg = defaultGame();
			if (pkg != null && startGame(pkg)) {
				finish();
				overridePendingTransition(0, 0);
				return;
			}
		}
		showing = true;
		build();
	}

	@Override
	protected void onResume() {
		super.onResume();
		if (showing) build();
	}

	/** The game picked last time, or the first one installed (the official app comes first). */
	private String defaultGame() {
		List<PackageInfo> games = GameLoader.installedGames(this);
		if (games.isEmpty()) return null;
		String saved = prefs().getString("pkg", null);
		for (PackageInfo pi : games) {
			if (pi.packageName.equals(saved)) return saved;
		}
		return games.get(0).packageName;
	}

	private boolean startGame(String pkg) {
		try {
			GameLoader.lastError = null;
			GameLoader.prepare(getApplicationContext(), pkg);
			prefs().edit().putString("pkg", pkg).apply();
			startActivity(new Intent(this, GameActivity.class));
			overridePendingTransition(0, 0);
			return true;
		} catch (Throwable t) {
			GameLoader.lastError = t;
			Log.e(CanvasApp.TAG, "could not start the game", t);
			return false;
		}
	}

	private SharedPreferences prefs() {
		return getSharedPreferences(CanvasApp.PREFS, MODE_PRIVATE);
	}

	private void build() {
		ScrollView scroll = new ScrollView(this);
		scroll.setBackgroundColor(BG);
		scroll.setFitsSystemWindows(true);
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setPadding(dp(20), dp(24), dp(20), dp(24));
		scroll.addView(col);

		TextView title = text("SPD God Mode", 30, ACCENT);
		title.setTypeface(Typeface.DEFAULT_BOLD);
		col.addView(title);
		col.addView(text("Runs your installed Shattered Pixel Dungeon with a mod menu on top. The game app itself is not changed.", 15, TEXT));
		col.addView(text("Opening SPD God Mode goes straight into the game. To come back to this screen, long-press its icon and pick Settings.", 14, DIM));

		List<PackageInfo> games = GameLoader.installedGames(this);
		if (games.isEmpty()) {
			TextView none = text("\nShattered Pixel Dungeon isn't installed. Install it from the Play Store or from "
					+ "https://github.com/00-evan/shattered-pixel-dungeon/releases first, then come back here.", 15, TEXT);
			Linkify.addLinks(none, Linkify.WEB_URLS);
			none.setLinkTextColor(ACCENT);
			none.setMovementMethod(LinkMovementMethod.getInstance());
			col.addView(none);
			setContentView(scroll);
			return;
		}

		//the main way: the menu inside the official app, through LSPosed or LSPatch
		TextView inj = text("\nInside the official app", 18, ACCENT);
		inj.setTypeface(Typeface.DEFAULT_BOLD);
		col.addView(inj);
		col.addView(text("SPD God Mode is also an Xposed module. Turn it on for Shattered Pixel Dungeon in LSPosed "
				+ "(rooted phones), or add it to the game with LSPatch (no root), then open the game as usual: "
				+ "the MOD button appears on top of it and works on your real saves.", 14, TEXT));
		TextView open = text("Open Shattered Pixel Dungeon", 17, BG);
		open.setTypeface(Typeface.DEFAULT_BOLD);
		open.setGravity(Gravity.CENTER);
		GradientDrawable od = new GradientDrawable();
		od.setColor(ACCENT);
		od.setCornerRadius(dp(10));
		open.setBackground(od);
		open.setPadding(0, dp(12), 0, dp(12));
		open.setOnClickListener(v -> openOfficial());
		LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		olp.setMargins(0, dp(12), 0, dp(8));
		col.addView(open, olp);

		TextView here = text("\nOr play inside this app", 18, ACCENT);
		here.setTypeface(Typeface.DEFAULT_BOLD);
		col.addView(here);
		col.addView(text("Without LSPosed or LSPatch, this app can run the installed game itself, with the menu on top. "
				+ "Saves made this way are separate from the official app's.", 14, TEXT));
		TextView pick = text("\nGame", 13, DIM);
		col.addView(pick);
		RadioGroup group = new RadioGroup(this);
		chosen = prefs().getString("pkg", games.get(0).packageName);
		boolean found = false;
		for (PackageInfo pi : games) {
			if (pi.packageName.equals(chosen)) found = true;
		}
		if (!found) chosen = games.get(0).packageName;
		for (PackageInfo pi : games) {
			RadioButton rb = new RadioButton(this);
			String label = String.valueOf(pi.applicationInfo.loadLabel(getPackageManager()));
			rb.setText(label + " " + pi.versionName + "\n" + pi.packageName);
			rb.setTextColor(TEXT);
			rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
			rb.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
			rb.setPadding(dp(6), dp(8), 0, dp(8));
			rb.setId(View_generateId());
			rb.setChecked(pi.packageName.equals(chosen));
			final String p = pi.packageName;
			rb.setOnCheckedChangeListener((b, on) -> { if (on) chosen = p; });
			group.addView(rb);
		}
		col.addView(group);

		TextView play = text("Play", 20, BG);
		play.setTypeface(Typeface.DEFAULT_BOLD);
		play.setGravity(Gravity.CENTER);
		GradientDrawable d = new GradientDrawable();
		d.setColor(ACCENT);
		d.setCornerRadius(dp(10));
		play.setBackground(d);
		play.setPadding(0, dp(14), 0, dp(14));
		play.setOnClickListener(v -> play());
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.setMargins(0, dp(16), 0, dp(16));
		col.addView(play, lp);

		col.addView(text("In the game, tap the red MOD button to open the menu: items, cheats, map and travel, "
				+ "and an info overlay. Drag the button to move it.", 14, DIM));

		if (lastCrash != null) {
			TextView crash = text("\nThe game crashed last time. Tap Play to carry on from "
					+ "your game's last save. A screenshot of the details below helps fix it:\n\n" + lastCrash, 12, 0xFFE07060);
			crash.setTypeface(Typeface.MONOSPACE);
			crash.setTextIsSelectable(true);
			col.addView(crash, 2);
		}

		if (GameLoader.lastError != null) {
			StringWriter sw = new StringWriter();
			GameLoader.lastError.printStackTrace(new PrintWriter(sw));
			TextView err = text("\nLast problem starting the game:\n" + sw, 12, 0xFFE07060);
			err.setTypeface(Typeface.MONOSPACE);
			err.setTextIsSelectable(true);
			col.addView(err);
		}

		setContentView(scroll);
	}

	private static int nextId = 1000;

	private static int View_generateId() {
		return nextId++;
	}

	private void openOfficial() {
		for (PackageInfo pi : GameLoader.installedGames(this)) {
			Intent launch = getPackageManager().getLaunchIntentForPackage(pi.packageName);
			if (launch != null) {
				startActivity(launch);
				return;
			}
		}
	}

	private void play() {
		if (startGame(chosen)) {
			finish(); //back from the game closes the app, as it does for the game on its own
		} else {
			build();
		}
	}
}
