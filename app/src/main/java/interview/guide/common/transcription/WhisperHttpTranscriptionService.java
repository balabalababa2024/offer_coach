package interview.guide.common.transcription;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * 调用本地 Whisper HTTP 服务的转写实现。
 *
 * 服务契约：POST {whisper-url}/transcribe，multipart 字段 file，返回 {"text": "..."}。
 */
@Service
@ConditionalOnProperty(
    prefix = "app.transcription",
    name = "provider",
    havingValue = "whisper"
)
public class WhisperHttpTranscriptionService implements TranscriptionService {

    private final TranscriptionProperties properties;
    private final RestClient restClient;

    public WhisperHttpTranscriptionService(TranscriptionProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(Math.max(1, properties.getTimeoutSeconds()) * 1000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String transcribe(byte[] audio, String filename) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new ByteArrayResource(audio) {
            @Override
            public String getFilename() {
                return filename;
            }
        }).contentType(MediaType.APPLICATION_OCTET_STREAM);

        try {
            WhisperResponse response = restClient.post()
                .uri(properties.getWhisperUrl() + "/transcribe")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(builder.build())
                .retrieve()
                .body(WhisperResponse.class);

            if (response == null || response.text() == null || response.text().isBlank()) {
                throw new BusinessException(ErrorCode.AUDIO_TRANSCRIPTION_FAILED,
                    "Whisper 转写返回为空");
            }
            return response.text().trim();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.AUDIO_TRANSCRIPTION_FAILED,
                "Whisper 转写失败: " + e.getMessage());
        }
    }

    private record WhisperResponse(String text) {}
}
