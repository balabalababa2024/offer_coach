package interview.guide.modules.voiceinterview.service;

import interview.guide.common.evaluation.EvaluationReport;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.voiceinterview.dto.WrongQuestionDTO;
import interview.guide.modules.voiceinterview.model.VoiceInterviewEvaluationEntity;
import interview.guide.modules.voiceinterview.model.VoiceInterviewSessionEntity;
import interview.guide.modules.voiceinterview.model.WrongQuestionMarkEntity;
import interview.guide.modules.voiceinterview.repository.VoiceInterviewEvaluationRepository;
import interview.guide.modules.voiceinterview.repository.VoiceInterviewSessionRepository;
import interview.guide.modules.voiceinterview.repository.WrongQuestionMarkRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 错题清单：自动聚合评分 < 60 的题，并合并用户手动标记。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WrongQuestionService {

    private static final int WRONG_SCORE_THRESHOLD = 60;

    private final VoiceInterviewSessionRepository sessionRepository;
    private final VoiceInterviewEvaluationRepository evaluationRepository;
    private final WrongQuestionMarkRepository markRepository;
    private final ObjectMapper objectMapper;

    public List<WrongQuestionDTO> list(String userId, String sort) {
        List<VoiceInterviewSessionEntity> sessions =
            sessionRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        Map<String, Entry> entries = new LinkedHashMap<>();

        List<Long> sessionIds = sessions.stream()
            .map(VoiceInterviewSessionEntity::getId)
            .toList();

        if (!sessionIds.isEmpty()) {
            for (VoiceInterviewEvaluationEntity evaluation
                : evaluationRepository.findBySessionIdIn(sessionIds)) {
                mergeEvaluation(entries, evaluation);
            }
        }

        for (WrongQuestionMarkEntity mark : markRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            String question = trimToNull(mark.getQuestionText());
            if (question == null) {
                continue;
            }
            Entry entry = entries.computeIfAbsent(
                key(question, mark.getCategory()),
                ignored -> new Entry(question, mark.getCategory()));
            entry.errorCount++;
            entry.lastWrongAt = later(entry.lastWrongAt, mark.getCreatedAt());
            entry.lastSessionId = mark.getSessionId();
            entry.manual = true;
        }

        Comparator<Entry> byDate = Comparator
            .comparing((Entry entry) -> entry.lastWrongAt,
                Comparator.nullsLast(Comparator.naturalOrder()))
            .reversed();
        Comparator<Entry> comparator = "date".equalsIgnoreCase(sort)
            ? byDate
            : Comparator.comparingInt((Entry entry) -> entry.errorCount).reversed()
                .thenComparing(byDate);

        return entries.values().stream()
            .sorted(comparator)
            .map(Entry::toDTO)
            .toList();
    }

    @Transactional
    public void mark(String userId, Long sessionId, Integer questionIndex,
                     String question, String category) {
        if (sessionId == null || questionIndex == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "会话和题目序号不能为空");
        }
        sessionRepository.findById(sessionId)
            .filter(session -> userId.equals(session.getUserId()))
            .orElseThrow(() -> new BusinessException(ErrorCode.VOICE_SESSION_NOT_FOUND,
                "语音面试会话不存在: " + sessionId));

        WrongQuestionMarkEntity mark = markRepository
            .findByUserIdAndSessionIdAndQuestionIndex(userId, sessionId, questionIndex)
            .orElseGet(() -> WrongQuestionMarkEntity.builder()
                .userId(userId)
                .sessionId(sessionId)
                .questionIndex(questionIndex)
                .build());
        mark.setQuestionText(question);
        mark.setCategory(category);
        markRepository.save(mark);
        log.info("手动标记错题: user={}, session={}, questionIndex={}",
            userId, sessionId, questionIndex);
    }

    @Transactional
    public void unmark(String userId, Long sessionId, Integer questionIndex) {
        markRepository.deleteByUserIdAndSessionIdAndQuestionIndex(
            userId, sessionId, questionIndex);
    }

    private void mergeEvaluation(Map<String, Entry> entries,
                                 VoiceInterviewEvaluationEntity evaluation) {
        if (evaluation.getQuestionEvaluationsJson() == null) {
            return;
        }
        List<EvaluationReport.QuestionEvaluation> questions;
        try {
            questions = objectMapper.readValue(
                evaluation.getQuestionEvaluationsJson(),
                new TypeReference<List<EvaluationReport.QuestionEvaluation>>() {});
        } catch (Exception e) {
            log.warn("解析语音评估题目失败: sessionId={}, error={}",
                evaluation.getSessionId(), e.getMessage());
            return;
        }

        LocalDateTime at = evaluation.getInterviewDate() != null
            ? evaluation.getInterviewDate() : evaluation.getCreatedAt();

        for (EvaluationReport.QuestionEvaluation question : questions) {
            if (question.score() >= WRONG_SCORE_THRESHOLD) {
                continue;
            }
            String text = trimToNull(question.question());
            if (text == null) {
                continue;
            }
            Entry entry = entries.computeIfAbsent(
                key(text, question.category()),
                ignored -> new Entry(text, question.category()));
            entry.errorCount++;
            entry.lastWrongAt = later(entry.lastWrongAt, at);
            entry.lastSessionId = evaluation.getSessionId();
        }
    }

    private String key(String question, String category) {
        return question.trim() + "\u0000" + (category == null ? "" : category.trim());
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private LocalDateTime later(LocalDateTime current, LocalDateTime candidate) {
        if (candidate == null) {
            return current;
        }
        return current == null || candidate.isAfter(current) ? candidate : current;
    }

    private static final class Entry {
        private final String question;
        private final String category;
        private int errorCount;
        private LocalDateTime lastWrongAt;
        private Long lastSessionId;
        private boolean manual;

        private Entry(String question, String category) {
            this.question = question;
            this.category = category;
        }

        private WrongQuestionDTO toDTO() {
            return new WrongQuestionDTO(
                question, category, errorCount, lastWrongAt, lastSessionId, manual);
        }
    }
}
