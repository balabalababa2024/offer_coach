import { request } from './request';

export type AudioImportStatus = 'UPLOADED' | 'PROCESSING' | 'COMPLETED' | 'FAILED';

export interface AudioImportItem {
  id: number;
  filename: string;
  fileSize: number;
  contentType: string;
  status: AudioImportStatus;
  transcript: string | null;
  error: string | null;
  createdAt: string;
  completedAt: string | null;
}

export const audioImportApi = {
  async upload(file: File): Promise<AudioImportItem> {
    const form = new FormData();
    form.append('file', file);
    return request.post<AudioImportItem>('/api/voice-interview/imports', form);
  },

  async list(): Promise<AudioImportItem[]> {
    return request.get<AudioImportItem[]>('/api/voice-interview/imports');
  },

  async get(id: number): Promise<AudioImportItem> {
    return request.get<AudioImportItem>(`/api/voice-interview/imports/${id}`);
  },

  async delete(id: number): Promise<void> {
    return request.delete(`/api/voice-interview/imports/${id}`);
  },
};
