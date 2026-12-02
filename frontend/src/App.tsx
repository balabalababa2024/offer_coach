import { BrowserRouter, Navigate, Route, Routes, useNavigate, useOutletContext, useParams } from 'react-router-dom';
import Layout from './components/Layout';
import { Suspense, lazy } from 'react';
import { AuthProvider } from './context/AuthContext';
import { ProtectedRoute } from './components/ProtectedRoute';
import { ErrorBoundary } from './components/ErrorBoundary';

// Auth 页面（不在 Layout 里）
const LoginPage = lazy(() => import('./pages/LoginPage'));
const RegisterPage = lazy(() => import('./pages/RegisterPage'));

// Lazy load components
const UploadPage = lazy(() => import('./pages/UploadPage'));
const HistoryList = lazy(() => import('./pages/HistoryPage'));
const ResumeDetailPage = lazy(() => import('./pages/ResumeDetailPage'));
const InterviewHistoryPage = lazy(() => import('./pages/InterviewHistoryPage'));
const VoiceInterviewPage = lazy(() => import('./pages/VoiceInterviewPage'));
const VoiceInterviewEvaluationPage = lazy(() => import('./pages/VoiceInterviewEvaluationPage'));
const AudioImportPage = lazy(() => import('./pages/AudioImportPage'));
const WrongQuestionsPage = lazy(() => import('./pages/WrongQuestionsPage'));
const InterviewSchedulePage = lazy(() => import('./pages/InterviewSchedulePage'));
const SettingsPage = lazy(() => import('./pages/SettingsPage'));
const ResumeRewritePage = lazy(() => import('./pages/ResumeRewritePage'));

// Loading component
const Loading = () => (
  <div className="flex flex-col items-center justify-center min-h-[50vh] gap-3">
    <div className="w-10 h-10 border-3 border-slate-200 border-t-primary-500 rounded-full animate-spin" />
    <p className="text-sm text-slate-500 dark:text-slate-400">页面加载中...</p>
  </div>
);

// 上传页面包装器
function UploadPageWrapper() {
  const navigate = useNavigate();

  const handleUploadComplete = (resumeId: number) => {
    // 异步模式：上传成功后跳转到简历库，让用户在列表中查看分析状态
    navigate('/history', { state: { newResumeId: resumeId } });
  };

  return <UploadPage onUploadComplete={handleUploadComplete} />;
}

// 历史记录列表包装器
function HistoryListWrapper() {
  const navigate = useNavigate();

  const handleSelectResume = (id: number) => {
    navigate(`/history/${id}`);
  };

  return <HistoryList onSelectResume={handleSelectResume} />;
}

// 简历详情包装器
function ResumeDetailWrapper() {
  const { resumeId } = useParams<{ resumeId: string }>();
  const navigate = useNavigate();
  const { openInterviewModalWithResume } = useOutletContext<{ openInterviewModalWithResume: (resumeId: number) => void }>();

  if (!resumeId) {
    return <Navigate to="/history" replace />;
  }

  const handleBack = () => {
    navigate('/history');
  };

  const handleStartInterview = (id: number) => {
    openInterviewModalWithResume(id);
  };

  return (
    <ResumeDetailPage
      resumeId={parseInt(resumeId, 10)}
      onBack={handleBack}
      onStartInterview={handleStartInterview}
    />
  );
}

function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <ErrorBoundary>
          <Suspense fallback={<Loading />}>
            <Routes>
            {/* 认证页面（不需要 Layout） */}
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />

            {/* 需要登录的主应用 */}
            <Route
              path="/"
              element={
                <ProtectedRoute>
                  <Layout />
                </ProtectedRoute>
              }
            >
              {/* 默认重定向到简历管理页面 */}
              <Route index element={<Navigate to="/history" replace />} />

            {/* 上传页面 */}
            <Route path="upload" element={<UploadPageWrapper />} />

            {/* 历史记录列表（简历库） */}
            <Route path="history" element={<HistoryListWrapper />} />

            {/* 简历改稿工坊 */}
            <Route path="resume-rewrite" element={<ResumeRewritePage />} />

            {/* 简历详情 */}
            <Route path="history/:resumeId" element={<ResumeDetailWrapper />} />

            {/* 面试记录列表 */}
            <Route path="interviews" element={<InterviewHistoryWrapper />} />

            {/* 错题清单 */}
            <Route path="wrong-questions" element={<WrongQuestionsPage />} />

            {/* 语音面试 */}
            <Route path="voice-interview" element={<VoiceInterviewPageWrapper />} />

            {/* 语音面试评估报告 */}
            <Route path="voice-interview/:sessionId/evaluation" element={<VoiceInterviewEvaluationPage />} />

            {/* 外部录音导入 / 转写复盘 */}
            <Route path="audio-import" element={<AudioImportPage />} />

            {/* 面试日程管理 */}
            <Route path="interview-schedule" element={<InterviewSchedulePage />} />

            {/* 设置 */}
            <Route path="settings" element={<SettingsPage />} />
          </Route>

            </Routes>
          </Suspense>
        </ErrorBoundary>
      </BrowserRouter>
    </AuthProvider>
  );
}

// 面试记录页面包装器
function InterviewHistoryWrapper() {
  const navigate = useNavigate();

  const handleBack = () => {
    navigate('/history');
  };

  return <InterviewHistoryPage onBack={handleBack} />;
}

// 语音面试页面包装器
function VoiceInterviewPageWrapper() {
  return <VoiceInterviewPage />;
}

export default App;
