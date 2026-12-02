package interview.guide.common.transcription;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 本地演示/测试用转写：返回固定文本，不依赖外部 ASR。
 */
@Service
@ConditionalOnProperty(
    prefix = "app.transcription",
    name = "provider",
    havingValue = "mock",
    matchIfMissing = true
)
public class MockTranscriptionService implements TranscriptionService {

    private static final String MOCK_TRANSCRIPT = """
        面试官：请先做一个简单的自我介绍。
        候选人：你好，我是计算机相关专业的应届生，主要做 Java 后端开发，熟悉 Spring Boot、MySQL 和 Redis。
        面试官：请说明你在项目中如何设计缓存，以及如何避免缓存穿透和雪崩。
        候选人：我会先做空值缓存和布隆过滤，热点数据设置随机过期时间，并对缓存更新做互斥锁。
        面试官：如果线上接口突然变慢，你会怎么排查？
        候选人：先看监控和日志，再定位是数据库、缓存还是下游依赖，最后根据慢查询和线程栈定位问题。
        面试官：好的，今天的面试到这里。
        """;

    @Override
    public String transcribe(byte[] audio, String filename) {
        return MOCK_TRANSCRIPT.trim();
    }
}
