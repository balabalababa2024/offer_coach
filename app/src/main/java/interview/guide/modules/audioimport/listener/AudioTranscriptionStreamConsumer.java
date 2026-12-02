package interview.guide.modules.audioimport.listener;

import interview.guide.common.async.AbstractStreamConsumer;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.modules.audioimport.model.AudioImportStatus;
import interview.guide.modules.audioimport.repository.AudioImportRepository;
import interview.guide.modules.audioimport.service.AudioImportService;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.stream.StreamMessageId;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 录音转写 Stream 消费者。
 */
@Slf4j
@Component
public class AudioTranscriptionStreamConsumer
    extends AbstractStreamConsumer<AudioTranscriptionStreamConsumer.AudioTask> {

    private final AudioImportService audioImportService;
    private final AudioImportRepository repository;
    private final AudioTranscriptionStreamProducer producer;

    public AudioTranscriptionStreamConsumer(RedisService redisService,
                                            AudioImportService audioImportService,
                                            AudioImportRepository repository,
                                            AudioTranscriptionStreamProducer producer) {
        super(redisService);
        this.audioImportService = audioImportService;
        this.repository = repository;
        this.producer = producer;
    }

    record AudioTask(Long importId) {}

    @Override
    protected String taskDisplayName() {
        return "录音转写";
    }

    @Override
    protected String streamKey() {
        return AsyncTaskStreamConstants.AUDIO_TRANSCRIBE_STREAM_KEY;
    }

    @Override
    protected String groupName() {
        return AsyncTaskStreamConstants.AUDIO_TRANSCRIBE_GROUP_NAME;
    }

    @Override
    protected String consumerPrefix() {
        return AsyncTaskStreamConstants.AUDIO_TRANSCRIBE_CONSUMER_PREFIX;
    }

    @Override
    protected String threadName() {
        return "audio-transcribe-consumer";
    }

    @Override
    protected AudioTask parsePayload(StreamMessageId messageId, Map<String, String> data) {
        String importId = data.get(AsyncTaskStreamConstants.FIELD_AUDIO_IMPORT_ID);
        if (importId == null) {
            log.warn("录音转写消息格式错误，跳过: messageId={}", messageId);
            return null;
        }
        try {
            return new AudioTask(Long.parseLong(importId));
        } catch (NumberFormatException e) {
            log.warn("录音转写消息 ID 非法，跳过: messageId={}, importId={}", messageId, importId);
            return null;
        }
    }

    @Override
    protected String payloadIdentifier(AudioTask payload) {
        return "audioImportId=" + payload.importId();
    }

    @Override
    protected boolean shouldSkip(AudioTask payload) {
        return repository.findById(payload.importId())
            .map(entity -> entity.getStatus() == AudioImportStatus.COMPLETED)
            .orElse(true);
    }

    @Override
    protected void markProcessing(AudioTask payload) {
        audioImportService.markProcessing(payload.importId());
    }

    @Override
    protected void processBusiness(AudioTask payload) {
        if (!repository.existsById(payload.importId())) {
            log.warn("录音导入记录已删除，跳过转写: id={}", payload.importId());
            return;
        }
        audioImportService.transcribe(payload.importId());
    }

    @Override
    protected void markCompleted(AudioTask payload) {
        // 转写成功时 AudioImportService 已写入 COMPLETED
    }

    @Override
    protected void markFailed(AudioTask payload, String error) {
        audioImportService.markFailed(payload.importId(), error);
    }

    @Override
    protected void retryMessage(AudioTask payload, int retryCount) {
        producer.retryTask(payload.importId(), retryCount);
    }
}
