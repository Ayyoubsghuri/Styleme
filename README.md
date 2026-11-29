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

```bash
python3 -m http.server 8000
# open http://localhost:8000 — tap "Load demo closet" to try it instantly
```

On a phone, open the HTTPS URL and use **Add to Home Screen**. It's a PWA and works offline.

## How the splice works

Every photo is cover-cropped to the same 768×1024 frame (`js/imaging.js → normalise`).
Each item stores a `waist` ratio. In `compose()` the bottom photo is the base. The top photo
is shifted so its waist lands on the bottom photo's waist, then faded out across a soft
seam. Results depend on taking photos from the same spot, in the same pose. The camera
outline, the ghost overlay and the per-fit alignment sliders help with that.

## Code map

```
index.html            app shell
styles.css            design system (dark, mono display type, glass pills)
js/app.js             router + all screens
js/imaging.js         normalise / compose / cutout / colour detection
js/db.js              IndexedDB wrapper
js/demo.js            procedural demo closet + demo product
js/icons.js           line icons
sw.js, manifest       offline PWA
```

## Next steps

- AI garment transfer (e.g. a virtual try-on model) for store items, in place of the manual drag-and-drop
- Automatic waist and pose detection (MediaPipe Pose) to auto-align photos
- A third zone for shoes / outerwear layers
- Cloud sync and sharing fits with friends
- A native wrapper (Capacitor) for the App Store and Play Store
