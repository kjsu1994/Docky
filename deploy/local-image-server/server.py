"""
Docky Local GPU Image Generation Server (SDXL-Turbo on RTX 5060)
Exposes an OpenAI-compatible POST /v1/images/generations endpoint on port 7865.
"""

import base64
import io
import logging
import os
import threading
import time
from typing import Optional

import torch
from diffusers import AutoPipelineForText2Image
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
logger = logging.getLogger("docky-image-server")

MODEL_ID = os.environ.get("DOCKY_IMAGE_MODEL_ID", "stabilityai/sdxl-turbo")
DEFAULT_STEPS = int(os.environ.get("DOCKY_IMAGE_STEPS", "4"))
DEFAULT_WIDTH = int(os.environ.get("DOCKY_IMAGE_WIDTH", "512"))
DEFAULT_HEIGHT = int(os.environ.get("DOCKY_IMAGE_HEIGHT", "384"))

app = FastAPI(title="Docky Local Image Server")
_pipe = None
_gpu_lock = threading.Lock()


class ImageGenerationRequest(BaseModel):
    model: Optional[str] = "sdxl-turbo"
    prompt: str = Field(..., min_length=1, max_length=1000)
    n: Optional[int] = 1
    size: Optional[str] = None
    response_format: Optional[str] = "b64_json"
    num_inference_steps: Optional[int] = None


def get_pipeline():
    global _pipe
    if _pipe is not None:
        return _pipe
    with _gpu_lock:
        if _pipe is not None:
            return _pipe
        device = "cuda" if torch.cuda.is_available() else "cpu"
        dtype = torch.float16 if device == "cuda" else torch.float32
        logger.info("Loading %s on %s (dtype=%s)...", MODEL_ID, device, dtype)
        t0 = time.time()
        pipe = AutoPipelineForText2Image.from_pretrained(
            MODEL_ID,
            torch_dtype=dtype,
            variant="fp16" if device == "cuda" else None,
        )
        pipe = pipe.to(device)
        if device == "cuda":
            pipe.enable_attention_slicing()
            # Keep memory tidy on 8GB VRAM GPUs
            if hasattr(pipe, "enable_vae_slicing"):
                pipe.enable_vae_slicing()
        _pipe = pipe
        logger.info("Model loaded in %.1fs", time.time() - t0)
        return _pipe


@app.on_event("startup")
def warmup():
    try:
        get_pipeline()
    except Exception as exc:
        logger.exception("Failed to warm up model on startup: %s", exc)


@app.get("/health")
def health():
    return {
        "status": "ok",
        "model": MODEL_ID,
        "cuda": torch.cuda.is_available(),
        "device": torch.cuda.get_device_name(0) if torch.cuda.is_available() else "cpu",
        "loaded": _pipe is not None,
    }


@app.post("/v1/images/generations")
def generate_image(req: ImageGenerationRequest):
    width, height = DEFAULT_WIDTH, DEFAULT_HEIGHT
    if req.size and "x" in req.size:
        try:
            parts = req.size.lower().split("x", 1)
            w = max(256, min(768, (int(parts[0]) // 64) * 64))
            h = max(256, min(768, (int(parts[1]) // 64) * 64))
            width, height = w, h
        except ValueError:
            pass

    steps = max(1, min(8, req.num_inference_steps or DEFAULT_STEPS))
    t0 = time.time()
    try:
        pipe = get_pipeline()
        with _gpu_lock:
            with torch.inference_mode():
                result = pipe(
                    prompt=req.prompt,
                    num_inference_steps=steps,
                    guidance_scale=0.0,
                    width=width,
                    height=height,
                )
        image = result.images[0]
        buf = io.BytesIO()
        image.save(buf, format="JPEG", quality=85)
        b64 = base64.b64encode(buf.getvalue()).decode("ascii")
        elapsed = time.time() - t0
        logger.info("Generated %dx%d in %.2fs (steps=%d, prompt_len=%d)", width, height, elapsed, steps, len(req.prompt))
        return {
            "created": int(time.time()),
            "data": [{"b64_json": b64}],
        }
    except Exception as exc:
        logger.exception("Image generation failed: %s", exc)
        raise HTTPException(status_code=500, detail="Image generation failed")


if __name__ == "__main__":
    import uvicorn
    port = int(os.environ.get("DOCKY_IMAGE_PORT", "7865"))
    uvicorn.run(app, host="0.0.0.0", port=port, log_level="info")
