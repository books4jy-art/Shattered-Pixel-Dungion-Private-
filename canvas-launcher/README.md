# SPD Canvas

A launcher for Android that runs the **original, unmodified Shattered Pixel Dungeon app** with a mod
menu drawn on top, in the style of the Canvas mod loader for Sky.

It reads the installed game (from the Play Store or the GitHub releases) and runs it inside its own
window: the game's code, native libraries and assets all come from the installed app, which is never
changed. The launcher then draws a floating **MOD** button over the game.

## The mod menu

Tap the yellow **MOD** button in the game (drag it to move it):

- **Items:** search any item the game can generate (weapons, armor, wands, rings, artifacts,
  potions and scrolls including exotic ones, seeds, stones, trinkets, bags and more), pick an upgrade
  level and an amount, tap to add it to your backpack.
- **Cheats:** god mode (no damage, full health), heal, level up, +1 strength, fill hunger,
  identify everything you carry, +1000 gold, +100 alchemy energy.
- **Map:** reveal the whole floor (with secret doors), reveal hidden traps, go down or up a floor.
- **Info:** a corner box with your floor, health and gold, hidden traps left, and the health of
  every enemy in sight.

## Things to know

- Needs Android 11 or newer, and Shattered Pixel Dungeon installed.
- Saves made in SPD Canvas are separate from the original app's saves. Android keeps each app's
  files private, so the launcher can't open the original app's saves without root.
- The menu finds the game's classes by name. It is written for v4.0.2 and should keep working with
  later versions unless they rename things; a menu button that stops working shows a message
  instead of crashing the game.
- It can also run the "Shattered PD Custom" APK from this repository, if that is installed.

## How it works

- `GameLoader` loads the installed game's APK(s) in a class loader of its own, with the game's native
  libraries on its library path.
- `CanvasComponentFactory` creates the game's own `AndroidLauncher` activity when the launcher starts
  its `GameActivity`, so the game runs exactly as it would on its own.
- `CanvasApp` gives that activity the game's assets (through Android 11's `ResourcesLoader`), sets
  the real game version, and attaches `ModMenu`.
- `ModMenu` is plain Android views over the game's surface. `GameApi` does each action by reflection,
  on the game's render thread, between frames.

## Building

```sh
../gradlew -p canvas-launcher assembleRelease
```

Signing uses the same `SPD_KEYSTORE` and `SPD_KEYSTORE_PASS` environment variables as the custom APK
(see `docs/android-apk.md`). Needs JDK 17+ and the Android SDK (platform 36).
