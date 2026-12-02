package interview.guide.modules.resume.service;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 简历改写服务
 * 支持多种改写模式：STAR 法则 / 量化成果 / JD 适配 / ATS 优化 / 综合
 */
@Slf4j
@Service
public class ResumeRewriteService {

    private static final List<String> VALID_MODES = List.of(
        "STAR", "QUANTIFY", "JD_MATCH", "ATS", "COMPREHENSIVE"
    );

    private static final Map<String, String> MODE_DESCRIPTIONS = Map.of(
        "STAR", "STAR 法则改写：让项目/实习经历有故事性（情境-任务-行动-结果）",
        "QUANTIFY", "量化成果改写：为模糊描述补充数据指标（百分比、绝对值）",
        "JD_MATCH", "JD 适配改写：根据目标岗位描述调整简历重点和关键词",
        "ATS", "ATS 优化改写：提高简历通过自动筛选的概率（关键词密度、格式）",
        "COMPREHENSIVE", "综合模式：自动识别每句话的最佳改写策略，兼顾以上所有"
    );

    private final LlmProviderRegistry llmProviderRegistry;
    private final StructuredOutputInvoker structuredOutputInvoker;
    private final ResumeRewriteProperties properties;
    private final ResourceLoader resourceLoader;

    // ---- Prompt 模板（构造时加载） ----
    private final PromptTemplate systemPromptTemplate;
    private final PromptTemplate userPromptTemplate;
    private final BeanOutputConverter<ResumeRewriteDTO> outputConverter;

    public ResumeRewriteService(LlmProviderRegistry llmProviderRegistry,
                                StructuredOutputInvoker structuredOutputInvoker,
                                ResumeRewriteProperties properties,
                                ResourceLoader resourceLoader) throws IOException {
        this.llmProviderRegistry = llmProviderRegistry;
        this.structuredOutputInvoker = structuredOutputInvoker;
        this.properties = properties;
        this.resourceLoader = resourceLoader;

        this.systemPromptTemplate = new PromptTemplate(loadPrompt(properties.getSystemPromptPath()));
        this.userPromptTemplate = new PromptTemplate(loadPrompt(properties.getUserPromptPath()));
        this.outputConverter = new BeanOutputConverter<>(ResumeRewriteDTO.class);
    }

    private String loadPrompt(String path) throws IOException {
        return resourceLoader.getResource(path).getContentAsString(StandardCharsets.UTF_8);
    }

    /**
     * 简历改写请求参数（DTO）
     */
    public record RewriteRequest(
        String resumeText,
        String mode,          // STAR / QUANTIFY / JD_MATCH / ATS / COMPREHENSIVE
        String jdText,        // 可选，JD_MATCH 模式需要
        String llmProvider    // 可选，指定 LLM
    ) {}

    /**
     * 简历改写最终返回结果
     */
    public record ResumeRewriteResponse(
        String overallSummary,
        int rewriteCount,
        List<RewriteItem> rewrites,
        List<String> overallSuggestions,
        List<String> jdKeywords
    ) {}

    public record RewriteItem(
        String section,
        String mode,
        String original,
        String rewritten,
        String reason,
        String suggestedPattern
    ) {}

    // ---- LLM 内部 DTO ----
    private record ResumeRewriteDTO(
        String overallSummary,
        int rewriteCount,
        List<RewriteItem> rewrites,
        List<String> overallSuggestions,
        List<String> jdKeywords
    ) {}

    /**
     * 执行简历改写
     *
     * @param request 改写请求
     * @return 改写结果
     */
    public ResumeRewriteResponse rewrite(RewriteRequest request) {
        // 参数校验
        if (request.resumeText() == null || request.resumeText().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "简历内容不能为空");
        }

        String mode = normalizeMode(request.mode());
        if ("JD_MATCH".equals(mode) && (request.jdText() == null || request.jdText().isBlank())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "JD 适配模式需要提供目标 JD 内容");
        }

        log.info("开始简历改写: mode={}, resumeLength={}, jdLength={}",
            mode, request.resumeText().length(),
            request.jdText() != null ? request.jdText().length() : 0);

        try {
            ChatClient chatClient = (request.llmProvider() != null && !request.llmProvider().isBlank())
                ? llmProviderRegistry.getChatClientOrDefault(request.llmProvider())
                : llmProviderRegistry.getDefaultChatClient();

            String systemPrompt = systemPromptTemplate.render();

            Map<String, Object> variables = new HashMap<>();
            variables.put("resumeText", request.resumeText());
            variables.put("rewriteMode", MODE_DESCRIPTIONS.getOrDefault(mode, MODE_DESCRIPTIONS.get("COMPREHENSIVE")));
            variables.put("jdText", request.jdText() != null ? request.jdText() : "（未提供，跳过 JD 适配）");
            String userPrompt = userPromptTemplate.render(variables);

            String systemPromptWithFormat = systemPrompt + "\n\n" + outputConverter.getFormat();

            ResumeRewriteDTO dto = structuredOutputInvoker.invoke(
                chatClient, systemPromptWithFormat, userPrompt, outputConverter,
                ErrorCode.RESUME_ANALYSIS_FAILED, "简历改写失败：", "简历改写", log
            );

            if (dto == null) {
                throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "AI 返回为空，请重试");
            }

            ResumeRewriteResponse response = new ResumeRewriteResponse(
                dto.overallSummary() != null ? dto.overallSummary() : "",
                dto.rewriteCount(),
                dto.rewrites() != null ? dto.rewrites() : List.of(),
                dto.overallSuggestions() != null ? dto.overallSuggestions() : List.of(),
                dto.jdKeywords() != null ? dto.jdKeywords() : List.of()
            );

            log.info("简历改写完成: rewriteCount={}, overallSuggestions={}",
                response.rewriteCount(), response.overallSuggestions().size());

            return response;

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("简历改写失败: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.RESUME_ANALYSIS_FAILED, "简历改写失败：" + e.getMessage());
        }
    }

    private String normalizeMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return "COMPREHENSIVE";
        }
        String upper = mode.toUpperCase().trim();
        if (VALID_MODES.contains(upper)) {
            return upper;
        }
        log.warn("未知改写模式 {}，降级为综合模式", mode);
        return "COMPREHENSIVE";
    }

    /**
     * 获取所有支持的改写模式及其描述（给前端下拉选择用）
     */
    public Map<String, String> getAvailableModes() {
        return Map.copyOf(MODE_DESCRIPTIONS);
    }
}
