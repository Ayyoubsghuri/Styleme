# StyleMe — your closet, on you

![StyleMe screens](docs/preview.png)

StyleMe is a **store first**: browse real products from Zara, Nike, Ralph Lauren, H&M, Uniqlo
and more, pick a piece, and StyleMe tells you what goes with it — "this tee → these pants, these
shoes, this jacket" — from the stores *and* from your own closet. Only at the end does AI dress you
in the look, on your own computer's GPU.

1. **Shop** — real products with clean photos, prices and buy links ([Channel3](https://channel3.ai) catalog API).
2. **Match** — pick a top and see the bottoms, shoes and jackets that suit it, ranked by colour harmony and style.
3. **Build the look** — slot by slot, with a style check, the total and **Shop the look**.
4. **Dress me with AI** (last) — [StyleMe Studio](desktop/README.md), a desktop app running
   [OpenTryOn](https://github.com/tryonlabs/opentryon)'s open try-on models (FASHN VTON 1.5 by default)
   on your PC, puts the look on your own photo.

Your own clothes still work the original way: one photo of you in each top and each pair of bottoms,
spliced at the waist so you can mix everything you own.

StyleMe is a **native Android app** (Kotlin + Jetpack Compose). `desktop/` is the AI try-on studio,
`www/` the older web version.

## Screens

| Screen | What it does |
| --- | --- |
| **Shop** (bag) | Search, Men / Women, categories, **Shop by store** (Zara, H&M, Nike, Ralph Lauren, Uniqlo, adidas, Mango, Levi's, Carhartt WIP…) and a product grid with prices and hearts. |
| **Product** | Photos, brand, price (sale prices shown), store, colour and fit details, **Add to look**, **Buy**, and **Pairs well with**: rows of matching bottoms / shoes / jackets with a match score and the reason ("Neutral base", "Same vibe: streetwear"), including pieces you already own. |
| **Your Look** (bag icon) | A flat-lay of the look, one row per slot (jacket, top, bottom, shoes) with swap and remove, a **Style & fit** check, the total, **Shop the look**, **Save**, and finally **Dress me with AI**. |
| **Dress me** | Sends your try-on body photo and the garments to StyleMe Studio on your PC and shows you wearing the look. Save it to your looks. |
| **Closet** (hanger) | Your own clothes, shot with the guided camera, as product cut-outs. |
| **Stylist** (sparkles) | "Dress for any *moment*": describe an occasion or pick one, and get a look from your closet. |
| **Saved** (heart) | Store looks (with their AI photo) and closet looks, filtered by occasion. |
| **Menu** | Channel3 API key, StyleMe Studio address + connection test, your try-on body, demo closet, erase. |

### Setting it up

- **Store:** create a free developer account at [channel3.ai](https://channel3.ai) (1,000 searches a month,
  then $0.007 each), copy the API key, and paste it in the app (Shop tab or Menu). It stays on the phone.
- **AI try-on:** install StyleMe Studio on a PC with an NVIDIA GPU — see [desktop/README.md](desktop/README.md) —
  and enter the address it shows in **Menu → StyleMe Studio address**.

## Install / build

**Install:** copy the APK to your phone and open it (allow "install unknown apps" for your file
manager or browser). Every push builds a fresh APK in GitHub Actions
(**Actions → Android APK → artifact `StyleMe-debug-apk`**), plus PNG previews of every screen
(artifact `StyleMe-screens`).

**Build it yourself** (JDK 17+ and the Android SDK, e.g. Android Studio):

```bash
cd android
./gradlew assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # renders every screen to app/build/shots/ (no emulator needed)
# with live store data:   CHANNEL3_API_KEY=... ./gradlew testDebugUnitTest
# phone→studio check:      STYLEME_STUDIO=127.0.0.1:8765 ./gradlew testDebugUnitTest   (studio running)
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
  shop/Catalog.kt          Channel3 product search + detail, cached
  shop/Matcher.kt          what goes with what: colour harmony, style, pattern rules
  shop/ShopState.kt        the look being built, hearts, saved store looks
  shop/Studio.kt           client for the desktop AI try-on studio
  imaging/Imaging.kt       normalise / compose / cut-outs / colour names
  imaging/Segmenter.kt     MediaPipe person + clothes masks
  ui/                      Compose screens, theme (Inter + Allison script), icons
android/app/src/test/      Robolectric + Roborazzi screen renders, studio round trip
desktop/                   StyleMe Studio: AI try-on on your GPU (OpenTryOn, FastAPI)
www/                       web/PWA version, shared model + demo closet
scripts/build-demo.cjs     builds the demo closet from photos
```

## Next steps

- Learned outfit compatibility (a model trained on outfits, e.g. Polyvore) on top of the colour/style rules
- Size advice from body measurements
- Automatic waist detection (MediaPipe Pose), so you don't have to drag the waist line by hand
- A third zone for shoes / outerwear layers
- Cloud sync and sharing looks with friends
- An iOS version
