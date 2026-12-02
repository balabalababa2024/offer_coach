package interview.guide.modules.audioimport.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.transcription.TranscriptionService;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.modules.audioimport.dto.AudioImportDTO;
import interview.guide.modules.audioimport.listener.AudioTranscriptionStreamProducer;
import interview.guide.modules.audioimport.model.AudioImportEntity;
import interview.guide.modules.audioimport.model.AudioImportStatus;
import interview.guide.modules.audioimport.repository.AudioImportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 外部录音导入与异步转写。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AudioImportService {

    private static final long MAX_SIZE = 50L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
        "mp3", "wav", "m4a", "aac", "ogg", "webm", "flac"
    );

    private final AudioImportRepository repository;
    private final FileStorageService storageService;
    private final TranscriptionService transcriptionService;
    private final AudioTranscriptionStreamProducer producer;

    public AudioImportDTO create(String userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请上传音频文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "音频文件不能超过 50MB");
        }
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "audio";
        String ext = extensionOf(filename);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ErrorCode.AUDIO_FILE_TYPE_NOT_SUPPORTED,
                "不支持的音频格式: " + ext);
        }

        // 对象存储调用在数据库写入之前，避免长事务
        String objectKey = storageService.uploadAudio(file, userId);

        AudioImportEntity entity = AudioImportEntity.builder()
            .userId(userId)
            .originalFilename(filename)
            .objectKey(objectKey)
            .fileSize(file.getSize())
            .contentType(file.getContentType())
            .status(AudioImportStatus.UPLOADED)
            .build();
        AudioImportEntity saved = repository.save(entity);
        producer.sendTask(saved.getId());
        log.info("音频导入已创建: id={}, user={}, file={}", saved.getId(), userId, filename);
        return AudioImportDTO.from(saved);
    }

    public List<AudioImportDTO> list(String userId) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId).stream()
            .map(AudioImportDTO::from)
            .toList();
    }

    public AudioImportDTO get(String userId, Long id) {
        return AudioImportDTO.from(requireOwned(userId, id));
    }

    public void delete(String userId, Long id) {
        AudioImportEntity entity = requireOwned(userId, id);
        try {
            storageService.deleteObject(entity.getObjectKey());
        } catch (Exception e) {
            log.warn("删除录音文件失败: id={}, key={}, error={}",
                id, entity.getObjectKey(), e.getMessage());
        }
        repository.delete(entity);
        log.info("音频导入已删除: id={}, user={}", id, userId);
    }

    /**
     * 由 Stream 消费者调用。外部 ASR 调用不在事务内。
     */
    public void transcribe(Long id) {
        AudioImportEntity entity = repository.findById(id).orElse(null);
        if (entity == null) {
            log.warn("音频导入记录不存在，跳过转写: id={}", id);
            return;
        }
        if (entity.getStatus() == AudioImportStatus.COMPLETED) {
            return;
        }

        markProcessing(id);
        try {
            byte[] audio = storageService.downloadFile(entity.getObjectKey());
            String transcript = transcriptionService.transcribe(audio, entity.getOriginalFilename());
            if (transcript == null || transcript.isBlank()) {
                throw new BusinessException(ErrorCode.AUDIO_TRANSCRIPTION_FAILED, "转写结果为空");
            }

            AudioImportEntity latest = repository.findById(id).orElse(null);
            if (latest == null) {
                return;
            }
            latest.setTranscriptText(transcript);
            latest.setStatus(AudioImportStatus.COMPLETED);
            latest.setErrorMessage(null);
            latest.setCompletedAt(LocalDateTime.now());
            repository.save(latest);
            log.info("音频转写完成: id={}, textLength={}", id, transcript.length());
        } catch (Exception e) {
            markFailed(id, e.getMessage());
            if (e instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(ErrorCode.AUDIO_TRANSCRIPTION_FAILED,
                "音频转写失败: " + e.getMessage());
        }
    }

    public void markProcessing(Long id) {
        repository.findById(id).ifPresent(entity -> {
            entity.setStatus(AudioImportStatus.PROCESSING);
            entity.setErrorMessage(null);
            repository.save(entity);
        });
    }

    public void markFailed(Long id, String error) {
        repository.findById(id).ifPresent(entity -> {
            entity.setStatus(AudioImportStatus.FAILED);
            entity.setErrorMessage(truncate(error));
            repository.save(entity);
        });
    }

    private AudioImportEntity requireOwned(String userId, Long id) {
        return repository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new BusinessException(ErrorCode.AUDIO_IMPORT_NOT_FOUND,
                "录音导入记录不存在: " + id));
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot >= 0 ? filename.substring(dot + 1).toLowerCase() : "";
    }

    private String truncate(String error) {
        if (error == null) {
            return null;
        }
        return error.length() > 500 ? error.substring(0, 500) : error;
    }
}
