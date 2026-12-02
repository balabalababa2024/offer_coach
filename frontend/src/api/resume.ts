import { request } from './request';
import type { UploadResponse } from '../types/resume';

/** 改写模式枚举（后端 ResumeRewriteService.MODE_DESCRIPTIONS key） */
export type RewriteMode = 'STAR' | 'QUANTIFY' | 'JD_MATCH' | 'ATS' | 'COMPREHENSIVE';

export interface RewriteItem {
  section: string;
  mode: string;
  original: string;
  rewritten: string;
  reason: string;
  suggestedPattern: string;
}

export interface ResumeRewriteResponse {
  overallSummary: string;
  rewriteCount: number;
  rewrites: RewriteItem[];
  overallSuggestions: string[];
  jdKeywords: string[];
}

export interface ResumeRewriteRequest {
  resumeText: string;
  mode?: RewriteMode;
  jdText?: string;
}

export const resumeApi = {
  /**
   * 上传简历并获取分析结果
   */
  async uploadAndAnalyze(file: File): Promise<UploadResponse> {
    const formData = new FormData();
    formData.append('file', file);
    return request.upload<UploadResponse>('/api/resumes/upload', formData);
  },

  /**
   * 健康检查
   */
  async healthCheck(): Promise<{ status: string; service: string }> {
    return request.get('/api/resumes/health');
  },

  /**
   * 获取简历改写支持的模式列表
   */
  async getRewriteModes(): Promise<Record<string, string>> {
    return request.get('/api/resumes/rewrite-modes');
  },

  /**
   * 简历改写（直接传文本）
   */
  async rewrite(params: ResumeRewriteRequest): Promise<ResumeRewriteResponse> {
    return request.post('/api/resumes/rewrite', params);
  },

  /**
   * 简历改写（基于已上传的简历 ID）
   */
  async rewriteExisting(resumeId: number, params?: { mode?: RewriteMode; jdText?: string }): Promise<ResumeRewriteResponse> {
    return request.post(`/api/resumes/${resumeId}/rewrite`, params ?? {});
  },
};
