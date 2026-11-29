# StyleMe — your closet, on you

![StyleMe screens](docs/preview.png)

Take **one photo of yourself in each top** and **one in each pair of bottoms**.
StyleMe splices them at the waist, so you can see every top × bottom combination
on your own body without trying anything on. A rule-based stylist picks looks for
any occasion, and store screenshots can be tried on before you buy.

StyleMe is a **native Android app** (Kotlin + Jetpack Compose, no web view). The
original web version is kept in `www/` as an offline PWA.

## Screens

| Screen | What it does |
| --- | --- |
| **Explore** (compass) | Script wordmark, search, wishlist and menu. Underline tabs (All / Tops / Bottoms / Wishlist), "Sort and filter", and a two-column store-style grid of garment cut-outs. |
| **Stylist** (sparkles) | "Dress for any *moment*". Describe the occasion ("style me for a job interview") or pick from a fan of occasion cards (Casual, Work, Night Out, Weekend, Vacation, School, Gym, Church). Each card already shows the stylist's pick, on you. |
| **Your Look** | The outfit on your body. Swipe the top or bottom half of the photo to swap pieces, open the "Wearing" card to step through each piece, **Try another look** for the next suggestion, heart to save, download to Photos or share. The second page is a flat lay of both pieces. |
| **Saved** (heart) | Saved looks with occasion filter chips. Long-press to delete. |
| **Camera** button | Guided camera (body outline, ghost of your last photo, 10s/3s timer, front/back), gallery upload, or **try on a store piece**. Then drag the waist line, and save. Colour and cut-out are detected on-device. |
| **Item** | Product shot / on-you photo, colour, "Pairs with" previews and **Try it on**. Wishlist pieces get "I bought it". |
| **Try it on** | Pick a store screenshot (or **Share → StyleMe** from Instagram, Pinterest or any shop). The backdrop is removed; drag, pinch and twist it onto your body, then save it to your wishlist or closet. |
| **Menu** | Your try-on body photo, stats, shooting tips, demo closet, erase everything. |

Everything stays on the phone: no account, no server, no upload.

## Install / build

**Install:** copy the APK to your phone and open it (allow "install unknown apps" for your file
manager or browser). Every push builds a fresh APK in GitHub Actions
(**Actions → Android APK → artifact `StyleMe-debug-apk`**), plus PNG previews of every screen
(artifact `StyleMe-screens`).

**Build it yourself** (JDK 17+ and the Android SDK, e.g. Android Studio):

```bash
cd android
./gradlew assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # renders every screen to app/build/shots/*.png (no emulator needed)
```

Or open `android/` in Android Studio and press Run. Android 8.0+ (API 26).

**Play Store release:** create a keystore and `android/keystore.properties` (both git-ignored) with
`storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then `./gradlew assembleRelease bundleRelease`.

**Web / PWA:** `npm run serve` → http://localhost:8000.

## Taking good photos

The mixing only looks real if every photo is shot the same way:

- One person, **head to shoes** in the frame
- The **same pose, distance and camera height** each time (the ghost overlay and self-timer help)
- A **plain background** and even light
- One photo per top and one photo per pair of bottoms

> The demo closet (loaded on first launch) is built from studio-mannequin photos by
> `node scripts/build-demo.cjs <photo-dir>`, which writes the photo, person mask and cut-outs into
> `www/demo/` (the Android build copies them into its assets). The demo photos are store images:
> replace them with photos you own before a Play Store release.

## How the mixing works

1. **Segmentation (once per photo, on-device):** when you save an item, the bundled MediaPipe
   multiclass segmenter (`selfie_multiclass_256x256.tflite`) separates the person, and specifically
   the *clothes*, from the background.
2. **Product shot:** the clothes mask makes a garment-only cut-out for cards and the item page.
3. **Mixing** (`Imaging.compose`):
   - Auto-align: the top photo is scaled so head→waist length matches the bottom photo, and the torso is centred over the hips.
   - Exposure match: brightness is evened out between the two photos.
   - Both halves go on one clean studio backdrop, with a floor shadow, joined at the marked waist.
4. If the model can't run, it falls back to colour-based backdrop detection.

## Code map

```
android/app/src/main/java/app/styleme/closet/
  MainActivity.kt          entry, camera-button sheet, Share → StyleMe
  data/Store.kt            items, saved looks, photos on disk, demo closet
  data/Stylist.kt          occasion → ranked outfits from your closet
  imaging/Imaging.kt       normalise / compose / cut-outs / colour names
  imaging/Segmenter.kt     MediaPipe person + clothes masks
  ui/                      Compose screens, theme (Inter + Allison script), icons
android/app/src/test/      Robolectric + Roborazzi screen renders
www/                       web/PWA version, shared model + demo closet
scripts/build-demo.cjs     builds the demo closet from photos
```

## Next steps

- AI garment transfer (a virtual try-on model) for store pieces, in place of drag-and-drop
- Automatic waist detection (MediaPipe Pose), so you don't have to drag the waist line by hand
- A third zone for shoes / outerwear layers
- Cloud sync and sharing looks with friends
- An iOS version
