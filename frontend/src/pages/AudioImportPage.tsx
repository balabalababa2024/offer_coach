import {useCallback, useEffect, useRef, useState} from 'react';
import {motion} from 'framer-motion';
import {CheckCircle2, Copy, FileAudio, Loader2, Trash2, Upload, XCircle} from 'lucide-react';
import {audioImportApi, type AudioImportItem, type AudioImportStatus} from '../api/audioImport';
import {formatDate} from '../utils/date';

function StatusBadge({status}: {status: AudioImportStatus}) {
  const config: Record<AudioImportStatus, {label: string; className: string; icon: React.ReactNode}> = {
    UPLOADED: {
      label: '排队中',
      className: 'bg-amber-100 text-amber-700 dark:bg-amber-900/30 dark:text-amber-300',
      icon: <Loader2 className="h-3 w-3 animate-spin" />,
    },
    PROCESSING: {
      label: '转写中',
      className: 'bg-primary-100 text-primary-700 dark:bg-primary-900/30 dark:text-primary-300',
      icon: <Loader2 className="h-3 w-3 animate-spin" />,
    },
    COMPLETED: {
      label: '已完成',
      className: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-300',
      icon: <CheckCircle2 className="h-3 w-3" />,
    },
    FAILED: {
      label: '失败',
      className: 'bg-red-100 text-red-700 dark:bg-red-900/30 dark:text-red-300',
      icon: <XCircle className="h-3 w-3" />,
    },
  };
  const current = config[status] ?? config.UPLOADED;
  return (
    <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-medium ${current.className}`}>
      {current.icon}
      {current.label}
    </span>
  );
}

function formatSize(bytes: number): string {
  if (!bytes) return '-';
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

export default function AudioImportPage() {
  const [items, setItems] = useState<AudioImportItem[]>([]);
  const [selected, setSelected] = useState<AudioImportItem | null>(null);
  const [loading, setLoading] = useState(true);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const list = await audioImportApi.list();
      setItems(list);
      setSelected(current => {
        if (!current) return list[0] ?? null;
        return list.find(item => item.id === current.id) ?? list[0] ?? null;
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : '加载录音记录失败');
    } finally {
      if (!silent) setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // 有任务在转写时轮询
  useEffect(() => {
    if (!items.some(item => item.status === 'PROCESSING' || item.status === 'UPLOADED')) {
      return;
    }
    const timer = window.setInterval(() => load(true), 3000);
    return () => window.clearInterval(timer);
  }, [items, load]);

  const handleFile = async (file: File | null) => {
    if (!file) return;
    setUploading(true);
    setError('');
    try {
      const item = await audioImportApi.upload(file);
      setSelected(item);
      await load(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : '上传失败');
    } finally {
      setUploading(false);
      if (inputRef.current) inputRef.current.value = '';
    }
  };

  const handleDelete = async (id: number) => {
    if (!window.confirm('确定删除这条录音及转写结果吗？')) return;
    try {
      await audioImportApi.delete(id);
      if (selected?.id === id) setSelected(null);
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : '删除失败');
    }
  };

  const copyTranscript = async () => {
    if (!selected?.transcript) return;
    await navigator.clipboard.writeText(selected.transcript);
  };

  return (
    <div className="w-full">
      <div className="mb-8 flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-3 text-2xl font-bold text-slate-800 dark:text-white">
            <FileAudio className="h-7 w-7 text-primary-500" />
            录音复盘
          </h1>
          <p className="mt-1 text-slate-500 dark:text-slate-400">
            导入其他平台或真人面试录音，转写后进入复盘
          </p>
        </div>
        <button
          type="button"
          onClick={() => inputRef.current?.click()}
          disabled={uploading}
          className="inline-flex items-center gap-2 rounded-xl bg-primary-600 px-4 py-2.5 text-sm font-medium text-white shadow-sm transition-colors hover:bg-primary-700 disabled:opacity-50"
        >
          {uploading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Upload className="h-4 w-4" />}
          {uploading ? '上传中...' : '上传录音'}
        </button>
        <input
          ref={inputRef}
          type="file"
          accept=".mp3,.wav,.m4a,.aac,.ogg,.webm,.flac,audio/*"
          className="hidden"
          onChange={event => handleFile(event.target.files?.[0] ?? null)}
        />
      </div>

      {error && (
        <div className="mb-6 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-600 dark:border-red-900/40 dark:bg-red-900/20 dark:text-red-300">
          {error}
        </div>
      )}

      <div className="grid gap-6 xl:grid-cols-[360px_1fr]">
        <div className="space-y-3">
          {loading && (
            <div className="flex items-center justify-center rounded-2xl border border-slate-100 bg-white py-16 dark:border-slate-700 dark:bg-slate-800">
              <Loader2 className="h-6 w-6 animate-spin text-primary-500" />
            </div>
          )}

          {!loading && items.length === 0 && (
            <div className="rounded-2xl border border-dashed border-primary-200 bg-cream-50/80 p-8 text-center dark:border-primary-900/40 dark:bg-slate-800">
              <FileAudio className="mx-auto mb-3 h-10 w-10 text-primary-300" />
              <p className="text-sm font-medium text-slate-700 dark:text-slate-200">还没有录音</p>
              <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                支持 mp3 / wav / m4a / aac / ogg / webm / flac，最大 50MB
              </p>
            </div>
          )}

          {items.map(item => (
            <motion.button
              key={item.id}
              type="button"
              onClick={() => setSelected(item)}
              initial={{opacity: 0, y: 8}}
              animate={{opacity: 1, y: 0}}
              className={`w-full rounded-2xl border p-4 text-left transition-colors ${
                selected?.id === item.id
                  ? 'border-primary-300 bg-primary-50/80 dark:border-primary-700 dark:bg-primary-900/20'
                  : 'border-slate-100 bg-white hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-800 dark:hover:bg-slate-700/50'
              }`}
            >
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium text-slate-800 dark:text-white">{item.filename}</p>
                  <p className="mt-1 text-xs text-slate-400">
                    {formatSize(item.fileSize)} · {formatDate(item.createdAt)}
                  </p>
                </div>
                <StatusBadge status={item.status} />
              </div>
            </motion.button>
          ))}
        </div>

        <div className="min-h-[320px] rounded-2xl border border-slate-100 bg-white p-6 shadow-sm dark:border-slate-700 dark:bg-slate-800">
          {!selected ? (
            <div className="flex h-full min-h-[280px] items-center justify-center text-sm text-slate-400">
              选择左侧录音查看转写结果
            </div>
          ) : (
            <div>
              <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-100 pb-4 dark:border-slate-700">
                <div className="min-w-0">
                  <p className="truncate text-base font-semibold text-slate-800 dark:text-white">{selected.filename}</p>
                  <p className="mt-1 text-xs text-slate-400">
                    {formatSize(selected.fileSize)} · 状态 {selected.status}
                  </p>
                </div>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={copyTranscript}
                    disabled={!selected.transcript}
                    className="inline-flex items-center gap-1 rounded-lg border border-primary-200 px-3 py-1.5 text-xs font-medium text-primary-700 hover:bg-leaf-100 disabled:opacity-50 dark:border-primary-800 dark:text-primary-300"
                  >
                    <Copy className="h-3.5 w-3.5" />
                    复制转写
                  </button>
                  <button
                    type="button"
                    onClick={() => handleDelete(selected.id)}
                    className="inline-flex items-center gap-1 rounded-lg border border-red-200 px-3 py-1.5 text-xs font-medium text-red-600 hover:bg-red-50 dark:border-red-900/40 dark:text-red-300"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    删除
                  </button>
                </div>
              </div>

              {selected.status === 'FAILED' && (
                <div className="mt-4 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-600 dark:border-red-900/40 dark:bg-red-900/20 dark:text-red-300">
                  {selected.error || '转写失败，请检查转写服务配置'}
                </div>
              )}

              {selected.status !== 'COMPLETED' ? (
                <div className="flex min-h-[220px] flex-col items-center justify-center text-center">
                  <Loader2 className="mb-3 h-8 w-8 animate-spin text-primary-500" />
                  <p className="text-sm text-slate-500 dark:text-slate-400">
                    {selected.status === 'FAILED' ? '转写失败' : '正在转写，请稍候...'}
                  </p>
                  <p className="mt-1 text-xs text-slate-400">
                    默认使用 Mock 转写；配置 `APP_TRANSCRIPTION_PROVIDER=whisper` 可接入本地 Whisper
                  </p>
                </div>
              ) : (
                <pre className="mt-5 whitespace-pre-wrap break-words font-sans text-sm leading-7 text-slate-700 dark:text-slate-200">
                  {selected.transcript}
                </pre>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
