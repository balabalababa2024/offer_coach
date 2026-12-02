import {useCallback, useEffect, useState} from 'react';
import {motion} from 'framer-motion';
import {BookX, CalendarDays, ListChecks, Loader2} from 'lucide-react';
import {wrongQuestionApi, type WrongQuestion} from '../api/wrongQuestions';
import {formatDate} from '../utils/date';

type SortMode = 'count' | 'date';

export default function WrongQuestionsPage() {
  const [sort, setSort] = useState<SortMode>('count');
  const [items, setItems] = useState<WrongQuestion[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setItems(await wrongQuestionApi.list(sort));
    } catch (err) {
      setError(err instanceof Error ? err.message : '加载错题清单失败');
    } finally {
      setLoading(false);
    }
  }, [sort]);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <div className="w-full">
      <div className="mb-8 flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-3 text-2xl font-bold text-slate-800 dark:text-white">
            <BookX className="h-7 w-7 text-primary-500" />
            错题清单
          </h1>
          <p className="mt-1 text-slate-500 dark:text-slate-400">
            自动汇总低分题，也可在面试评估里手动标记
          </p>
        </div>

        <div className="inline-flex rounded-xl border border-primary-200 bg-cream-50 p-1 dark:border-primary-800 dark:bg-slate-800">
          <button
            type="button"
            onClick={() => setSort('count')}
            className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium transition-colors ${
              sort === 'count'
                ? 'bg-primary-600 text-white'
                : 'text-primary-700 hover:bg-leaf-100 dark:text-primary-300'
            }`}
          >
            <ListChecks className="h-4 w-4" />
            按错误次数
          </button>
          <button
            type="button"
            onClick={() => setSort('date')}
            className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium transition-colors ${
              sort === 'date'
                ? 'bg-primary-600 text-white'
                : 'text-primary-700 hover:bg-leaf-100 dark:text-primary-300'
            }`}
          >
            <CalendarDays className="h-4 w-4" />
            按日期
          </button>
        </div>
      </div>

      {error && (
        <div className="mb-6 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-600 dark:border-red-900/40 dark:bg-red-900/20 dark:text-red-300">
          {error}
        </div>
      )}

      {loading ? (
        <div className="flex items-center justify-center rounded-2xl border border-slate-100 bg-white py-20 dark:border-slate-700 dark:bg-slate-800">
          <Loader2 className="h-7 w-7 animate-spin text-primary-500" />
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-primary-200 bg-cream-50/80 p-12 text-center dark:border-primary-900/40 dark:bg-slate-800">
          <BookX className="mx-auto mb-3 h-12 w-12 text-primary-300" />
          <p className="text-sm font-medium text-slate-700 dark:text-slate-200">还没有错题</p>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
            完成语音面试评估后，评分低于 60 的题目会自动收录
          </p>
        </div>
      ) : (
        <div className="space-y-3">
          {items.map((item, index) => (
            <motion.div
              key={`${item.question}-${item.category ?? ''}`}
              initial={{opacity: 0, y: 8}}
              animate={{opacity: 1, y: 0}}
              transition={{delay: index * 0.03}}
              className="rounded-2xl border border-slate-100 bg-white p-5 shadow-sm dark:border-slate-700 dark:bg-slate-800"
            >
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0 flex-1">
                  <div className="mb-2 flex flex-wrap items-center gap-2">
                    <span className="rounded-full bg-primary-50 px-2.5 py-0.5 text-[11px] font-medium text-primary-700 dark:bg-primary-900/30 dark:text-primary-300">
                      {item.category || '综合'}
                    </span>
                    <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-semibold text-amber-700 dark:bg-amber-900/30 dark:text-amber-300">
                      错 {item.errorCount} 次
                    </span>
                    {item.manual && (
                      <span className="rounded-full bg-leaf-100 px-2.5 py-0.5 text-[11px] font-medium text-primary-700 dark:bg-primary-900/30 dark:text-primary-300">
                        手动标记
                      </span>
                    )}
                  </div>
                  <p className="text-sm leading-6 text-slate-700 dark:text-slate-200">
                    {item.question}
                  </p>
                </div>
                <div className="text-right text-xs text-slate-400">
                  <p>{item.lastWrongAt ? formatDate(item.lastWrongAt) : '-'}</p>
                  {item.lastSessionId != null && (
                    <p className="mt-1">会话 #{String(item.lastSessionId).slice(-6)}</p>
                  )}
                </div>
              </div>
            </motion.div>
          ))}
        </div>
      )}
    </div>
  );
}
