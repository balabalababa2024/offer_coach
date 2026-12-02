package interview.guide.modules.voiceinterview.repository;

import interview.guide.modules.voiceinterview.model.ProctorEventType;
import interview.guide.modules.voiceinterview.model.VoiceProctorEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface VoiceProctorEventRepository extends JpaRepository<VoiceProctorEventEntity, Long> {

    List<VoiceProctorEventEntity> findBySessionIdOrderByStartedAtAsc(Long sessionId);

    List<VoiceProctorEventEntity> findByCreatedAtBefore(LocalDateTime createdAt);

    long countBySessionId(Long sessionId);

    long countBySessionIdAndEventType(Long sessionId, ProctorEventType eventType);
}
