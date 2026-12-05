# Glimpse

A personal fork of [Zero](https://github.com/vandamd/zero) by Vandam Dinh (MIT license, kept as-is), tuned for the Light Phone III with Moment M-Series lenses. Installs next to the original Zero as **Glimpse** (`com.vandam.zero.lens`) and saves into the same `Pictures/Zero` folder.

## What's new

**Lens profiles**
- Native, Tele 58mm, Anamorphic Blue, Anamorphic Gold, Wide 18mm, Fisheye 14mm, Macro 10x
- Swipe across the viewfinder to change lens, or tap the lens name in the right-hand panel. The name flashes big in the middle, with a haptic tick.
- Fixed-focus profiles turn autofocus off and park the lens at the profile's distance: no hunting, no clicking. A `?` after the name means the lens isn't calibrated yet (it starts at Zero's old HF distance, 2.2m).
- Native and Macro keep autofocus by default.
- Flash is blocked on lens profiles (the mount covers the LED).

**Calibration** (deliberately tucked away: hold the READY status word for 2 seconds)
- The viewfinder zooms 3x and a focus slider appears. Drag until the subject is sharpest. The distance shows in the status spot.
- **SAVE** stores it to that lens. **AF** switches that lens back to autofocus. **EXIT** cancels.

**Metadata**
- JPEGs get EXIF `LensMake` / `LensModel` (e.g. `Moment` / `Anamorphic 1.33x Blue Flare`), which Immich shows in the info panel.
- File names get a lens tag: `ZERO_20261201_120000_TELE58.jpg`.
- DNGs can't take lens tags after the fact, so the lens goes in the DNG description plus the file name.
- **CPL** toggle in the right panel adds ` + PolarPro CPL` to the lens tag and `_CPL` to the file name.

**Color looks** (tap the RGB/BW button to cycle, global across lenses)
- **RGB**: Zero's minimal-processing color.
- **BW**: Zero's original grayscale.
- **SEPIA**: warm-toned black and white. Free speed-wise: it's done on the raw luma/chroma data.
- **IRID**: a soft pearly, oil-on-water shimmer. Applied on save (status reads DEVELOPING). The viewfinder shows it live on Android 13+.
- RAW always saves untouched.

**Anamorphic**
- The viewfinder shows the desqueezed picture with letterbox bars.
- JPEGs are desqueezed on save (4000x3000 becomes 4000x2256, about 16:9; height is shrunk, nothing is upscaled). Status reads **DEVELOPING** while it works.
- RAW stays squeezed (tagged).

**Fixes**
- Sideways photos: Zero reset its rotation to portrait every time it opened, so quick shots or flat-held shots saved portrait. It now starts from the last known angle (landscape by default), keeps it when the phone is flat, and HF uses the angle at the moment you press the shutter.
- Dead shutter after resume: an old camera session could reopen the camera and steal it from the new one. The camera now reopens itself after errors, waits out the lock-screen resume bounce, and the status shows **WAIT** instead of **READY** until it can actually shoot. Pressing the shutter while not ready says **NOT READY** and kicks a reopen. A stuck capture resets itself after 6 seconds.

All of Zero's existing controls work as before (long-press RGB/BW for OIS, long-press flash for viewfinder off, long-press grid for preview, long-press mode for red text, volume down to hide the UI).

## Build

Lives on the `glimpse` branch of github.com/Git-Slug/zero. Every push to that branch builds an APK on GitHub and publishes it as a release named `glimpse-<number>`.

**Install and update with Obtainium (on the Light Phone):** add `https://github.com/Git-Slug/zero` as a GitHub source. Each new build shows up as an update.

**Signing:** builds use the dev key in `signing/` so every build installs over the last one and calibrations survive. Swap it for a private key before any public release (that will need one reinstall).

**Build on the iMac instead (optional):** same key, so it's interchangeable.
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug
```

Red text mode needs its permission granted for the new app id (Luma can handle the gray filter instead):
```bash
adb shell pm grant com.vandam.zero.lens android.permission.WRITE_SECURE_SETTINGS
```

## Maybe someday

Noodling, not committed. Build v1 for personal use first; the profile list is already stored as editable data, so opening it up later costs the same.

- **Profile editor:** reorder, add, duplicate, hide, delete; edit name, short label, file tag, lens make/model, squeeze, flash, focus mode
- **Import/export profiles** as a small file (lens names and squeeze carry over; focus needs recalibrating per phone/mount)
- **Public release:** own app id, signed release builds, GitHub releases for Obtainium, credit Zero (MIT)
- **Send the two bug fixes upstream to Zero** (sideways photos, dead shutter), separate from the lens features
- **Video mode** (per profile, fixed focus; fisheye first)
- **Front (selfie) camera:** first check whether Open Camera's switch-camera button works on the LP3
- **Camera-to-print flow** (Immich keeps backing up as normal). Shooting stays fast with no popups; printing is its own mode.
  - **Glimpse shoots** with a DEVELOP button. All the fun stuff lives in Glimpse (code we control): the develop mode below, the print countdown, the date stamp.
  - **DEVELOP mode:** the day's photos as a stack of crooked cards on true AMOLED black, cropped to the 2x3 sticker shape. To consider: a thin border that isn't pure black (dark gray hairline) so dark shots don't vanish into the background.
    - Flick away = skip (no spin). Nothing is ever deleted; every shot is saved and backed up as normal.
    - Tap = the card straightens up into "about to print" mode. The 2x3 crop is automatic; no editing beyond the walkthrough steps below.
    - **"Set your studio" opening screen:** arrows point to the physical buttons in landscape and say what each does here (volume up = back, volume down = skip, half-press = yes, wheel = screen brightness now, dial on the dial steps). Reminds you to set your brightness for editing, plus a rotating tip to get into the zone. Wheel is screen brightness on this screen; half-press to start. Needs exact button positions on the LP3 for the arrows.
    - **Screen brightness is never touched by Glimpse** (Zero doesn't either). The wheel stays screen brightness on every step except the dial steps (straighten, look, date stamp), which label it plainly, e.g. "WHEEL: STRAIGHTEN", so nobody mistakes it for photo brightness. Red text mode carries into DEVELOP for night editing.
    - **Light Phone-style walkthrough** (text only, all black), one question per screen, e.g. PRINT THIS ONE? > STRAIGHTEN > LOOK > DATE STAMP > SAVE A COPY OR JUST PRINT? > PRINTING. The save step gives the choice to keep a styled copy (extra storage) or just print.
    - **Physical buttons, only inside DEVELOP** (camera mode keeps Zero's mapping):
      - Half-press shutter (focus) = yes / next step
      - Volume down = no / skip
      - Volume up = back one step
      - Wheel = the dial on steps that pick a value (straighten, look, date stamp style); screen brightness on every other step. Needs testing: unknown whether LightOS passes wheel turns to apps (check with Key Mapper's trigger recorder; also exclude Glimpse from the Key Mapper wheel-tap = back rule)
      - Full shutter press = back to shooting
      - Home: untouched
    - **Last step is configurable ("Send to")**, picked once in settings from Glimpse's own text list (never the stock Android share sheet; after choosing, photos go straight to that app): the stripped Liene app (Ricky's default), Immich (it already accepts shared photos), a gallery app, any app that takes images, or ask every time. Optionally keep the original and the final copy side by side.
    - **Mini key mapper in settings:** let people remap which button does yes / no / back / dial inside DEVELOP (for a public release).
    - Print countdown: prints left in the pack (paper/ribbon). If the printer can't report it, Glimpse counts and you reset it when loading a new pack.
  - **The modded Liene app stays thin:** it only accepts the photo from Glimpse, shows its printing animation (keep that), and prints. If the Bluetooth protocol ever gets cracked, Glimpse prints directly and Liene drops out.
- **Use Light's own SDK components** (LightOS SDK: open source, Jetpack Compose UI library, emulator) so Glimpse's screens look native, and a possible future Tool Library submission (tools must be open source).
- **Field notes (hidden feature):** per-lens tips from the Lenses doc, shown full screen in the Light style. Long-press the lens name (freed up now that calibration moved to the 2-second hold on READY).
- **Optional date stamp:** retro orange corner date, like an old film camera
- **Print to the Liene Pearl N200 Pro** (2x3 sticker printer, Bluetooth only; Android's built-in printing can't see it, and the Liene app doesn't accept shared photos):
  - *Direct print button in Glimpse:* record the Bluetooth traffic on the Pixel 6 Pro while the Liene app prints, plus read the Liene app's code, then print from Glimpse with no Liene app. Big, not guaranteed.
  - *Stripped Liene app:* mod Liene Photo down to a black theme and just pick photo, then print (same idea as the Lithium/Cardzilla builds). More likely to work soon.
    - Cut: AI styles, borders/frames, stickers, and the rest of the cheesy stuff
    - Keep: the date/photo info; which edits stay is still to decide (at home, at the computer)
    - Landscape, AMOLED black, options compact enough to fit the LP3's near-square screen
