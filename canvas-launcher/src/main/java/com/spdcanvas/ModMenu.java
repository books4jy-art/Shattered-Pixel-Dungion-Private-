package com.spdcanvas;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The SPD Labs button drawn over the game. Tapping it opens the SPD Labs window inside the game
 * (from the add-on, see LabsLoader); dragging moves it. Also keeps the add-on's per-frame overlay
 * attached, and (in launcher mode) unlocks every hero.
 */
public class ModMenu {

	final Activity activity;
	private final Handler handler = new Handler(Looper.getMainLooper());
	private PixelArt art;

	private FrameLayout layer;
	private TextView fab, toastView;
	private boolean resumed = true;

	/** Set in launcher mode: unlock every hero in this app's own saves, once the game is running. */
	public static boolean unlockHeroes = false;
	private static boolean heroesDone = false;

	public ModMenu(Activity a) {
		activity = a;
	}

	public boolean isFor(Activity a) { return activity == a; }

	public void onResume() { resumed = true; }

	public void onPause() { resumed = false; }

	@SuppressLint("ClickableViewAccessibility")
	public void attach() {
		ViewGroup content = activity.findViewById(android.R.id.content);
		if (content == null) return;
		art = new PixelArt(activity);
		int g = art.game;

		//a full-screen layer that only takes touches on its own views, the rest reach the game
		layer = new FrameLayout(activity);
		content.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

		toastView = new TextView(activity);
		art.style(toastView, 7, PixelArt.WHITE, g);
		toastView.setBackground(art.toast());
		toastView.setGravity(Gravity.CENTER);
		toastView.setVisibility(View.GONE);
		FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
		tp.setMargins(8 * g, 0, 8 * g, 30 * g);
		layer.addView(toastView, tp);

		//the button keeps the game's own scale and its original place
		fab = new TextView(activity);
		fab.setText("LABS");
		art.style(fab, 6, PixelArt.WHITE, g);
		fab.setGravity(Gravity.CENTER);
		fab.setBackground(art.redButton(g));
		fab.setPadding(0, 0, 0, 0);
		FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(22 * g, 16 * g, Gravity.TOP | Gravity.START);
		fp.setMargins(2 * g, 40 * g, 0, 0);
		layer.addView(fab, fp);
		fab.setOnTouchListener(new FabDrag());
		fab.setOnClickListener(v -> openLabs(0));

		try {
			LabsLoader.get(activity);
		} catch (Throwable t) {
			toast("SPD Labs couldn't load: " + t.getMessage());
		}
		handler.post(ticker);
	}

	public void detach() {
		handler.removeCallbacksAndMessages(null);
		if (layer != null && layer.getParent() instanceof ViewGroup) {
			((ViewGroup) layer.getParent()).removeView(layer);
		}
		layer = null;
	}

	/** Opens the in-game window. If the game is mid-turn, tries again shortly (for a few seconds). */
	private void openLabs(int attempt) {
		if (LabsLoader.loader == null) {
			toast("SPD Labs couldn't load.");
			return;
		}
		GameApi.run(activity, () -> (String) LabsLoader.call("open"), msg -> {
			if ("busy".equals(msg)) {
				if (attempt < 30) handler.postDelayed(() -> openLabs(attempt + 1), 100);
				else toast("The game is busy, try again in a moment.");
			} else {
				toast(msg);
			}
		});
	}

	private final Runnable ticker = new Runnable() {
		@Override
		public void run() {
			if (layer == null) return;
			if (resumed && LabsLoader.loader != null) {
				//keeps the add-on's per-frame overlay (toggles, info box, hitboxes) on the game screen
				GameApi.run(activity, () -> {
					LabsLoader.call("tick");
					return null;
				}, null);
				if (unlockHeroes && !heroesDone) {
					heroesDone = true;
					GameApi.run(activity, GameApi::unlockAllHeroes, msg -> {
						if (msg != null && (msg.equals("not ready") || msg.startsWith("Didn't work"))) heroesDone = false;
						else toast(msg);
					});
				}
			}
			handler.postDelayed(this, 300);
		}
	};

	private final Runnable hideToast = () -> { if (toastView != null) toastView.setVisibility(View.GONE); };

	private void toast(String msg) {
		if (msg == null || msg.isEmpty() || toastView == null) return;
		toastView.setText(msg);
		toastView.setVisibility(View.VISIBLE);
		toastView.bringToFront();
		handler.removeCallbacks(hideToast);
		handler.postDelayed(hideToast, 2500);
	}

	/** Moves the button when dragged, opens SPD Labs when tapped. */
	private class FabDrag implements View.OnTouchListener {
		float downX, downY, startX, startY;
		boolean moved;

		@Override
		public boolean onTouch(View v, MotionEvent e) {
			int g = art.game;
			switch (e.getActionMasked()) {
				case MotionEvent.ACTION_DOWN:
					downX = e.getRawX(); downY = e.getRawY();
					startX = v.getTranslationX(); startY = v.getTranslationY();
					moved = false;
					return true;
				case MotionEvent.ACTION_MOVE:
					float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
					if (Math.abs(dx) + Math.abs(dy) > 3 * g) moved = true;
					if (moved) {
						int top = ((FrameLayout.LayoutParams) v.getLayoutParams()).topMargin;
						v.setTranslationX(clamp(startX + dx, -2 * g, layer.getWidth() - 24 * g));
						v.setTranslationY(clamp(startY + dy, -top, layer.getHeight() - top - 16 * g));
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
}
