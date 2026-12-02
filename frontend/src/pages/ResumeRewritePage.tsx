import { useState, useCallback, useEffect } from 'react';
import { Loader2, Sparkles, FileText, Target, Wand2, BookOpen, ArrowLeftRight, CheckCircle2, AlertCircle } from 'lucide-react';
import { resumeApi, type ResumeRewriteResponse, type RewriteMode } from '../api/resume';

interface ModeOption {
  value: RewriteMode;
  label: string;
  description: string;
  icon: React.ReactNode;
}

const MODE_OPTIONS: ModeOption[] = [
  {
    value: 'COMPREHENSIVE',
    label: '综合模式',
    description: '自动识别每句话的最佳改写策略',
    icon: <Wand2 className="w-4 h-4" />,
  },
  {
    value: 'STAR',
    label: 'STAR 法则',
    description: '让项目/实习经历有故事性（情境-任务-行动-结果）',
    icon: <FileText className="w-4 h-4" />,
  },
  {
    value: 'QUANTIFY',
    label: '量化成果',
    description: '为模糊描述补充数据指标',
    icon: <Target className="w-4 h-4" />,
  },
  {
    value: 'JD_MATCH',
    label: 'JD 适配',
    description: '根据目标岗位描述调整简历重点',
    icon: <BookOpen className="w-4 h-4" />,
  },
  {
    value: 'ATS',
    label: 'ATS 优化',
    description: '提高简历通过自动筛选的概率',
    icon: <Sparkles className="w-4 h-4" />,
  },
];

export default function ResumeRewritePage() {
  const [resumeText, setResumeText] = useState('');
  const [mode, setMode] = useState<RewriteMode>('COMPREHENSIVE');
  const [jdText, setJdText] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState<ResumeRewriteResponse | null>(null);
  const [copiedIdx, setCopiedIdx] = useState<number | null>(null);

  const handleRewrite = useCallback(async () => {
    if (!resumeText.trim()) {
      setError('请输入简历内容');
      return;
    }
    if (mode === 'JD_MATCH' && !jdText.trim()) {
      setError('JD 适配模式需要填写目标 JD 内容');
      return;
    }

    setError('');
    setLoading(true);
    setResult(null);

    try {
      const response = await resumeApi.rewrite({
        resumeText: resumeText.trim(),
        mode,
        jdText: jdText.trim() || undefined,
      });
      setResult(response);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : '改写失败，请重试';
      setError(message);
    } finally {
      setLoading(false);
    }
  }, [resumeText, mode, jdText]);

  const handleCopy = (text: string, idx: number) => {
    navigator.clipboard.writeText(text);
    setCopiedIdx(idx);
    setTimeout(() => setCopiedIdx(null), 1500);
  };

  const handleUseAll = () => {
    if (!result?.rewrites) return;
    let updated = resumeText;
    // 从后往前替换，避免索引偏移
    const sortedItems = [...result.rewrites].sort((a, b) => {
      const ai = updated.indexOf(a.original);
      const bi = updated.indexOf(b.original);
      return bi - ai;
    });
    for (const item of sortedItems) {
      const idx = updated.indexOf(item.original);
      if (idx !== -1) {
        updated = updated.slice(0, idx) + item.rewritten + updated.slice(idx + item.original.length);
      }
    }
    setResumeText(updated);
    setResult(null);
  };

  // 快捷键：Ctrl/Cmd + Enter 触发改写
  useEffect(() => {
    const handler = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key === 'Enter' && !loading) {
        e.preventDefault();
        handleRewrite();
      }
    };
    window.addEventListener('keydown', handler);
    return () => window.removeEventListener('keydown', handler);
  }, [handleRewrite, loading]);

  return (
    <div className="max-w-7xl mx-auto">
      {/* Header */}
      <div className="mb-8">
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white flex items-center gap-3">
          <div className="w-10 h-10 bg-gradient-to-br from-orange-500 to-pink-500 rounded-xl flex items-center justify-center text-white">
            <Wand2 className="w-5 h-5" />
          </div>
          简历改稿工坊
        </h1>
        <p className="mt-2 text-slate-500 dark:text-slate-400">
          AI 逐行诊断 + 深度改写，让你的简历从"合格"变成"让面试官眼前一亮"。支持 STAR 法则、量化成果、JD 适配、ATS 优化等多种模式。
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Left Panel: Input */}
        <div className="space-y-4">
          {/* Mode Selector */}
          <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-5">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-white mb-3 flex items-center gap-2">
              <Target className="w-4 h-4 text-primary-500" />
              改写模式
            </h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
              {MODE_OPTIONS.map((opt) => (
                <button
                  key={opt.value}
                  onClick={() => setMode(opt.value)}
                  className={`flex items-start gap-3 px-4 py-3 rounded-xl text-left transition-all
                    ${mode === opt.value
                      ? 'bg-primary-50 dark:bg-primary-900/30 border-2 border-primary-500 text-primary-700 dark:text-primary-300'
                      : 'bg-slate-50 dark:bg-slate-800 border-2 border-transparent hover:bg-slate-100 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300'
                    }`}
                >
                  <div className={`mt-0.5 ${mode === opt.value ? 'text-primary-500' : 'text-slate-400'}`}>
                    {opt.icon}
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="font-medium text-sm">{opt.label}</div>
                    <div className="text-xs opacity-75 mt-0.5 leading-tight">{opt.description}</div>
                  </div>
                </button>
              ))}
            </div>
          </div>

          {/* JD Input (conditional) */}
          {mode === 'JD_MATCH' && (
            <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-5">
              <h2 className="text-sm font-semibold text-slate-900 dark:text-white mb-2 flex items-center gap-2">
                <BookOpen className="w-4 h-4 text-emerald-500" />
                目标职位描述（JD）
                <span className="text-xs font-normal text-slate-400 ml-auto">建议 50 字以上</span>
              </h2>
              <textarea
                value={jdText}
                onChange={(e) => setJdText(e.target.value)}
                placeholder="粘贴目标岗位的 JD，AI 会从中提取关键词并调整简历重点..."
                rows={4}
                className="w-full px-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-white placeholder-slate-400 resize-none focus:outline-none focus:ring-2 focus:ring-primary-500 focus:border-transparent"
              />
            </div>
          )}

          {/* Resume Text Input */}
          <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-5">
            <div className="flex items-center justify-between mb-2">
              <h2 className="text-sm font-semibold text-slate-900 dark:text-white flex items-center gap-2">
                <FileText className="w-4 h-4 text-slate-500" />
                简历原文
                <span className="text-xs font-normal text-slate-400">
                  {resumeText.length} 字
                </span>
              </h2>
              {resumeText && (
                <button
                  onClick={() => { setResumeText(''); setResult(null); }}
                  className="text-xs text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                >
                  清空
                </button>
              )}
            </div>
            <textarea
              value={resumeText}
              onChange={(e) => setResumeText(e.target.value)}
              placeholder="粘贴你的简历全文，AI 会逐行分析并改写...\n\n提示：建议包含项目经历、实习经历、专业技能、教育经历等完整板块"
              rows={16}
              className="w-full px-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm text-slate-900 dark:text-white placeholder-slate-400 resize-none focus:outline-none focus:ring-2 focus:ring-primary-500 focus:border-transparent font-mono leading-relaxed"
            />
          </div>

          {/* Action Button */}
          <div className="flex gap-3">
            <button
              onClick={handleRewrite}
              disabled={loading || !resumeText.trim()}
              className="flex-1 px-6 py-3.5 bg-gradient-to-r from-orange-500 to-pink-500 text-white rounded-xl font-semibold flex items-center justify-center gap-2 hover:shadow-lg hover:shadow-orange-500/30 transition-all disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {loading ? (
                <>
                  <Loader2 className="w-5 h-5 animate-spin" />
                  AI 正在改写...
                </>
              ) : (
                <>
                  <Sparkles className="w-5 h-5" />
                  开始改写
                  <span className="text-xs opacity-70">(Ctrl+Enter)</span>
                </>
              )}
            </button>
            {result && (
              <button
                onClick={handleUseAll}
                className="px-4 py-3.5 bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 rounded-xl font-medium flex items-center gap-2 hover:bg-slate-200 dark:hover:bg-slate-700 transition-colors"
              >
                <ArrowLeftRight className="w-4 h-4" />
                应用全部
              </button>
            )}
          </div>

          {/* Error */}
          {error && (
            <div className="flex items-center gap-2 px-4 py-3 bg-red-50 dark:bg-red-900/20 border border-red-200 dark:border-red-800 rounded-xl text-red-700 dark:text-red-300 text-sm">
              <AlertCircle className="w-4 h-4 flex-shrink-0" />
              {error}
            </div>
          )}
        </div>

        {/* Right Panel: Result */}
        <div className="space-y-4">
          {!result && !loading && (
            <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-8 text-center">
              <div className="w-16 h-16 mx-auto mb-4 bg-gradient-to-br from-orange-100 to-pink-100 dark:from-orange-900/20 dark:to-pink-900/20 rounded-2xl flex items-center justify-center">
                <FileText className="w-8 h-8 text-orange-500" />
              </div>
              <h3 className="text-lg font-semibold text-slate-900 dark:text-white mb-2">
                等待 AI 改写
              </h3>
              <p className="text-sm text-slate-500 dark:text-slate-400 max-w-sm mx-auto">
                在左侧粘贴简历内容，选择改写模式，点击"开始改写"按钮。AI 会逐行诊断并给出改写建议。
              </p>
            </div>
          )}

          {loading && (
            <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-8 text-center">
              <Loader2 className="w-10 h-10 mx-auto text-primary-500 animate-spin mb-4" />
              <h3 className="text-lg font-semibold text-slate-900 dark:text-white mb-2">
                AI 正在改写你的简历
              </h3>
              <p className="text-sm text-slate-500 dark:text-slate-400">
                分析简历结构，识别需要改写的条目，生成深度建议...
              </p>
            </div>
          )}

          {result && !loading && (
            <>
              {/* Summary Card */}
              <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-5">
                <div className="flex items-center justify-between mb-3">
                  <h2 className="text-sm font-semibold text-slate-900 dark:text-white flex items-center gap-2">
                    <Sparkles className="w-4 h-4 text-orange-500" />
                    改写总结
                  </h2>
                  <span className="px-2.5 py-1 bg-orange-100 dark:bg-orange-900/30 text-orange-700 dark:text-orange-300 rounded-full text-xs font-medium">
                    共 {result.rewriteCount} 处改写
                  </span>
                </div>
                <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                  {result.overallSummary}
                </p>
                {result.jdKeywords.length > 0 && (
                  <div className="mt-3 pt-3 border-t border-slate-100 dark:border-slate-700">
                    <div className="text-xs text-slate-400 mb-1.5">JD 关键词提取</div>
                    <div className="flex flex-wrap gap-1.5">
                      {result.jdKeywords.map((kw, i) => (
                        <span key={i} className="px-2 py-0.5 bg-emerald-50 dark:bg-emerald-900/30 text-emerald-700 dark:text-emerald-300 rounded text-xs">
                          {kw}
                        </span>
                      ))}
                    </div>
                  </div>
                )}
              </div>

              {/* Overall Suggestions */}
              {result.overallSuggestions.length > 0 && (
                <div className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 p-5">
                  <h2 className="text-sm font-semibold text-slate-900 dark:text-white mb-3 flex items-center gap-2">
                    <CheckCircle2 className="w-4 h-4 text-emerald-500" />
                    整体改进建议
                  </h2>
                  <ul className="space-y-2">
                    {result.overallSuggestions.map((suggestion, i) => (
                      <li key={i} className="flex items-start gap-2 text-sm text-slate-600 dark:text-slate-300">
                        <span className="flex-shrink-0 w-5 h-5 bg-emerald-100 dark:bg-emerald-900/30 text-emerald-700 dark:text-emerald-300 rounded-full flex items-center justify-center text-xs font-medium">
                          {i + 1}
                        </span>
                        <span className="leading-relaxed">{suggestion}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {/* Rewrite Items */}
              {result.rewrites.length > 0 && (
                <div className="space-y-3">
                  <h2 className="text-sm font-semibold text-slate-900 dark:text-white flex items-center gap-2 px-1">
                    <ArrowLeftRight className="w-4 h-4 text-primary-500" />
                    逐行改写建议
                  </h2>
                  {result.rewrites.map((item, idx) => (
                    <div
                      key={idx}
                      className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-100 dark:border-slate-700 overflow-hidden"
                    >
                      {/* Header: Section tag + Mode tag */}
                      <div className="flex items-center gap-2 px-5 py-3 bg-slate-50 dark:bg-slate-800/50 border-b border-slate-100 dark:border-slate-700">
                        <span className="px-2 py-0.5 bg-slate-200 dark:bg-slate-700 text-slate-600 dark:text-slate-300 rounded text-xs font-medium">
                          {item.section}
                        </span>
                        <span className="px-2 py-0.5 bg-orange-100 dark:bg-orange-900/30 text-orange-700 dark:text-orange-300 rounded text-xs">
                          {item.mode}
                        </span>
                      </div>

                      {/* Content */}
                      <div className="p-5 space-y-3">
                        {/* Original */}
                        <div>
                          <div className="text-xs text-slate-400 mb-1 font-medium">原文</div>
                          <div className="text-sm text-slate-500 dark:text-slate-400 bg-slate-50 dark:bg-slate-800/50 rounded-lg px-3 py-2 font-mono leading-relaxed line-through decoration-slate-300 dark:decoration-slate-600">
                            {item.original}
                          </div>
                        </div>

                        {/* Rewritten */}
                        <div>
                          <div className="flex items-center justify-between mb-1">
                            <div className="text-xs text-primary-500 mb-1 font-medium">改写后</div>
                            <button
                              onClick={() => handleCopy(item.rewritten, idx)}
                              className="text-xs text-slate-400 hover:text-primary-500"
                            >
                              {copiedIdx === idx ? '已复制 ✓' : '复制'}
                            </button>
                          </div>
                          <div className="text-sm text-slate-900 dark:text-white bg-gradient-to-r from-primary-50 to-orange-50 dark:from-primary-900/20 dark:to-orange-900/20 rounded-lg px-3 py-2 font-mono leading-relaxed">
                            {item.rewritten}
                          </div>
                        </div>

                        {/* Reason */}
                        <div className="text-xs text-slate-500 dark:text-slate-400 bg-amber-50 dark:bg-amber-900/10 rounded-lg px-3 py-2 border-l-2 border-amber-300 dark:border-amber-700">
                          <span className="font-medium text-amber-700 dark:text-amber-400">改写理由：</span>
                          {item.reason}
                        </div>

                        {/* Pattern */}
                        {item.suggestedPattern && (
                          <div className="text-xs text-slate-500 dark:text-slate-400 bg-primary-50 dark:bg-primary-900/10 rounded-lg px-3 py-2 border-l-2 border-primary-300 dark:border-primary-700">
                            <span className="font-medium text-primary-700 dark:text-primary-400">参考句式：</span>
                            <span className="font-mono">{item.suggestedPattern}</span>
                          </div>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
}
