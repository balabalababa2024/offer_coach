import { request } from './request';

export interface WrongQuestion {
  question: string;
  category: string | null;
  errorCount: number;
  lastWrongAt: string | null;
  lastSessionId: number | null;
  manual: boolean;
}

export const wrongQuestionApi = {
  async list(sort: 'count' | 'date'): Promise<WrongQuestion[]> {
    return request.get<WrongQuestion[]>(
      `/api/voice-interview/wrong-questions?sort=${sort}`
    );
  },

  async mark(
    sessionId: number,
    questionIndex: number,
    question: string,
    category?: string | null
  ): Promise<void> {
    return request.post('/api/voice-interview/wrong-questions', {
      sessionId,
      questionIndex,
      question,
      category,
    });
  },

  async unmark(sessionId: number, questionIndex: number): Promise<void> {
    return request.delete(
      `/api/voice-interview/wrong-questions/${sessionId}/${questionIndex}`
    );
  },
};
