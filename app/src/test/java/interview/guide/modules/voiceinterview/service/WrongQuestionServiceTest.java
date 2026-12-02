package interview.guide.modules.voiceinterview.service;

import interview.guide.common.evaluation.EvaluationReport;
import interview.guide.modules.voiceinterview.dto.WrongQuestionDTO;
import interview.guide.modules.voiceinterview.model.VoiceInterviewEvaluationEntity;
import interview.guide.modules.voiceinterview.model.VoiceInterviewSessionEntity;
import interview.guide.modules.voiceinterview.model.WrongQuestionMarkEntity;
import interview.guide.modules.voiceinterview.repository.VoiceInterviewEvaluationRepository;
import interview.guide.modules.voiceinterview.repository.VoiceInterviewSessionRepository;
import interview.guide.modules.voiceinterview.repository.WrongQuestionMarkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("错题清单聚合")
class WrongQuestionServiceTest {

    private static final String USER_ID = "user-1";
    private static final LocalDateTime JAN_1 = LocalDateTime.of(2026, 1, 1, 10, 0);
    private static final LocalDateTime JAN_3 = LocalDateTime.of(2026, 1, 3, 10, 0);
    private static final LocalDateTime JAN_4 = LocalDateTime.of(2026, 1, 4, 10, 0);
    private static final LocalDateTime JAN_5 = LocalDateTime.of(2026, 1, 5, 10, 0);
    private static final LocalDateTime JAN_10 = LocalDateTime.of(2026, 1, 10, 10, 0);

    private final VoiceInterviewSessionRepository sessionRepository =
        mock(VoiceInterviewSessionRepository.class);
    private final VoiceInterviewEvaluationRepository evaluationRepository =
        mock(VoiceInterviewEvaluationRepository.class);
    private final WrongQuestionMarkRepository markRepository =
        mock(WrongQuestionMarkRepository.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private WrongQuestionService service;

    @BeforeEach
    void setUp() {
        service = new WrongQuestionService(
            sessionRepository, evaluationRepository, markRepository, objectMapper);
    }

    @Test
    @DisplayName("自动聚合低分题，合并手动标记，按错误次数排序")
    void aggregatesLowScoreQuestionsAndManualMarks() throws Exception {
        when(sessionRepository.findByUserIdOrderByUpdatedAtDesc(USER_ID))
            .thenReturn(List.of(session(1L), session(2L)));
        when(evaluationRepository.findBySessionIdIn(List.of(1L, 2L)))
            .thenReturn(List.of(
                evaluation(1L, JAN_1,
                    question("Q1", "Java", 40),
                    question("Q2", "Java", 80)),
                evaluation(2L, JAN_3,
                    question("Q1", "Java", 50),
                    question("Q3", "项目", 30))));
        when(markRepository.findByUserIdOrderByCreatedAtDesc(USER_ID))
            .thenReturn(List.of(
                mark(1L, "Q1", "Java", JAN_5),
                mark(2L, "Q4", "项目", JAN_4)));

        List<WrongQuestionDTO> result = service.list(USER_ID, "count");

        assertThat(result).extracting(WrongQuestionDTO::question)
            .containsExactly("Q1", "Q4", "Q3");
        assertThat(result.get(0).errorCount()).isEqualTo(3);
        assertThat(result.get(0).manual()).isTrue();
        assertThat(result.get(0).lastWrongAt()).isEqualTo(JAN_5);
        assertThat(result.get(1).errorCount()).isEqualTo(1);
        assertThat(result.get(1).manual()).isTrue();
        assertThat(result.get(2).manual()).isFalse();
        assertThat(result).extracting(WrongQuestionDTO::question)
            .doesNotContain("Q2");
    }

    @Test
    @DisplayName("按最近错误日期排序")
    void sortsByDate() throws Exception {
        when(sessionRepository.findByUserIdOrderByUpdatedAtDesc(USER_ID))
            .thenReturn(List.of(session(1L), session(2L)));
        when(evaluationRepository.findBySessionIdIn(List.of(1L, 2L)))
            .thenReturn(List.of(
                evaluation(1L, JAN_1,
                    question("Q1", "Java", 40),
                    question("Q2", "Java", 80)),
                evaluation(2L, JAN_3,
                    question("Q1", "Java", 50),
                    question("Q3", "项目", 30))));
        when(markRepository.findByUserIdOrderByCreatedAtDesc(USER_ID))
            .thenReturn(List.of(
                mark(1L, "Q1", "Java", JAN_5),
                mark(2L, "Q4", "项目", JAN_4),
                mark(2L, "Q3", "项目", JAN_10)));

        List<WrongQuestionDTO> result = service.list(USER_ID, "date");

        assertThat(result).extracting(WrongQuestionDTO::question)
            .containsExactly("Q3", "Q1", "Q4");
    }

    @Test
    @DisplayName("评估 JSON 解析失败时仍返回手动标记")
    void malformedEvaluationJsonDoesNotBreakManualMarks() {
        when(sessionRepository.findByUserIdOrderByUpdatedAtDesc(USER_ID))
            .thenReturn(List.of(session(1L)));
        when(evaluationRepository.findBySessionIdIn(List.of(1L)))
            .thenReturn(List.of(VoiceInterviewEvaluationEntity.builder()
                .sessionId(1L)
                .questionEvaluationsJson("{not-json")
                .createdAt(JAN_1)
                .build()));
        when(markRepository.findByUserIdOrderByCreatedAtDesc(USER_ID))
            .thenReturn(List.of(mark(1L, "Q1", "Java", JAN_5)));

        List<WrongQuestionDTO> result = service.list(USER_ID, "count");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).question()).isEqualTo("Q1");
        assertThat(result.get(0).errorCount()).isEqualTo(1);
        assertThat(result.get(0).manual()).isTrue();
    }

    private VoiceInterviewSessionEntity session(Long id) {
        return VoiceInterviewSessionEntity.builder()
            .id(id)
            .userId(USER_ID)
            .roleType("java")
            .build();
    }

    private VoiceInterviewEvaluationEntity evaluation(
        Long sessionId, LocalDateTime date,
        EvaluationReport.QuestionEvaluation... questions) throws Exception {
        return VoiceInterviewEvaluationEntity.builder()
            .sessionId(sessionId)
            .questionEvaluationsJson(objectMapper.writeValueAsString(List.of(questions)))
            .interviewDate(date)
            .createdAt(date)
            .build();
    }

    private EvaluationReport.QuestionEvaluation question(
        String text, String category, int score) {
        return new EvaluationReport.QuestionEvaluation(
            0, text, category, "answer", score, "feedback");
    }

    private WrongQuestionMarkEntity mark(
        Long sessionId, String question, String category, LocalDateTime at) {
        return WrongQuestionMarkEntity.builder()
            .userId(USER_ID)
            .sessionId(sessionId)
            .questionIndex(0)
            .questionText(question)
            .category(category)
            .createdAt(at)
            .build();
    }
}
