# Custom Android APK

An Android build of the original Shattered Pixel Dungeon v4.0.2 with only the gameplay changes from
this repository, and none of the web (browser) changes:

- every hero is unlocked from the start
- every hero starts with an identified +4 ring of wealth, a fully charged +9 skeleton key,
  10 scrolls of identify, 10 scrolls of magic mapping and an identified wand of prismatic light
  (+2 for the mage)

It installs as a separate app, "Shattered PD Custom" (`com.shatteredpixel.shatteredpixeldungeon.custom`),
next to the official game if that is installed. Update checks and the news feed are turned off,
since they would point at the official game.

## Building

`android-custom.patch` holds every change, made against the upstream import commit (`2951c87`):

```sh
git worktree add ../spd-apk 2951c87
cd ../spd-apk
git apply ../Shattered-Pixel-Dungion-Private-/docs/android-custom.patch
echo "sdk.dir=$ANDROID_HOME" > local.properties
SPD_KEYSTORE=/path/to/spd-custom.keystore SPD_KEYSTORE_PASS=... ./gradlew :android:assembleRelease
```

The APK is written to `android/build/outputs/apk/release/android-release.apk`. Needs JDK 17+ and
the Android SDK (platform 36, build tools 36).

Sign every new version with the same keystore, so it installs as an update over the previous one
and keeps its saves. A build signed with a different key can only be installed after uninstalling
the old one, which deletes its saves. The keystore is not kept in this repository.
