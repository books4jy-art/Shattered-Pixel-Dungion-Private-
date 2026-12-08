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

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		build();
	}

	@Override
	protected void onResume() {
		super.onResume();
		build();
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

		col.addView(text("In the game, tap the yellow MOD button to open the menu: give items, cheats, map and travel, "
				+ "and an info overlay. Drag the button to move it.", 14, TEXT));
		col.addView(text("\nYour saves here are separate from the original app's saves, because Android keeps each app's files private. "
				+ "Games you start here stay here.", 14, DIM));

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

	private void play() {
		try {
			GameLoader.lastError = null;
			GameLoader.prepare(getApplicationContext(), chosen);
			prefs().edit().putString("pkg", chosen).apply();
			startActivity(new Intent(this, GameActivity.class));
		} catch (Throwable t) {
			GameLoader.lastError = t;
			Log.e(CanvasApp.TAG, "could not start the game", t);
			build();
		}
	}
}
