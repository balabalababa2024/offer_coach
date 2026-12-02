package interview.guide.common.evaluation;

import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.evaluation.EvaluationReport.CategoryScore;
import interview.guide.common.evaluation.EvaluationReport.QuestionEvaluation;
import interview.guide.common.evaluation.EvaluationReport.ReferenceAnswer;
import interview.guide.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 统一面试评估服务
 * 文字面试和语音面试共用的评估逻辑：分批评估 + 结构化输出 + 二次汇总 + 降级兜底
 *
 * 支持按 skill 类型选择评估 Prompt：
 * - technical（默认）：准确性/完整性/深度/表达 技术面试维度
 * - behavioral / hr：STAR 法则、真诚度、行动细节 行为面维度
 */
@Service
public class UnifiedEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(UnifiedEvaluationService.class);
    private static final int MAX_REFERENCE_CONTEXT_CHARS = 6000;

    private final PromptBundle defaultBundle;
    private final PromptBundle behavioralBundle;
    private final BeanOutputConverter<BatchReportDTO> outputConverter;
    private final BeanOutputConverter<SummaryDTO> summaryOutputConverter;
    private final StructuredOutputInvoker structuredOutputInvoker;
    private final int evaluationBatchSize;
    private final CoVeVerificationService coVeVerificationService;
    private final InterviewEvaluationProperties evaluationProperties;
    private final ObjectMapper objectMapper;

    // 批次评估结果
    private record BatchReportDTO(
        int overallScore,
        String overallFeedback,
        List<String> strengths,
        List<String> improvements,
        List<QuestionEvalDTO> questionEvaluations
    ) {}

    private record QuestionEvalDTO(
        int questionIndex,
        int score,
        String feedback,
        String referenceAnswer,
        List<String> keyPoints
    ) {}

    private record BatchResult(
        int startIndex,
        int endIndex,
        BatchReportDTO report
    ) {}

    private record SummaryDTO(
        String overallFeedback,
        List<String> strengths,
        List<String> improvements
    ) {}

    /** 按 evaluationType 选择的 Prompt 模板集合 */
    private record PromptBundle(
        PromptTemplate systemPromptTemplate,
        PromptTemplate userPromptTemplate,
        PromptTemplate summarySystemPromptTemplate,
        PromptTemplate summaryUserPromptTemplate
    ) {}

    public UnifiedEvaluationService(
            StructuredOutputInvoker structuredOutputInvoker,
            ResourceLoader resourceLoader,
            InterviewEvaluationProperties evaluationProperties,
            CoVeVerificationService coVeVerificationService,
            ObjectMapper objectMapper) throws IOException {
        this.structuredOutputInvoker = structuredOutputInvoker;
        this.evaluationProperties = evaluationProperties;
        this.coVeVerificationService = coVeVerificationService;
        this.objectMapper = objectMapper;

        // 默认技术面试模板
        this.defaultBundle = new PromptBundle(
            new PromptTemplate(loadPrompt(resourceLoader, evaluationProperties.getSystemPromptPath())),
            new PromptTemplate(loadPrompt(resourceLoader, evaluationProperties.getUserPromptPath())),
            new PromptTemplate(loadPrompt(resourceLoader, evaluationProperties.getSummarySystemPromptPath())),
            new PromptTemplate(loadPrompt(resourceLoader, evaluationProperties.getSummaryUserPromptPath()))
        );

        // 行为面/HR 面模板
        InterviewEvaluationProperties.BehavioralPromptPaths bp = evaluationProperties.getBehavioral();
        this.behavioralBundle = new PromptBundle(
            new PromptTemplate(loadPrompt(resourceLoader, bp.getSystemPromptPath())),
            new PromptTemplate(loadPrompt(resourceLoader, bp.getUserPromptPath())),
            new PromptTemplate(loadPrompt(resourceLoader, bp.getSummarySystemPromptPath())),
            new PromptTemplate(loadPrompt(resourceLoader, bp.getSummaryUserPromptPath()))
        );

        this.outputConverter = new BeanOutputConverter<>(BatchReportDTO.class);
        this.summaryOutputConverter = new BeanOutputConverter<>(SummaryDTO.class);
        this.evaluationBatchSize = Math.max(1, evaluationProperties.getBatchSize());
    }

    private PromptBundle resolveBundle(String evaluationType) {
        if (evaluationType != null && !evaluationType.isBlank()
                && ("behavioral".equalsIgnoreCase(evaluationType) || "hr".equalsIgnoreCase(evaluationType))) {
            return behavioralBundle;
        }
        return defaultBundle;
    }

    /**
     * 评估面试问答（文字和语音通用），使用技术面试评估维度
     */
    public EvaluationReport evaluate(ChatClient chatClient,
                                     String sessionId,
                                     List<QaRecord> qaRecords,
                                     String resumeText) {
        return evaluate(chatClient, sessionId, qaRecords, resumeText, null, "technical");
    }

    public EvaluationReport evaluate(ChatClient chatClient,
                                     String sessionId,
                                     List<QaRecord> qaRecords,
                                     String resumeText,
                                     String referenceContext) {
        return evaluate(chatClient, sessionId, qaRecords, resumeText, referenceContext, "technical");
    }

    /**
     * 评估面试问答，支持指定 skill 类型以选择不同的评估维度（technical / behavioral / hr）
     */
    public EvaluationReport evaluate(ChatClient chatClient,
                                     String sessionId,
                                     List<QaRecord> qaRecords,
                                     String resumeText,
                                     String referenceContext,
                                     String evaluationType) {
        log.info("开始评估面试: sessionId={}, 共{}题, evaluationType={}",
            sessionId, qaRecords.size(), evaluationType);

        PromptBundle bundle = resolveBundle(evaluationType);

        String resumeContext = resumeText != null ? resumeText : "";
        // 超长简历截断，保留前 3000 字符（约 1500~2000 tokens），避免极端情况下 token 消耗过大
        if (resumeContext.length() > 3000) {
            resumeContext = resumeContext.substring(0, 3000) + "\n...(简历内容过长，已截断)";
        }
        String referenceBaseline = referenceContext != null ? referenceContext.trim() : "";
        if (referenceBaseline.length() > MAX_REFERENCE_CONTEXT_CHARS) {
            referenceBaseline = referenceBaseline.substring(0, MAX_REFERENCE_CONTEXT_CHARS)
                + "\n...(参考基线过长，已截断)";
        }

        // 分批评估
        List<BatchResult> batchResults = evaluateInBatches(
            chatClient, sessionId, resumeContext, qaRecords, referenceBaseline, bundle
        );

        // 合并批次结果
        List<QuestionEvalDTO> mergedEvaluations = mergeQuestionEvaluations(batchResults);
        String fallbackFeedback = mergeOverallFeedback(batchResults);
        List<String> fallbackStrengths = mergeListItems(batchResults, true);
        List<String> fallbackImprovements = mergeListItems(batchResults, false);

        // CoVe-Lite 自校验：单次全量 LLM 检查草稿准确性，失败降级为原始草稿
        if (evaluationProperties.isCoveEnabled()) {
            mergedEvaluations = runCoVeVerification(
                chatClient, sessionId, mergedEvaluations, qaRecords,
                resumeContext, referenceBaseline
            );
        }

        // 二次汇总
        SummaryDTO summary = summarizeBatchResults(
            chatClient, sessionId, resumeContext, referenceBaseline, qaRecords,
            mergedEvaluations, fallbackFeedback, fallbackStrengths, fallbackImprovements,
            bundle
        );

        return buildReport(sessionId, qaRecords, mergedEvaluations,
            summary.overallFeedback(), summary.strengths(), summary.improvements());
    }

    private String loadPrompt(ResourceLoader resourceLoader, String path) throws IOException {
        Resource resource = resourceLoader.getResource(path);
        return resource.getContentAsString(StandardCharsets.UTF_8);
    }

    private List<BatchResult> evaluateInBatches(ChatClient chatClient, String sessionId,
                                                 String resumeContext, List<QaRecord> qaRecords,
                                                 String referenceContext, PromptBundle bundle) {
        List<BatchResult> results = new ArrayList<>();
        for (int start = 0; start < qaRecords.size(); start += evaluationBatchSize) {
            int end = Math.min(start + evaluationBatchSize, qaRecords.size());
            List<QaRecord> batch = qaRecords.subList(start, end);
            BatchReportDTO report = evaluateBatch(chatClient, sessionId, resumeContext, referenceContext, batch, bundle);
            results.add(new BatchResult(start, end, report));
        }
        return results;
    }

    private BatchReportDTO evaluateBatch(ChatClient chatClient, String sessionId,
                                          String resumeContext, String referenceContext,
                                          List<QaRecord> batch, PromptBundle bundle) {
        String qaRecords = buildQARecords(batch);
        String systemPrompt = bundle.systemPromptTemplate().render();

        Map<String, Object> variables = new HashMap<>();
        variables.put("resumeText", resumeContext);
        variables.put("qaRecords", qaRecords);
        variables.put("referenceContext",
            (referenceContext != null && !referenceContext.isBlank()) ? referenceContext : "无");
        String userPrompt = bundle.userPromptTemplate().render(variables);

        String systemPromptWithFormat = systemPrompt + "\n\n" + outputConverter.getFormat();
        try {
            return structuredOutputInvoker.invoke(
                chatClient, systemPromptWithFormat, userPrompt, outputConverter,
                ErrorCode.INTERVIEW_EVALUATION_FAILED, "批次评估失败：", "批次评估", log
            );
        } catch (Exception e) {
            log.error("批次评估失败: sessionId={}, batchSize={}, error={}",
                sessionId, batch.size(), e.getMessage(), e);
            // 返回空报告，让合并逻辑用零分兜底
            return null;
        }
    }

    private String buildQARecords(List<QaRecord> batch) {
        StringBuilder sb = new StringBuilder();
        for (QaRecord q : batch) {
            sb.append(String.format("问题%d [%s]: %s\n",
                q.questionIndex() + 1, q.category(), q.question()));
            sb.append(String.format("回答: %s\n\n",
                q.userAnswer() != null ? q.userAnswer() : "(未回答)"));
        }
        return sb.toString();
    }

    private List<QuestionEvalDTO> mergeQuestionEvaluations(List<BatchResult> batchResults) {
        List<QuestionEvalDTO> merged = new ArrayList<>();
        for (BatchResult result : batchResults) {
            int expectedSize = result.endIndex() - result.startIndex();
            List<QuestionEvalDTO> current =
                result.report() != null && result.report().questionEvaluations() != null
                    ? result.report().questionEvaluations()
                    : List.of();
            for (int i = 0; i < expectedSize; i++) {
                if (i < current.size() && current.get(i) != null) {
                    merged.add(current.get(i));
                } else {
                    merged.add(new QuestionEvalDTO(
                        result.startIndex() + i, 0,
                        "该题未成功生成评估结果，系统按 0 分处理。", "", List.of()
                    ));
                }
            }
        }
        return merged;
    }

    private String mergeOverallFeedback(List<BatchResult> batchResults) {
        String feedback = batchResults.stream()
            .map(BatchResult::report)
            .filter(r -> r != null && r.overallFeedback() != null && !r.overallFeedback().isBlank())
            .map(BatchReportDTO::overallFeedback)
            .collect(Collectors.joining("\n\n"));
        return feedback.isBlank() ? "本次面试已完成分批评估，但未生成有效综合评语。" : feedback;
    }

    private List<String> mergeListItems(List<BatchResult> batchResults, boolean strengthsMode) {
        Set<String> merged = new LinkedHashSet<>();
        for (BatchResult result : batchResults) {
            BatchReportDTO report = result.report();
            if (report == null) continue;
            List<String> items = strengthsMode ? report.strengths() : report.improvements();
            if (items == null) continue;
            items.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .forEach(merged::add);
        }
        return merged.stream().limit(8).toList();
    }

    private SummaryDTO summarizeBatchResults(
            ChatClient chatClient, String sessionId, String resumeContext, String referenceContext,
            List<QaRecord> qaRecords, List<QuestionEvalDTO> evaluations,
            String fallbackFeedback, List<String> fallbackStrengths, List<String> fallbackImprovements,
            PromptBundle bundle) {
        try {
            String summarySystem = bundle.summarySystemPromptTemplate().render();
            Map<String, Object> vars = new HashMap<>();
            vars.put("resumeText", resumeContext);
            vars.put("referenceContext",
                (referenceContext != null && !referenceContext.isBlank()) ? referenceContext : "无");
            vars.put("categorySummary", buildCategorySummary(qaRecords, evaluations));
            vars.put("questionHighlights", buildQuestionHighlights(qaRecords, evaluations));
            vars.put("fallbackOverallFeedback", fallbackFeedback);
            vars.put("fallbackStrengths", String.join("\n", fallbackStrengths));
            vars.put("fallbackImprovements", String.join("\n", fallbackImprovements));
            String summaryUser = bundle.summaryUserPromptTemplate().render(vars);

            String systemWithFormat = summarySystem + "\n\n" + summaryOutputConverter.getFormat();
            SummaryDTO dto = structuredOutputInvoker.invoke(
                chatClient, systemWithFormat, summaryUser, summaryOutputConverter,
                ErrorCode.INTERVIEW_EVALUATION_FAILED, "总结评估失败：", "总结评估", log
            );

            String feedback = dto != null && dto.overallFeedback() != null && !dto.overallFeedback().isBlank()
                ? dto.overallFeedback() : fallbackFeedback;
            List<String> strengths = sanitizeItems(dto != null ? dto.strengths() : null, fallbackStrengths);
            List<String> improvements = sanitizeItems(dto != null ? dto.improvements() : null, fallbackImprovements);
            return new SummaryDTO(feedback, strengths, improvements);
        } catch (Exception e) {
            log.warn("二次汇总评估失败，降级到批次聚合结果: sessionId={}, error={}", sessionId, e.getMessage());
            return new SummaryDTO(fallbackFeedback, fallbackStrengths, fallbackImprovements);
        }
    }

    private List<String> sanitizeItems(List<String> primary, List<String> fallback) {
        List<String> source = (primary != null && !primary.isEmpty()) ? primary : fallback;
        if (source == null || source.isEmpty()) return List.of();
        return source.stream()
            .filter(item -> item != null && !item.isBlank())
            .map(String::trim).distinct().limit(8).toList();
    }

    private EvaluationReport buildReport(String sessionId, List<QaRecord> qaRecords,
                                          List<QuestionEvalDTO> evaluations,
                                          String overallFeedback,
                                          List<String> strengths, List<String> improvements) {
        List<QuestionEvaluation> questionDetails = new ArrayList<>();
        List<ReferenceAnswer> referenceAnswers = new ArrayList<>();
        Map<String, List<Integer>> categoryScoresMap = new HashMap<>();

        long answeredCount = qaRecords.stream()
            .filter(q -> q.userAnswer() != null && !q.userAnswer().isBlank())
            .count();

        int evalSize = evaluations != null ? evaluations.size() : 0;

        for (int i = 0; i < qaRecords.size(); i++) {
            QaRecord q = qaRecords.get(i);
            QuestionEvalDTO eval = i < evalSize ? evaluations.get(i) : null;

            boolean hasAnswer = q.userAnswer() != null && !q.userAnswer().isBlank();
            int score = hasAnswer && eval != null ? eval.score() : 0;
            String feedback = eval != null && eval.feedback() != null
                ? eval.feedback() : "该题未成功生成评估反馈。";
            String refAnswer = eval != null && eval.referenceAnswer() != null
                ? eval.referenceAnswer() : "";
            List<String> keyPoints = eval != null && eval.keyPoints() != null
                ? eval.keyPoints() : List.of();

            questionDetails.add(new QuestionEvaluation(
                q.questionIndex(), q.question(), q.category(), q.userAnswer(), score, feedback
            ));
            referenceAnswers.add(new ReferenceAnswer(
                q.questionIndex(), q.question(), refAnswer, keyPoints
            ));
            categoryScoresMap.computeIfAbsent(q.category(), k -> new ArrayList<>()).add(score);
        }

        List<CategoryScore> categoryScores = categoryScoresMap.entrySet().stream()
            .map(e -> new CategoryScore(
                e.getKey(),
                (int) e.getValue().stream().mapToInt(Integer::intValue).average().orElse(0),
                e.getValue().size()
            ))
            .collect(Collectors.toList());

        int overallScore = answeredCount == 0 ? 0
            : (int) questionDetails.stream().mapToInt(QuestionEvaluation::score).average().orElse(0);

        return new EvaluationReport(
            sessionId, qaRecords.size(), overallScore, categoryScores, questionDetails,
            overallFeedback,
            strengths != null ? strengths : List.of(),
            improvements != null ? improvements : List.of(),
            referenceAnswers
        );
    }

    private String buildCategorySummary(List<QaRecord> qaRecords, List<QuestionEvalDTO> evaluations) {
        Map<String, List<Integer>> categoryScores = new HashMap<>();
        for (int i = 0; i < qaRecords.size(); i++) {
            QaRecord q = qaRecords.get(i);
            QuestionEvalDTO eval = i < evaluations.size() ? evaluations.get(i) : null;
            int score = 0;
            if (eval != null && q.userAnswer() != null && !q.userAnswer().isBlank()) {
                score = eval.score();
            }
            categoryScores.computeIfAbsent(q.category(), k -> new ArrayList<>()).add(score);
        }
        return categoryScores.entrySet().stream()
            .map(entry -> {
                int avg = (int) entry.getValue().stream().mapToInt(Integer::intValue).average().orElse(0);
                return String.format("- %s: 平均分 %d, 题数 %d", entry.getKey(), avg, entry.getValue().size());
            })
            .sorted()
            .collect(Collectors.joining("\n"));
    }

    private String buildQuestionHighlights(List<QaRecord> qaRecords, List<QuestionEvalDTO> evaluations) {
        List<String> highlights = new ArrayList<>();
        for (int i = 0; i < qaRecords.size(); i++) {
            QaRecord q = qaRecords.get(i);
            QuestionEvalDTO eval = i < evaluations.size() ? evaluations.get(i) : null;
            int score = eval != null ? eval.score() : 0;
            String feedback = eval != null && eval.feedback() != null ? eval.feedback() : "";
            String shortQ = q.question().length() > 50 ? q.question().substring(0, 50) + "..." : q.question();
            String shortF = feedback.length() > 80 ? feedback.substring(0, 80) + "..." : feedback;
            highlights.add(String.format("- Q%d | %s | 分数:%d | 反馈:%s", q.questionIndex() + 1, shortQ, score, shortF));
        }
        return highlights.stream().limit(20).collect(Collectors.joining("\n"));
    }

    // ---- CoVe-Lite 辅助方法 ----

    private List<QuestionEvalDTO> runCoVeVerification(
            ChatClient chatClient, String sessionId,
            List<QuestionEvalDTO> mergedEvaluations, List<QaRecord> qaRecords,
            String resumeContext, String referenceContext) {

        String draftJson = serializeMergedEvaluations(mergedEvaluations);
        CoVeVerificationService.VerificationCorrections corrections = coVeVerificationService.verify(
            chatClient, sessionId, draftJson, qaRecords, resumeContext, referenceContext
        );
        return applyCorrections(mergedEvaluations, corrections);
    }

    private String serializeMergedEvaluations(List<QuestionEvalDTO> mergedEvaluations) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(mergedEvaluations);
        } catch (Exception e) {
            log.warn("CoVe 草稿 JSON 序列化失败，降级为文本格式: {}", e.getMessage());
            StringBuilder sb = new StringBuilder("[\n");
            for (QuestionEvalDTO eval : mergedEvaluations) {
                sb.append(String.format(
                    "  { questionIndex: %d, score: %d, feedback: %s, referenceAnswer: %s }\n",
                    eval.questionIndex(), eval.score(),
                    truncateForCoVe(eval.feedback(), 200),
                    truncateForCoVe(eval.referenceAnswer(), 300)
                ));
            }
            sb.append("]");
            return sb.toString();
        }
    }

    private String truncateForCoVe(String text, int maxLen) {
        if (text == null) return "\"\"";
        String escaped = text.replace("\"", "\\\"");
        if (escaped.length() <= maxLen) return "\"" + escaped + "\"";
        return "\"" + escaped.substring(0, maxLen) + "...\"";
    }

    private List<QuestionEvalDTO> applyCorrections(
            List<QuestionEvalDTO> mergedEvaluations,
            CoVeVerificationService.VerificationCorrections corrections) {

        if (corrections == null || corrections.corrections() == null || corrections.corrections().isEmpty()) {
            return mergedEvaluations;
        }

        // 按 questionIndex 建索引，O(1) 查找
        Map<Integer, CoVeVerificationService.QuestionCorrection> correctionMap = new HashMap<>();
        for (CoVeVerificationService.QuestionCorrection c : corrections.corrections()) {
            correctionMap.put(c.questionIndex(), c);
        }

        List<QuestionEvalDTO> result = new ArrayList<>(mergedEvaluations.size());
        for (QuestionEvalDTO original : mergedEvaluations) {
            CoVeVerificationService.QuestionCorrection c = correctionMap.get(original.questionIndex());
            if (c == null) {
                result.add(original);
                continue;
            }

            // 逐字段应用修正，null 表示不改
            int score = c.correctedScore() != null ? c.correctedScore() : original.score();
            String feedback = c.correctedFeedback() != null ? c.correctedFeedback() : original.feedback();
            String refAnswer = c.correctedReference() != null ? c.correctedReference() : original.referenceAnswer();

            log.debug("CoVe 修正: questionIndex={}, score {}->{}, reason={}",
                original.questionIndex(), original.score(), score, c.reason());

            result.add(new QuestionEvalDTO(
                original.questionIndex(), score, feedback, refAnswer, original.keyPoints()
            ));
        }
        return result;
    }
}
