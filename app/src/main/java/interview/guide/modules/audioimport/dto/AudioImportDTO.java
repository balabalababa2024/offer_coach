package interview.guide.modules.audioimport.dto;

import interview.guide.modules.audioimport.model.AudioImportEntity;

import java.time.LocalDateTime;

public record AudioImportDTO(
    Long id,
    String filename,
    Long fileSize,
    String contentType,
    String status,
    String transcript,
    String error,
    LocalDateTime createdAt,
    LocalDateTime completedAt
) {
    public static AudioImportDTO from(AudioImportEntity entity) {
        return new AudioImportDTO(
            entity.getId(),
            entity.getOriginalFilename(),
            entity.getFileSize(),
            entity.getContentType(),
            entity.getStatus() != null ? entity.getStatus().name() : null,
            entity.getTranscriptText(),
            entity.getErrorMessage(),
            entity.getCreatedAt(),
            entity.getCompletedAt()
        );
    }
}
