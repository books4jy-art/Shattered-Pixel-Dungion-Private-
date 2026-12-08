package com.spdcanvas;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Placeholder for the game. Normally CanvasComponentFactory creates the game's activity in its
 * place, so this only runs if the game could not be loaded: it sends the player back to the
 * launcher, which shows what went wrong.
 */
public class GameActivity extends Activity {

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		startActivity(new Intent(this, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
		finish();
	}
}
