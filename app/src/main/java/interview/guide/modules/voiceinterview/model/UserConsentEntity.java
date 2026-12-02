package interview.guide.modules.voiceinterview.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户知情同意记录（摄像头、录音等）。
 */
@Entity
@Table(
    name = "user_consents",
    indexes = {
        @Index(name = "idx_consent_user_type", columnList = "user_id,consent_type,consented_at")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserConsentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", length = 64, nullable = false)
    private String userId;

    @Column(name = "consent_type", length = 32, nullable = false)
    private String consentType;

    @Column(name = "version", length = 32, nullable = false)
    private String version;

    @Column(name = "consented_at", nullable = false)
    private LocalDateTime consentedAt;

    @Column(name = "ip", length = 64)
    private String ip;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @PrePersist
    protected void onCreate() {
        if (this.consentedAt == null) {
            this.consentedAt = LocalDateTime.now();
        }
    }
}
