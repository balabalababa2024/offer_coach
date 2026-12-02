package interview.guide.modules.voiceinterview.controller;

import interview.guide.common.result.Result;
import interview.guide.modules.voiceinterview.model.ProctorEventType;
import interview.guide.modules.voiceinterview.model.UserConsentEntity;
import interview.guide.modules.voiceinterview.model.VoiceProctorEventEntity;
import interview.guide.modules.voiceinterview.service.VoiceProctorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 语音面试摄像头监考接口：事件上报、抓拍查看、知情同意。
 */
@Slf4j
@RestController
@RequestMapping("/api/voice-interview")
@RequiredArgsConstructor
@Tag(name = "语音面试监考", description = "摄像头抓拍、离屏事件与知情同意")
public class VoiceProctorController {

    private final VoiceProctorService proctorService;

    @PostMapping(
        value = "/sessions/{sessionId}/proctor-events",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public Result<ProctorEventDTO> recordEvent(
        @PathVariable Long sessionId,
        @RequestParam ProctorEventType eventType,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startedAt,
        @RequestParam(required = false) Long durationMs,
        @RequestParam(required = false) Double confidence,
        @RequestPart(required = false) MultipartFile snapshot
    ) {
        VoiceProctorEventEntity event = proctorService.recordEvent(
            sessionId, eventType, startedAt, durationMs, confidence, snapshot);
        return Result.success(ProctorEventDTO.from(event));
    }

    @GetMapping("/sessions/{sessionId}/proctor-events")
    public Result<List<ProctorEventDTO>> listEvents(@PathVariable Long sessionId) {
        List<ProctorEventDTO> events = proctorService.listEvents(sessionId).stream()
            .map(ProctorEventDTO::from)
            .toList();
        return Result.success(events);
    }

    @GetMapping("/sessions/{sessionId}/proctor-events/{eventId}/snapshot")
    public ResponseEntity<byte[]> getSnapshot(@PathVariable Long sessionId,
                                              @PathVariable Long eventId) {
        byte[] snapshot = proctorService.loadSnapshot(sessionId, eventId);
        if (snapshot == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
            .contentType(MediaType.IMAGE_JPEG)
            .body(snapshot);
    }

    @PostMapping("/consent")
    public Result<Void> recordConsent(@RequestBody ConsentRequest request,
                                      HttpServletRequest httpRequest) {
        proctorService.recordConsent(
            request.type(),
            request.version(),
            clientIp(httpRequest),
            httpRequest.getHeader("User-Agent")
        );
        return Result.success(null);
    }

    @GetMapping("/consent")
    public Result<ConsentDTO> latestConsent(@RequestParam String type) {
        UserConsentEntity consent = proctorService.latestConsent(type);
        if (consent == null) {
            return Result.success(null);
        }
        return Result.success(new ConsentDTO(
            consent.getConsentType(), consent.getVersion(), consent.getConsentedAt()));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    public record ProctorEventDTO(
        Long id,
        String eventType,
        LocalDateTime startedAt,
        Long durationMs,
        Double confidence,
        boolean snapshotAvailable
    ) {
        static ProctorEventDTO from(VoiceProctorEventEntity event) {
            return new ProctorEventDTO(
                event.getId(),
                event.getEventType().name(),
                event.getStartedAt(),
                event.getDurationMs(),
                event.getConfidence(),
                event.getSnapshotKey() != null && !event.getSnapshotKey().isBlank()
            );
        }
    }

    public record ConsentRequest(String type, String version) {}

    public record ConsentDTO(String type, String version, LocalDateTime consentedAt) {}
}
