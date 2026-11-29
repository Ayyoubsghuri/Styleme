# StyleMe Studio — AI try-on on your own computer

The StyleMe phone app builds the look: you pick a piece from a store, StyleMe suggests what
goes with it, and you finish with **Dress me with AI**. That last step runs here, on your
computer's graphics card, with an open-source try-on model from
[OpenTryOn](https://github.com/tryonlabs/opentryon). The phone sends your photo and the
garments over your home Wi-Fi; nothing goes to a cloud service.

![StyleMe Studio](../docs/studio.png)

## What you need

- A PC with an **NVIDIA GPU, about 8 GB VRAM or more** (RTX 3060 12 GB, 3070, 4060 Ti 16 GB…).
  Without one it falls back to CPU, which works but takes many minutes per look.
- Python 3.10+ and Git.
- The phone and the PC on the **same Wi-Fi**.

## Install

**Windows:** double-click `install.bat`, then `start-studio.bat`.

**Linux / macOS:**

```bash
./install.sh
.venv/bin/python studio.py
```

The first try-on downloads the model weights (~2 GB for FASHN VTON 1.5) into
`~/.cache/opentryon`.

## Connect the phone

When the studio starts it prints, and shows in its window, an address like `192.168.1.20:8765`.
In the StyleMe app: **Menu → StyleMe Studio address**, enter it, tap **Test**. Then build a look and tap
**Dress me with AI**. If the phone can't connect, allow Python through the firewall for private networks.

## Models

| `--engine` | Model | Notes |
| --- | --- | --- |
| `fashn` (default) | FASHN VTON 1.5 | Handles flat product photos (what the stores give you). Apache-2.0. |
| `catvton` | CatVTON | Under 8 GB VRAM. CC BY-NC-SA: personal use only. |
| `leffa` | Leffa | CVPR 2025. Check the weights' licence before any commercial use. |
| `mock` | none | Pastes the garments on. Tests the phone link without a GPU. |

```bash
python studio.py --engine catvton      # other model
python studio.py --preload             # load the model at start, not on the first request
python studio.py --no-window           # headless (server only)
```

Garments are applied one layer at a time — top, then bottom, then jacket — so a full look
takes a few model runs (about 20–60 seconds each on a mid-range GPU). Every result is saved
to the `StyleMe Studio` folder in your home directory and shown under **Recent looks**.

You can also use the studio on its own: drop your photo and garment images into the window
and press **Dress me**.

## API (what the phone calls)

- `GET /health` → `{ ok, model, engine, device, loaded, error }`
- `POST /tryon` (multipart) → JPEG
  - files: `person` (required), `top`, `bottom`, `outer` (at least one)
  - fields: `top_photo_type` / `bottom_photo_type` / `outer_photo_type` = `flat-lay` | `model`,
    `top_category` = `tops` | `one-pieces`, `steps` (default 30)
- `GET /results`, `GET /results/{name}`

## Licence note

OpenTryOn itself is CC BY-NC 4.0 (non-commercial), and so is CatVTON. That's fine for personal
use. Before selling StyleMe or the studio, switch to a commercially licensed model or a hosted API.
