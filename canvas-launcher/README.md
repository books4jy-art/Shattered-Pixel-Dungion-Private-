# SPD God Mode

A mod menu for Android's **Shattered Pixel Dungeon** that runs **inside the official app**, in the
style of the Canvas mod loader for Sky.

![The mod menu over the game: the Items and Cheats tabs](docs/preview.png)

*Preview of the menu on a 1080×2340 phone, made with the game's own art at the same sizes the app
uses, drawn over a screenshot of the game. The menu is drawn at about 60% of the game's own pixel
scale, so it leaves most of the screen to the game.*

There are two ways to get it: a ready-made copy of the game with the menu built in (no root), or
SPD God Mode as an **Xposed module**: with **LSPosed** (rooted phones) or **LSPatch** (no root) it
loads into the official Shattered Pixel Dungeon app itself and draws a MOD button over the game. It
works on your real game and your real saves, and the menu is drawn with the game's own interface
art: its window frame, red buttons, tabs, checkboxes, pixel font and item sprites, at the game's own
pixel scale.

Without LSPosed or LSPatch, the same APK also works on its own like Canvas: opening it goes
straight into the installed game, running inside SPD God Mode (with separate saves).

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

### No root: the game with the menu built in (easiest)

[apk/Shattered-Pixel-Dungeon-4.0.2-God-Mode.apk](https://github.com/books4jy-art/SPD-God-Mode/blob/main/apk/Shattered-Pixel-Dungeon-4.0.2-God-Mode.apk)
is Shattered Pixel Dungeon 4.0.2 built from the official source, unchanged except for the MOD menu
on top. It installs as "Shattered Pixel Dungeon", in place of the official app.

1. Uninstall the official Shattered Pixel Dungeon. **This deletes its saves on the phone:** Android
   won't install a differently signed copy over it, and without root its saves can't be copied out.
2. Install `Shattered-Pixel-Dungeon-4.0.2-God-Mode.apk` (allow installs from unknown sources when
   Android asks) and open it: the MOD button is on top of the game.

Its update checks are turned off, since the official updates can't install over it. The source
changes are in [builtin/god-mode-builtin.patch](builtin/god-mode-builtin.patch), made against
Shattered Pixel Dungeon v4.0.2.

### Keeping the official app: SPD God Mode module

The module APK is [apk/SPD-God-Mode-1.5.apk](https://github.com/books4jy-art/SPD-God-Mode/blob/main/apk/SPD-God-Mode-1.5.apk). Installing it on its own
does **not** change the official app: Android doesn't let one app load into another, so it needs
LSPosed or LSPatch to get inside the game. You also need Shattered Pixel Dungeon installed (Play
Store, or https://github.com/00-evan/shattered-pixel-dungeon/releases) and Android 11 or newer for
launcher mode.

#### Rooted phone: LSPosed

1. Install the SPD God Mode APK.
2. In **LSPosed**, open Modules, turn on **SPD God Mode**, and tick **Shattered Pixel Dungeon** in
   its scope (it is suggested already).
3. Force-stop Shattered Pixel Dungeon (or restart the phone), then open the game as usual.

The official app is not changed, and the menu works on its normal saves.

#### No root: LSPatch

1. Install **LSPatch** and the SPD God Mode APK.
2. In LSPatch, patch the Shattered Pixel Dungeon app and include SPD God Mode as a module
   (in "integrated" mode the module is built into the patched app).
3. Uninstall the original Shattered Pixel Dungeon, then install the patched one LSPatch made.

Because the patched app is signed differently, the original has to be uninstalled first, and that
deletes the original's saves on the phone.

#### Without either: launcher mode (like Canvas)

Open **SPD God Mode**: it goes straight into your installed Shattered Pixel Dungeon, running inside
SPD God Mode with the MOD button on top, and every hero unlocked from the start. This is how
Canvas runs Sky. Saves and unlocks made this way are separate from the official app's (whose own
progress is never touched) (Sky keeps its progress online, so Canvas doesn't have that
problem; Shattered Pixel Dungeon keeps its saves on the phone).

To choose a different game or read the setup notes, long-press the SPD God Mode icon and pick
**Settings**. That screen also opens by itself if the game can't start, with what went wrong.

## Things to know

- The menu only changes the game while your hero is waiting for you to act, like the game's own
  buttons do. If you tap something mid-turn, it happens a moment later.
- If the game ever crashes in launcher mode, SPD God Mode shows what went wrong the next time you
  open it. A screenshot of that screen helps fix it.

- The menu finds the game's classes by name. It is written for v4.0.2 and should keep working with
  later versions unless they rename things; a menu button that stops working shows a message
  instead of crashing the game.
- It also works with the "Shattered PD Custom" APK.

## How it works

- As a module, `xposed/ModEntry` is loaded into the game's own process by LSPosed or LSPatch. It
  hooks the game's `AndroidLauncher.onCreate` and attaches `ModMenu` to the game's activity.
- `ModMenu` is plain Android views over the game's surface, styled by `PixelArt` with the game's
  own art. `GameApi` does each action by reflection, on the game's render thread, between frames.
- In launcher mode, `GameLoader` loads the installed game's APK(s) in a class loader of its own,
  `CanvasComponentFactory` creates the game's own activity in place of `GameActivity`, and
  `CanvasApp` gives it the game's assets (through Android 11's `ResourcesLoader`) before attaching
  the same menu.

## Building

```sh
./gradlew assembleRelease
```

Release signing reads the keystore from the `SPD_KEYSTORE` and `SPD_KEYSTORE_PASS` environment
variables (key alias `spdcustom`). Needs JDK 17+ and the Android SDK (platform 36). The Xposed API (`de.robv.android.xposed:api:82`)
is only used for compiling, from https://api.xposed.info/.
