package interview.guide.common.evaluation;

import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CoVe-Lite 面试评估自校验服务
 *
 * 在批次评估完成后，对整份草稿做单次全量 LLM 自校验，找出分数/反馈/参考答案中的明显错误，
 * 输出结构化的修正列表。这是一次额外的 LLM 调用（+1），在保证开销可控的前提下降低幻觉率。
 *
 * 降级策略：CoVe 调用失败时返回空修正列表，评估流程继续使用原始草稿结果，不中断。
 */
@Service
public class CoVeVerificationService {

    private static final Logger log = LoggerFactory.getLogger(CoVeVerificationService.class);

    /** CoVe 自校验的结构化输出 DTO */
    public record VerificationCorrections(
        List<QuestionCorrection> corrections
    ) {}

    /** 单题修正项，null 字段表示不改 */
    public record QuestionCorrection(
        int questionIndex,
        Integer correctedScore,
        String correctedFeedback,
        String correctedReference,
        String reason
    ) {}

    private final StructuredOutputInvoker structuredOutputInvoker;
    private final BeanOutputConverter<VerificationCorrections> outputConverter;
    private final PromptTemplate systemPromptTemplate;
    private final PromptTemplate userPromptTemplate;

    public CoVeVerificationService(
            StructuredOutputInvoker structuredOutputInvoker,
            ResourceLoader resourceLoader,
            InterviewEvaluationProperties evaluationProperties) throws IOException {
        this.structuredOutputInvoker = structuredOutputInvoker;
        this.outputConverter = new BeanOutputConverter<>(VerificationCorrections.class);

        this.systemPromptTemplate = new PromptTemplate(
            loadPrompt(resourceLoader, evaluationProperties.getCoveSystemPromptPath())
        );
        this.userPromptTemplate = new PromptTemplate(
            loadPrompt(resourceLoader, evaluationProperties.getCoveUserPromptPath())
        );
    }

    private String loadPrompt(ResourceLoader resourceLoader, String path) throws IOException {
        Resource resource = resourceLoader.getResource(path);
        return resource.getContentAsString(StandardCharsets.UTF_8);
    }

    /**
     * 对合并后的评估草稿做 CoVe-Lite 自校验。
     *
     * @param chatClient       LLM 客户端
     * @param sessionId        会话 ID（仅用于日志）
     * @param draftEvaluationJson 批次合并后的评估草稿 JSON（由调用方序列化）
     * @param qaRecords        原始问答记录
     * @param resumeContext    简历摘要（已截断）
     * @param referenceContext 参考基线（已截断）
     * @return 修正列表；失败时返回空列表，不会返回 null
     */
    public VerificationCorrections verify(
            ChatClient chatClient,
            String sessionId,
            String draftEvaluationJson,
            List<QaRecord> qaRecords,
            String resumeContext,
            String referenceContext) {

        String systemPrompt = systemPromptTemplate.render();
        String qaText = buildQAText(qaRecords);

        Map<String, Object> variables = new HashMap<>();
        variables.put("resumeText", resumeContext != null ? resumeContext : "无");
        variables.put("qaRecords", qaText);
        variables.put("referenceContext",
            (referenceContext != null && !referenceContext.isBlank()) ? referenceContext : "无");
        variables.put("draftEvaluation", draftEvaluationJson);

        String userPrompt = userPromptTemplate.render(variables);
        String systemWithFormat = systemPrompt + "\n\n" + outputConverter.getFormat();

        try {
            VerificationCorrections corrections = structuredOutputInvoker.invoke(
                chatClient, systemWithFormat, userPrompt, outputConverter,
                ErrorCode.INTERVIEW_EVALUATION_FAILED, "CoVe 自校验失败：",
                "CoVe 评估自校验", log
            );

            int size = corrections != null && corrections.corrections() != null
                ? corrections.corrections().size() : 0;
            log.info("CoVe 自校验完成: sessionId={}, 修正{}处", sessionId, size);
            return corrections != null ? corrections : new VerificationCorrections(List.of());
        } catch (Exception e) {
            log.warn("CoVe 自校验失败，降级使用原始草稿: sessionId={}, error={}",
                sessionId, e.getMessage());
            return new VerificationCorrections(List.of());
        }
    }

    private String buildQAText(List<QaRecord> qaRecords) {
        StringBuilder sb = new StringBuilder();
        for (QaRecord q : qaRecords) {
            sb.append(String.format("Q%d [%s]: %s\n",
                q.questionIndex() + 1, q.category(), q.question()));
            sb.append(String.format("A: %s\n\n",
                q.userAnswer() != null ? q.userAnswer() : "(未回答)"));
        }
        return sb.toString();
    }
}
