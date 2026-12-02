"""本地 Whisper 转写服务。

启动：
    cd asr-service
    python -m venv .venv
    source .venv/Scripts/activate   # Git Bash
    pip install -r requirements.txt
    python app.py

后端配置：
    APP_TRANSCRIPTION_PROVIDER=whisper
    APP_TRANSCRIPTION_WHISPER_URL=http://localhost:8090
"""

import os
import tempfile

from fastapi import FastAPI, File, UploadFile
from faster_whisper import WhisperModel

MODEL_NAME = os.getenv("WHISPER_MODEL", "small")
DEVICE = os.getenv("WHISPER_DEVICE", "cpu")
COMPUTE_TYPE = os.getenv("WHISPER_COMPUTE_TYPE", "int8")
LANGUAGE = os.getenv("WHISPER_LANGUAGE", "zh")

app = FastAPI(title="Interview Coach ASR")
model = WhisperModel(MODEL_NAME, device=DEVICE, compute_type=COMPUTE_TYPE)


@app.get("/health")
def health():
    return {"status": "ok", "model": MODEL_NAME}


@app.post("/transcribe")
async def transcribe(file: UploadFile = File(...)):
    suffix = os.path.splitext(file.filename or "audio.wav")[1] or ".wav"
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        tmp.write(await file.read())
        path = tmp.name

    try:
        segments, info = model.transcribe(path, language=LANGUAGE, vad_filter=True)
        text = "".join(segment.text for segment in segments).strip()
        return {"text": text, "language": info.language, "duration": info.duration}
    finally:
        os.unlink(path)


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host="127.0.0.1", port=int(os.getenv("ASR_PORT", "8090")))
