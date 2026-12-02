package interview.guide.modules.audioimport.listener;

import interview.guide.common.async.AbstractStreamProducer;
import interview.guide.common.constant.AsyncTaskStreamConstants;
import interview.guide.common.transaction.TransactionalExecutor;
import interview.guide.infrastructure.redis.RedisService;
import interview.guide.modules.audioimport.model.AudioImportStatus;
import interview.guide.modules.audioimport.repository.AudioImportRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 录音转写任务生产者。
 */
@Slf4j
@Component
public class AudioTranscriptionStreamProducer extends AbstractStreamProducer<AudioTranscriptionStreamProducer.Task> {

    private final AudioImportRepository repository;
    private final TransactionalExecutor transactionalExecutor;

    public AudioTranscriptionStreamProducer(RedisService redisService,
                                            AudioImportRepository repository,
                                            TransactionalExecutor transactionalExecutor) {
        super(redisService);
        this.repository = repository;
        this.transactionalExecutor = transactionalExecutor;
    }

    public void sendTask(Long importId) {
        sendTask(new Task(importId, 0));
    }

    public void retryTask(Long importId, int retryCount) {
        sendTask(new Task(importId, retryCount));
    }

    record Task(Long importId, int retryCount) {}

    @Override
    protected String taskDisplayName() {
        return "录音转写";
    }

    @Override
    protected String streamKey() {
        return AsyncTaskStreamConstants.AUDIO_TRANSCRIBE_STREAM_KEY;
    }

    @Override
    protected Map<String, String> buildMessage(Task task) {
        return Map.of(
            AsyncTaskStreamConstants.FIELD_AUDIO_IMPORT_ID, String.valueOf(task.importId()),
            AsyncTaskStreamConstants.FIELD_RETRY_COUNT, String.valueOf(task.retryCount())
        );
    }

    @Override
    protected String payloadIdentifier(Task task) {
        return "audioImportId=" + task.importId();
    }

    @Override
    protected void onSendFailed(Task task, String error) {
        transactionalExecutor.runRequiresNew(() -> repository.findById(task.importId())
            .ifPresent(entity -> {
                entity.setStatus(AudioImportStatus.FAILED);
                entity.setErrorMessage(truncateError(error));
                repository.save(entity);
            }));
    }
}
