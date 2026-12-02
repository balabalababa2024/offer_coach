# ASR Service

本地 Whisper 转写服务，供后端 `WhisperHttpTranscriptionService` 调用。

## 启动

```bash
cd asr-service
python -m venv .venv
source .venv/Scripts/activate   # Git Bash；PowerShell 用 .venv\Scripts\Activate.ps1
pip install -r requirements.txt
python app.py
```

默认地址：`http://127.0.0.1:8090`，首次启动会下载 Whisper 模型。

## 后端配置

`.env`：

```bash
APP_TRANSCRIPTION_PROVIDER=whisper
APP_TRANSCRIPTION_WHISPER_URL=http://localhost:8090
APP_TRANSCRIPTION_TIMEOUT_SECONDS=300
```

重启后端后，录音导入会调用本地 Whisper。

## 说明

- 默认模型 `small`，可通过 `WHISPER_MODEL` 改成 `base` / `medium`。
- CPU 模式默认 `int8`；有 GPU 可设置 `WHISPER_DEVICE=cuda`。
- 不配置时后端默认使用 `mock` 转写，方便本地演示与测试。
