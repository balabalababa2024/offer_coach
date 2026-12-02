package interview.guide.modules.audioimport.controller;

import interview.guide.common.auth.SecurityUtils;
import interview.guide.common.result.Result;
import interview.guide.modules.audioimport.dto.AudioImportDTO;
import interview.guide.modules.audioimport.service.AudioImportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 外部录音导入与转写复盘。
 */
@Slf4j
@RestController
@RequestMapping("/api/voice-interview/imports")
@RequiredArgsConstructor
@Tag(name = "录音导入", description = "上传外部面试录音、异步转写与复盘")
public class AudioImportController {

    private final AudioImportService audioImportService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<AudioImportDTO> upload(@RequestPart("file") MultipartFile file) {
        String userId = SecurityUtils.currentUserExternalId();
        log.info("上传录音导入: userId={}, file={}", userId,
            file != null ? file.getOriginalFilename() : null);
        return Result.success(audioImportService.create(userId, file));
    }

    @GetMapping
    public Result<List<AudioImportDTO>> list() {
        return Result.success(audioImportService.list(SecurityUtils.currentUserExternalId()));
    }

    @GetMapping("/{id}")
    public Result<AudioImportDTO> get(@PathVariable Long id) {
        return Result.success(audioImportService.get(SecurityUtils.currentUserExternalId(), id));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        audioImportService.delete(SecurityUtils.currentUserExternalId(), id);
        return Result.success(null);
    }
}
