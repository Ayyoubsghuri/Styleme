# StyleMe — your closet, on you

![StyleMe screens](docs/preview.png)

Take **one photo of yourself in each top** and **one in each pair of bottoms**.
StyleMe splices them at the waist, so you can see every top × bottom combination
on your own body without trying anything on.

## Features

| Screen | What it does |
| --- | --- |
| **Closet** | A hero of your latest fit, a "Saved fits" poster rail, a category rail and a product grid. Each piece shows as a clean garment cut-out. The closet is filtered by Tops / Bottoms. |
| **Add** | A guided camera with a body outline, a 10s/3s self-timer, a "ghost" of your last photo for alignment, and a front/back camera switch. You can upload a photo instead. You then drag a line to mark your waist. The app auto-detects the colour; you pick the category. |
| **Item** | A product shot and an "on you" photo, switched with dots, plus mini previews of what the piece pairs with. |
| **Studio** | The mixer. The glass Top / Bottom toggle picks which half the vertical thumbnail rail changes. You can also swipe the top or bottom half of the photo. Shuffle picks a random outfit. Adjust fine-tunes the alignment. Save fit puts it into a folder. |
| **Fits** | Folders (School, Gym, Church, Going Out by default, plus any you create). You can log when you wear a fit, move it between folders, or reopen it in Studio. |
| **Shop** | Upload a screenshot of a store item. The app cuts out its background, and you drag, pinch and rotate it onto your photo. Save it to your **wishlist** (with store, price and a running total) or as **bought**. Either way it shows up in Studio, so you can mix it with clothes you already own before buying. |
| **Me** | Your base photo (used in Shop), stats, shooting tips, a demo closet, and erase-all. |

All photos stay on the device (IndexedDB). There are no accounts and no servers.

## Run it

The web app in `www/` has no build step: fonts, the MediaPipe runtime and the model are all bundled, so it
works offline. The camera needs `localhost` or HTTPS.

### Android app

StyleMe ships as a native Android app (Capacitor 8, package `app.styleme.closet`, Android 7.0+).

**Install:** copy the APK to your phone and open it. You'll have to allow "install unknown apps" for
your file manager or browser. Every push also builds a fresh APK in GitHub Actions
(**Actions → Android APK → artifact `StyleMe-debug-apk`**).

**Build it yourself** (needs Node 22, JDK 21 and the Android SDK, i.e. Android Studio):

```bash
npm install
npm run apk            # syncs www/ into android/ and builds android/app/build/outputs/apk/debug/app-debug.apk
npx cap open android   # or open the project in Android Studio and press Run
```

**Play Store release:** create a keystore and an `android/keystore.properties` file (both are git-ignored)
containing `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Then run `npm run apk:release` to get a
signed APK and an AAB.

**App icon / splash:** edit `scripts/render-assets.cjs`, then run
`node scripts/render-assets.cjs && npx capacitor-assets generate --android`.

### Web / PWA

```bash
npm run serve          # http://localhost:8000 — tap "Load demo closet" to try it instantly
```

## Taking good photos

The mixing only looks real if every photo is shot the same way:

- One person, **head to shoes** in the frame
- The **same pose, distance and camera height** each time (the ghost overlay and self-timer help)
- A **plain background** and even light
- One photo per top and one photo per pair of bottoms

> The demo closet (loaded on first launch) is built from real studio-mannequin photos by
> `node scripts/build-demo.cjs <photo-dir>`. It writes the photo, person mask and cut-outs into `www/demo/`.
> The demo photos are store images: replace them with photos you own before a Play Store release.

## How the mixing works

1. **Segmentation (once per photo, on-device):** when you save an item, the bundled MediaPipe
   multiclass segmenter (`www/models/selfie_multiclass_256x256.tflite`) separates the person,
   and specifically the *clothes*, from the background. It runs offline; no photo leaves the phone.
2. **Product shot:** the clothes mask makes a garment-only cut-out, used for cards, rails and the item page.
3. **Mixing** (`www/js/imaging.js → compose`):
   - Auto-align: the top photo is scaled so head→waist length matches the bottom photo, and the torso is centred over the hips.
   - Exposure match: brightness is evened out between the two photos.
   - Both halves go on one clean studio backdrop, with a floor shadow, joined at the marked waist.
4. If the model can't run, it falls back to colour-based backdrop detection.
   The Studio sliders fine-tune any pair.

## Code map

```
www/index.html            app shell
www/styles.css            design system (dark, mono display type, glass pills)
www/js/app.js             router + all screens + Android back button
www/js/imaging.js         normalise / compose / cutout / colour detection
www/js/db.js              IndexedDB wrapper
www/demo/                 demo closet photos, masks and cut-outs (real mannequin)
www/js/icons.js           line icons
www/fonts/                bundled fonts (offline)
www/vendor/mediapipe/     MediaPipe tasks-vision runtime (wasm, offline)
www/models/               segmentation model
www/sw.js, manifest       offline PWA (web only)
android/                  native Android project (Capacitor)
assets/                   icon + splash sources
scripts/                  font, icon and demo-closet generators
```

## Next steps

- AI garment transfer (e.g. a virtual try-on model) for store items, in place of the manual drag-and-drop
- Automatic waist detection (MediaPipe Pose), so you don't have to drag the waist line by hand
- A third zone for shoes / outerwear layers
- Cloud sync and sharing fits with friends
- An iOS build (`npx cap add ios`, needs a Mac)
