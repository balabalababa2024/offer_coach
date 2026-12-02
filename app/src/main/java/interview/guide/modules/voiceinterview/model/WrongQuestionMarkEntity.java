package interview.guide.modules.voiceinterview.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户手动标记的错题。
 */
@Entity
@Table(
    name = "wrong_question_marks",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_wrong_mark_user_session_question",
        columnNames = {"user_id", "session_id", "question_index"}
    ),
    indexes = @Index(name = "idx_wrong_mark_user", columnList = "user_id,created_at")
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WrongQuestionMarkEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 64, nullable = false)
    private String userId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "question_index", nullable = false)
    private Integer questionIndex;

    @Column(name = "question_text", columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "category", length = 128)
    private String category;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
