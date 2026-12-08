package com.spdcanvas;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.SparseArray;
import android.widget.TextView;

import java.io.InputStream;

/**
 * The game's own interface art, read from the installed game: window frames, buttons, tabs and
 * checkboxes (interfaces/chrome.png and icons.png), item sprites (sprites/items.png) and the pixel
 * font. Everything is scaled up by whole pixels without smoothing, like the game draws it.
 */
public final class PixelArt {

	//the game's text colours
	public static final int WHITE = 0xFFFFFFFF;
	public static final int TITLE = 0xFFFFFF44; //Window.TITLE_COLOR
	public static final int GREY = 0xFFB4B4B4;
	public static final int SLOT = 0x9953564D;   //InventorySlot.NORMAL

	public final int s; //screen pixels per game pixel, for the menu window
	public final int game; //the game's own interface scale, for the MOD button
	/** The menu window is drawn at this fraction of the size it has at the game's own scale. */
	public static final float MENU_SIZE = 0.8f;
	public final Typeface font;
	private Bitmap chrome, icons, items;
	private final SparseArray<Bitmap> sprites = new SparseArray<>();

	PixelArt(Activity a) {
		game = gameZoom(a);
		s = Math.max(2, Math.round(game * MENU_SIZE));
		Typeface f = null;
		try {
			f = Typeface.createFromAsset(a.getAssets(), "fonts/pixel_font.ttf");
		} catch (Exception ignored) {
		}
		font = f != null ? f : Typeface.MONOSPACE;
		chrome = load(a, "interfaces/chrome.png");
		icons = load(a, "interfaces/icons.png");
		items = load(a, "sprites/items.png");
	}

	private static int gameZoom(Activity a) {
		try {
			int z = ((Number) Refl.sget("com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene", "defaultZoom")).intValue();
			if (z >= 2) return z;
		} catch (Throwable ignored) {
		}
		android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
		int w = Math.min(dm.widthPixels, dm.heightPixels), h = Math.max(dm.widthPixels, dm.heightPixels);
		int max = Math.max(2, (int) Math.min(w / 135f, h / 225f));
		return Math.max(2, Math.min(max, (int) Math.ceil(dm.density * 2.5f)));
	}

	private static Bitmap load(Activity a, String path) {
		BitmapFactory.Options o = new BitmapFactory.Options();
		o.inScaled = false;
		try (InputStream in = a.getAssets().open(path)) {
			return BitmapFactory.decodeStream(in, null, o);
		} catch (Exception e) {
			return null;
		}
	}

	// ---- text ----

	/** Game text: the pixel font at a game size (6 small, 7 normal, 9 titles), crisp. */
	public void style(TextView t, int size, int color) {
		style(t, size, color, s);
	}

	public void style(TextView t, int size, int color, int scale) {
		t.setTypeface(font);
		t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * scale * 1.15f);
		t.setTextColor(color);
		t.getPaint().setAntiAlias(false);
		t.setIncludeFontPadding(false);
		t.setLineSpacing(scale, 1f);
	}

	// ---- chrome (Chrome.Type in the game) ----

	public Drawable window()        { return nine(chrome, 0, 0, 20, 20, 6, 6, 6, 6); }
	public Drawable toast()         { return nine(chrome, 20, 9, 9, 9, 4, 4, 4, 4); } //TOAST_TR
	public Drawable redButton()     { return nine(chrome, 38, 0, 6, 6, 2, 2, 2, 2); }
	public Drawable redButton(int scale) { return chrome == null ? redButton() : new NinePatch(chrome, 38, 0, 6, 6, 2, 2, 2, 2, scale); }
	public Drawable greyButton()    { return nine(chrome, 38, 6, 6, 6, 2, 2, 2, 2); }
	public Drawable tabSelected()   { return nine(chrome, 65, 22, 8, 13, 3, 7, 3, 5); }
	public Drawable tabUnselected() { return nine(chrome, 75, 22, 8, 13, 3, 7, 3, 5); }

	public Drawable checked()   { return region(icons, 64, 32, 12, 12); }
	public Drawable unchecked() { return region(icons, 48, 32, 12, 12); }

	private Drawable nine(Bitmap b, int x, int y, int w, int h, int l, int t, int r, int bm) {
		if (b == null) return new android.graphics.drawable.ColorDrawable(0xFF2A2A2A);
		return new NinePatch(b, x, y, w, h, l, t, r, bm, s);
	}

	private Drawable region(Bitmap b, int x, int y, int w, int h) {
		if (b == null) return new android.graphics.drawable.ColorDrawable(0);
		Bitmap cut = Bitmap.createBitmap(b, x, y, w, h);
		BitmapDrawable d = new BitmapDrawable(null, Bitmap.createScaledBitmap(cut, w * s, h * s, false));
		d.setFilterBitmap(false);
		return d;
	}

	/** An item's sprite, cut from the sheet and scaled up. Null if it has none. */
	public Bitmap sprite(GameApi.Entry e) {
		if (items == null || e.image < 0) return null;
		Bitmap cached = sprites.get(e.image);
		if (cached != null) return cached;
		int x, y, w, h;
		if (e.right > e.left && e.bottom > e.top) {
			x = Math.round(e.left * items.getWidth());
			y = Math.round(e.top * items.getHeight());
			w = Math.round((e.right - e.left) * items.getWidth());
			h = Math.round((e.bottom - e.top) * items.getHeight());
		} else {
			x = (e.image % 16) * 16; //ItemSpriteSheet: 16 sprites of 16x16 per row
			y = (e.image / 16) * 16;
			w = h = 16;
		}
		if (w <= 0 || h <= 0 || x + w > items.getWidth() || y + h > items.getHeight()) return null;
		Bitmap out = Bitmap.createScaledBitmap(Bitmap.createBitmap(items, x, y, w, h), w * s, h * s, false);
		sprites.put(e.image, out);
		return out;
	}

	/** A nine-patch from a region of a sheet: corners kept, edges and middle stretched, by whole pixels. */
	static final class NinePatch extends Drawable {
		private final Bitmap b;
		private final int x, y, w, h, l, t, r, bm, s;
		private final Paint paint = new Paint();
		private final Rect src = new Rect(), dst = new Rect();

		NinePatch(Bitmap b, int x, int y, int w, int h, int l, int t, int r, int bm, int s) {
			this.b = b; this.x = x; this.y = y; this.w = w; this.h = h;
			this.l = l; this.t = t; this.r = r; this.bm = bm; this.s = s;
			paint.setFilterBitmap(false);
			paint.setAntiAlias(false);
		}

		@Override
		public void draw(Canvas c) {
			Rect d = getBounds();
			int[] sx = {x, x + l, x + w - r, x + w};
			int[] sy = {y, y + t, y + h - bm, y + h};
			int[] dx = {d.left, d.left + l * s, d.right - r * s, d.right};
			int[] dy = {d.top, d.top + t * s, d.bottom - bm * s, d.bottom};
			for (int i = 0; i < 3; i++) {
				for (int j = 0; j < 3; j++) {
					if (sx[i + 1] <= sx[i] || sy[j + 1] <= sy[j] || dx[i + 1] <= dx[i] || dy[j + 1] <= dy[j]) continue;
					src.set(sx[i], sy[j], sx[i + 1], sy[j + 1]);
					dst.set(dx[i], dy[j], dx[i + 1], dy[j + 1]);
					c.drawBitmap(b, src, dst, paint);
				}
			}
		}

		@Override
		public boolean getPadding(Rect padding) {
			padding.set(l * s, t * s, r * s, bm * s);
			return true;
		}

		@Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
		@Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
		@Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
	}
}
