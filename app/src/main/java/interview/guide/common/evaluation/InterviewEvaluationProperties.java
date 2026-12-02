package interview.guide.common.evaluation;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.interview.evaluation")
public class InterviewEvaluationProperties {

    private int batchSize = 8;
    private String systemPromptPath = "classpath:prompts/interview-evaluation-system.st";
    private String userPromptPath = "classpath:prompts/interview-evaluation-user.st";
    private String summarySystemPromptPath = "classpath:prompts/interview-evaluation-summary-system.st";
    private String summaryUserPromptPath = "classpath:prompts/interview-evaluation-summary-user.st";

    /** 行为面专用评估模板路径（behavioral/hr skill 使用） */
    private BehavioralPromptPaths behavioral = new BehavioralPromptPaths();

    /**
     * CoVe-Lite 自校验开关。
     * 开启后，批次评估完成后会额外调用一次 LLM 对整份草稿做分数/参考答案/反馈的自校验，
     * 降低幻觉率。默认为 true。
     */
    private boolean coveEnabled = true;

    private String coveSystemPromptPath = "classpath:prompts/interview-evaluation-cove-system.st";
    private String coveUserPromptPath = "classpath:prompts/interview-evaluation-cove-user.st";

    @Data
    public static class BehavioralPromptPaths {
        private String systemPromptPath = "classpath:prompts/behavioral-evaluation-system.st";
        private String userPromptPath = "classpath:prompts/behavioral-evaluation-user.st";
        private String summarySystemPromptPath = "classpath:prompts/behavioral-evaluation-summary-system.st";
        private String summaryUserPromptPath = "classpath:prompts/behavioral-evaluation-summary-user.st";
    }
}
