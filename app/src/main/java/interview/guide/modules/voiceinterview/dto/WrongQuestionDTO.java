package interview.guide.modules.voiceinterview.dto;

import java.time.LocalDateTime;

/**
 * 错题清单条目。
 */
public record WrongQuestionDTO(
    String question,
    String category,
    int errorCount,
    LocalDateTime lastWrongAt,
    Long lastSessionId,
    boolean manual
) {}
