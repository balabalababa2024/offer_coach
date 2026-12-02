import { useCallback, useEffect, useRef, useState } from 'react';
import { Camera, CameraOff, ShieldAlert, ShieldCheck } from 'lucide-react';
import { FaceLandmarker, FilesetResolver } from '@mediapipe/tasks-vision';
import { voiceInterviewApi } from '../api/voiceInterview';

const ABSENCE_SECONDS = 3;
const COOLDOWN_MS = 10_000;
const SNAPSHOT_INTERVAL_MS = 10_000;
const CONSENT_VERSION = '2026-12-01';

interface ProctoringCameraProps {
  sessionId: number | null;
  active: boolean;
}

/**
 * 语音面试摄像头监考：
 * - 本机人脸检测，不上传视频
 * - 离开画面 >= 3 秒：警告 + 抓拍 + 上报事件
 * - 每 10 秒定时抓拍一张（PERIODIC，不扣分）
 */
export default function ProctoringCamera({ sessionId, active }: ProctoringCameraProps) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const sessionIdRef = useRef<number | null>(sessionId);
  const streamRef = useRef<MediaStream | null>(null);
  const detectorRef = useRef<FaceLandmarker | null>(null);
  const intervalRef = useRef<number | null>(null);
  const runningRef = useRef(false);
  const absenceSinceRef = useRef<number | null>(null);
  const absenceReportedRef = useRef(false);
  const lastEventAtRef = useRef(0);
  const lastPeriodicRef = useRef(0);

  const [consented, setConsented] = useState<boolean | null>(null);
  const [skipped, setSkipped] = useState(false);
  const [running, setRunning] = useState(false);
  const [cameraError, setCameraError] = useState<string | null>(null);
  const [detectorError, setDetectorError] = useState<string | null>(null);
  const [facePresent, setFacePresent] = useState(false);
  const [warning, setWarning] = useState(false);
  const [eventCount, setEventCount] = useState(0);
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    sessionIdRef.current = sessionId;
  }, [sessionId]);

  // 查询是否已经同意过摄像头监考
  useEffect(() => {
    if (!active || !sessionId) return;
    let cancelled = false;
    voiceInterviewApi.getConsent('CAMERA')
      .then(info => {
        if (!cancelled) setConsented(!!info);
      })
      .catch(() => {
        if (!cancelled) setConsented(false);
      });
    return () => {
      cancelled = true;
    };
  }, [active, sessionId]);

  const uploadSnapshot = useCallback(async (
    eventType: string,
    durationMs: number,
    confidence: number,
  ) => {
    const video = videoRef.current;
    const sid = sessionIdRef.current;
    if (!video || !sid || video.readyState < 2) return;

    const canvas = document.createElement('canvas');
    canvas.width = 320;
    canvas.height = 240;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

    const blob = await new Promise<Blob | null>(resolve =>
      canvas.toBlob(resolve, 'image/jpeg', 0.7)
    );
    if (!blob) return;

    const form = new FormData();
    form.append('eventType', eventType);
    form.append('durationMs', String(Math.max(0, Math.round(durationMs))));
    form.append('confidence', String(confidence));
    form.append('snapshot', blob, 'snapshot.jpg');

    try {
      await voiceInterviewApi.recordProctorEvent(sid, form);
    } catch (err) {
      console.warn('上报摄像头事件失败', err);
    }
  }, []);

  const initDetector = useCallback(async () => {
    if (detectorRef.current) return;
    try {
      const vision = await FilesetResolver.forVisionTasks('/mediapipe/wasm');
      const create = (delegate: 'GPU' | 'CPU') => FaceLandmarker.createFromOptions(vision, {
        baseOptions: {
          modelAssetPath: '/models/face_landmarker.task',
          delegate,
        },
        runningMode: 'VIDEO',
        numFaces: 1,
        minFaceDetectionConfidence: 0.5,
      });
      try {
        detectorRef.current = await create('GPU');
      } catch {
        detectorRef.current = await create('CPU');
      }
    } catch (err) {
      console.warn('人脸检测模型加载失败，降级为仅定时抓拍', err);
      setDetectorError('人脸检测不可用，当前仅定时抓拍');
    }
  }, []);

  const tick = useCallback(() => {
    const video = videoRef.current;
    if (!video || video.readyState < 2) return;

    let faces = -1;
    if (detectorRef.current) {
      try {
        const result = detectorRef.current.detectForVideo(video, performance.now());
        faces = result.faceLandmarks?.length ?? 0;
        setFacePresent(faces > 0);
      } catch {
        faces = -1;
      }
    }

    const now = Date.now();

    if (faces === 0) {
      if (absenceSinceRef.current == null) {
        absenceSinceRef.current = now;
      }
      const duration = now - absenceSinceRef.current;
      if (duration >= ABSENCE_SECONDS * 1000
          && !absenceReportedRef.current
          && now - lastEventAtRef.current >= COOLDOWN_MS) {
        absenceReportedRef.current = true;
        lastEventAtRef.current = now;
        setWarning(true);
        setEventCount(count => count + 1);
        void uploadSnapshot('NO_FACE', duration, 0);
      }
    } else if (faces > 0) {
      absenceSinceRef.current = null;
      absenceReportedRef.current = false;
      setWarning(false);
    }

    if (now - lastPeriodicRef.current >= SNAPSHOT_INTERVAL_MS) {
      lastPeriodicRef.current = now;
      void uploadSnapshot('PERIODIC', 0, 1);
    }
  }, [uploadSnapshot]);

  const stop = useCallback(() => {
    if (intervalRef.current != null) {
      window.clearInterval(intervalRef.current);
      intervalRef.current = null;
    }
    streamRef.current?.getTracks().forEach(track => track.stop());
    streamRef.current = null;
    detectorRef.current?.close();
    detectorRef.current = null;
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    runningRef.current = false;
    setRunning(false);
    setFacePresent(false);
    setWarning(false);
  }, []);

  const start = useCallback(async () => {
    if (runningRef.current || !sessionIdRef.current) return;
    runningRef.current = true;
    setRunning(true);
    setCameraError(null);
    setDetectorError(null);

    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { width: { ideal: 640 }, height: { ideal: 480 }, facingMode: 'user' },
        audio: false,
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play().catch(() => undefined);
      }
    } catch (err) {
      console.warn('摄像头不可用', err);
      setCameraError('无法访问摄像头，请检查浏览器权限');
      runningRef.current = false;
      setRunning(false);
      return;
    }

    await initDetector();
    lastPeriodicRef.current = Date.now();
    intervalRef.current = window.setInterval(tick, 600);
  }, [initDetector, tick]);

  // 同意 + 会话进行中时启动摄像头
  useEffect(() => {
    if (!active || !sessionId || consented !== true || skipped) {
      return;
    }
    void start();
    return () => {
      stop();
    };
  }, [active, sessionId, consented, skipped, retryKey, start, stop]);

  const handleConsent = async () => {
    try {
      await voiceInterviewApi.recordConsent('CAMERA', CONSENT_VERSION);
      setConsented(true);
    } catch (err) {
      alert(err instanceof Error ? err.message : '记录知情同意失败');
    }
  };

  if (!active || !sessionId) {
    return null;
  }

  if (skipped) {
    return (
      <div className="fixed bottom-6 right-6 z-40 w-64 rounded-2xl border border-amber-200 bg-cream-50/95 p-4 shadow-lg backdrop-blur dark:border-amber-900/50 dark:bg-slate-800/95">
        <p className="flex items-center gap-2 text-sm font-semibold text-amber-700 dark:text-amber-300">
          <CameraOff className="h-4 w-4" />
          摄像头未开启
        </p>
        <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
          本次不计行为分，可随时开启监考。
        </p>
        <button
          type="button"
          onClick={() => {
            setSkipped(false);
            setRetryKey(key => key + 1);
          }}
          className="mt-3 w-full rounded-lg bg-primary-600 px-3 py-2 text-xs font-medium text-white hover:bg-primary-700"
        >
          开启摄像头
        </button>
      </div>
    );
  }

  if (consented === null) {
    return null;
  }

  if (!consented) {
    return (
      <div className="fixed bottom-6 right-6 z-40 w-72 rounded-2xl border border-primary-200 bg-cream-50/95 p-4 shadow-lg backdrop-blur dark:border-primary-800 dark:bg-slate-800/95">
        <p className="flex items-center gap-2 text-sm font-semibold text-primary-800 dark:text-primary-200">
          <ShieldCheck className="h-4 w-4" />
          开启摄像头监考
        </p>
        <p className="mt-2 text-xs leading-relaxed text-slate-600 dark:text-slate-300">
          面试过程中本机检测人脸，离开画面时会抓拍并警告。视频不会上传，仅保存截帧用于复盘，默认保留 7 天，可随面试删除。
        </p>
        <div className="mt-3 flex gap-2">
          <button
            type="button"
            onClick={handleConsent}
            className="flex-1 rounded-lg bg-primary-600 px-3 py-2 text-xs font-medium text-white hover:bg-primary-700"
          >
            同意并开启
          </button>
          <button
            type="button"
            onClick={() => setSkipped(true)}
            className="rounded-lg border border-primary-200 px-3 py-2 text-xs font-medium text-primary-700 hover:bg-leaf-100 dark:border-primary-800 dark:text-primary-300"
          >
            跳过
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="fixed bottom-6 right-6 z-40 w-64 rounded-2xl border border-primary-100 bg-cream-50/95 p-3 shadow-lg backdrop-blur dark:border-slate-700 dark:bg-slate-800/95">
      <div className="flex items-center justify-between gap-2">
        <p className="flex items-center gap-1.5 text-xs font-semibold text-primary-800 dark:text-primary-200">
          <Camera className="h-3.5 w-3.5" />
          摄像头监考
        </p>
        <span className={`inline-flex items-center gap-1 text-[10px] ${warning ? 'text-amber-600' : 'text-emerald-600'}`}>
          <span className={`h-1.5 w-1.5 rounded-full ${warning ? 'bg-amber-500' : 'bg-emerald-500'}`} />
          {cameraError ? '异常' : running ? (warning ? '离开画面' : '检测中') : '未启动'}
        </span>
      </div>

      <div className="relative mt-2 overflow-hidden rounded-xl bg-slate-900">
        <video
          ref={videoRef}
          autoPlay
          muted
          playsInline
          className="h-32 w-full scale-x-[-1] object-cover"
        />
        {!running && (
          <div className="absolute inset-0 flex items-center justify-center bg-slate-900/70 text-center text-[11px] text-white/80">
            {cameraError || '摄像头未启动'}
          </div>
        )}
        {warning && running && (
          <div className="absolute inset-x-0 bottom-0 flex items-center gap-1 bg-amber-500/90 px-2 py-1 text-[10px] font-medium text-white">
            <ShieldAlert className="h-3 w-3" />
            检测到离开画面，请回到镜头前
          </div>
        )}
      </div>

      <div className="mt-2 flex items-center justify-between text-[10px] text-slate-500 dark:text-slate-400">
        <span>{facePresent ? '已检测到人脸' : '未检测到人脸'}</span>
        <span>离开 {eventCount} 次</span>
      </div>
      {detectorError && (
        <p className="mt-1 text-[10px] text-amber-600 dark:text-amber-400">{detectorError}</p>
      )}
      {cameraError && (
        <button
          type="button"
          onClick={() => setRetryKey(key => key + 1)}
          className="mt-2 w-full rounded-lg border border-primary-200 px-2 py-1.5 text-[10px] font-medium text-primary-700 hover:bg-leaf-100"
        >
          重试摄像头
        </button>
      )}
    </div>
  );
}
