package interview.guide.modules.voiceinterview.service;

import interview.guide.common.auth.SecurityUtils;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.modules.voiceinterview.config.VoiceProctoringProperties;
import interview.guide.modules.voiceinterview.model.ProctorEventType;
import interview.guide.modules.voiceinterview.model.UserConsentEntity;
import interview.guide.modules.voiceinterview.model.VoiceInterviewSessionEntity;
import interview.guide.modules.voiceinterview.model.VoiceProctorEventEntity;
import interview.guide.modules.voiceinterview.repository.UserConsentRepository;
import interview.guide.modules.voiceinterview.repository.VoiceInterviewSessionRepository;
import interview.guide.modules.voiceinterview.repository.VoiceProctorEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 摄像头监考：事件记录、抓拍存储、行为分与保留期清理。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VoiceProctorService {

    private final VoiceProctorEventRepository eventRepository;
    private final VoiceInterviewSessionRepository sessionRepository;
    private final UserConsentRepository consentRepository;
    private final FileStorageService storageService;
    private final VoiceProctoringProperties properties;

    public VoiceProctorEventEntity recordEvent(Long sessionId,
                                               ProctorEventType eventType,
                                               LocalDateTime startedAt,
                                               Long durationMs,
                                               Double confidence,
                                               MultipartFile snapshot) {
        VoiceInterviewSessionEntity session = requireOwnedSession(sessionId);

        String snapshotKey = null;
        // 外部存储调用放在事务/数据库写入之前
        if (snapshot != null && !snapshot.isEmpty()) {
            snapshotKey = storageService.uploadVoiceSnapshot(snapshot, session.getUserId(), sessionId);
        }

        VoiceProctorEventEntity event = VoiceProctorEventEntity.builder()
            .sessionId(sessionId)
            .userId(session.getUserId())
            .eventType(eventType)
            .startedAt(startedAt != null ? startedAt : LocalDateTime.now())
            .durationMs(durationMs != null ? Math.max(0, durationMs) : 0L)
            .confidence(confidence)
            .snapshotKey(snapshotKey)
            .build();
        return eventRepository.save(event);
    }

    public List<VoiceProctorEventEntity> listEvents(Long sessionId) {
        requireOwnedSession(sessionId);
        return eventRepository.findBySessionIdOrderByStartedAtAsc(sessionId);
    }

    public byte[] loadSnapshot(Long sessionId, Long eventId) {
        requireOwnedSession(sessionId);
        VoiceProctorEventEntity event = eventRepository.findById(eventId)
            .filter(e -> sessionId.equals(e.getSessionId()))
            .orElseThrow(() -> new BusinessException(ErrorCode.VOICE_EVALUATION_NOT_FOUND,
                "抓拍记录不存在"));
        if (event.getSnapshotKey() == null || event.getSnapshotKey().isBlank()) {
            return null;
        }
        return storageService.downloadFile(event.getSnapshotKey());
    }

    public int eventCount(Long sessionId) {
        return (int) eventRepository.countBySessionId(sessionId);
    }

    public int behaviorScore(Long sessionId) {
        long absenceCount = eventRepository.countBySessionIdAndEventType(
            sessionId, ProctorEventType.NO_FACE);
        long coveredCount = eventRepository.countBySessionIdAndEventType(
            sessionId, ProctorEventType.CAMERA_COVERED);
        return VoiceProctorScoreCalculator.behaviorScore(
            absenceCount,
            coveredCount,
            properties.getPenaltyPerAbsence(),
            properties.getMaxAbsencePenalty(),
            properties.getCameraCoveredPenalty()
        );
    }

    public int finalScore(int technicalScore, int behaviorScore, boolean proctoringApplied) {
        return VoiceProctorScoreCalculator.finalScore(
            technicalScore, behaviorScore, proctoringApplied, properties.getBehaviorWeight());
    }

    /**
     * 删除会话的抓拍与事件（随会话删除）。
     */
    public void deleteEventsForSession(Long sessionId) {
        List<VoiceProctorEventEntity> events =
            eventRepository.findBySessionIdOrderByStartedAtAsc(sessionId);
        for (VoiceProctorEventEntity event : events) {
            deleteSnapshotQuietly(event.getSnapshotKey());
        }
        eventRepository.deleteAll(events);
        log.info("Deleted proctor events for session: {}, count={}", sessionId, events.size());
    }

    /**
     * 每天凌晨清理超过保留期的抓拍与事件。
     */
    @Scheduled(cron = "0 0 3 * * *")
    public void cleanupExpiredEvents() {
        int retentionDays = properties.getRetentionDays();
        if (retentionDays <= 0) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        List<VoiceProctorEventEntity> expired = eventRepository.findByCreatedAtBefore(cutoff);
        if (expired.isEmpty()) {
            return;
        }
        for (VoiceProctorEventEntity event : expired) {
            deleteSnapshotQuietly(event.getSnapshotKey());
        }
        eventRepository.deleteAll(expired);
        log.info("Cleaned {} expired proctor events (retentionDays={})",
            expired.size(), retentionDays);
    }

    public UserConsentEntity recordConsent(String type, String version,
                                           String ip, String userAgent) {
        if (type == null || type.isBlank() || version == null || version.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "同意类型和版本不能为空");
        }
        String userId = SecurityUtils.currentUserExternalId();
        UserConsentEntity consent = UserConsentEntity.builder()
            .userId(userId)
            .consentType(type.trim().toUpperCase())
            .version(version.trim())
            .consentedAt(LocalDateTime.now())
            .ip(ip)
            .userAgent(userAgent != null && userAgent.length() > 512
                ? userAgent.substring(0, 512) : userAgent)
            .build();
        return consentRepository.save(consent);
    }

    public UserConsentEntity latestConsent(String type) {
        String userId = SecurityUtils.currentUserExternalId();
        return consentRepository
            .findTopByUserIdAndConsentTypeOrderByConsentedAtDesc(
                userId, type == null ? "" : type.trim().toUpperCase())
            .orElse(null);
    }

    private VoiceInterviewSessionEntity requireOwnedSession(Long sessionId) {
        VoiceInterviewSessionEntity session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new BusinessException(ErrorCode.VOICE_SESSION_NOT_FOUND,
                "语音面试会话不存在: " + sessionId));
        String currentUser = SecurityUtils.currentUserExternalId();
        if (session.getUserId() == null || !session.getUserId().equals(currentUser)) {
            throw new BusinessException(ErrorCode.VOICE_SESSION_NOT_FOUND,
                "语音面试会话不存在: " + sessionId);
        }
        return session;
    }

    private void deleteSnapshotQuietly(String snapshotKey) {
        if (snapshotKey == null || snapshotKey.isBlank()) {
            return;
        }
        try {
            storageService.deleteObject(snapshotKey);
        } catch (Exception e) {
            log.warn("删除抓拍文件失败: key={}, error={}", snapshotKey, e.getMessage());
        }
    }
}
