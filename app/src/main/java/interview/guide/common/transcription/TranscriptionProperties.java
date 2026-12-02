package interview.guide.common.transcription;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 录音转写配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.transcription")
public class TranscriptionProperties {

    /** mock | whisper */
    private String provider = "mock";

    /** 本地 Whisper HTTP 服务地址 */
    private String whisperUrl = "http://localhost:8090";

    /** 转写超时（秒） */
    private int timeoutSeconds = 300;
}
