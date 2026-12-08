# SPD God Mode

A launcher for Android that runs the **original, unmodified Shattered Pixel Dungeon app** with a mod
menu drawn on top, in the style of the Canvas mod loader for Sky.

![The mod menu over the game: the Items and Cheats tabs](docs/preview.png)

*Preview of the menu, made with the game's own art at the same sizes the app uses. It is drawn
over a screenshot of the game.*

It reads the installed game (from the Play Store or the GitHub releases) and runs it inside its own
window: the game's code, native libraries and assets all come from the installed app, which is never
changed. The menu is drawn with the game's own interface art: its window frame, red buttons, tabs,
checkboxes, pixel font and item sprites, at the game's own pixel scale.

## The mod menu

Tap the red **MOD** button in the game (drag it to move it):

- **Items:** every item the game can make, shown as its sprite in backpack-style slots, sorted by
  kind (trinkets, weapons, armor, thrown weapons, wands, rings, artifacts, food, potions, seeds,
  scrolls, stones, exotic potions and scrolls, bags and more). Pick an upgrade level and an amount,
  then tap a sprite to put that item in your backpack. Hold a sprite to see its name. There is a
  search box too.
- **Cheats:**
  - **No damage** (nothing can hurt you, shown as a golden glow) and **Infinite health** (health
    refills to full all the time) are separate toggles.
  - Type how many **levels**, **strength**, **gold** or **alchemy energy** to add, then tap Add.
  - Heal to full, fill hunger, identify everything you carry.
- **Map:** reveal the whole floor (with secret doors), reveal hidden traps, go down or up a floor.
- **Info:** a corner box with your floor, health and gold, hidden traps left, and the health of
  every enemy in sight.

## Install

1. Install Shattered Pixel Dungeon (Play Store, or the APK from
   https://github.com/00-evan/shattered-pixel-dungeon/releases).
2. Download and install the APK from https://github.com/books4jy-art/SPD-God-Mode (apk folder)
   (allow installs from unknown sources when Android asks).
3. Open **SPD God Mode**, pick the game and tap **Play**.

## Things to know

- Needs Android 11 or newer.
- Saves made in SPD God Mode are separate from the original app's saves. Android keeps each app's
  files private, so the launcher can't open the original app's saves without root.
- The menu finds the game's classes by name. It is written for v4.0.2 and should keep working with
  later versions unless they rename things; a menu button that stops working shows a message
  instead of crashing the game.
- It can also run the "Shattered PD Custom" APK, if that is installed.

## How it works

- `GameLoader` loads the installed game's APK(s) in a class loader of its own, with the game's native
  libraries on its library path.
- `CanvasComponentFactory` creates the game's own `AndroidLauncher` activity when the launcher starts
  its `GameActivity`, so the game runs exactly as it would on its own.
- `CanvasApp` gives that activity the game's assets (through Android 11's `ResourcesLoader`), sets
  the real game version, and attaches `ModMenu`.
- `ModMenu` is plain Android views over the game's surface, styled by `PixelArt` with the game's own
  art. `GameApi` does each action by reflection, on the game's render thread, between frames.

## Building

```sh
./gradlew assembleRelease
```

Release signing reads the keystore from the `SPD_KEYSTORE` and `SPD_KEYSTORE_PASS` environment
variables (key alias `spdcustom`). Needs JDK 17+ and the Android SDK (platform 36).
