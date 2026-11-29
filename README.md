# StyleMe — your closet, on you

![StyleMe screens](docs/preview.png)

Take **one photo of yourself in each top** and **one in each pair of bottoms**.
StyleMe splices them at the waist, so you can see every top × bottom combination
on your own body without trying anything on.

## Features

| Screen | What it does |
| --- | --- |
| **Closet** | All your pieces, filtered by Tops / Bottoms and category. Shows how many fits are possible. |
| **Add** | A guided camera with a body outline, a 10s/3s self-timer, a "ghost" of your last photo for alignment, and a front/back camera switch. You can upload a photo instead. You then drag a line to mark your waist. The app auto-detects the colour; you pick the category. |
| **Studio** | The mixer. Swipe the top or bottom half of the photo (or tap the arrows or the thumbnails) to change pieces. Shuffle picks a random outfit. Adjust nudges the alignment. Save fit puts it into a folder. |
| **Fits** | Folders (School, Gym, Church, Going Out by default, plus any you create). You can log when you wear a fit, move it between folders, or reopen it in Studio. |
| **Shop** | Upload a screenshot of a store item. The app cuts out its background, and you drag, pinch and rotate it onto your photo. Save it to your **wishlist** (with store, price and a running total) or as **bought**. Either way it shows up in Studio, so you can mix it with clothes you already own before buying. |
| **Me** | Your base photo (used in Shop), stats, shooting tips, a demo closet, and erase-all. |

All photos stay on the device (IndexedDB). There are no accounts and no servers.

## Run it

It has no build step and no dependencies. Serve the folder over HTTP; the camera needs `localhost` or HTTPS:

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

## How the splice works

Every photo is cover-cropped to the same 768×1024 frame (`www/js/imaging.js → normalise`).
Each item stores a `waist` ratio. In `compose()` the bottom photo is the base. The top photo
is shifted so its waist lands on the bottom photo's waist, then faded out across a soft
seam. Results depend on taking photos from the same spot, in the same pose. The camera
outline, the ghost overlay and the per-fit alignment sliders help with that.

## Code map

```
www/index.html            app shell
www/styles.css            design system (dark, mono display type, glass pills)
www/js/app.js             router + all screens + Android back button
www/js/imaging.js         normalise / compose / cutout / colour detection
www/js/db.js              IndexedDB wrapper
www/js/demo.js            procedural demo closet + demo product
www/js/icons.js           line icons
www/fonts/                bundled fonts (offline)
www/sw.js, manifest       offline PWA (web only)
android/                  native Android project (Capacitor)
assets/                   icon + splash sources
scripts/                  font + icon generators
```

## Next steps

- AI garment transfer (e.g. a virtual try-on model) for store items, in place of the manual drag-and-drop
- Automatic waist and pose detection (MediaPipe Pose) to auto-align photos
- A third zone for shoes / outerwear layers
- Cloud sync and sharing fits with friends
- An iOS build (`npx cap add ios`, needs a Mac)
