"""
StyleMe Studio — the desktop half of StyleMe.

Runs an open-source virtual try-on model from OpenTryOn (https://github.com/tryonlabs/opentryon)
on your own NVIDIA GPU and lets the StyleMe phone app use it over Wi-Fi:

    phone (look + your photo)  --Wi-Fi-->  StyleMe Studio (GPU)  -->  you, wearing the look

Engines:
    fashn    FASHN VTON 1.5 (default). Works with flat product photos. Apache-2.0. ~2 GB weights.
    catvton  CatVTON (<8 GB VRAM). CC BY-NC-SA — personal use only.
    leffa    Leffa (CVPR 2025).
    mock     No AI: pastes the garments on. For testing the phone connection without a GPU.

Usage:
    python studio.py                 # serve on port 8765 and open the window
    python studio.py --engine catvton --port 8765 --no-window
"""
from __future__ import annotations

import argparse
import io
import os
import socket
import threading
import time
import webbrowser
from pathlib import Path
from typing import Optional

from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, HTMLResponse, JSONResponse, Response
from PIL import Image, ImageOps

HERE = Path(__file__).resolve().parent
RESULTS = Path(os.getenv("STYLEME_RESULTS", Path.home() / "StyleMe Studio")).expanduser()
RESULTS.mkdir(parents=True, exist_ok=True)


# ----------------------------------------------------------------------------- engines

class Engine:
    name = "engine"

    def device(self) -> str:
        try:
            import torch
            if torch.cuda.is_available():
                return torch.cuda.get_device_name(0)
            if getattr(torch.backends, "mps", None) and torch.backends.mps.is_available():
                return "Apple GPU (MPS)"
        except Exception:
            pass
        return "CPU"

    def dress(self, person: Image.Image, garment: Image.Image, category: str, photo_type: str, steps: int) -> Image.Image:
        raise NotImplementedError


class FashnEngine(Engine):
    """FASHN VTON 1.5 through OpenTryOn. category: tops | bottoms | one-pieces."""
    name = "FASHN VTON 1.5"

    def __init__(self):
        from tryon.models.fashn_vton import FashnVTONLocalAdapter  # opentryon
        self.adapter = FashnVTONLocalAdapter()

    def dress(self, person, garment, category, photo_type, steps):
        return self.adapter.generate_and_decode(
            person=person, garment=garment, category=category,
            garment_photo_type=photo_type, num_timesteps=steps, num_samples=1,
        )[0]


class _MaskedEngine(Engine):
    garment_types = {"tops": "upper_body", "bottoms": "lower_body", "one-pieces": "dresses"}

    def dress(self, person, garment, category, photo_type, steps):
        return self.adapter.generate_and_decode(
            person=person, garment=garment, garment_type=self.garment_types[category], num_inference_steps=steps,
        )[0]


class CatVTONEngine(_MaskedEngine):
    name = "CatVTON"

    def __init__(self):
        from tryon.models.catvton import CatVTONAdapter
        self.adapter = CatVTONAdapter()


class LeffaEngine(_MaskedEngine):
    name = "Leffa"

    def __init__(self):
        from tryon.models.leffa import LeffaAdapter
        self.adapter = LeffaAdapter()


class MockEngine(Engine):
    """No model: pastes the garment over the right part of the body. Lets you test the phone link."""
    name = "Mock (no AI)"

    def device(self):
        return "no GPU needed"

    def dress(self, person, garment, category, photo_type, steps):
        out = person.convert("RGBA")
        w, h = out.size
        g = garment.convert("RGBA")
        if photo_type == "flat-lay" and g.getextrema()[3][0] == 255:  # opaque product shot: drop the white backdrop
            px = g.load()
            for y in range(g.height):
                for x in range(g.width):
                    r, gg, b, a = px[x, y]
                    if r > 235 and gg > 235 and b > 235:
                        px[x, y] = (r, gg, b, 0)
        box = {"tops": (0.27, 0.17, 0.73, 0.5), "bottoms": (0.3, 0.45, 0.7, 0.93), "one-pieces": (0.27, 0.17, 0.73, 0.85)}[category]
        bw, bh = int((box[2] - box[0]) * w), int((box[3] - box[1]) * h)
        g = ImageOps.contain(g, (bw, bh))
        out.alpha_composite(g, (int(box[0] * w + (bw - g.width) / 2), int(box[1] * h + (bh - g.height) / 2)))
        time.sleep(0.4)
        return out.convert("RGB")


ENGINES = {"fashn": FashnEngine, "catvton": CatVTONEngine, "leffa": LeffaEngine, "mock": MockEngine}


# ----------------------------------------------------------------------------- server

app = FastAPI(title="StyleMe Studio")
app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_methods=["*"], allow_headers=["*"])

state = {"engine_id": "fashn", "engine": None, "error": None, "lock": threading.Lock()}


def engine() -> Engine:
    with state["lock"]:
        if state["engine"] is None:
            try:
                state["engine"] = ENGINES[state["engine_id"]]()
                state["error"] = None
            except ImportError as e:
                state["error"] = "OpenTryOn isn't installed"
                raise HTTPException(503, f"OpenTryOn / the {state['engine_id']} model isn't installed on this computer. "
                                         f"Run install.bat (Windows) or install.sh, or start with --engine mock to test. ({e})")
            except Exception as e:  # no GPU, out of memory, weights download failed…
                state["error"] = f"{type(e).__name__}: {e}"
                raise HTTPException(503, f"Couldn't start {state['engine_id']}: {e}")
        return state["engine"]


def _image(data: bytes) -> Image.Image:
    """Decode an upload; transparent cut-outs are put on white, like a product shot."""
    try:
        im = ImageOps.exif_transpose(Image.open(io.BytesIO(data)))
    except Exception:
        raise HTTPException(400, "One of the images couldn't be read")
    if im.mode in ("RGBA", "LA", "P"):
        im = im.convert("RGBA")
        bg = Image.new("RGBA", im.size, (255, 255, 255, 255))
        bg.alpha_composite(im)
        im = bg
    return im.convert("RGB")


@app.get("/health")
def health():
    e = ENGINES[state["engine_id"]]
    dev = (state["engine"] or e.__new__(e)).device()
    return {"ok": True, "model": e.name, "engine": state["engine_id"], "device": dev, "loaded": state["engine"] is not None, "error": state["error"]}


@app.post("/tryon")
async def tryon(
    person: UploadFile = File(...),
    top: Optional[UploadFile] = File(None),
    bottom: Optional[UploadFile] = File(None),
    outer: Optional[UploadFile] = File(None),
    top_photo_type: str = Form("flat-lay"),
    bottom_photo_type: str = Form("flat-lay"),
    outer_photo_type: str = Form("flat-lay"),
    top_category: str = Form("tops"),
    steps: int = Form(30),
):
    """Dress the person in up to three garments, one layer at a time: top, bottom, then outerwear."""
    img = _image(await person.read())
    layers = [(top, top_category, top_photo_type), (bottom, "bottoms", bottom_photo_type), (outer, "tops", outer_photo_type)]
    layers = [(f, c, t) for f, c, t in layers if f is not None]
    if not layers:
        raise HTTPException(400, "Send at least one garment (top, bottom or outer)")
    eng = engine()
    started = time.time()
    for f, category, photo_type in layers:
        garment = _image(await f.read())
        photo_type = photo_type if photo_type in ("model", "flat-lay") else "flat-lay"
        img = eng.dress(img, garment, category, photo_type, max(4, min(int(steps), 60)))
    name = time.strftime("look-%Y%m%d-%H%M%S.jpg")
    img.save(RESULTS / name, quality=92)
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=92)
    return Response(buf.getvalue(), media_type="image/jpeg", headers={"X-Seconds": f"{time.time() - started:.1f}", "X-Saved-As": name})


@app.get("/results")
def results():
    files = sorted(RESULTS.glob("look-*.jpg"), reverse=True)[:40]
    return {"results": [f.name for f in files]}


@app.get("/results/{name}")
def result(name: str):
    f = RESULTS / Path(name).name
    if not f.exists():
        raise HTTPException(404)
    return FileResponse(f)


@app.get("/", response_class=HTMLResponse)
def ui():
    return (HERE / "ui.html").read_text(encoding="utf-8").replace("{{ADDRESS}}", state.get("address", ""))


# ----------------------------------------------------------------------------- startup

def lan_ip() -> str:
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("10.255.255.255", 1))  # no packet is sent; just picks the LAN interface
        return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"
    finally:
        s.close()


def main():
    ap = argparse.ArgumentParser(description="StyleMe Studio: AI try-on on your GPU for the StyleMe app")
    ap.add_argument("--engine", choices=list(ENGINES), default=os.getenv("STYLEME_ENGINE", "fashn"))
    ap.add_argument("--port", type=int, default=8765)
    ap.add_argument("--host", default="0.0.0.0", help="0.0.0.0 lets your phone on the same Wi-Fi connect")
    ap.add_argument("--no-window", action="store_true", help="don't open the studio window")
    ap.add_argument("--preload", action="store_true", help="load the model now instead of on the first request")
    args = ap.parse_args()

    state["engine_id"] = args.engine
    state["address"] = f"{lan_ip()}:{args.port}"
    print(f"\n  StyleMe Studio · {ENGINES[args.engine].name}")
    print(f"  In the StyleMe app: Menu → StyleMe Studio address → {state['address']}\n")
    if args.preload:
        threading.Thread(target=lambda: engine(), daemon=True).start()

    url = f"http://127.0.0.1:{args.port}/"
    if args.no_window:
        _serve(args)
    elif _has_webview():
        # a real desktop window (pywebview); the server runs alongside it
        threading.Thread(target=_serve, args=(args,), daemon=True).start()
        time.sleep(1.2)
        import webview
        webview.create_window("StyleMe Studio", url, width=1180, height=820)
        webview.start()  # returns when the window is closed
    else:
        threading.Timer(1.2, lambda: webbrowser.open(url)).start()
        _serve(args)


def _has_webview() -> bool:
    try:
        import webview  # noqa: F401
        return True
    except ImportError:
        return False


def _serve(args):
    import uvicorn
    uvicorn.run(app, host=args.host, port=args.port, log_level="warning")


if __name__ == "__main__":
    main()
